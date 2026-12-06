package com.exteragram.messenger.preferences.logs

import android.os.Bundle
import android.view.View
import com.exteragram.messenger.logs.ActivityTracker
import com.exteragram.messenger.preferences.BasePreferencesActivity
import org.telegram.messenger.ContactsController
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.DialogsActivity
import org.telegram.ui.ProfileActivity
import java.util.ArrayList

/** Manages users tracked for online status and activity logs per account owner (8B). */
class TrackedUsersActivity : BasePreferencesActivity(), NotificationCenter.NotificationCenterDelegate {

    companion object {
        private const val ITEM_ADD = 1
        private const val ENTRY_BASE_ID = 100
    }

    private val displayedUserIds = ArrayList<Long>()

    override fun onFragmentCreate(): Boolean {
        super.onFragmentCreate()
        notificationCenter.addObserver(this, NotificationCenter.updateInterfaces)
        ActivityTracker.getInstance(currentAccount).requestTrackedUserStatuses(true)
        return true
    }

    override fun onFragmentDestroy() {
        notificationCenter.removeObserver(this, NotificationCenter.updateInterfaces)
        super.onFragmentDestroy()
    }

    override fun onResume() {
        super.onResume()
        if (fragmentView != null) {
            listView.adapter?.update(true)
        }
    }

    override fun getTitle(): String = getString(R.string.WgTrackedUsers)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val tracker = ActivityTracker.getInstance(currentAccount)
        displayedUserIds.clear()
        displayedUserIds.addAll(tracker.trackedUsers)

        items.add(
            uButton(
                id = ITEM_ADD,
                text = getString(R.string.WgTrackedUsersAdd),
                icon = R.drawable.msg_add,
                accent = true,
                linkAlias = "trackedUsersAdd",
            )
        )

        if (displayedUserIds.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.WgTrackedUsersEmpty)))
            return
        }

        items.add(UItem.asHeader(formatString(R.string.WgTrackedUsersCount, displayedUserIds.size)))
        displayedUserIds.forEachIndexed { idx, uid ->
            val user = messagesController.getUser(uid)
            val name = if (user != null) {
                ContactsController.formatName(user.first_name, user.last_name).ifEmpty { "User $uid" }
            } else {
                "User $uid"
            }
            val status = if (user != null) {
                LocaleController.formatUserStatus(currentAccount, user)
            } else {
                "ID $uid"
            }
            items.add(
                uButton(
                    id = ENTRY_BASE_ID + idx,
                    text = name,
                    icon = R.drawable.msg_usersearch,
                    value = status,
                    searchable = false,
                )
            )
        }
        items.add(UItem.asShadow())
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id == ITEM_ADD) {
            openUserPicker()
            return
        }
        if (item.id >= ENTRY_BASE_ID) {
            val userId = displayedUserIds.getOrNull(item.id - ENTRY_BASE_ID) ?: return
            ItemOptions.makeOptions(this, view).apply {
                add(R.drawable.msg_calendar2, getString(R.string.WgUserActivityLog)) {
                    UserActivityBottomSheet(this@TrackedUsersActivity, userId).show()
                }
                add(R.drawable.msg_discussion, getString(R.string.SendMessage)) {
                    presentFragment(ChatActivity.of(userId))
                }
                add(R.drawable.msg_contacts, getString(R.string.WgOpenProfile)) {
                    val args = Bundle().apply { putLong("user_id", userId) }
                    presentFragment(ProfileActivity(args))
                }
                add(R.drawable.msg_delete, getString(R.string.WgTrackUserDisable), true) {
                    ActivityTracker.getInstance(currentAccount).setUserTracked(userId, false)
                    listView.adapter?.update(true)
                }
                setScrimViewBackground(listView.getClipBackground(view))
                setDismissOnMoveOutside(true)
                show()
            }
        }
    }

    private fun openUserPicker() {
        val args = Bundle().apply {
            putBoolean("onlySelect", true)
            putBoolean("checkCanWrite", false)
            putBoolean("allowMultiple", true)
            putInt("dialogsType", DialogsActivity.DIALOGS_TYPE_USERS_ONLY)
        }
        val picker = DialogsActivity(args)
        picker.setDelegate { dialogsActivity, dids, _, _, _, _, _, _ ->
            if (!dids.isNullOrEmpty()) {
                val tracker = ActivityTracker.getInstance(currentAccount)
                var addedCount = 0
                var lastId = 0L
                for (key in dids) {
                    val did = key.dialogId
                    if (did > 0L && did != userConfig.clientUserId) {
                        if (tracker.setUserTracked(did, true)) {
                            addedCount++
                            lastId = did
                        }
                    }
                }
                if (addedCount > 0) {
                    if (fragmentView != null) {
                        listView.adapter?.update(true)
                    }
                    val bulletinText = if (addedCount == 1) {
                        val u = messagesController.getUser(lastId)
                        val name = if (u != null) ContactsController.formatName(u.first_name, u.last_name).ifEmpty { "ID $lastId" } else "ID $lastId"
                        formatString(R.string.WgTrackUserAdded, name)
                    } else {
                        formatString(R.string.WgTrackedUsersAddedCount, addedCount)
                    }
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip, bulletinText).show()
                }
            }
            dialogsActivity.finishFragment()
            true
        }
        presentFragment(picker)
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        super.didReceivedNotification(id, account, *args)
        if (id == NotificationCenter.updateInterfaces) {
            val mask = (args.firstOrNull() as? Int) ?: 0
            if (mask == 0 || (mask and MessagesController.UPDATE_MASK_STATUS) != 0) {
                if (fragmentView != null) {
                    listView.adapter?.update(false)
                }
            }
        }
    }
}
