package com.exteragram.messenger.preferences.logs

import android.app.Dialog
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.exteragram.messenger.logs.AvatarHistory
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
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

/** Displays archived avatars in a 3-column grid with full-size preview, gallery save, share, and cleanup (8B). */
class AvatarHistoryActivity : BaseFragment {

    companion object {
        private const val MENU_CLEAR = 1

        private fun createArgs(dialogId: Long): Bundle = Bundle().apply {
            putLong("dialog_id", dialogId)
        }
    }

    private val dialogId: Long
    private val entries = ArrayList<AvatarHistory.AvatarEntry>()
    private var listView: RecyclerListView? = null
    private var adapter: AvatarAdapter? = null
    private var emptyView: LinearLayout? = null

    constructor(dialogId: Long) : super(createArgs(dialogId)) {
        this.dialogId = dialogId
    }

    constructor(args: Bundle?) : super(args) {
        this.dialogId = args?.getLong("dialog_id", 0L) ?: 0L
    }

    override fun createView(context: Context): View {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back)
        actionBar.setAllowOverlayTitle(true)
        actionBar.setTitle(getString(R.string.WgAvatarHistoryTitle))
        val menu = actionBar.createMenu()
        menu.addItem(MENU_CLEAR, R.drawable.msg_delete)
        actionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
            override fun onItemClick(id: Int) {
                if (id == -1) {
                    finishFragment()
                } else if (id == MENU_CLEAR) {
                    confirmClearAll()
                }
            }
        })

        val root = FrameLayout(context).apply {
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray, resourceProvider))
        }

        val rv = RecyclerListView(context).apply {
            layoutManager = GridLayoutManager(context, 3)
            clipToPadding = false
            setPadding(dp(4f), dp(4f), dp(4f), dp(16f))
            setOnItemClickListener { _, position ->
                entries.getOrNull(position)?.let { showFullPreview(it) }
            }
            setOnItemLongClickListener { view, position ->
                entries.getOrNull(position)?.let { showOptions(view, it) }
                true
            }
        }
        adapter = AvatarAdapter(context)
        rv.adapter = adapter
        listView = rv
        root.addView(rv, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))

        val empty = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        val emptyImg = ImageView(context).apply {
            setImageResource(R.drawable.msg_photos)
            setColorFilter(Theme.getColor(Theme.key_emptyListPlaceholder, resourceProvider))
        }
        empty.addView(emptyImg, LayoutHelper.createLinear(72, 72, Gravity.CENTER, 0, 0, 0, 12))
        val emptyTxt = TextView(context).apply {
            text = getString(R.string.WgAvatarHistoryEmpty)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
            setTextColor(Theme.getColor(Theme.key_emptyListPlaceholder, resourceProvider))
            gravity = Gravity.CENTER
        }
        empty.addView(emptyTxt, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 24, 0, 24, 0))
        emptyView = empty
        root.addView(empty, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))

        loadHistory()
        fragmentView = root
        return root
    }

    private fun loadHistory() {
        AvatarHistory.getInstance(currentAccount).getAvatarHistory(dialogId) { list ->
            entries.clear()
            if (list != null) {
                entries.addAll(list)
            }
            emptyView?.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
            adapter?.notifyDataSetChanged()
        }
    }

    private fun showOptions(anchor: View, entry: AvatarHistory.AvatarEntry) {
        val file = File(entry.localPath)
        if (!file.exists()) return
        ItemOptions.makeOptions(this, anchor).apply {
            add(R.drawable.msg_openin, getString(R.string.WgViewFullScreen)) {
                showFullPreview(entry)
            }
            add(R.drawable.msg_download, getString(R.string.WgAvatarHistorySaveGallery)) {
                saveToGallery(file)
            }
            add(R.drawable.msg_share, getString(R.string.ShareFile)) {
                shareFile(file)
            }
            add(R.drawable.msg_delete, getString(R.string.Delete), true) {
                AvatarHistory.getInstance(currentAccount).deleteEntry(dialogId, entry.photoId) {
                    loadHistory()
                }
            }
            setDismissOnMoveOutside(true)
            show()
        }
    }

    private fun showFullPreview(entry: AvatarHistory.AvatarEntry) {
        val act = parentActivity ?: return
        val items = entries.filter { File(it.localPath).exists() }.toMutableList()
        if (items.isEmpty()) return
        val startIdx = items.indexOfFirst { it.photoId == entry.photoId && it.localPath == entry.localPath }.coerceAtLeast(0)
        val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())

        val dialog = Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val container = FrameLayout(act).apply { setBackgroundColor(Color.BLACK) }

        val topLabel = TextView(act).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
            typeface = AndroidUtilities.bold()
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(145, 0, 0, 0))
        }

        var currentIndex = startIdx
        fun updateHeader(pos: Int) {
            val cur = items.getOrNull(pos) ?: return
            currentIndex = pos
            topLabel.text = "${pos + 1} / ${items.size} • ${dateFormat.format(Date(cur.timestamp))}"
        }

        val lm = LinearLayoutManager(act, LinearLayoutManager.HORIZONTAL, false)
        val pager = RecyclerView(act).apply { layoutManager = lm }
        PagerSnapHelper().attachToRecyclerView(pager)
        val pagerAdapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount(): Int = items.size
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val img = BackupImageView(act).apply {
                    layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    setAspectFit(true)
                    setOnClickListener { dialog.dismiss() }
                }
                return RecyclerListView.Holder(img)
            }
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                (holder.itemView as BackupImageView).setImage(items[position].localPath, null, null)
            }
        }
        pager.adapter = pagerAdapter
        pager.scrollToPosition(startIdx)
        pager.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    val pos = lm.findFirstCompletelyVisibleItemPosition()
                    if (pos in items.indices) updateHeader(pos)
                }
            }
        })
        updateHeader(startIdx)

        container.addView(pager, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat(), Gravity.CENTER, 4f, 48f, 4f, 72f))
        container.addView(topLabel, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.TOP))

        val bottomBar = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(165, 0, 0, 0))
            setPadding(dp(12f), dp(8f), dp(12f), dp(12f))
        }
        fun actionBtn(icon: Int, label: String, click: (AvatarHistory.AvatarEntry) -> Unit): LinearLayout {
            return LinearLayout(act).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(18f), dp(6f), dp(18f), dp(6f))
                setOnClickListener { items.getOrNull(currentIndex)?.let(click) }
                val iv = ImageView(act).apply {
                    setImageResource(icon)
                    setColorFilter(Color.WHITE)
                }
                val tv = TextView(act).apply {
                    text = label
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f)
                }
                addView(iv, LayoutHelper.createLinear(24, 24))
                addView(tv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0f, 4f, 0f, 0f))
            }
        }
        bottomBar.addView(actionBtn(R.drawable.msg_download, getString(R.string.WgAvatarHistorySaveGallery)) { cur ->
            saveToGallery(File(cur.localPath))
        })
        bottomBar.addView(actionBtn(R.drawable.msg_share, getString(R.string.ShareFile)) { cur ->
            shareFile(File(cur.localPath))
        })
        bottomBar.addView(actionBtn(R.drawable.msg_delete, getString(R.string.Delete)) { cur ->
            AvatarHistory.getInstance(currentAccount).deleteEntry(dialogId, cur.photoId) {
                loadHistory()
            }
            val idx = items.indexOfFirst { it.photoId == cur.photoId && it.localPath == cur.localPath }
            if (idx >= 0) {
                items.removeAt(idx)
                pagerAdapter.notifyItemRemoved(idx)
            }
            if (items.isEmpty()) dialog.dismiss() else updateHeader(currentIndex.coerceAtMost(items.lastIndex))
        })
        container.addView(bottomBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM))

        dialog.setContentView(container)
        dialog.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        dialog.show()
    }

    private fun saveToGallery(file: File) {
        val act = parentActivity ?: return
        AvatarHistory.saveToGallery(act, file) { success ->
            val msg = getString(if (success == true) R.string.WgAvatarHistorySaved else R.string.WgAvatarHistorySaveFailed)
            val icon = if (success == true) R.raw.chats_infotip else R.raw.error
            BulletinFactory.of(this).createSimpleBulletin(icon, msg).show()
        }
    }

    private fun shareFile(file: File) {
        val act = parentActivity ?: return
        try {
            val lower = file.name.lowercase(Locale.ROOT)
            val mime = when {
                lower.endsWith(".png") -> "image/png"
                lower.endsWith(".webp") -> "image/webp"
                else -> "image/jpeg"
            }
            val uri = FileProvider.getUriForFile(act, "${ApplicationLoader.getApplicationId()}.provider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            act.startActivity(Intent.createChooser(intent, getString(R.string.ShareFile)))
        } catch (e: Exception) {
            FileLog.e(e)
        }
    }

    private fun confirmClearAll() {
        val act = parentActivity ?: return
        if (entries.isEmpty()) return
        AlertDialog.Builder(act, resourceProvider)
            .setTitle(getString(R.string.WgAvatarHistoryTitle))
            .setMessage(getString(R.string.WgAvatarHistoryClearAllConfirm))
            .setPositiveButton(getString(R.string.Delete)) { _: DialogInterface?, _: Int ->
                AvatarHistory.getInstance(currentAccount).clearDialogHistory(dialogId) {
                    loadHistory()
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, getString(R.string.WgLogsCleared)).show()
                }
            }
            .setNegativeButton(getString(R.string.Cancel), null)
            .show()
    }

    private inner class AvatarAdapter(private val context: Context) : RecyclerListView.SelectionAdapter() {
        private val dateFormat = SimpleDateFormat("dd.MM.yy", Locale.getDefault())

        override fun isEnabled(holder: RecyclerView.ViewHolder): Boolean = true

        override fun getItemCount(): Int = entries.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val frame = object : FrameLayout(context) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    super.onMeasure(widthMeasureSpec, widthMeasureSpec)
                }
            }.apply {
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
            }
            val image = BackupImageView(context).apply {
                setRoundRadius(dp(8f))
            }
            frame.addView(image, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))

            val dateTv = TextView(context).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f)
                setBackgroundColor(Color.argb(130, 0, 0, 0))
                setPadding(dp(4f), dp(2f), dp(4f), dp(2f))
            }
            frame.addView(dateTv, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT.toFloat(), Gravity.BOTTOM or Gravity.RIGHT, 4f, 0f, 4f, 4f))
            return RecyclerListView.Holder(frame)
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val frame = holder.itemView as FrameLayout
            val image = frame.getChildAt(0) as BackupImageView
            val dateTv = frame.getChildAt(1) as TextView
            val entry = entries[position]
            image.setImage(entry.localPath, null, null)
            dateTv.text = dateFormat.format(Date(entry.timestamp))
        }
    }
}
