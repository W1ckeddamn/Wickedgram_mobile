package com.exteragram.messenger.preferences.vault

import android.app.Dialog
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.exteragram.messenger.vault.VaultManager
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.ContactsController
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MediaController
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.RecyclerListView
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayList
import java.util.Date
import java.util.Locale

/** Isolated Vault gallery with category filter pills, statistics, preview, gallery export, jump-to-chat, and cleanup (8A). */
class VaultViewerActivity @JvmOverloads constructor(
    private val filterDialogId: Long = 0L,
) : BaseFragment() {

    companion object {
        private const val TAB_ALL = 0
        private const val TAB_PHOTOS = 1
        private const val TAB_VIDEOS = 2
        private const val TAB_AUDIO = 3
        private const val TAB_FILES = 4
        private const val MENU_CLEAR = 1
    }

    private val allRecords = ArrayList<VaultManager.VaultFileRecord>()
    private val visibleRecords = ArrayList<VaultManager.VaultFileRecord>()
    private var selectedTab = TAB_ALL
    private var listView: RecyclerListView? = null
    private var adapter: VaultGridAdapter? = null
    private var emptyView: LinearLayout? = null
    private var statsView: TextView? = null
    private val tabButtons = ArrayList<TextView>()

    override fun createView(context: Context): View {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back)
        actionBar.setAllowOverlayTitle(true)
        actionBar.setTitle(getString(R.string.WgVaultOpenGallery))
        val menu = actionBar.createMenu()
        menu.addItem(MENU_CLEAR, R.drawable.msg_delete)
        actionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
            override fun onItemClick(id: Int) {
                if (id == -1) {
                    finishFragment()
                } else if (id == MENU_CLEAR) {
                    confirmClear()
                }
            }
        })

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray, resourceProvider))
        }

        val statsTv = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f)
            setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourceProvider))
            setPadding(dp(16f), dp(8f), dp(16f), dp(4f))
        }
        statsView = statsTv
        root.addView(statsTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        val tabScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val tabRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12f), dp(4f), dp(12f), dp(8f))
        }
        tabButtons.clear()
        val tabs = listOf(
            TAB_ALL to getString(R.string.WgVaultTabAll),
            TAB_PHOTOS to getString(R.string.WgVaultTabPhotos),
            TAB_VIDEOS to getString(R.string.WgVaultTabVideos),
            TAB_AUDIO to getString(R.string.WgVaultTabAudio),
            TAB_FILES to getString(R.string.WgVaultTabFiles),
        )
        tabs.forEach { (tabId, label) ->
            val pill = TextView(context).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f)
                typeface = AndroidUtilities.bold()
                setPadding(dp(14f), dp(6f), dp(14f), dp(6f))
                setOnClickListener {
                    selectedTab = tabId
                    updateTabStyles()
                    applyFilter()
                }
            }
            tabButtons.add(pill)
            tabRow.addView(pill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0f, 0f, 8f, 0f))
        }
        tabScroll.addView(tabRow)
        root.addView(tabScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
        updateTabStyles()

        val gridContainer = FrameLayout(context)
        val rv = RecyclerListView(context).apply {
            layoutManager = GridLayoutManager(context, 3)
            clipToPadding = false
            setPadding(dp(4f), dp(4f), dp(4f), dp(16f))
            setOnItemClickListener { view, position ->
                visibleRecords.getOrNull(position)?.let { showRecordOptions(view, it) }
            }
        }
        adapter = VaultGridAdapter(context)
        rv.adapter = adapter
        listView = rv
        gridContainer.addView(rv, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))

        val empty = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        val emptyImg = ImageView(context).apply {
            setImageResource(R.drawable.msg_archive)
            setColorFilter(Theme.getColor(Theme.key_emptyListPlaceholder, resourceProvider))
        }
        empty.addView(emptyImg, LayoutHelper.createLinear(72, 72, Gravity.CENTER, 0, 0, 0, 12))
        val emptyTxt = TextView(context).apply {
            text = getString(R.string.WgVaultEmpty)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
            setTextColor(Theme.getColor(Theme.key_emptyListPlaceholder, resourceProvider))
            gravity = Gravity.CENTER
        }
        empty.addView(emptyTxt, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 24, 0, 24, 0))
        emptyView = empty
        gridContainer.addView(empty, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))

        root.addView(gridContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f))
        loadRecords()
        fragmentView = root
        return root
    }

    private fun updateTabStyles() {
        val activeBg = Theme.getColor(Theme.key_featuredStickers_addButton, resourceProvider)
        val activeTxt = Theme.getColor(Theme.key_featuredStickers_buttonText, resourceProvider)
        val idleBg = Theme.getColor(Theme.key_windowBackgroundWhite, resourceProvider)
        val idleTxt = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourceProvider)
        tabButtons.forEachIndexed { index, tv ->
            val selected = index == selectedTab
            tv.background = Theme.createRoundRectDrawable(dp(16f), if (selected) activeBg else idleBg)
            tv.setTextColor(if (selected) activeTxt else idleTxt)
        }
    }

    private fun loadRecords() {
        VaultManager.getInstance(currentAccount).getVaultRecords(filterDialogId) { list ->
            allRecords.clear()
            if (list != null) {
                allRecords.addAll(list)
            }
            applyFilter()
        }
    }

    private fun applyFilter() {
        visibleRecords.clear()
        var totalSize = 0L
        for (rec in allRecords) {
            if (matchesTab(rec.fileName, selectedTab)) {
                visibleRecords.add(rec)
                totalSize += rec.sizeBytes
            }
        }
        statsView?.text = formatString(R.string.WgVaultGalleryStats, visibleRecords.size, AndroidUtilities.formatFileSize(totalSize))
        emptyView?.visibility = if (visibleRecords.isEmpty()) View.VISIBLE else View.GONE
        adapter?.notifyDataSetChanged()
    }

    private fun matchesTab(name: String, tab: Int): Boolean {
        if (tab == TAB_ALL) return true
        val lower = name.lowercase(Locale.ROOT)
        val isPhoto = lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")
        val isVideo = lower.endsWith(".mp4") || lower.endsWith(".mov") || lower.endsWith(".mkv") || lower.endsWith(".webm")
        val isAudio = lower.endsWith(".ogg") || lower.endsWith(".oga") || lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".wav")
        return when (tab) {
            TAB_PHOTOS -> isPhoto
            TAB_VIDEOS -> isVideo
            TAB_AUDIO -> isAudio
            TAB_FILES -> !isPhoto && !isVideo && !isAudio
            else -> true
        }
    }

    private fun showRecordOptions(anchor: View, rec: VaultManager.VaultFileRecord) {
        val file = File(rec.vaultPath)
        if (!file.exists()) return
        ItemOptions.makeOptions(this, anchor).apply {
            val lower = rec.fileName.lowercase(Locale.ROOT)
            val isImage = lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")
            if (isImage) {
                add(R.drawable.msg_openin, getString(R.string.WgViewFullScreen)) {
                    showImagePreview(file, rec)
                }
            }
            add(R.drawable.msg_discussion, getString(R.string.WgVaultGoToMessage)) {
                presentFragment(ChatActivity.of(rec.dialogId, rec.mid))
            }
            add(R.drawable.msg_download, getString(R.string.WgAvatarHistorySaveGallery)) {
                val act = parentActivity ?: return@add
                val type = if (lower.endsWith(".mp4")) 1 else if (isImage) 0 else 2
                val mime = when {
                    lower.endsWith(".png") -> "image/png"
                    lower.endsWith(".mp4") -> "video/mp4"
                    isImage -> "image/jpeg"
                    else -> "*/*"
                }
                MediaController.saveFile(file.absolutePath, act, type, file.name, mime) { uri ->
                    val ok = uri != null
                    BulletinFactory.of(this@VaultViewerActivity).createSimpleBulletin(
                        if (ok) R.raw.chats_infotip else R.raw.error,
                        getString(if (ok) R.string.WgAvatarHistorySaved else R.string.WgAvatarHistorySaveFailed)
                    ).show()
                }
            }
            add(R.drawable.msg_share, getString(R.string.ShareFile)) {
                shareFile(file)
            }
            add(R.drawable.msg_delete, getString(R.string.Delete), true) {
                file.delete()
                VaultManager.getInstance(currentAccount).pruneOrphanDatabaseEntries { loadRecords() }
            }
            setDismissOnMoveOutside(true)
            show()
        }
    }

    private fun showImagePreview(file: File, rec: VaultManager.VaultFileRecord) {
        val act = parentActivity ?: return
        val dialog = Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val container = FrameLayout(act).apply { setBackgroundColor(Color.BLACK) }
        val img = BackupImageView(act).apply {
            setAspectFit(true)
            setImage(file.absolutePath, null, null)
            setOnClickListener { dialog.dismiss() }
        }
        container.addView(img, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat(), Gravity.CENTER, 12f, 48f, 12f, 24f))
        val header = TextView(act).apply {
            text = "${resolveDialogLabel(rec.dialogId)} • ${AndroidUtilities.formatFileSize(rec.sizeBytes)}"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
            gravity = Gravity.CENTER
        }
        container.addView(header, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48f, Gravity.TOP))
        dialog.setContentView(container)
        dialog.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        dialog.show()
    }

    private fun shareFile(file: File) {
        val act = parentActivity ?: return
        try {
            val uri = FileProvider.getUriForFile(act, "${ApplicationLoader.getApplicationId()}.provider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "*/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            act.startActivity(Intent.createChooser(intent, getString(R.string.ShareFile)))
        } catch (e: Exception) {
            FileLog.e(e)
        }
    }

    private fun resolveDialogLabel(dialogId: Long): String {
        if (dialogId > 0L) {
            val u = messagesController.getUser(dialogId)
            if (u != null) {
                val n = ContactsController.formatName(u.first_name, u.last_name)
                if (!TextUtils.isEmpty(n)) return n
            }
            return "ID $dialogId"
        }
        return messagesController.getChat(-dialogId)?.title ?: "Chat $dialogId"
    }

    private fun confirmClear() {
        val act = parentActivity ?: return
        if (allRecords.isEmpty()) return
        AlertDialog.Builder(act, resourceProvider)
            .setTitle(getString(R.string.WgVaultOpenGallery))
            .setMessage(getString(R.string.WgVaultClearConfirm))
            .setPositiveButton(getString(R.string.Delete)) { _: DialogInterface?, _: Int ->
                val done = Runnable {
                    loadRecords()
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, getString(R.string.WgLogsCleared)).show()
                }
                if (filterDialogId != 0L) {
                    VaultManager.getInstance(currentAccount).clearChatVault(filterDialogId, done)
                } else {
                    VaultManager.getInstance(currentAccount).clearVault(0L, done)
                }
            }
            .setNegativeButton(getString(R.string.Cancel), null)
            .show()
    }

    private inner class VaultGridAdapter(private val context: Context) : RecyclerListView.SelectionAdapter() {
        private val dateFormat = SimpleDateFormat("dd.MM", Locale.getDefault())

        override fun isEnabled(holder: RecyclerView.ViewHolder): Boolean = true

        override fun getItemCount(): Int = visibleRecords.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val frame = object : FrameLayout(context) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    super.onMeasure(widthMeasureSpec, widthMeasureSpec)
                }
            }.apply {
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
            }
            val bg = View(context).apply {
                setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite, resourceProvider))
            }
            frame.addView(bg, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))

            val img = BackupImageView(context).apply {
                setRoundRadius(dp(8f))
            }
            frame.addView(img, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))

            val badge = TextView(context).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10f)
                setBackgroundColor(Color.argb(145, 0, 0, 0))
                setPadding(dp(4f), dp(2f), dp(4f), dp(2f))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            frame.addView(badge, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT.toFloat(), Gravity.BOTTOM or Gravity.LEFT, 4f, 0f, 4f, 4f))
            return RecyclerListView.Holder(frame)
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val frame = holder.itemView as FrameLayout
            val img = frame.getChildAt(1) as BackupImageView
            val badge = frame.getChildAt(2) as TextView
            val rec = visibleRecords[position]
            val lower = rec.fileName.lowercase(Locale.ROOT)
            val isVisual = lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".mp4")
            if (isVisual) {
                img.setImage(rec.vaultPath, "200_200", null)
            } else {
                img.setImageResource(R.drawable.msg_view_file)
            }
            badge.text = "${dateFormat.format(Date(rec.modifiedMs))} • ${AndroidUtilities.formatFileSize(rec.sizeBytes)}"
        }
    }
}
