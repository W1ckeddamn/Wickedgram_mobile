package com.exteragram.messenger.preferences.vault

import android.app.Dialog
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Color
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.VideoView
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import com.exteragram.messenger.vault.EditDiffModel
import com.exteragram.messenger.vault.VaultManager
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MediaController
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.R
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.TextCell
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.BottomSheetWithRecyclerListView
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.RecyclerListView
import java.io.File
import java.util.ArrayList
import java.util.Locale

/** Sliding bottom sheet showing chronological message edit revisions with word-level LCS diff and archived Vault media. */
class EditHistoryBottomSheet(
    private val fragment: BaseFragment,
    private val messageObject: MessageObject,
) : BottomSheetWithRecyclerListView(fragment, false, false, ActionBarType.SLIDING) {

    private class RevisionItem(
        val message: TLRPC.Message,
        val versionDate: Int,
        val isOriginal: Boolean,
        val isCurrent: Boolean,
        val revisionNum: Int,
    )

    private companion object {
        const val VIEW_TYPE_CARD = 0
        const val VIEW_TYPE_CLEAR = 1
        const val VIEW_TYPE_INFO = 2
    }

    private var listAdapter: RevisionAdapter? = null
    private var _revisions: ArrayList<RevisionItem>? = null
    private val revisions: ArrayList<RevisionItem>
        get() = _revisions ?: ArrayList<RevisionItem>().also { _revisions = it }
    private var loaded = false

    init {
        topPadding = 0.28f
        fixNavigationBar()
        setBackgroundColor(Theme.getColor(Theme.key_dialogBackgroundGray, resourcesProvider))
        setSlidingActionBar()
        setShowHandle(true)
        loadRevisions()

        recyclerListView.setOnItemClickListener { view, position ->
            val index = position - 1
            if (index < 0) return@setOnItemClickListener
            if (revisions.isEmpty()) return@setOnItemClickListener
            if (index == revisions.size) {
                confirmClearEdits()
                return@setOnItemClickListener
            }
            val rev = revisions.getOrNull(index) ?: return@setOnItemClickListener
            val vaultFile = resolveRevisionFile(rev)
            if (vaultFile != null && vaultFile.exists()) {
                showRevisionOptions(view, rev, vaultFile)
            } else {
                copyText(rev.message.message)
            }
        }
    }

    private fun loadRevisions() {
        val owner = messageObject.messageOwner
        if (owner == null) {
            loaded = true
            listAdapter?.notifyDataSetChanged()
            return
        }
        val dialogId = messageObject.dialogId
        val mid = messageObject.id
        MessagesStorage.getInstance(currentAccount).loadWickedgramMessageEdits(dialogId, mid) { dbEdits ->
            revisions.clear()
            val list = dbEdits ?: ArrayList()
            val curDate = if (owner.edit_date != 0) owner.edit_date else owner.date
            val hasCurrentInDb = list.any {
                (if (it.edit_date != 0) it.edit_date else it.date) == curDate && TextUtils.equals(it.message, owner.message)
            }
            val merged = ArrayList<TLRPC.Message>(list.size + 1)
            merged.addAll(list)
            if (!hasCurrentInDb) {
                merged.add(owner)
            }
            val revTotal = merged.size
            merged.forEachIndexed { idx, msg ->
                val vDate = if (msg.edit_date != 0) msg.edit_date else msg.date
                revisions.add(
                    RevisionItem(
                        message = msg,
                        versionDate = vDate,
                        isOriginal = idx == 0,
                        isCurrent = idx == revTotal - 1,
                        revisionNum = idx + 1,
                    )
                )
            }
            revisions.reverse()
            loaded = true
            updateTitle()
            listAdapter?.notifyDataSetChanged()
        }
    }

    override fun getTitle(): CharSequence = getString(R.string.WgEditHistory)

    override fun createAdapter(listView: RecyclerListView): RecyclerListView.SelectionAdapter {
        return RevisionAdapter().also { listAdapter = it }
    }

    private fun showRevisionOptions(anchor: View, rev: RevisionItem, vaultFile: File?) {
        val container = getContainer() ?: return
        ItemOptions.makeOptions(container, resourcesProvider, anchor).apply {
            setScrimViewBackground(Theme.createRoundRectDrawable(dp(12f), Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)))
            if (vaultFile != null && vaultFile.exists()) {
                add(R.drawable.msg_openin, getString(R.string.WgViewFullScreen)) {
                    previewFile(vaultFile, LocaleController.formatDateTime(rev.versionDate.toLong(), true))
                }
                add(R.drawable.msg_download, getString(R.string.WgAvatarHistorySaveGallery)) {
                    saveFileToGallery(vaultFile)
                }
                add(R.drawable.msg_share, getString(R.string.ShareFile)) {
                    shareFile(vaultFile)
                }
            }
            if (!TextUtils.isEmpty(rev.message.message)) {
                add(R.drawable.msg_copy, getString(R.string.Copy)) {
                    copyText(rev.message.message)
                }
            }
            setDismissOnMoveOutside(true)
            show()
        }
    }

    private fun copyText(text: String?) {
        if (TextUtils.isEmpty(text)) return
        AndroidUtilities.addToClipboard(text)
        if (BulletinFactory.canShowBulletin(fragment)) {
            BulletinFactory.of(fragment).createCopyBulletin(getString(R.string.TextCopied)).show()
        }
    }

    private fun buildWordDiffText(cur: RevisionItem, prev: RevisionItem?): CharSequence {
        val newStr = cur.message.message ?: ""
        val oldStr = prev?.message?.message ?: ""
        if (prev == null || cur.isOriginal || oldStr == newStr) {
            return newStr
        }
        val segments = EditDiffModel.computeWordDiff(oldStr, newStr)
        if (segments.isEmpty()) return ""
        val redColor = Theme.getColor(Theme.key_text_RedRegular, resourcesProvider)
        val redBg = ColorUtils.setAlphaComponent(redColor, 0x1E)
        val addColor = Theme.getColor(Theme.key_windowBackgroundWhiteGreenText, resourcesProvider)
        val addBg = ColorUtils.setAlphaComponent(addColor, 0x1E)

        val ssb = SpannableStringBuilder()
        for (seg in segments) {
            if (seg.text.isEmpty()) continue
            val start = ssb.length
            ssb.append(seg.text)
            when (seg.kind) {
                EditDiffModel.KIND_DELETE -> {
                    ssb.setSpan(StrikethroughSpan(), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    ssb.setSpan(ForegroundColorSpan(redColor), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    ssb.setSpan(BackgroundColorSpan(redBg), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                EditDiffModel.KIND_INSERT -> {
                    ssb.setSpan(ForegroundColorSpan(addColor), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    ssb.setSpan(BackgroundColorSpan(addBg), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
        }
        return ssb
    }

    private fun resolveRevisionFile(rev: RevisionItem): File? {
        val vault = VaultManager.getInstance(currentAccount)
        val editFile = vault.getVaultFileForEdit(rev.message.id.toLong(), messageObject.dialogId, rev.versionDate)
        if (editFile != null && editFile.exists()) return editFile
        return vault.getVaultFile(rev.message)
    }

    private fun previewFile(file: File, caption: String) {
        val ctx = context ?: return
        val lower = file.name.lowercase(Locale.ROOT)
        val isVideo = lower.endsWith(".mp4") || lower.endsWith(".mov") || lower.endsWith(".mkv") || lower.endsWith(".webm")
        val dialog = Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = FrameLayout(ctx).apply { setBackgroundColor(Color.BLACK) }

        if (isVideo) {
            val videoView = VideoView(ctx).apply {
                setVideoPath(file.absolutePath)
                setOnPreparedListener { mp ->
                    mp.isLooping = true
                    start()
                }
                setOnClickListener {
                    if (isPlaying) pause() else start()
                }
            }
            root.addView(videoView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat(), Gravity.CENTER, 0f, 52f, 0f, 64f))
        } else {
            val img = BackupImageView(ctx).apply {
                setAspectFit(true)
                setImage(file.absolutePath, null, null)
                setOnClickListener { dialog.dismiss() }
            }
            root.addView(img, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat(), Gravity.CENTER, 12f, 52f, 12f, 64f))
        }

        val tv = TextView(ctx).apply {
            text = caption
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
            typeface = AndroidUtilities.bold()
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(140, 0, 0, 0))
        }
        root.addView(tv, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.TOP))

        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(165, 0, 0, 0))
            setPadding(dp(12f), dp(6f), dp(12f), dp(10f))
        }
        fun btn(iconRes: Int, label: String, click: () -> Unit): LinearLayout {
            return LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(20f), dp(4f), dp(20f), dp(4f))
                setOnClickListener { click() }
                addView(
                    ImageView(ctx).apply {
                        setImageResource(iconRes)
                        setColorFilter(Color.WHITE)
                    },
                    LayoutHelper.createLinear(24, 24)
                )
                addView(
                    TextView(ctx).apply {
                        text = label
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f)
                    },
                    LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0f, 4f, 0f, 0f)
                )
            }
        }
        bar.addView(btn(R.drawable.msg_download, getString(R.string.WgAvatarHistorySaveGallery)) { saveFileToGallery(file) })
        bar.addView(btn(R.drawable.msg_share, getString(R.string.ShareFile)) { shareFile(file) })
        root.addView(bar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM))

        dialog.setContentView(root)
        dialog.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        dialog.show()
    }

    private fun saveFileToGallery(file: File) {
        val act = AndroidUtilities.findActivity(context) ?: return
        val lower = file.name.lowercase(Locale.ROOT)
        val type = if (lower.endsWith(".mp4")) 1 else if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")) 0 else 2
        val mime = when {
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".mp4") -> "video/mp4"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            else -> "*/*"
        }
        MediaController.saveFile(file.absolutePath, act, type, file.name, mime) { uri ->
            if (BulletinFactory.canShowBulletin(fragment)) {
                val ok = uri != null
                BulletinFactory.of(fragment).createSimpleBulletin(
                    if (ok) R.raw.chats_infotip else R.raw.error,
                    getString(if (ok) R.string.WgAvatarHistorySaved else R.string.WgAvatarHistorySaveFailed)
                ).show()
            }
        }
    }

    private fun shareFile(file: File) {
        val act = AndroidUtilities.findActivity(context) ?: return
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

    private fun confirmClearEdits() {
        val ctx = context ?: return
        AlertDialog.Builder(ctx, resourcesProvider)
            .setTitle(getString(R.string.WgEditHistory))
            .setMessage(getString(R.string.WgLogsClearAllConfirm))
            .setPositiveButton(getString(R.string.Delete)) { _: DialogInterface?, _: Int ->
                MessagesStorage.getInstance(currentAccount).clearWickedgramMessageEdits(messageObject.dialogId, messageObject.id) {
                    revisions.clear()
                    listAdapter?.notifyDataSetChanged()
                    if (BulletinFactory.canShowBulletin(fragment)) {
                        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.ic_delete, getString(R.string.WgLogsCleared)).show()
                    }
                }
            }
            .setNegativeButton(getString(R.string.Cancel), null)
            .show()
    }

    private inner class RevisionAdapter : RecyclerListView.SelectionAdapter() {
        override fun isEnabled(holder: RecyclerView.ViewHolder): Boolean {
            return holder.itemViewType == VIEW_TYPE_CARD || holder.itemViewType == VIEW_TYPE_CLEAR
        }

        override fun getItemCount(): Int {
            if (!loaded || revisions.isEmpty()) return 1
            return revisions.size + 1
        }

        override fun getItemViewType(position: Int): Int {
            if (!loaded || revisions.isEmpty()) return VIEW_TYPE_INFO
            return if (position == revisions.size) VIEW_TYPE_CLEAR else VIEW_TYPE_CARD
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val ctx = parent.context
            return when (viewType) {
                VIEW_TYPE_INFO -> {
                    val tv = TextView(ctx).apply {
                        layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        setPadding(dp(24f), dp(36f), dp(24f), dp(36f))
                        gravity = Gravity.CENTER
                        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
                        setTextColor(Theme.getColor(Theme.key_dialogTextGray3, resourcesProvider))
                    }
                    RecyclerListView.Holder(tv)
                }
                VIEW_TYPE_CLEAR -> {
                    val cell = TextCell(ctx, resourcesProvider).apply {
                        background = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider).let { bg ->
                            Theme.createSelectorWithBackgroundDrawable(bg, Theme.getColor(Theme.key_listSelector, resourcesProvider))
                        }
                        setColors(Theme.key_text_RedRegular, Theme.key_text_RedRegular)
                    }
                    RecyclerListView.Holder(cell)
                }
                else -> RecyclerListView.Holder(RevisionCardView(ctx))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (holder.itemViewType) {
                VIEW_TYPE_INFO -> {
                    (holder.itemView as TextView).text = getString(if (loaded) R.string.WgEditHistoryEmpty else R.string.Loading)
                }
                VIEW_TYPE_CLEAR -> {
                    (holder.itemView as TextCell).setTextAndIcon(getString(R.string.ClearHistory), R.drawable.msg_delete, false)
                }
                else -> {
                    val rev = revisions[position]
                    val prev = revisions.getOrNull(position + 1)
                    (holder.itemView as RevisionCardView).bind(rev, prev)
                }
            }
        }
    }

    private inner class RevisionCardView(context: Context) : FrameLayout(context) {
        private val card: LinearLayout
        private val badgeView: TextView
        private val dateView: TextView
        private val bodyView: TextView
        private val mediaRow: LinearLayout
        private val mediaThumb: BackupImageView
        private val mediaLabel: TextView
        private var currentMediaFile: File? = null
        private var currentCaption: String = ""

        init {
            layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setPadding(dp(12f), dp(6f), dp(12f), dp(6f))

            card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
                background = Theme.createRoundRectDrawable(
                    dp(14f),
                    Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)
                )
            }
            addView(card, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT.toFloat()))

            val header = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            badgeView = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f)
                typeface = AndroidUtilities.bold()
                setPadding(dp(10f), dp(3f), dp(10f), dp(3f))
            }
            header.addView(badgeView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT))

            dateView = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f)
                setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider))
                gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
            }
            header.addView(dateView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 8, 0, 0, 0))
            card.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

            bodyView = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
                setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider))
                setLineSpacing(dp(2f).toFloat(), 1f)
            }
            card.addView(bodyView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 8f, 0f, 0f))

            mediaRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8f), dp(8f), dp(10f), dp(8f))
                background = Theme.createRoundRectDrawable(
                    dp(10f),
                    Theme.getColor(Theme.key_windowBackgroundGray, resourcesProvider)
                )
                setOnClickListener {
                    currentMediaFile?.takeIf { it.exists() }?.let { f -> previewFile(f, currentCaption) }
                }
            }
            mediaThumb = BackupImageView(context).apply {
                setRoundRadius(dp(6f))
            }
            mediaRow.addView(mediaThumb, LayoutHelper.createLinear(40, 40))
            mediaLabel = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f)
                setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4, resourcesProvider))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.MIDDLE
            }
            mediaRow.addView(mediaLabel, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 10, 0, 0, 0))
            card.addView(mediaRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 10f, 0f, 0f))
        }

        fun bind(rev: RevisionItem, prev: RevisionItem?) {
            val badgeText = when {
                rev.isCurrent -> getString(R.string.WgEditVersionCurrent)
                rev.isOriginal -> getString(R.string.WgEditVersionOriginal)
                else -> formatString(R.string.WgEditVersionNum, rev.revisionNum)
            }
            val accent = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider)
            val badgeColor = when {
                rev.isCurrent -> Theme.getColor(Theme.key_windowBackgroundWhiteGreenText, resourcesProvider)
                rev.isOriginal -> Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider)
                else -> accent
            }
            badgeView.text = badgeText
            badgeView.setTextColor(badgeColor)
            badgeView.background = Theme.createRoundRectDrawable(dp(10f), ColorUtils.setAlphaComponent(badgeColor, 0x1E))

            currentCaption = LocaleController.formatDateTime(rev.versionDate.toLong(), true)
            dateView.text = currentCaption

            val diffText = buildWordDiffText(rev, prev)
            if (TextUtils.isEmpty(diffText)) {
                bodyView.visibility = View.GONE
            } else {
                bodyView.visibility = View.VISIBLE
                bodyView.text = diffText
            }

            val file = resolveRevisionFile(rev)
            currentMediaFile = file
            if (file != null && file.exists()) {
                mediaRow.visibility = View.VISIBLE
                val lower = file.name.lowercase(Locale.ROOT)
                if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".mp4")) {
                    mediaThumb.setImage(file.absolutePath, "120_120", null)
                } else {
                    mediaThumb.setImageResource(R.drawable.msg_round_file_s)
                }
                mediaLabel.text = "${getString(R.string.WgEditMediaArchived)} • ${AndroidUtilities.formatFileSize(file.length())}"
            } else {
                mediaRow.visibility = View.GONE
            }
        }
    }
}
