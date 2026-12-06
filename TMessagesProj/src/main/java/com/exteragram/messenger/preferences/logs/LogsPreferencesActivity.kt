package com.exteragram.messenger.preferences.logs

import android.content.DialogInterface
import android.view.View
import com.exteragram.messenger.ExteraConfig
import com.exteragram.messenger.logs.ActivityTracker
import com.exteragram.messenger.logs.AvatarHistory
import com.exteragram.messenger.logs.ProfileLogger
import com.exteragram.messenger.logs.ReadHistoryManager
import com.exteragram.messenger.preferences.BasePreferencesActivity
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

/** Hub screen for Activity Tracking, Read Dates, Profile Change History, Avatar Archive, and Real Name Cache (8B). */
class LogsPreferencesActivity : BasePreferencesActivity() {

    enum class LogsItem {
        TRACK_ONLINE_STATUS,
        TRACK_SELF_ACTIVITY,
        TRACKED_USERS,
        MY_ACTIVITY_LOG,
        NOTIFY_ONLINE,
        NOTIFY_ALL_CONTACTS,
        TRACK_READ_DATES,
        PROFILE_HISTORY,
        AVATAR_HISTORY,
        SHOW_REAL_NAME,
        CLEAR_ACTIVITY_ALL,
        CLEAR_READ_DATES,
        CLEAR_PROFILE_HISTORY,
        CLEAR_AVATAR_HISTORY;

        val id: Int = ordinal + 1
    }

    override fun getTitle(): String = getString(R.string.WgLogsTitle)

    override fun onResume() {
        super.onResume()
        if (fragmentView != null) {
            listView.adapter?.update(true)
        }
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val trackedCount = ActivityTracker.getInstance(currentAccount).trackedUsersCount

        items.add(UItem.asHeader(getString(R.string.WgLogsActivityHeader)))
        items.add(
            uCheck(
                LogsItem.TRACK_ONLINE_STATUS,
                getString(R.string.WgTrackOnlineStatus),
                ExteraConfig.trackOnlineStatus,
                getString(R.string.WgTrackOnlineStatusInfo),
                linkAlias = "trackOnlineStatus",
            )
        )
        items.add(
            uCheck(
                LogsItem.TRACK_SELF_ACTIVITY,
                getString(R.string.WgTrackSelfActivity),
                ExteraConfig.trackSelfActivity,
                getString(R.string.WgTrackSelfActivityInfo),
                linkAlias = "trackSelfActivity",
            )
        )
        items.add(
            uButton(
                LogsItem.TRACKED_USERS,
                getString(R.string.WgTrackedUsers),
                R.drawable.msg_usersearch,
                value = formatString(R.string.WgTrackedUsersCount, trackedCount),
                linkAlias = "trackedUsers",
            )
        )
        items.add(
            uButton(
                LogsItem.MY_ACTIVITY_LOG,
                getString(R.string.WgMyActivityLog),
                R.drawable.msg_calendar2,
                linkAlias = "myActivityLog",
            )
        )
        items.add(
            uCheck(
                LogsItem.NOTIFY_ONLINE,
                getString(R.string.WgNotifyOnUserOnline),
                ExteraConfig.notifyOnUserOnline,
                getString(R.string.WgNotifyOnUserOnlineInfo),
                linkAlias = "notifyOnUserOnline",
            )
        )
        items.add(
            uCheck(
                LogsItem.NOTIFY_ALL_CONTACTS,
                getString(R.string.WgNotifyAllContactsOnline),
                ExteraConfig.notifyAllContactsOnline,
                getString(R.string.WgNotifyAllContactsOnlineInfo),
                linkAlias = "notifyAllContactsOnline",
            )
        )
        items.add(UItem.asShadow(getString(R.string.WgLogsInfo)))

        items.add(UItem.asHeader(getString(R.string.WgLogsHistoryHeader)))
        items.add(
            uCheck(
                LogsItem.TRACK_READ_DATES,
                getString(R.string.WgTrackReadDate),
                ExteraConfig.trackReadDate,
                getString(R.string.WgTrackReadDateInfo),
                linkAlias = "trackReadDate",
            )
        )
        items.add(
            uCheck(
                LogsItem.PROFILE_HISTORY,
                getString(R.string.WgProfileHistoryEnable),
                ExteraConfig.profileHistoryEnabled,
                getString(R.string.WgProfileHistoryEnableInfo),
                linkAlias = "profileHistoryEnabled",
            )
        )
        items.add(
            uCheck(
                LogsItem.AVATAR_HISTORY,
                getString(R.string.WgAvatarHistoryEnable),
                ExteraConfig.avatarHistoryEnabled,
                getString(R.string.WgAvatarHistoryEnableInfo),
                linkAlias = "avatarHistoryEnabled",
            )
        )
        items.add(
            uCheck(
                LogsItem.SHOW_REAL_NAME,
                getString(R.string.WgShowRealName),
                ExteraConfig.showRealName,
                getString(R.string.WgShowRealNameInfo),
                linkAlias = "showRealName",
            )
        )
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.WgLogsStorageHeader)))
        items.add(
            uButton(
                LogsItem.CLEAR_ACTIVITY_ALL,
                getString(R.string.WgLogsClearActivityAll),
                R.drawable.msg_delete,
                red = true,
                linkAlias = "clearAllActivityLogs",
            )
        )
        items.add(
            uButton(
                LogsItem.CLEAR_READ_DATES,
                getString(R.string.WgLogsClearReadDates),
                R.drawable.msg_delete,
                red = true,
                linkAlias = "clearSavedReadDates",
            )
        )
        items.add(
            uButton(
                LogsItem.CLEAR_PROFILE_HISTORY,
                getString(R.string.WgLogsClearProfileHistory),
                R.drawable.msg_delete,
                red = true,
                linkAlias = "clearAllProfileHistory",
            )
        )
        items.add(
            uButton(
                LogsItem.CLEAR_AVATAR_HISTORY,
                getString(R.string.WgLogsClearAvatarHistory),
                R.drawable.msg_delete,
                red = true,
                linkAlias = "clearAllAvatarHistory",
            )
        )
        items.add(UItem.asShadow())
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val id = item.id
        if (id <= 0 || id > LogsItem.entries.size) return
        when (LogsItem.entries[id - 1]) {
            LogsItem.TRACK_ONLINE_STATUS -> {
                ExteraConfig.trackOnlineStatus = !ExteraConfig.trackOnlineStatus
                if (ExteraConfig.trackOnlineStatus) {
                    ActivityTracker.getInstance(currentAccount).requestTrackedUserStatuses(true)
                }
                toggleBooleanSettingAndRefresh(view, item, ExteraConfig.trackOnlineStatus)
            }
            LogsItem.TRACK_SELF_ACTIVITY -> {
                ExteraConfig.trackSelfActivity = !ExteraConfig.trackSelfActivity
                if (ExteraConfig.trackSelfActivity) {
                    ActivityTracker.getInstance(currentAccount).onSelfAppResume()
                }
                toggleBooleanSettingAndRefresh(view, item, ExteraConfig.trackSelfActivity)
            }
            LogsItem.TRACKED_USERS -> presentFragment(TrackedUsersActivity())
            LogsItem.MY_ACTIVITY_LOG -> {
                val selfId = userConfig.clientUserId
                if (selfId > 0L) {
                    UserActivityBottomSheet(this, selfId).show()
                }
            }
            LogsItem.NOTIFY_ONLINE -> {
                ExteraConfig.notifyOnUserOnline = !ExteraConfig.notifyOnUserOnline
                toggleBooleanSettingAndRefresh(view, item, ExteraConfig.notifyOnUserOnline)
            }
            LogsItem.NOTIFY_ALL_CONTACTS -> {
                ExteraConfig.notifyAllContactsOnline = !ExteraConfig.notifyAllContactsOnline
                toggleBooleanSettingAndRefresh(view, item, ExteraConfig.notifyAllContactsOnline)
            }
            LogsItem.TRACK_READ_DATES -> {
                ExteraConfig.trackReadDate = !ExteraConfig.trackReadDate
                if (ExteraConfig.trackReadDate) {
                    ReadHistoryManager.getInstance(currentAccount).start()
                }
                toggleBooleanSettingAndRefresh(view, item, ExteraConfig.trackReadDate)
            }
            LogsItem.PROFILE_HISTORY -> {
                ExteraConfig.profileHistoryEnabled = !ExteraConfig.profileHistoryEnabled
                toggleBooleanSettingAndRefresh(view, item, ExteraConfig.profileHistoryEnabled)
            }
            LogsItem.AVATAR_HISTORY -> {
                ExteraConfig.avatarHistoryEnabled = !ExteraConfig.avatarHistoryEnabled
                if (ExteraConfig.avatarHistoryEnabled) {
                    AvatarHistory.getInstance(currentAccount).start()
                }
                toggleBooleanSettingAndRefresh(view, item, ExteraConfig.avatarHistoryEnabled)
            }
            LogsItem.SHOW_REAL_NAME -> {
                ExteraConfig.showRealName = !ExteraConfig.showRealName
                toggleBooleanSettingAndRefresh(view, item, ExteraConfig.showRealName)
            }
            LogsItem.CLEAR_ACTIVITY_ALL -> confirmClear(getString(R.string.WgLogsClearActivityAll)) {
                ActivityTracker.getInstance(currentAccount).clearAllHistory { showClearedBulletin() }
            }
            LogsItem.CLEAR_READ_DATES -> confirmClear(getString(R.string.WgLogsClearReadDates)) {
                ReadHistoryManager.getInstance(currentAccount).clearAll { showClearedBulletin() }
            }
            LogsItem.CLEAR_PROFILE_HISTORY -> confirmClear(getString(R.string.WgLogsClearProfileHistory)) {
                ProfileLogger.getInstance(currentAccount).clearAllProfileChanges { showClearedBulletin() }
            }
            LogsItem.CLEAR_AVATAR_HISTORY -> confirmClear(getString(R.string.WgLogsClearAvatarHistory)) {
                AvatarHistory.getInstance(currentAccount).clearAll { showClearedBulletin() }
            }
        }
    }

    private fun confirmClear(title: String, action: () -> Unit) {
        val activity = parentActivity ?: return
        AlertDialog.Builder(activity, resourceProvider)
            .setTitle(title)
            .setMessage(getString(R.string.WgLogsClearAllConfirm))
            .setPositiveButton(getString(R.string.Delete)) { _: DialogInterface?, _: Int -> action() }
            .setNegativeButton(getString(R.string.Cancel), null)
            .show()
    }

    private fun showClearedBulletin() {
        if (fragmentView != null) {
            listView.adapter?.update(true)
            BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, getString(R.string.WgLogsCleared)).show()
        }
    }
}
