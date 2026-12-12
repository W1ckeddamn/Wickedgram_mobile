package com.exteragram.messenger.preferences

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import com.exteragram.messenger.badges.LocalBadgeFile
import com.exteragram.messenger.badges.LocalBadgeRegistry
import org.json.JSONException
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.text.DateFormat
import java.util.Date

/**
 * Personal labels for users, kept on this device. They are never sent to Telegram and never
 * change anyone's real profile. The list can come from the user's own HTTPS JSON file.
 */
class LocalBadgesPreferencesActivity : BasePreferencesActivity() {

    private enum class Item {
        URL,
        AUTO,
        SYNC,
        ADD,
        ADMIN_ADD,
        EXPORT,
        IMPORT,
        RESET,
    }

    private val registry get() = LocalBadgeRegistry.get(currentAccount)

    override fun onFragmentCreate(): Boolean {
        registry.changed = { if (fragmentView != null) listView.adapter?.update(true) }
        return super.onFragmentCreate()
    }

    override fun onFragmentDestroy() {
        registry.changed = null
        super.onFragmentDestroy()
    }

    override fun getTitle(): String = getString(R.string.WgLocalBadges)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val reg = registry
        if (!reg.valid()) {
            items.add(UItem.asHeader(getString(R.string.WgLocalBadges)))
            items.add(UItem.asShadow(getString(R.string.WgLocalBadgesUnavailable)))
            return
        }
        val data = reg.data()
        items.add(UItem.asHeader(getString(R.string.WgLocalBadgesSource)))
        items.add(uButton(Item.URL, getString(R.string.WgLocalBadgesUrl), value = reg.url.ifEmpty { getString(R.string.WgLocalBadgesNotSet) }, searchable = false))
        items.add(uCheck(Item.AUTO, getString(R.string.WgLocalBadgesAuto), reg.automatic, if (reg.url.isEmpty()) getString(R.string.WgLocalBadgesAutoNeedsUrl) else getString(R.string.WgLocalBadgesAutoInfo), searchable = false))
        items.add(uButton(Item.SYNC, getString(if (reg.syncing) R.string.WgLocalBadgesSyncing else R.string.WgLocalBadgesSync), subtext = statusText(reg), searchable = false))
        items.add(UItem.asShadow(getString(R.string.WgLocalBadgesInfo)))

        items.add(UItem.asHeader(getString(R.string.WgLocalBadgesList)))
        items.add(UItem.asButton(100, getString(R.string.WgLocalBadgesCount), data.badges.size.toString()))
        items.add(UItem.asButton(101, getString(R.string.WgLocalBadgesAdmins), data.admins.size.toString()))
        items.add(uButton(Item.ADD, getString(R.string.WgLocalBadgesAdd), accent = true, searchable = false))
        items.add(uButton(Item.ADMIN_ADD, getString(R.string.WgLocalBadgesAdminAdd), accent = true, searchable = false))
        items.add(UItem.asShadow(getString(R.string.WgLocalBadgesEditInfo)))

        items.add(uButton(Item.EXPORT, getString(R.string.WgLocalBadgesExport), searchable = false))
        items.add(uButton(Item.IMPORT, getString(R.string.WgLocalBadgesImport), searchable = false))
        items.add(uButton(Item.RESET, getString(R.string.WgLocalBadgesReset), red = true, searchable = false))
        items.add(UItem.asShadow(getString(R.string.WgLocalBadgesFileInfo)))
    }

    private fun statusText(reg: LocalBadgeRegistry): CharSequence {
        if (reg.syncing) return getString(R.string.WgLocalBadgesSyncing)
        val time = reg.lastAttempt
        if (time == 0L) return getString(R.string.WgLocalBadgesNever)
        val stamp = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(time))
        return LocaleController.formatString(if (reg.success) R.string.WgLocalBadgesOk else R.string.WgLocalBadgesFailed, stamp)
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val reg = registry
        if (!reg.valid()) return
        when (item.id) {
            Item.URL.ordinal + 1 -> prompt(getString(R.string.WgLocalBadgesUrl), reg.url, "https://", false) { value ->
                if (!reg.setUrl(value.trim())) toast(R.string.WgLocalBadgesBadUrl)
            }
            Item.AUTO.ordinal + 1 -> {
                if (reg.url.isEmpty()) {
                    toast(R.string.WgLocalBadgesAutoNeedsUrl)
                } else {
                    reg.setAutomatic(!reg.automatic)
                    listView.adapter?.update(true)
                }
            }
            Item.SYNC.ordinal + 1 -> if (reg.url.isEmpty()) toast(R.string.WgLocalBadgesAutoNeedsUrl) else reg.sync(true)
            Item.ADD.ordinal + 1 -> addLabel(reg)
            Item.ADMIN_ADD.ordinal + 1 -> addAdmin(reg)
            Item.EXPORT.ordinal + 1 -> {
                runCatching { AndroidUtilities.addToClipboard(reg.data().encode()) }
                    .onSuccess { toast(R.string.WgLocalBadgesExported) }
                    .onFailure { toast(R.string.WgLocalBadgesBadFile) }
            }
            Item.IMPORT.ordinal + 1 -> importFromClipboard(reg)
            Item.RESET.ordinal + 1 -> confirm(getString(R.string.WgLocalBadgesReset), getString(R.string.WgLocalBadgesResetAsk)) {
                reg.reset()
                listView.adapter?.update(true)
            }
        }
    }

    private fun toast(res: Int) {
        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(res)).show()
    }

    private fun confirm(title: String, message: String, onYes: () -> Unit) {
        showDialog(
            AlertDialog.Builder(context, resourceProvider)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(R.string.Done)) { _, _ -> onYes() }
                .create()
        )
    }

    private fun addLabel(reg: LocalBadgeRegistry) {
        val data = reg.data()
        if (!data.canEdit(currentUserId())) {
            toast(R.string.WgLocalBadgesNoRights)
            return
        }
        prompt(getString(R.string.WgLocalBadgesUserId), "", "123456789", true) { idText ->
            val id = idText.trim().toLongOrNull()
            if (id == null || id <= 0) {
                toast(R.string.WgLocalBadgesBadId)
                return@prompt
            }
            val existing = data.badges[id]
            prompt(getString(R.string.WgLocalBadgesTitle), existing?.title().orEmpty(), getString(R.string.WgLocalBadgesTitleHint), false) { title ->
                prompt(getString(R.string.WgLocalBadgesDescription), existing?.description().orEmpty(), getString(R.string.WgLocalBadgesDescriptionHint), false) { description ->
                    saveCopy(reg) { copy ->
                        if (title.isBlank()) {
                            copy.badges.remove(id)
                        } else {
                            copy.badges[id] = LocalBadgeFile.Badge(id, title.trim(), description.trim(), existing?.iconType() ?: 1, existing?.customEmojiDocumentId() ?: 0L, existing?.color() ?: 0)
                        }
                    }
                }
            }
        }
    }

    private fun addAdmin(reg: LocalBadgeRegistry) {
        if (reg.data().ownerId != currentUserId()) {
            toast(R.string.WgLocalBadgesOwnerOnly)
            return
        }
        prompt(getString(R.string.WgLocalBadgesAdminAdd), "", "123456789", true) { idText ->
            val id = idText.trim().toLongOrNull()
            if (id == null || id <= 0) {
                toast(R.string.WgLocalBadgesBadId)
                return@prompt
            }
            saveCopy(reg) { copy ->
                if (id != copy.ownerId && !copy.admins.remove(id)) copy.admins.add(id)
            }
        }
    }

    private fun currentUserId(): Long = org.telegram.messenger.UserConfig.getInstance(currentAccount).clientUserId

    /** Edits a copy and validates it by a round trip through the parser before it is stored. */
    private fun saveCopy(reg: LocalBadgeRegistry, edit: (LocalBadgeFile) -> Unit) {
        try {
            val copy = LocalBadgeFile.parse(reg.data().encode(), reg.owner)
            edit(copy)
            reg.replace(copy)
        } catch (e: JSONException) {
            toast(R.string.WgLocalBadgesBadFile)
        } catch (e: IllegalStateException) {
            toast(R.string.WgLocalBadgesUnavailable)
        }
        listView.adapter?.update(true)
    }

    private fun importFromClipboard(reg: LocalBadgeRegistry) {
        val manager = ApplicationLoader.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val text = manager?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        if (text.isNullOrBlank()) {
            toast(R.string.WgLocalBadgesClipboardEmpty)
            return
        }
        try {
            val parsed = LocalBadgeFile.parse(text, reg.owner)
            if (parsed.ownerId != reg.owner) {
                toast(R.string.WgLocalBadgesWrongOwner)
                return
            }
            confirm(getString(R.string.WgLocalBadgesImport), LocaleController.formatString(R.string.WgLocalBadgesImportAsk, parsed.badges.size)) {
                reg.replace(parsed)
                listView.adapter?.update(true)
            }
        } catch (e: JSONException) {
            toast(R.string.WgLocalBadgesBadFile)
        }
    }

    private fun prompt(title: String, initial: String, hint: String, numeric: Boolean, onSave: (String) -> Unit) {
        context ?: return
        val editText = EditTextBoldCursor(context).apply {
            lineYFix = true
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
            setText(initial)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
            setHintColor(Theme.getColor(Theme.key_groupcreate_hintText, resourceProvider))
            setHintText(hint)
            isFocusable = true
            isSingleLine = true
            inputType = if (numeric) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            background = null
            setLineColors(
                Theme.getColor(Theme.key_windowBackgroundWhiteInputField, resourceProvider),
                Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider),
                Theme.getColor(Theme.key_text_RedRegular, resourceProvider)
            )
            setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider))
            setPadding(0, AndroidUtilities.dp(6f), 0, AndroidUtilities.dp(6f))
        }
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24f, 0f, 24f, 10f))
        }
        val dialog = AlertDialog.Builder(context, resourceProvider).apply {
            setTitle(title)
            makeCustomMaxHeight()
            setView(container)
            setWidth(AndroidUtilities.dp(292f))
            setPositiveButton(getString(R.string.Done)) { _, _ ->
                onSave(editText.text?.toString().orEmpty())
                listView.adapter?.update(true)
            }
            setNegativeButton(getString(R.string.Cancel), null)
        }.create()
        dialog.setOnDismissListener { AndroidUtilities.hideKeyboard(editText) }
        dialog.setOnShowListener {
            editText.requestFocus()
            editText.setSelection(editText.length())
            AndroidUtilities.showKeyboard(editText)
        }
        showDialog(dialog)
    }
}
