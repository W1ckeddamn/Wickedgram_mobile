package com.exteragram.messenger.preferences.logs

import android.content.DialogInterface
import android.view.View
import com.exteragram.messenger.avatarHistoryEnabled
import com.exteragram.messenger.logs.ActivityTracker
import com.exteragram.messenger.logRetentionDays
import com.exteragram.messenger.logs.AvatarHistory
import com.exteragram.messenger.logs.LogRetentionPolicy
import com.exteragram.messenger.logs.ProfileLogger
import com.exteragram.messenger.logs.ReadHistoryManager
import com.exteragram.messenger.notifyAllContactsOnline
import com.exteragram.messenger.notifyOnUserOnline
import com.exteragram.messenger.preferences.BasePreferencesActivity
import com.exteragram.messenger.profileHistoryEnabled
import com.exteragram.messenger.showRealName
import com.exteragram.messenger.trackOnlineStatus
import com.exteragram.messenger.trackReadDate
import com.exteragram.messenger.trackSelfActivity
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
        CLEAR_AVATAR_HISTORY,
        RETENTION;

        val id: Int = ordinal + 1
    }

    override fun getTitle(): String = getString(R.string.WgLogsTitle)

    override fun onResume() {
        super.onResume()
        if (fragmentView != null) {
            listView.adapter?.update(true)
        }
        // Old records are only removed after the user has picked a period.
        if (logRetentionDays == LogRetentionPolicy.UNDECIDED && !retentionAsked) {
            retentionAsked = true
            showRetentionDialog()
        }
    }

    private var retentionAsked = false

    private fun retentionLabel(days: Int): String = when {
        days <= 0 -> getString(R.string.WgVaultTtlForever)
        days == LogRetentionPolicy.SUGGESTED_DAYS -> formatString(R.string.WgLogsRetentionSuggested, days)
        else -> formatString(R.string.WgVaultDaysCount, days)
    }

    private fun showRetentionDialog() {
        val activity = parentActivity ?: return
        val choices = LogRetentionPolicy.CHOICES
        showDialog(
            AlertDialog.Builder(activity, resourceProvider)
                .setTitle(getString(R.string.WgLogsRetention))
                .setItems(choices.map { retentionLabel(it) as CharSequence }.toTypedArray()) { _, which ->
                    logRetentionDays = choices[which]
                    listView.adapter?.update(true)
                }
                .setNegativeButton(getString(R.string.Cancel), null)
                .create()
        )
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val trackedCount = ActivityTracker.getInstance(currentAccount).trackedUsersCount

        items.add(UItem.asHeader(getString(R.string.WgLogsActivityHeader)))
        items.add(
            uCheck(
                LogsItem.TRACK_ONLINE_STATUS,
                getString(R.string.WgTrackOnlineStatus),
                trackOnlineStatus,
                getString(R.string.WgTrackOnlineStatusInfo),
                linkAlias = "trackOnlineStatus",
            )
        )
        items.add(
            uCheck(
                LogsItem.TRACK_SELF_ACTIVITY,
                getString(R.string.WgTrackSelfActivity),
                trackSelfActivity,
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
                notifyOnUserOnline,
                getString(R.string.WgNotifyOnUserOnlineInfo),
                linkAlias = "notifyOnUserOnline",
            )
        )
        items.add(
            uCheck(
                LogsItem.NOTIFY_ALL_CONTACTS,
                getString(R.string.WgNotifyAllContactsOnline),
                notifyAllContactsOnline,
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
                trackReadDate,
                getString(R.string.WgTrackReadDateInfo),
                linkAlias = "trackReadDate",
            )
        )
        items.add(
            uCheck(
                LogsItem.PROFILE_HISTORY,
                getString(R.string.WgProfileHistoryEnable),
                profileHistoryEnabled,
                getString(R.string.WgProfileHistoryEnableInfo),
                linkAlias = "profileHistoryEnabled",
            )
        )
        items.add(
            uCheck(
                LogsItem.AVATAR_HISTORY,
                getString(R.string.WgAvatarHistoryEnable),
                avatarHistoryEnabled,
                getString(R.string.WgAvatarHistoryEnableInfo),
                linkAlias = "avatarHistoryEnabled",
            )
        )
        items.add(
            uCheck(
                LogsItem.SHOW_REAL_NAME,
                getString(R.string.WgShowRealName),
                showRealName,
                getString(R.string.WgShowRealNameInfo),
                linkAlias = "showRealName",
            )
        )
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.WgLogsStorageHeader)))
        items.add(
            uButton(
                LogsItem.RETENTION,
                getString(R.string.WgLogsRetention),
                R.drawable.msg_autodelete,
                value = if (logRetentionDays <= 0) getString(R.string.WgVaultTtlForever) else formatString(R.string.WgVaultDaysCount, logRetentionDays),
                linkAlias = "logRetentionDays",
            )
        )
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
        items.add(UItem.asShadow(getString(R.string.WgLogsRetentionInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val id = item.id
        if (id <= 0 || id > LogsItem.entries.size) return
        when (LogsItem.entries[id - 1]) {
            LogsItem.TRACK_ONLINE_STATUS -> {
                toggleBooleanSettingAndRefresh(item) { checked ->
                    trackOnlineStatus = checked
                    if (checked) {
                        ActivityTracker.getInstance(currentAccount).requestTrackedUserStatuses(true)
                    }
                }
            }
            LogsItem.TRACK_SELF_ACTIVITY -> {
                toggleBooleanSettingAndRefresh(item) { checked ->
                    trackSelfActivity = checked
                    if (checked) {
                        ActivityTracker.getInstance(currentAccount).onSelfAppResume()
                    }
                }
            }
            LogsItem.TRACKED_USERS -> presentFragment(TrackedUsersActivity())
            LogsItem.MY_ACTIVITY_LOG -> {
                val selfId = userConfig.clientUserId
                if (selfId > 0L) {
                    UserActivityBottomSheet(this, selfId).show()
                }
            }
            LogsItem.NOTIFY_ONLINE -> {
                toggleBooleanSettingAndRefresh(item) { checked ->
                    notifyOnUserOnline = checked
                }
            }
            LogsItem.NOTIFY_ALL_CONTACTS -> {
                toggleBooleanSettingAndRefresh(item) { checked ->
                    notifyAllContactsOnline = checked
                }
            }
            LogsItem.TRACK_READ_DATES -> {
                toggleBooleanSettingAndRefresh(item) { checked ->
                    trackReadDate = checked
                    if (checked) {
                        ReadHistoryManager.getInstance(currentAccount).start()
                    }
                }
            }
            LogsItem.PROFILE_HISTORY -> {
                toggleBooleanSettingAndRefresh(item) { checked ->
                    profileHistoryEnabled = checked
                }
            }
            LogsItem.AVATAR_HISTORY -> {
                toggleBooleanSettingAndRefresh(item) { checked ->
                    avatarHistoryEnabled = checked
                    if (checked) {
                        AvatarHistory.getInstance(currentAccount).start()
                    }
                }
            }
            LogsItem.SHOW_REAL_NAME -> {
                toggleBooleanSettingAndRefresh(item) { checked ->
                    showRealName = checked
                }
            }
            LogsItem.RETENTION -> showRetentionDialog()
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
