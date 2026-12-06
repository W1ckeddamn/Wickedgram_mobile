package com.exteragram.messenger.preferences.logs

import android.content.DialogInterface
import android.text.TextUtils
import com.exteragram.messenger.logs.ActivityLogModel
import com.exteragram.messenger.logs.ActivityTracker
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.ContactsController
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BottomSheetWithRecyclerListView
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.RecyclerListView
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList
import java.util.Calendar

/** Live-updating activity log sheet for a peer or own account (8B). */
class UserActivityBottomSheet(
    private val fragment: BaseFragment,
    private val userId: Long,
) : BottomSheetWithRecyclerListView(fragment, false, false, ActionBarType.SLIDING),
    NotificationCenter.NotificationCenterDelegate {

    companion object {
        private const val ID_TODAY_DURATION = 1
        private const val ID_TODAY_SESSIONS = 2
        private const val ID_TRACK_TOGGLE = 3
        private const val ID_FILTER = 4
        private const val ID_CLEAR = 999
        private const val ID_ENTRY_BASE = 100
        private const val FILTER_ALL = -1
    }

    private var adapter: UniversalAdapter? = null
    private val entries = ArrayList<ActivityLogModel.ActivityEntry>()
    private var todayDurationSec = 0L
    private var loaded = false
    private var filterTriggerType = FILTER_ALL

    private val tickerRunnable = object : Runnable {
        override fun run() {
            if (!isShowing || context == null) {
                return
            }
            if (loaded && ActivityTracker.getInstance(currentAccount).isSessionActive(userId)) {
                adapter?.update(true)
            }
            AndroidUtilities.runOnUIThread(this, 1000L)
        }
    }

    init {
        topPadding = 0.35f
        fixNavigationBar()
        setBackgroundColor(Theme.getColor(Theme.key_dialogBackgroundGray, resourcesProvider))
        setSlidingActionBar()
        setShowHandle(true)

        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.updateInterfaces)
        updateTitle()
        loadData()
        AndroidUtilities.runOnUIThread(tickerRunnable, 1000L)

        recyclerListView.setOnItemClickListener { _, position ->
            val universal = adapter ?: return@setOnItemClickListener
            val item = universal.getItem(position - 1) ?: return@setOnItemClickListener
            when (item.id) {
                ID_CLEAR -> showClearConfirmDialog()
                ID_FILTER -> cycleFilter()
                ID_TRACK_TOGGLE -> {
                    val tracker = ActivityTracker.getInstance(currentAccount)
                    val nowTracked = !tracker.isUserTracked(userId)
                    tracker.setUserTracked(userId, nowTracked)
                    updateTitle()
                    adapter?.update(true)
                }
                else -> {
                    if (!TextUtils.isEmpty(item.text)) {
                        val copyText = if (!TextUtils.isEmpty(item.textValue)) {
                            "${item.text} — ${item.textValue}"
                        } else {
                            item.text.toString()
                        }
                        AndroidUtilities.addToClipboard(copyText)
                        if (BulletinFactory.canShowBulletin(fragment)) {
                            BulletinFactory.of(fragment).createCopyBulletin(getString(R.string.TextCopied)).show()
                        }
                    }
                }
            }
        }
    }

    override fun dismiss() {
        AndroidUtilities.cancelRunOnUIThread(tickerRunnable)
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.updateInterfaces)
        super.dismiss()
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        if (id == NotificationCenter.updateInterfaces) {
            val mask = (args.firstOrNull() as? Int) ?: 0
            if (mask == 0 || (mask and MessagesController.UPDATE_MASK_STATUS) != 0) {
                loadData()
            }
        }
    }

    private fun loadData() {
        val tracker = ActivityTracker.getInstance(currentAccount)
        tracker.getActivityLogs(userId, 120) { result ->
            entries.clear()
            if (result != null) {
                entries.addAll(result)
            }
            tracker.getTodayTotalOnlineTimeAsync(userId) { todaySec ->
                todayDurationSec = todaySec ?: 0L
                loaded = true
                updateTitle()
                adapter?.update(true)
            }
        }
    }

    override fun getTitle(): CharSequence {
        val selfId = UserConfig.getInstance(currentAccount).clientUserId
        if (userId == 0L || userId == selfId) {
            return getString(R.string.WgMyActivityLog)
        }
        val user = MessagesController.getInstance(currentAccount).getUser(userId)
        return if (user != null) {
            val name = ContactsController.formatName(user.first_name, user.last_name)
            if (!TextUtils.isEmpty(name)) name else getString(R.string.WgUserActivityLog)
        } else {
            getString(R.string.WgUserActivityLog)
        }
    }

    override fun createAdapter(listView: RecyclerListView): RecyclerListView.SelectionAdapter {
        return UniversalAdapter(
            listView,
            context,
            currentAccount,
            baseFragment.classGuid,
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

        val self = userId == UserConfig.getInstance(currentAccount).clientUserId
        val tracker = ActivityTracker.getInstance(currentAccount)

        if (!self) {
            val tracked = tracker.isUserTracked(userId)
            items.add(
                UItem.asButton(
                    ID_TRACK_TOGGLE,
                    if (tracked) R.drawable.msg_notifications else R.drawable.msg_add,
                    getString(if (tracked) R.string.WgTrackUserDisable else R.string.WgTrackUserEnable),
                )
            )
            items.add(UItem.asShadow(null))
        }

        if (entries.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.WgUserActivityEmpty)))
            return
        }

        val nowSec = System.currentTimeMillis() / 1000L
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStartSec = cal.timeInMillis / 1000L
        val isOnlineOrForeground = if (self) {
            !ApplicationLoader.mainInterfacePaused
        } else {
            val u = MessagesController.getInstance(currentAccount).getUser(userId)
            u != null && u.status is org.telegram.tgnet.TLRPC.TL_userStatusOnline
        }
        val isActiveNow = (isOnlineOrForeground || tracker.isSessionActive(userId)) && tracker.isSessionActive(userId)

        val liveTotal = if (isActiveNow) {
            val activeStart = tracker.getActiveSessionStart(userId)
            ActivityLogModel.computeTodayTotalSeconds(
                entries,
                dayStartSec,
                activeStart,
                tracker.getActiveSessionType(userId),
                true,
                nowSec,
            )
        } else {
            todayDurationSec
        }
        val todaySessions = ActivityLogModel.countTodaySessions(entries, dayStartSec, isActiveNow, nowSec)

        val isRu = LocaleController.getInstance().currentLocale.language == "ru"
        val zeroLbl = if (isRu) "0 мин" else "0m"
        val hourLbl = if (isRu) "ч" else "h"
        val minLbl = if (isRu) "мин" else "m"
        val secLbl = if (isRu) "сек" else "s"

        val todayTimeLabel = getString(if (self) R.string.WgMyActivityTotalToday else R.string.WgUserActivityTotalToday)
        items.add(
            UItem.asButton(
                ID_TODAY_DURATION,
                R.drawable.msg_calendar2,
                todayTimeLabel,
                ActivityLogModel.formatDurationMinutes(liveTotal, zeroLbl, hourLbl, minLbl),
            )
        )
        items.add(
            UItem.asButton(
                ID_TODAY_SESSIONS,
                R.drawable.msg_usersearch,
                getString(R.string.WgUserActivitySessionsCount),
                todaySessions.toString(),
            )
        )
        items.add(UItem.asShadow(null))
        val filterLabel = when (filterTriggerType) {
            ActivityLogModel.TRIGGER_ONLINE -> getString(R.string.WgActivityFilterOnline)
            ActivityLogModel.TRIGGER_TYPING -> getString(R.string.WgActivityFilterTyping)
            ActivityLogModel.TRIGGER_MESSAGE -> getString(R.string.WgActivityFilterMessages)
            ActivityLogModel.TRIGGER_REACTION -> getString(R.string.WgActivityFilterReactions)
            else -> getString(R.string.WgActivityFilterAll)
        }
        items.add(UItem.asHeader(getString(R.string.WgActivityHistoryHeader)))
        items.add(UItem.asButton(ID_FILTER, R.drawable.msg_search, getString(R.string.Filters), filterLabel))

        val filtered = if (filterTriggerType == FILTER_ALL) {
            entries
        } else {
            entries.filter { it.triggerType == filterTriggerType }
        }
        val calNow = Calendar.getInstance()
        val todayYear = calNow.get(Calendar.YEAR)
        val todayDay = calNow.get(Calendar.DAY_OF_YEAR)
        val calYesterday = (calNow.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yestYear = calYesterday.get(Calendar.YEAR)
        val yestDay = calYesterday.get(Calendar.DAY_OF_YEAR)
        val calItem = Calendar.getInstance()
        var lastDayHeader = ""

        filtered.forEachIndexed { idx, entry ->
            calItem.timeInMillis = entry.timeStart * 1000L
            val y = calItem.get(Calendar.YEAR)
            val d = calItem.get(Calendar.DAY_OF_YEAR)
            val dayLabel = when {
                y == todayYear && d == todayDay -> getString(R.string.WgDayToday)
                y == yestYear && d == yestDay -> getString(R.string.WgDayYesterday)
                else -> LocaleController.formatDate(entry.timeStart)
            }
            if (dayLabel != lastDayHeader) {
                lastDayHeader = dayLabel
                items.add(UItem.asHeader(dayLabel))
            }
            val icon = when (entry.triggerType) {
                ActivityLogModel.TRIGGER_APP_OPEN -> R.drawable.msg_openin
                ActivityLogModel.TRIGGER_TYPING -> R.drawable.msg_edit
                ActivityLogModel.TRIGGER_MESSAGE -> R.drawable.msg_discussion
                ActivityLogModel.TRIGGER_REACTION -> R.drawable.msg_reactions2
                else -> R.drawable.msg_usersearch
            }
            val triggerLabel = when (entry.triggerType) {
                ActivityLogModel.TRIGGER_APP_OPEN -> getString(R.string.WgActivityTriggerAppOpen)
                ActivityLogModel.TRIGGER_TYPING -> getString(R.string.WgActivityTriggerTyping)
                ActivityLogModel.TRIGGER_MESSAGE -> getString(R.string.WgActivityTriggerMessage)
                ActivityLogModel.TRIGGER_REACTION -> getString(R.string.WgActivityTriggerReaction)
                else -> getString(R.string.WgActivityTriggerOnline)
            }
            val timeFormatted = LocaleController.getInstance().getFormatterDay().format(java.util.Date(entry.timeStart * 1000L))
            val title = "$timeFormatted • $triggerLabel"
            val entryActive = idx == 0 && filterTriggerType == FILTER_ALL && isActiveNow && entry.triggerType != ActivityLogModel.TRIGGER_REACTION
            val durSec = ActivityLogModel.computeEntryDurationSeconds(entry, entryActive, nowSec)
            val formattedDur = ActivityLogModel.formatSessionDuration(durSec, zeroLbl, hourLbl, minLbl, secLbl)
            val value = if (entryActive) {
                "${getString(R.string.Online)} ($formattedDur)"
            } else {
                formattedDur
            }
            items.add(UItem.asButton(ID_ENTRY_BASE + idx, icon, title, value))
        }

        items.add(UItem.asShadow(null))
        items.add(UItem.asButton(ID_CLEAR, R.drawable.msg_delete, getString(R.string.WgUserActivityClear)).red())
    }

    private fun cycleFilter() {
        val types = intArrayOf(
            FILTER_ALL,
            ActivityLogModel.TRIGGER_ONLINE,
            ActivityLogModel.TRIGGER_TYPING,
            ActivityLogModel.TRIGGER_MESSAGE,
            ActivityLogModel.TRIGGER_REACTION,
        )
        val curIdx = types.indexOf(filterTriggerType)
        filterTriggerType = types[(curIdx + 1) % types.size]
        adapter?.update(true)
    }

    private fun showClearConfirmDialog() {
        val ctx = context ?: return
        AlertDialog.Builder(ctx, resourcesProvider)
            .setTitle(getString(R.string.WgUserActivityClear))
            .setMessage(getString(R.string.WgUserActivityClearConfirm))
            .setPositiveButton(getString(R.string.Delete)) { _: DialogInterface?, _: Int ->
                ActivityTracker.getInstance(currentAccount).clearHistory(userId) {
                    entries.clear()
                    todayDurationSec = 0L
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
