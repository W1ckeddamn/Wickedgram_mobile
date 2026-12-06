package com.exteragram.messenger.preferences.automation

import android.content.DialogInterface
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.TextView
import com.exteragram.messenger.automation.ShadowbanController
import com.exteragram.messenger.preferences.BasePreferencesActivity
import org.telegram.messenger.ContactsController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.DialogsActivity
import java.util.ArrayList

/** Account-isolated local shadowban manager (AUTO07-AUTO08). */
class ShadowbanActivity : BasePreferencesActivity() {

    enum class ShadowbanItem {
        ADD_FROM_CHATS,
        ADD_BY_ID,
        CLEAR_ALL;

        val id: Int = ordinal + 1
    }

    private companion object {
        const val ENTRY_BASE_ID = 1000
    }

    private var displayedIds: List<Long> = emptyList()

    override fun getTitle(): String = getString(R.string.WgShadowbanTitle)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val controller = ShadowbanController.getInstance(currentAccount)
        displayedIds = controller.shadowBannedIds.toList()

        items.add(uButton(ShadowbanItem.ADD_FROM_CHATS, getString(R.string.WgShadowbanAddFromChats), R.drawable.msg_add, accent = true, linkAlias = "shadowbanAddChat"))
        items.add(uButton(ShadowbanItem.ADD_BY_ID, getString(R.string.WgShadowbanAddById), R.drawable.msg_edit, linkAlias = "shadowbanAddId"))
        if (displayedIds.isNotEmpty()) {
            items.add(uButton(ShadowbanItem.CLEAR_ALL, getString(R.string.ClearHistory), R.drawable.msg_delete, red = true, linkAlias = "shadowbanClear"))
        }
        items.add(UItem.asShadow(getString(R.string.WgShadowbanInfo)))

        if (displayedIds.isNotEmpty()) {
            items.add(UItem.asHeader(getString(R.string.WgShadowbanListHeader)))
            displayedIds.forEachIndexed { idx, peerId ->
                items.add(
                    uButton(
                        id = ENTRY_BASE_ID + idx,
                        text = resolvePeerTitle(peerId),
                        icon = R.drawable.msg_block2,
                        value = peerId.toString(),
                        searchable = false,
                    )
                )
            }
            items.add(UItem.asShadow())
        }
    }

    private fun resolvePeerTitle(peerId: Long): String {
        if (peerId > 0L) {
            val user = messagesController.getUser(peerId)
            if (user != null) {
                val name = ContactsController.formatName(user.first_name, user.last_name)
                if (name.isNotEmpty()) return name
            }
            return "User $peerId"
        }
        val chat = messagesController.getChat(-peerId)
        if (chat != null && !chat.title.isNullOrEmpty()) {
            return chat.title
        }
        return "Chat $peerId"
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val controller = ShadowbanController.getInstance(currentAccount)
        val id = item.id

        if (id >= ENTRY_BASE_ID) {
            val peerId = displayedIds.getOrNull(id - ENTRY_BASE_ID) ?: return
            ItemOptions.makeOptions(this, view).apply {
                add(R.drawable.msg_discussion, getString(R.string.OpenMessage)) {
                    presentFragment(ChatActivity.of(peerId))
                }
                add(R.drawable.msg_openprofile, getString(R.string.WgOpenProfile)) {
                    val args = Bundle()
                    if (peerId > 0L) args.putLong("user_id", peerId) else args.putLong("chat_id", -peerId)
                    presentFragment(org.telegram.ui.ProfileActivity(args))
                }
                add(R.drawable.msg_delete, getString(R.string.Delete), true) {
                    controller.removeShadowBan(peerId)
                    listView.adapter?.update(true)
                    BulletinFactory.of(this@ShadowbanActivity).createSimpleBulletin(R.raw.ic_delete, getString(R.string.WgShadowbanRemoved)).show()
                }
                setScrimViewBackground(listView.getClipBackground(view))
                setDismissOnMoveOutside(true)
                show()
            }
            return
        }

        if (id <= 0 || id > ShadowbanItem.entries.size) return
        when (ShadowbanItem.entries[id - 1]) {
            ShadowbanItem.ADD_FROM_CHATS -> {
                val args = Bundle().apply {
                    putBoolean("onlySelect", true)
                    putBoolean("allowMultiple", true)
                    putInt("dialogsType", DialogsActivity.DIALOGS_TYPE_FORWARD)
                }
                val picker = DialogsActivity(args)
                picker.setDelegate { fragment, dids, _, _, _, _, _, _ ->
                    if (dids != null) {
                        var addedAny = false
                        for (topic in dids) {
                            if (controller.addShadowBan(topic.dialogId)) {
                                addedAny = true
                            }
                        }
                        if (addedAny) {
                            listView.adapter?.update(true)
                        }
                    }
                    fragment.finishFragment()
                    true
                }
                presentFragment(picker)
            }
            ShadowbanItem.ADD_BY_ID -> {
                AutomationInputSheet.show(
                    fragment = this,
                    title = getString(R.string.WgShadowbanAddById),
                    label = getString(R.string.WgShadowbanIdHint),
                    buttonText = getString(R.string.Add),
                    maxLength = 24,
                    inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED,
                    validator = { text ->
                        val parsed = text.toLongOrNull()
                        if (parsed == null || parsed == 0L) "" else null
                    },
                ) { text ->
                    val parsed = text.toLongOrNull() ?: return@show false
                    if (parsed == 0L) return@show false
                    controller.addShadowBan(parsed)
                    listView.adapter?.update(true)
                    true
                }
            }
            ShadowbanItem.CLEAR_ALL -> {
                val dialog = AlertDialog.Builder(parentActivity ?: return, resourceProvider)
                    .setTitle(getString(R.string.WgShadowbanTitle))
                    .setMessage(getString(R.string.WgShadowbanClearConfirm))
                    .setNegativeButton(getString(R.string.Cancel), null)
                    .setPositiveButton(getString(R.string.Clear)) { _: DialogInterface?, _: Int ->
                        controller.clearAll()
                        listView.adapter?.update(true)
                    }
                    .create()
                showDialog(dialog)
                (dialog.getButton(DialogInterface.BUTTON_POSITIVE) as? TextView)?.setTextColor(Theme.getColor(Theme.key_text_RedBold, resourceProvider))
            }
        }
    }
}
