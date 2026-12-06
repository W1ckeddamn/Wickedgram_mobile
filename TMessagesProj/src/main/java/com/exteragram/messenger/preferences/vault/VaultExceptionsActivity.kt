package com.exteragram.messenger.preferences.vault

import android.os.Bundle
import android.view.View
import com.exteragram.messenger.preferences.BasePreferencesActivity
import com.exteragram.messenger.vault.VaultPolicy
import com.exteragram.messenger.vault.VaultPreferences
import org.telegram.messenger.ContactsController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.DialogsActivity
import java.util.ArrayList

/** Displays and edits chats that have custom Vault overrides or Never Expire protection (8A). */
class VaultExceptionsActivity : BasePreferencesActivity() {

    companion object {
        private const val ITEM_ADD = 1
        private const val ENTRY_BASE_ID = 100
    }

    private val displayedDialogIds = ArrayList<Long>()

    override fun getTitle(): String = getString(R.string.WgVaultExceptions)

    override fun onResume() {
        super.onResume()
        if (fragmentView != null) {
            listView.adapter?.update(true)
        }
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val prefs = VaultPreferences.getInstance(currentAccount)
        displayedDialogIds.clear()
        displayedDialogIds.addAll(prefs.dialogsWithOverrides)

        items.add(
            uButton(
                id = ITEM_ADD,
                text = getString(R.string.WgVaultExceptionsAdd),
                icon = R.drawable.msg_add,
                accent = true,
                linkAlias = "vaultExceptionsAdd",
            )
        )

        if (displayedDialogIds.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.WgVaultExceptionsEmpty)))
            return
        }

        items.add(UItem.asHeader(getString(R.string.WgVaultExceptions)))
        displayedDialogIds.forEachIndexed { idx, did ->
            val override = prefs.getChatOverride(did)
            val modeTxt = when (override.mode) {
                VaultPolicy.MODE_ALWAYS -> getString(R.string.WgChatVaultModeAlways)
                VaultPolicy.MODE_NEVER -> getString(R.string.WgChatVaultModeNever)
                else -> getString(R.string.WgChatVaultModeDefault)
            }
            val value = if (override.neverExpire) "$modeTxt • ∞" else modeTxt
            items.add(
                uButton(
                    id = ENTRY_BASE_ID + idx,
                    text = resolveTitle(did),
                    icon = if (did > 0) R.drawable.msg_contacts else R.drawable.msg_folders_groups,
                    value = value,
                    searchable = false,
                )
            )
        }
        items.add(UItem.asShadow())
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id == ITEM_ADD) {
            val args = Bundle().apply {
                putBoolean("onlySelect", true)
                putInt("dialogsType", DialogsActivity.DIALOGS_TYPE_FORWARD)
            }
            val picker = DialogsActivity(args)
            picker.setDelegate { dialogsActivity, dids, _, _, _, _, _, _ ->
                dialogsActivity.finishFragment()
                val did = dids?.firstOrNull()?.dialogId ?: 0L
                if (did != 0L) {
                    ChatVaultBottomSheet(this, did) {
                        if (fragmentView != null) {
                            listView.adapter?.update(true)
                        }
                    }.show()
                }
                true
            }
            presentFragment(picker)
            return
        }
        if (item.id >= ENTRY_BASE_ID) {
            val did = displayedDialogIds.getOrNull(item.id - ENTRY_BASE_ID) ?: return
            ChatVaultBottomSheet(this, did) {
                if (fragmentView != null) {
                    listView.adapter?.update(true)
                }
            }.show()
        }
    }

    private fun resolveTitle(dialogId: Long): String {
        if (dialogId > 0L) {
            val user = messagesController.getUser(dialogId)
            if (user != null) {
                val n = ContactsController.formatName(user.first_name, user.last_name)
                if (n.isNotEmpty()) return n
            }
            return "User $dialogId"
        }
        val chat = messagesController.getChat(-dialogId)
        return chat?.title?.takeIf { it.isNotEmpty() } ?: "Chat $dialogId"
    }
}
