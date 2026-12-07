package com.exteragram.messenger.preferences.vault

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Environment
import android.text.TextUtils
import android.util.TypedValue
import android.webkit.MimeTypeMap
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.VideoView
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.exteragram.messenger.utils.StealthMode
import com.exteragram.messenger.vault.VaultManager
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.ContactsController
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MediaController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.ActionBarMenuItem
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.NumberTextView
import org.telegram.ui.Components.RecyclerListView
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayList
import java.util.Date
import java.util.LinkedHashSet
import java.util.Locale

/** Upgraded Vault Gallery with search, sort/chat filter, count badges, file cards, and swipeable media viewer. */
class VaultViewerActivity @JvmOverloads constructor(
    private val initialFilterDialogId: Long = 0L,
) : BaseFragment(), NotificationCenter.NotificationCenterDelegate {

    companion object {
        private const val TAB_ALL = 0
        private const val TAB_PHOTOS = 1
        private const val TAB_VIDEOS = 2
        private const val TAB_AUDIO = 3
        private const val TAB_FILES = 4

        private const val SORT_NEWEST = 0
        private const val SORT_OLDEST = 1
        private const val SORT_LARGEST = 2

        private const val MENU_SEARCH = 1
        private const val MENU_MORE = 2
        private const val SUB_SORT_NEWEST = 10
        private const val SUB_SORT_OLDEST = 11
        private const val SUB_SORT_LARGEST = 12
        private const val SUB_FILTER_CHAT = 13
        private const val SUB_SELECT = 14
        private const val SUB_CLEAR = 15

        private const val ACT_SELECT_ALL = 20
        private const val ACT_SAVE_SELECTED = 21
        private const val ACT_EXPORT_ZIP_SELECTED = 22
        private const val ACT_DELETE_SELECTED = 23
    }

    private val allRecords = ArrayList<VaultManager.VaultFileRecord>()
    private val visibleRecords = ArrayList<VaultManager.VaultFileRecord>()
    private val selectedPaths = LinkedHashSet<String>()
    private var selectionMode = false
    private var selectedTab = TAB_ALL
    private var sortMode = SORT_NEWEST
    private var selectedDialogFilter = initialFilterDialogId
    private var searchQuery = ""

    private var listView: RecyclerListView? = null
    private var adapter: VaultGridAdapter? = null
    private var emptyView: LinearLayout? = null
    private var selectedCountView: NumberTextView? = null
    private val tabButtons = ArrayList<TextView>()

    override fun onFragmentCreate(): Boolean {
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.wgStealthModeChanged)
        return super.onFragmentCreate()
    }

    override fun onFragmentDestroy() {
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.wgStealthModeChanged)
        super.onFragmentDestroy()
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        if (id == NotificationCenter.wgStealthModeChanged && !StealthMode.isUnlocked()) {
            finishFragment(false)
        }
    }

    override fun onResume() {
        super.onResume()
        if (!StealthMode.isUnlocked()) {
            finishFragment(false)
        }
    }

    override fun createView(context: Context): View {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back)
        actionBar.setAllowOverlayTitle(true)
        actionBar.setTitle(getString(R.string.WgVaultOpenGallery))

        val menu = actionBar.createMenu()
        menu.addItem(MENU_SEARCH, R.drawable.outline_header_search).setIsSearchField(true)
            .setActionBarMenuItemSearchListener(object : ActionBarMenuItem.ActionBarMenuItemSearchListener() {
                override fun onSearchCollapse() {
                    searchQuery = ""
                    applyFilter()
                }

                override fun onTextChanged(editText: EditText) {
                    searchQuery = editText.text?.toString()?.trim().orEmpty()
                    applyFilter()
                }
            })

        val moreItem = menu.addItem(MENU_MORE, R.drawable.ic_ab_other)
        moreItem.addSubItem(SUB_SORT_NEWEST, R.drawable.msg_calendar2, getString(R.string.WgVaultSortNewest))
        moreItem.addSubItem(SUB_SORT_OLDEST, R.drawable.msg_calendar, getString(R.string.WgVaultSortOldest))
        moreItem.addSubItem(SUB_LARGEST_KEY(), R.drawable.msg_stats, getString(R.string.WgVaultSortLargest))
        if (initialFilterDialogId == 0L) {
            moreItem.addSubItem(SUB_FILTER_CHAT, R.drawable.msg_folders, getString(R.string.WgVaultFilterByChat))
        }
        moreItem.addSubItem(SUB_SELECT, R.drawable.msg_select, getString(R.string.WgVaultSelect))
        moreItem.addSubItem(SUB_CLEAR, R.drawable.msg_delete, getString(R.string.WgVaultClearAll))

        val actionMode = actionBar.createActionMode()
        selectedCountView = NumberTextView(actionMode.context).apply {
            setTextSize(18)
            setTypeface(AndroidUtilities.bold())
            setTextColor(Theme.getColor(Theme.key_actionBarActionModeDefaultIcon, resourceProvider))
        }
        actionMode.addView(selectedCountView, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1.0f, 72, 0, 0, 0))
        actionMode.addItemWithWidth(ACT_SELECT_ALL, R.drawable.msg_select, dp(48f), getString(R.string.WgVaultSelectAll))
        actionMode.addItemWithWidth(ACT_SAVE_SELECTED, R.drawable.msg_download, dp(48f), getString(R.string.WgAvatarHistorySaveGallery))
        actionMode.addItemWithWidth(ACT_EXPORT_ZIP_SELECTED, R.drawable.msg_archive, dp(48f), getString(R.string.WgVaultExportZip))
        actionMode.addItemWithWidth(ACT_DELETE_SELECTED, R.drawable.msg_delete, dp(48f), getString(R.string.Delete))

        actionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
            override fun onItemClick(id: Int) {
                when (id) {
                    -1 -> {
                        if (selectionMode) {
                            exitSelectionMode()
                        } else {
                            finishFragment()
                        }
                    }
                    SUB_SORT_NEWEST -> {
                        sortMode = SORT_NEWEST
                        applyFilter()
                    }
                    SUB_SORT_OLDEST -> {
                        sortMode = SORT_OLDEST
                        applyFilter()
                    }
                    SUB_SORT_LARGEST -> {
                        sortMode = SORT_LARGEST
                        applyFilter()
                    }
                    SUB_FILTER_CHAT -> showChatFilterPicker()
                    SUB_SELECT -> enterSelectionMode(null)
                    SUB_CLEAR -> confirmClear()
                    ACT_SELECT_ALL -> toggleSelectAllVisible()
                    ACT_SAVE_SELECTED -> saveSelectedToGallery()
                    ACT_EXPORT_ZIP_SELECTED -> exportSelectedToZip()
                    ACT_DELETE_SELECTED -> confirmDeleteSelected()
                }
            }
        })

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray, resourceProvider))
        }

        val tabContainer = FrameLayout(context).apply {
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite, resourceProvider))
            elevation = dp(1f).toFloat()
        }
        val tabScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val tabRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12f), dp(8f), dp(12f), dp(10f))
        }
        tabButtons.clear()
        for (tabId in TAB_ALL..TAB_FILES) {
            val pill = TextView(context).apply {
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
        tabContainer.addView(tabScroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT.toFloat()))
        root.addView(tabContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
        updateTabLabelsAndStyles()

        val gridContainer = FrameLayout(context)
        val rv = RecyclerListView(context).apply {
            layoutManager = GridLayoutManager(context, 3)
            clipToPadding = false
            setPadding(dp(6f), dp(8f), dp(6f), dp(18f))
            setOnItemClickListener { view, position ->
                visibleRecords.getOrNull(position)?.let { rec ->
                    if (selectionMode) {
                        toggleSelection(rec)
                    } else if (isVisualMedia(rec.fileName)) {
                        showSwipeMediaViewer(rec)
                    } else {
                        showRecordOptions(view, rec)
                    }
                }
            }
            setOnItemLongClickListener { _, position ->
                visibleRecords.getOrNull(position)?.let { rec ->
                    if (!selectionMode) {
                        enterSelectionMode(rec)
                    } else {
                        toggleSelection(rec)
                    }
                    true
                } ?: false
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
                setImageResource(R.drawable.msg_gallery)
                setColorFilter(Theme.getColor(Theme.key_featuredStickers_addButton, resourceProvider))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ColorUtils.setAlphaComponent(Theme.getColor(Theme.key_featuredStickers_addButton, resourceProvider), 0x1A))
                }
                scaleType = ImageView.ScaleType.CENTER
            }
            empty.addView(emptyImg, LayoutHelper.createLinear(76, 76, Gravity.CENTER, 0, 0, 0, 14))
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

    private fun SUB_LARGEST_KEY(): Int = SUB_SORT_LARGEST

    private fun updateTabLabelsAndStyles() {
        val baseTitles = listOf(
            getString(R.string.WgVaultTabAll),
            getString(R.string.WgVaultTabPhotos),
            getString(R.string.WgVaultTabVideos),
            getString(R.string.WgVaultTabAudio),
            getString(R.string.WgVaultTabFiles),
        )
        val counts = IntArray(5)
        for (rec in allRecords) {
            if (selectedDialogFilter != 0L && rec.dialogId != selectedDialogFilter) continue
            counts[TAB_ALL]++
            when {
                isPhoto(rec.fileName) -> counts[TAB_PHOTOS]++
                isVideo(rec.fileName) -> counts[TAB_VIDEOS]++
                isAudio(rec.fileName) -> counts[TAB_AUDIO]++
                else -> counts[TAB_FILES]++
            }
        }
        tabButtons.forEachIndexed { idx, tv ->
            val cnt = counts[idx]
            tv.text = if (allRecords.isEmpty()) baseTitles[idx] else "${baseTitles[idx]} ($cnt)"
        }
        updateTabStyles()
    }

    private fun updateTabStyles() {
        val activeBg = Theme.getColor(Theme.key_featuredStickers_addButton, resourceProvider)
        val activeTxt = Theme.getColor(Theme.key_featuredStickers_buttonText, resourceProvider)
        val idleBg = Theme.getColor(Theme.key_windowBackgroundGray, resourceProvider)
        val idleTxt = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourceProvider)
        tabButtons.forEachIndexed { index, tv ->
            val selected = index == selectedTab
            tv.background = Theme.createRoundRectDrawable(dp(16f), if (selected) activeBg else idleBg)
            tv.setTextColor(if (selected) activeTxt else idleTxt)
        }
    }

    private fun loadRecords() {
        VaultManager.getInstance(currentAccount).getVaultRecords(initialFilterDialogId) { list ->
            allRecords.clear()
            if (list != null) {
                allRecords.addAll(list)
            }
            updateTabLabelsAndStyles()
            applyFilter()
        }
    }

    private fun applyFilter() {
        visibleRecords.clear()
        var totalSize = 0L
        val q = searchQuery.lowercase(Locale.ROOT)
        for (rec in allRecords) {
            if (selectedDialogFilter != 0L && rec.dialogId != selectedDialogFilter) continue
            if (!matchesTab(rec.fileName, selectedTab)) continue
            if (q.isNotEmpty()) {
                val fnMatch = rec.fileName.lowercase(Locale.ROOT).contains(q)
                val chatMatch = resolveDialogLabel(rec.dialogId).lowercase(Locale.ROOT).contains(q)
                if (!fnMatch && !chatMatch) continue
            }
            visibleRecords.add(rec)
            totalSize += rec.sizeBytes
        }
        when (sortMode) {
            SORT_OLDEST -> visibleRecords.sortBy { it.modifiedMs }
            SORT_LARGEST -> visibleRecords.sortByDescending { it.sizeBytes }
            else -> visibleRecords.sortByDescending { it.modifiedMs }
        }
        val subtitle = formatString(R.string.WgVaultGalleryStats, visibleRecords.size, AndroidUtilities.formatFileSize(totalSize))
        actionBar.setSubtitle(
            if (selectedDialogFilter != 0L) "${resolveDialogLabel(selectedDialogFilter)} • $subtitle" else subtitle
        )
        emptyView?.visibility = if (visibleRecords.isEmpty()) View.VISIBLE else View.GONE
        adapter?.notifyDataSetChanged()
    }

    private fun showChatFilterPicker() {
        val act = parentActivity ?: return
        val distinctIds = allRecords.map { it.dialogId }.distinct()
        val ids = ArrayList<Long>(distinctIds.size + 1)
        val labels = ArrayList<CharSequence>(distinctIds.size + 1)
        ids.add(0L)
        labels.add(getString(R.string.WgVaultAllChats))
        distinctIds.forEach { did ->
            ids.add(did)
            labels.add(resolveDialogLabel(did))
        }
        AlertDialog.Builder(act, resourceProvider)
            .setTitle(getString(R.string.WgVaultFilterByChat))
            .setItems(labels.toTypedArray()) { _, which ->
                selectedDialogFilter = ids[which]
                updateTabLabelsAndStyles()
                applyFilter()
            }
            .show()
    }

    private fun isPhoto(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")
    }

    private fun isVideo(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower.endsWith(".mp4") || lower.endsWith(".mov") || lower.endsWith(".mkv") || lower.endsWith(".webm")
    }

    private fun isAudio(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower.endsWith(".ogg") || lower.endsWith(".oga") || lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".wav")
    }

    private fun isVisualMedia(name: String): Boolean = isPhoto(name) || isVideo(name)

    private fun matchesTab(name: String, tab: Int): Boolean {
        if (tab == TAB_ALL) return true
        return when (tab) {
            TAB_PHOTOS -> isPhoto(name)
            TAB_VIDEOS -> isVideo(name)
            TAB_AUDIO -> isAudio(name)
            TAB_FILES -> !isPhoto(name) && !isVideo(name) && !isAudio(name)
            else -> true
        }
    }

    override fun onBackPressed(invoked: Boolean): Boolean {
        if (selectionMode) {
            if (invoked) {
                exitSelectionMode()
            }
            return false
        }
        return super.onBackPressed(invoked)
    }

    private fun enterSelectionMode(initial: VaultManager.VaultFileRecord?) {
        selectionMode = true
        selectedPaths.clear()
        if (initial != null) {
            selectedPaths.add(initial.vaultPath)
        }
        if (!actionBar.isActionModeShowed) {
            actionBar.showActionMode()
        }
        updateSelectionUi()
    }

    private fun exitSelectionMode() {
        selectionMode = false
        selectedPaths.clear()
        if (actionBar.isActionModeShowed) {
            actionBar.hideActionMode()
        }
        adapter?.notifyDataSetChanged()
    }

    private fun toggleSelection(rec: VaultManager.VaultFileRecord) {
        if (!selectedPaths.remove(rec.vaultPath)) {
            selectedPaths.add(rec.vaultPath)
        }
        if (selectedPaths.isEmpty()) {
            exitSelectionMode()
            return
        }
        updateSelectionUi()
    }

    private fun toggleSelectAllVisible() {
        val visiblePaths = visibleRecords.map { it.vaultPath }
        val allSelected = visiblePaths.isNotEmpty() && visiblePaths.all { selectedPaths.contains(it) }
        if (allSelected) {
            selectedPaths.clear()
            exitSelectionMode()
        } else {
            selectedPaths.addAll(visiblePaths)
            updateSelectionUi()
        }
    }

    private fun updateSelectionUi() {
        selectedCountView?.setNumber(selectedPaths.size, true)
        adapter?.notifyDataSetChanged()
    }

    private fun selectedRecords(): List<VaultManager.VaultFileRecord> {
        return visibleRecords.filter { selectedPaths.contains(it.vaultPath) }
    }

    private fun saveSelectedToGallery() {
        val act = parentActivity ?: return
        val files = selectedRecords().map { File(it.vaultPath) }.filter { it.exists() && it.length() > 0L }
        if (files.isEmpty()) return
        var savedCount = 0
        var remaining = files.size
        for (file in files) {
            val lower = file.name.lowercase(Locale.ROOT)
            val type = if (isVideo(lower)) 1 else if (isPhoto(lower)) 0 else 2
            val mime = resolveMimeType(file)
            MediaController.saveFile(file.absolutePath, act, type, file.name, mime) { uri ->
                if (uri != null) {
                    savedCount++
                }
                remaining--
                if (remaining == 0 && fragmentView != null) {
                    BulletinFactory.of(this).createSimpleBulletin(
                        if (savedCount > 0) R.raw.chats_infotip else R.raw.error,
                        if (savedCount > 0) formatString(R.string.WgVaultBatchSaved, savedCount) else getString(R.string.WgAvatarHistorySaveFailed)
                    ).show()
                }
            }
        }
        exitSelectionMode()
    }

    private fun exportSelectedToZip() {
        val act = parentActivity ?: return
        val files = selectedRecords().map { File(it.vaultPath) }.filter { it.exists() && it.length() > 0L }
        if (files.isEmpty()) return
        val outDir = act.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(ApplicationLoader.getFilesDirFixed(), "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val destZip = File(outDir, "vault_selected_$stamp.zip")
        VaultManager.getInstance(currentAccount).exportVaultToZip(destZip, files, null) { outFile ->
            if (outFile == null || !outFile.exists()) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.WgAvatarHistorySaveFailed)).show()
                return@exportVaultToZip
            }
            BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip, formatString(R.string.WgVaultZipExported, outFile.name)).show()
            try {
                val uri = FileProvider.getUriForFile(act, "${ApplicationLoader.getApplicationId()}.provider", outFile)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                act.startActivity(Intent.createChooser(intent, getString(R.string.WgVaultExportZip)))
            } catch (e: Exception) {
                FileLog.e(e)
            }
        }
        exitSelectionMode()
    }

    private fun confirmDeleteSelected() {
        val act = parentActivity ?: return
        val targets = selectedRecords()
        if (targets.isEmpty()) return
        AlertDialog.Builder(act, resourceProvider)
            .setTitle(getString(R.string.Delete))
            .setMessage(formatString(R.string.WgVaultBatchDeleteConfirm, targets.size))
            .setPositiveButton(getString(R.string.Delete)) { _: DialogInterface?, _: Int ->
                for (rec in targets) {
                    val f = File(rec.vaultPath)
                    if (f.exists()) {
                        f.delete()
                    }
                }
                exitSelectionMode()
                VaultManager.getInstance(currentAccount).pruneOrphanDatabaseEntries {
                    loadRecords()
                }
            }
            .setNegativeButton(getString(R.string.Cancel), null)
            .show()
    }

    private fun showRecordOptions(anchor: View, rec: VaultManager.VaultFileRecord) {
        val file = File(rec.vaultPath)
        if (!file.exists()) return
        ItemOptions.makeOptions(this, anchor).apply {
            if (isVisualMedia(rec.fileName)) {
                add(R.drawable.msg_openin, getString(R.string.WgViewFullScreen)) {
                    showSwipeMediaViewer(rec)
                }
            }
            add(R.drawable.msg_openin, getString(R.string.WgVaultOpenWith)) {
                openExternally(file)
            }
            add(R.drawable.msg_info, getString(R.string.WgVaultDetails)) {
                showFileDetails(rec)
            }
            add(R.drawable.msg_select, getString(R.string.WgVaultSelect)) {
                enterSelectionMode(rec)
            }
            add(R.drawable.msg_discussion, getString(R.string.WgVaultGoToMessage)) {
                presentFragment(ChatActivity.of(rec.dialogId, rec.mid))
            }
            add(R.drawable.msg_download, getString(R.string.WgAvatarHistorySaveGallery)) {
                saveToGallery(file)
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

    private fun showSwipeMediaViewer(startRecord: VaultManager.VaultFileRecord) {
        val act = parentActivity ?: return
        val items = visibleRecords.filter { isVisualMedia(it.fileName) && File(it.vaultPath).exists() }.toMutableList()
        if (items.isEmpty()) return
        val startIdx = items.indexOfFirst { it.vaultPath == startRecord.vaultPath }.coerceAtLeast(0)
        val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())

        val dialog = Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val container = FrameLayout(act).apply { setBackgroundColor(Color.BLACK) }

        val topBar = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16f), dp(14f), dp(16f), dp(10f))
            setBackgroundColor(Color.argb(150, 0, 0, 0))
        }
        val titleTv = TextView(act).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
            typeface = AndroidUtilities.bold()
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val metaTv = TextView(act).apply {
            setTextColor(Color.argb(200, 255, 255, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        topBar.addView(titleTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT))
        topBar.addView(metaTv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0f, 2f, 0f, 0f))

        var currentIndex = startIdx
        fun updateHeader(pos: Int) {
            val rec = items.getOrNull(pos) ?: return
            currentIndex = pos
            titleTv.text = "${pos + 1} / ${items.size} • ${resolveDialogLabel(rec.dialogId)}"
            metaTv.text = "${dateFormat.format(Date(rec.modifiedMs))} • ${AndroidUtilities.formatFileSize(rec.sizeBytes)}"
        }

        val pagerLm = LinearLayoutManager(act, LinearLayoutManager.HORIZONTAL, false)
        val pager = RecyclerView(act).apply {
            layoutManager = pagerLm
        }
        PagerSnapHelper().attachToRecyclerView(pager)

        val pagerAdapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount(): Int = items.size

            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val page = FrameLayout(act).apply {
                    layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
                val img = BackupImageView(act).apply {
                    setAspectFit(true)
                    setOnClickListener { dialog.dismiss() }
                }
                page.addView(img, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat(), Gravity.CENTER, 4f, 64f, 4f, 68f))

                val video = VideoView(act).apply {
                    visibility = View.GONE
                }
                page.addView(video, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat(), Gravity.CENTER, 4f, 64f, 4f, 68f))
                return RecyclerListView.Holder(page)
            }

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val page = holder.itemView as FrameLayout
                val img = page.getChildAt(0) as BackupImageView
                val video = page.getChildAt(1) as VideoView
                val rec = items[position]
                if (isVideo(rec.fileName)) {
                    img.visibility = View.GONE
                    video.visibility = View.VISIBLE
                    video.setVideoPath(rec.vaultPath)
                    video.setOnPreparedListener { mp ->
                        mp.isLooping = true
                        video.start()
                    }
                    video.setOnClickListener {
                        if (video.isPlaying) video.pause() else video.start()
                    }
                } else {
                    video.stopPlayback()
                    video.visibility = View.GONE
                    img.visibility = View.VISIBLE
                    img.setImage(rec.vaultPath, null, null)
                }
            }

            override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
                val page = holder.itemView as FrameLayout
                val video = page.getChildAt(1) as? VideoView
                video?.stopPlayback()
            }
        }
        pager.adapter = pagerAdapter
        pager.scrollToPosition(startIdx)
        pager.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    val pos = pagerLm.findFirstCompletelyVisibleItemPosition()
                    if (pos in items.indices) {
                        updateHeader(pos)
                    }
                }
            }
        })
        updateHeader(startIdx)

        container.addView(pager, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))
        container.addView(topBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP))

        val bottomBar = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(170, 0, 0, 0))
            setPadding(dp(8f), dp(8f), dp(8f), dp(12f))
        }
        fun barButton(icon: Int, label: String, click: (VaultManager.VaultFileRecord) -> Unit): LinearLayout {
            return LinearLayout(act).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(14f), dp(4f), dp(14f), dp(4f))
                setOnClickListener {
                    items.getOrNull(currentIndex)?.let(click)
                }
                addView(
                    ImageView(act).apply {
                        setImageResource(icon)
                        setColorFilter(Color.WHITE)
                    },
                    LayoutHelper.createLinear(24, 24)
                )
                addView(
                    TextView(act).apply {
                        text = label
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f)
                        maxLines = 1
                    },
                    LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0f, 4f, 0f, 0f)
                )
            }
        }
        bottomBar.addView(barButton(R.drawable.msg_openin, getString(R.string.WgVaultOpenWith)) { rec ->
            openExternally(File(rec.vaultPath))
        })
        bottomBar.addView(barButton(R.drawable.msg_info, getString(R.string.WgVaultDetails)) { rec ->
            showFileDetails(rec)
        })
        bottomBar.addView(barButton(R.drawable.msg_discussion, getString(R.string.WgVaultGoToMessage)) { rec ->
            dialog.dismiss()
            presentFragment(ChatActivity.of(rec.dialogId, rec.mid))
        })
        bottomBar.addView(barButton(R.drawable.msg_download, getString(R.string.WgAvatarHistorySaveGallery)) { rec ->
            saveToGallery(File(rec.vaultPath))
        })
        bottomBar.addView(barButton(R.drawable.msg_share, getString(R.string.ShareFile)) { rec ->
            shareFile(File(rec.vaultPath))
        })
        bottomBar.addView(barButton(R.drawable.msg_delete, getString(R.string.Delete)) { rec ->
            File(rec.vaultPath).delete()
            VaultManager.getInstance(currentAccount).pruneOrphanDatabaseEntries { loadRecords() }
            val removedIdx = items.indexOfFirst { it.vaultPath == rec.vaultPath }
            if (removedIdx >= 0) {
                items.removeAt(removedIdx)
                pagerAdapter.notifyItemRemoved(removedIdx)
            }
            if (items.isEmpty()) {
                dialog.dismiss()
            } else {
                updateHeader(currentIndex.coerceAtMost(items.lastIndex))
            }
        })
        container.addView(bottomBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM))

        dialog.setContentView(container)
        dialog.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        dialog.show()
    }

    private fun saveToGallery(file: File) {
        val act = parentActivity ?: return
        val lower = file.name.lowercase(Locale.ROOT)
        val type = if (isVideo(lower)) 1 else if (isPhoto(lower)) 0 else 2
        val mime = when {
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".mp4") -> "video/mp4"
            isPhoto(lower) -> "image/jpeg"
            else -> "*/*"
        }
        MediaController.saveFile(file.absolutePath, act, type, file.name, mime) { uri ->
            val ok = uri != null
            BulletinFactory.of(this).createSimpleBulletin(
                if (ok) R.raw.chats_infotip else R.raw.error,
                getString(if (ok) R.string.WgAvatarHistorySaved else R.string.WgAvatarHistorySaveFailed)
            ).show()
        }
    }

    private fun resolveMimeType(file: File): String {
        val ext = file.extension.lowercase(Locale.ROOT)
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "ogg", "oga" -> "audio/ogg"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        }
    }

    private fun openExternally(file: File) {
        val act = parentActivity ?: return
        if (!file.exists()) return
        try {
            val uri = FileProvider.getUriForFile(act, "${ApplicationLoader.getApplicationId()}.provider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, resolveMimeType(file))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            act.startActivity(Intent.createChooser(intent, getString(R.string.WgVaultOpenWith)))
        } catch (_: ActivityNotFoundException) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.WgVaultNoExternalApp)).show()
        } catch (e: Exception) {
            FileLog.e(e)
            BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.WgVaultNoExternalApp)).show()
        }
    }

    private fun showFileDetails(rec: VaultManager.VaultFileRecord) {
        val act = parentActivity ?: return
        val dateStr = SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.getDefault()).format(Date(rec.modifiedMs))
        val kindLabel = when {
            isPhoto(rec.fileName) -> getString(R.string.WgVaultTabPhotos)
            isVideo(rec.fileName) -> getString(R.string.WgVaultTabVideos)
            isAudio(rec.fileName) -> getString(R.string.WgVaultTabAudio)
            else -> getString(R.string.WgVaultTabFiles)
        }
        val body = formatString(
            R.string.WgVaultDetailsBody,
            rec.fileName,
            kindLabel,
            AndroidUtilities.formatFileSize(rec.sizeBytes),
            dateStr,
            resolveDialogLabel(rec.dialogId),
            rec.dialogId,
            rec.mid,
            rec.vaultPath,
        )
        AlertDialog.Builder(act, resourceProvider)
            .setTitle(getString(R.string.WgVaultDetails))
            .setMessage(body)
            .setNeutralButton(getString(R.string.WgVaultCopyPath)) { _, _ ->
                AndroidUtilities.addToClipboard(rec.vaultPath)
                BulletinFactory.of(this).createSimpleBulletin(R.raw.copy, getString(R.string.WgVaultPathCopied)).show()
            }
            .setPositiveButton(getString(R.string.Close), null)
            .show()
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
        val totalBytes = allRecords.sumOf { it.sizeBytes }
        AlertDialog.Builder(act, resourceProvider)
            .setTitle(getString(R.string.WgVaultOpenGallery))
            .setMessage(formatString(R.string.WgVaultClearConfirmDetailed, allRecords.size, AndroidUtilities.formatFileSize(totalBytes)))
            .setPositiveButton(getString(R.string.Delete)) { _: DialogInterface?, _: Int ->
                val done = Runnable {
                    loadRecords()
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, getString(R.string.WgLogsCleared)).show()
                }
                if (initialFilterDialogId != 0L) {
                    VaultManager.getInstance(currentAccount).clearChatVault(initialFilterDialogId, done)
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
                setPadding(dp(3f), dp(3f), dp(3f), dp(3f))
            }

            val card = FrameLayout(context).apply {
                background = GradientDrawable().apply {
                    cornerRadius = dp(12f).toFloat()
                    setColor(Theme.getColor(Theme.key_windowBackgroundWhite, resourceProvider))
                    setStroke(dp(0.75f).coerceAtLeast(1), ColorUtils.setAlphaComponent(Theme.getColor(Theme.key_divider, resourceProvider), 0x55))
                }
                clipToOutline = true
            }
            frame.addView(card, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))

            val img = BackupImageView(context).apply {
                setRoundRadius(dp(12f))
            }
            card.addView(img, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))

            val docCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8f), dp(8f), dp(8f), dp(22f))
                visibility = View.GONE
            }
            val docIconBox = FrameLayout(context).apply {
                val accent = Theme.getColor(Theme.key_featuredStickers_addButton, resourceProvider)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ColorUtils.setAlphaComponent(accent, 0x22))
                }
            }
            val docIcon = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER
                setColorFilter(Theme.getColor(Theme.key_featuredStickers_addButton, resourceProvider))
            }
            docIconBox.addView(docIcon, LayoutHelper.createFrame(24, 24, Gravity.CENTER))
            docCard.addView(docIconBox, LayoutHelper.createLinear(42, 42))

            val docName = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f)
                typeface = AndroidUtilities.bold()
                setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourceProvider))
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.MIDDLE
            }
            docCard.addView(docName, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 6f, 0f, 0f))
            card.addView(docCard, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))

            val videoBadge = ImageView(context).apply {
                setImageResource(R.drawable.msg_round_play_m)
                setColorFilter(Color.WHITE)
                scaleType = ImageView.ScaleType.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.argb(145, 0, 0, 0))
                }
                visibility = View.GONE
            }
            card.addView(videoBadge, LayoutHelper.createFrame(38, 38, Gravity.CENTER))

            val chatTag = TextView(context).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10f)
                setPadding(dp(6f), dp(2f), dp(6f), dp(2f))
                background = Theme.createRoundRectDrawable(dp(6f), Color.argb(135, 0, 0, 0))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                visibility = View.GONE
            }
            card.addView(chatTag, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT.toFloat(), Gravity.TOP or Gravity.LEFT, 5f, 5f, 5f, 0f))

            val badge = TextView(context).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10f)
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(Color.TRANSPARENT, Color.argb(175, 0, 0, 0))
                )
                setPadding(dp(6f), dp(8f), dp(6f), dp(4f))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            card.addView(badge, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM))

            val checkBadge = TextView(context).apply {
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f)
                typeface = AndroidUtilities.bold()
                visibility = View.GONE
            }
            card.addView(checkBadge, LayoutHelper.createFrame(24, 24f, Gravity.TOP or Gravity.RIGHT, 0f, 6f, 6f, 0f))

            return RecyclerListView.Holder(frame)
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val frame = holder.itemView as FrameLayout
            val card = frame.getChildAt(0) as FrameLayout
            val img = card.getChildAt(0) as BackupImageView
            val docCard = card.getChildAt(1) as LinearLayout
            val docIconBox = docCard.getChildAt(0) as FrameLayout
            val docIcon = docIconBox.getChildAt(0) as ImageView
            val docName = docCard.getChildAt(1) as TextView
            val videoBadge = card.getChildAt(2) as ImageView
            val chatTag = card.getChildAt(3) as TextView
            val badge = card.getChildAt(4) as TextView
            val checkBadge = card.getChildAt(5) as TextView

            val rec = visibleRecords[position]
            val selected = selectedPaths.contains(rec.vaultPath)
            card.scaleX = if (selectionMode && selected) 0.93f else 1.0f
            card.scaleY = if (selectionMode && selected) 0.93f else 1.0f
            if (selectionMode) {
                checkBadge.visibility = View.VISIBLE
                val accent = Theme.getColor(Theme.key_featuredStickers_addButton, resourceProvider)
                checkBadge.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (selected) accent else Color.argb(110, 0, 0, 0))
                    setStroke(dp(1.5f), Color.WHITE)
                }
                checkBadge.text = if (selected) "✓" else ""
            } else {
                checkBadge.visibility = View.GONE
            }
            val visual = isVisualMedia(rec.fileName)
            if (visual) {
                img.visibility = View.VISIBLE
                docCard.visibility = View.GONE
                img.setImage(rec.vaultPath, "240_240", null)
                videoBadge.visibility = if (isVideo(rec.fileName)) View.VISIBLE else View.GONE
            } else {
                img.visibility = View.GONE
                videoBadge.visibility = View.GONE
                docCard.visibility = View.VISIBLE
                docIcon.setImageResource(if (isAudio(rec.fileName)) R.drawable.files_music else R.drawable.msg_round_file_s)
                docName.text = rec.fileName
            }

            if (selectedDialogFilter == 0L && initialFilterDialogId == 0L) {
                chatTag.visibility = View.VISIBLE
                chatTag.text = resolveDialogLabel(rec.dialogId)
            } else {
                chatTag.visibility = View.GONE
            }
            badge.text = "${dateFormat.format(Date(rec.modifiedMs))} • ${AndroidUtilities.formatFileSize(rec.sizeBytes)}"
        }
    }
}
