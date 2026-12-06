package com.exteragram.messenger.preferences.vault

import android.app.Dialog
import android.content.DialogInterface
import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import com.exteragram.messenger.vault.VaultManager
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.R
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.BottomSheetWithRecyclerListView
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.RecyclerListView
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.io.File
import java.util.ArrayList

/** Sliding bottom sheet showing chronological message edit revisions, inline diff, and archived Vault media (8A). */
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
        var showDiff: Boolean,
    )

    companion object {
        private const val ID_CLEAR = 900
        private const val ID_ENTRY_BASE = 100
    }

    private var adapter: UniversalAdapter? = null
    private val revisions = ArrayList<RevisionItem>()
    private var loaded = false

    init {
        topPadding = 0.30f
        fixNavigationBar()
        setBackgroundColor(Theme.getColor(Theme.key_dialogBackgroundGray, resourcesProvider))
        setSlidingActionBar()
        setShowHandle(true)
        loadRevisions()

        recyclerListView.setOnItemClickListener { _, position ->
            val u = adapter ?: return@setOnItemClickListener
            val item = u.getItem(position - 1) ?: return@setOnItemClickListener
            if (item.id == ID_CLEAR) {
                confirmClearEdits()
                return@setOnItemClickListener
            }
            if (item.id >= ID_ENTRY_BASE) {
                val rev = revisions.getOrNull(item.id - ID_ENTRY_BASE) ?: return@setOnItemClickListener
                val vaultFile = resolveRevisionFile(rev)
                if (vaultFile != null && vaultFile.exists()) {
                    previewFile(vaultFile, LocaleController.formatDateTime(rev.versionDate.toLong(), true))
                    return@setOnItemClickListener
                }
                val text = rev.message.message
                if (!TextUtils.isEmpty(text)) {
                    AndroidUtilities.addToClipboard(text)
                    if (BulletinFactory.canShowBulletin(fragment)) {
                        BulletinFactory.of(fragment).createCopyBulletin(getString(R.string.TextCopied)).show()
                    }
                }
            }
        }
    }

    private fun loadRevisions() {
        val owner = messageObject.messageOwner
        if (owner == null) {
            loaded = true
            adapter?.update(true)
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
                val isOrig = idx == 0
                val isCur = idx == revTotal - 1
                revisions.add(
                    RevisionItem(
                        message = msg,
                        versionDate = vDate,
                        isOriginal = isOrig,
                        isCurrent = isCur,
                        revisionNum = idx + 1,
                        showDiff = !isOrig,
                    )
                )
            }
            revisions.reverse()
            loaded = true
            updateTitle()
            adapter?.update(true)
        }
    }

    override fun getTitle(): CharSequence = getString(R.string.WgEditHistory)

    override fun createAdapter(listView: RecyclerListView): RecyclerListView.SelectionAdapter {
        return UniversalAdapter(
            listView,
            context,
            currentAccount,
            fragment.classGuid,
            false,
            this::fillItems,
            resourcesProvider,
        ).also { adapter = it }
    }

    private fun fillItems(items: ArrayList<UItem>, universalAdapter: UniversalAdapter) {
        if (!loaded) {
            items.add(UItem.asHeader(getString(R.string.Loading)))
            return
        }
        if (revisions.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.WgEditHistoryEmpty)))
            return
        }
        revisions.forEachIndexed { idx, rev ->
            val badge = when {
                rev.isCurrent -> getString(R.string.WgEditVersionCurrent)
                rev.isOriginal -> getString(R.string.WgEditVersionOriginal)
                else -> formatString(R.string.WgEditVersionNum, rev.revisionNum)
            }
            val ts = LocaleController.formatDateTime(rev.versionDate.toLong(), true)
            items.add(UItem.asHeader("$badge • $ts"))

            val prevRev = revisions.getOrNull(idx + 1)
            val display = buildDisplayText(rev, prevRev)
            val vaultFile = resolveRevisionFile(rev)
            val subValue = if (vaultFile != null && vaultFile.exists()) getString(R.string.WgEditMediaArchived) else ""
            val rowText = if (TextUtils.isEmpty(display)) {
                subValue.ifEmpty { "—" }
            } else if (subValue.isNotEmpty()) {
                "$display\n[$subValue]"
            } else {
                display
            }
            items.add(UItem.asButton(ID_ENTRY_BASE + idx, if (vaultFile != null) R.drawable.msg_photos else R.drawable.msg_edit, rowText))
        }
        items.add(UItem.asShadow(null))
        items.add(UItem.asButton(ID_CLEAR, R.drawable.msg_delete, getString(R.string.ClearHistory)).red())
    }

    private fun buildDisplayText(cur: RevisionItem, prev: RevisionItem?): CharSequence {
        val newStr = cur.message.message ?: ""
        val oldStr = prev?.message?.message ?: ""
        if (prev == null || !cur.showDiff || oldStr == newStr) {
            return newStr
        }
        val ssb = SpannableStringBuilder()
        if (oldStr.isNotEmpty()) {
            val start = ssb.length
            ssb.append(oldStr)
            ssb.setSpan(StrikethroughSpan(), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            ssb.setSpan(ForegroundColorSpan(Theme.getColor(Theme.key_text_RedRegular, resourcesProvider)), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            ssb.append("\n")
        }
        if (newStr.isNotEmpty()) {
            ssb.append(newStr)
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
        val dialog = Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = FrameLayout(ctx).apply { setBackgroundColor(Color.BLACK) }
        val img = BackupImageView(ctx).apply {
            setAspectFit(true)
            setImage(file.absolutePath, null, null)
            setOnClickListener { dialog.dismiss() }
        }
        root.addView(img, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat(), Gravity.CENTER, 12f, 48f, 12f, 24f))
        val tv = TextView(ctx).apply {
            text = caption
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        root.addView(tv, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48f, Gravity.TOP))
        dialog.setContentView(root)
        dialog.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        dialog.show()
    }

    private fun confirmClearEdits() {
        val ctx = context ?: return
        AlertDialog.Builder(ctx, resourcesProvider)
            .setTitle(getString(R.string.WgEditHistory))
            .setMessage(getString(R.string.WgLogsClearAllConfirm))
            .setPositiveButton(getString(R.string.Delete)) { _: DialogInterface?, _: Int ->
                MessagesStorage.getInstance(currentAccount).clearWickedgramMessageEdits(messageObject.dialogId, messageObject.id) {
                    revisions.clear()
                    adapter?.update(true)
                    if (BulletinFactory.canShowBulletin(fragment)) {
                        BulletinFactory.of(fragment).createSimpleBulletin(R.raw.ic_delete, getString(R.string.WgLogsCleared)).show()
                    }
                }
            }
            .setNegativeButton(getString(R.string.Cancel), null)
            .show()
    }
}
