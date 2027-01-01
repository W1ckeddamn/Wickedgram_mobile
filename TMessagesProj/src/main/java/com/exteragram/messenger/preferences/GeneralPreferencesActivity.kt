/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.preferences

import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import com.exteragram.messenger.*
import com.exteragram.messenger.translator.TranslationProviders
import com.exteragram.messenger.translator.TranslatorUtils
import com.exteragram.messenger.ghost.GhostController
import com.exteragram.messenger.ghost.GhostPolicy
import com.exteragram.messenger.security.ChatLocks
import com.exteragram.messenger.simulator.ActivitySimulator
import com.exteragram.messenger.simulator.ActivitySimulatorPolicy
import com.exteragram.messenger.streamer.StreamerPolicy
import com.exteragram.messenger.vault.ChatLockPolicy
import com.exteragram.messenger.utils.addIf
import com.exteragram.messenger.utils.text.ZalgoFilter
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.Premium.PremiumFeatureBottomSheet
import org.telegram.ui.Components.TranslateAlert2
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.PremiumPreviewFragment
import org.telegram.ui.RestrictedLanguagesSelectActivity
import java.util.ArrayList
import java.util.regex.Pattern

open class GeneralPreferencesActivity(private val section: Int = SECTION_GENERAL) : BasePreferencesActivity() {

    enum class GeneralItem {
        SHOW_TRANSLATE_BUTTON,
        SHOW_TRANSLATE_CHAT_BUTTON,
        TRANSLATION_PROVIDERS,
        TRANSLATION_TARGET_LANGUAGE,
        DO_NOT_TRANSLATE_LANGUAGES,
        DISABLE_NUMBER_ROUNDING,
        FORMAT_TIME_WITH_SECONDS,
        RELATIVE_LAST_SEEN,
        IN_APP_VIBRATION,
        CONFIRM_CALLS,
        CLEAN_URLS,
        FIX_SOCIAL_LINKS,
        FILTER_ZALGO,
        DOWNLOAD_SPEED_BOOST,
        UPLOAD_SPEED_BOOST,
        CUSTOM_SAVE_PATH,
        HIDE_PHONE_NUMBER,
        HIDE_OTHER_PHONE_NUMBERS,
        HIDE_USERNAME,
        HIDE_OTHER_USERNAMES,
        SHOW_ID_AND_DC,
        DEFAULT_PROFILE_TAB,
        HIDE_ARCHIVE_FOLDER,
        ARCHIVE_ON_PULL,
        DISABLE_UNARCHIVE_SWIPE,
        DISABLE_NOTIFICATION_DELAY,
        ALLOW_SAME_PHONE_LOGIN,
        BYPASS_EMU_DETECTOR,
        NO_SIM_LOGIN,
        DEVICE_SPOOFING,
        SPOOF_BRAND,
        SPOOF_MODEL,
        SPOOF_SYSTEM,
        SPOOF_VENDOR,
        LOCK_ARCHIVE,
        LOCK_SECRET,
        LOCK_SAVED,
        LOCK_DELETE,
        LOCK_GRACE,
        LOCK_MASKED,
        GHOST_MASTER,
        GHOST_READ,
        GHOST_READ_REPLY,
        GHOST_READ_MEDIA,
        GHOST_MARK_OPTION,
        GHOST_TYPING,
        GHOST_UPLOAD,
        GHOST_ONLINE,
        GHOST_OFFLINE_SEND,
        GHOST_READ_DATE,
        GHOST_STORIES,
        SIM_RUN,
        SIM_DURATION,
        SIM_SCHEDULE,
        SIM_TIME,
        SIM_SCHEDULE_DURATION,
        SIM_REPEAT,
        SIM_BREAKS,
        SIM_NOTIFY,
        SIM_BATTERY,
        STREAMER_MASTER,
        STREAMER_NAME,
        STREAMER_PHONES,
        STREAMER_USERNAMES,
        STREAMER_AVATARS,
        STREAMER_PREVIEWS,
        STREAMER_NOTIFICATIONS,
        STREAMER_IDS,
        STREAMER_ACCOUNTS,
        STREAMER_GUARD_CALLS,
        STREAMER_GUARD_DELETE,
        OPEN_GHOST,
        OPEN_STREAMER,
        OPEN_LOCKS,
        OPEN_SIMULATOR,
        OPEN_DEVICE,
        OPEN_LOCAL_BADGES,
        PERSISTENT_BACKGROUND,
        OPEN_TRANSLATION,
        OPEN_STORAGE,
        OPEN_PROFILE,
        OPEN_IDENTITY,
        OPEN_PROTECTION;

        val id: Int = ordinal + 1
    }

    private lateinit var idOptions: Array<CharSequence>
    private lateinit var profileTabs: Array<CharSequence>
    private lateinit var translationProviders: Array<CharSequence>
    private val fiveMinutesAgo by lazy { ConnectionsManager.getInstance(currentAccount).currentTime - 60 * 5 }

    companion object {
        const val SECTION_GENERAL = 0
        const val SECTION_PRIVACY = 1
        const val SECTION_DEVICE = 2
        const val SECTION_LOCKS = 3
        const val SECTION_GHOST = 4
        const val SECTION_SIMULATOR = 5
        const val SECTION_STREAMER = 6
        const val SECTION_TRANSLATION = 7
        const val SECTION_STORAGE = 8
        const val SECTION_PROFILE = 9
        const val SECTION_IDENTITY = 10
        private val SAVE_PATH_PATTERN = Pattern.compile("^(?!\\.{1,2}$)[A-Za-z0-9._ -]{1,255}$")
    }

    override fun initializeOptionStrings() {
        idOptions = arrayOf(
            getString(R.string.Hide),
            "Telegram API",
            "Bot API"
        )
        profileTabs = arrayOf(
            getString(R.string.Default),
            getString(R.string.SharedMediaTab2),
            getString(R.string.SharedGroupsTab2)
        )
        translationProviders = TranslationProviders.names()
    }

    override fun getTitle(): String = when (section) {
        SECTION_PRIVACY -> getString(R.string.WgPrivacyCategory)
        SECTION_DEVICE -> getString(R.string.WgDeviceSpoofing)
        SECTION_LOCKS -> getString(R.string.WgChatLocksSection)
        SECTION_GHOST -> getString(R.string.WgGhostSection)
        SECTION_SIMULATOR -> getString(R.string.WgSimSection)
        SECTION_STREAMER -> getString(R.string.WgStreamerSection)
        SECTION_TRANSLATION -> getString(R.string.TranslateMessages)
        SECTION_STORAGE -> getString(R.string.WgPageStorage)
        SECTION_PROFILE -> getString(R.string.WgPageProfile)
        SECTION_IDENTITY -> getString(R.string.WgPageIdentity)
        else -> getString(R.string.General)
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        when (section) {
            SECTION_PRIVACY -> fillPrivacyHub(items)
            SECTION_DEVICE -> fillDeviceItems(items)
            SECTION_LOCKS -> fillLockItems(items)
            SECTION_GHOST -> fillGhostItems(items)
            SECTION_SIMULATOR -> fillSimulatorItems(items)
            SECTION_STREAMER -> fillStreamerItems(items)
            SECTION_TRANSLATION -> fillTranslationItems(items)
            SECTION_STORAGE -> fillStorageItems(items)
            SECTION_PROFILE -> fillProfileItems(items)
            SECTION_IDENTITY -> fillIdentityItems(items)
            else -> fillGeneralItems(items)
        }
    }

    /** One entry per Wickedgram privacy tool, so each tool gets its own short screen. */
    private fun fillPrivacyHub(items: ArrayList<UItem>) {
        items.add(UItem.asHeader(getString(R.string.WgPrivacyCategory)))
        items.add(uButton(GeneralItem.OPEN_GHOST, getString(R.string.WgGhostSection), R.drawable.msg_stories_stealth, subtext = getString(if (GhostController.isMasterActive()) R.string.WgGhostEnabled else R.string.WgGhostDisabled), linkAlias = "ghostSection"))
        items.add(uButton(GeneralItem.OPEN_STREAMER, getString(R.string.WgStreamerSection), R.drawable.msg_message, subtext = getString(if (streamerMode) R.string.WgStreamerEnabled else R.string.WgStreamerDisabled), linkAlias = "streamerSection"))
        items.add(uButton(GeneralItem.OPEN_LOCKS, getString(R.string.WgChatLocksSection), R.drawable.msg_secret, subtext = getString(R.string.WgPrivacyLocksInfo), linkAlias = "chatLocksSection"))
        items.add(uButton(GeneralItem.OPEN_SIMULATOR, getString(R.string.WgSimSection), R.drawable.msg_online, subtext = getString(R.string.WgPrivacySimInfo), linkAlias = "simulatorSection"))
        items.add(uButton(GeneralItem.OPEN_DEVICE, getString(R.string.WgDeviceSpoofing), R.drawable.msg_policy, subtext = getString(R.string.WgPrivacyDeviceInfo), linkAlias = "deviceSection"))
        items.add(uButton(GeneralItem.OPEN_IDENTITY, getString(R.string.WgPageIdentity), R.drawable.msg_contacts, subtext = getString(R.string.WgPageIdentityInfo), linkAlias = "identityPage"))
        items.add(uButton(GeneralItem.OPEN_PROTECTION, getString(R.string.WgPageProtection), R.drawable.msg_screencast, subtext = getString(R.string.WgPageProtectionInfo), linkAlias = "contentProtectionPage"))
        items.add(UItem.asShadow())
    }

    private fun fillGeneralItems(items: ArrayList<UItem>) {
        items.add(uButton(GeneralItem.OPEN_TRANSLATION, getString(R.string.TranslateMessages), R.drawable.msg_translate, subtext = getString(R.string.WgPageTranslationInfo), linkAlias = "translationPage"))
        items.add(uButton(GeneralItem.OPEN_STORAGE, getString(R.string.WgPageStorage), R.drawable.msg_download, subtext = getString(R.string.WgPageStorageInfo), linkAlias = "storagePage"))
        items.add(uButton(GeneralItem.OPEN_PROFILE, getString(R.string.WgPageProfile), R.drawable.msg_openprofile, subtext = getString(R.string.WgPageProfileInfo), linkAlias = "profilePage"))
        items.add(uButton(GeneralItem.OPEN_LOCAL_BADGES, getString(R.string.WgLocalBadges), R.drawable.msg_stories_stealth, subtext = getString(R.string.WgLocalBadgesEntryInfo), linkAlias = "localBadges"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.General)))
        items.add(uCheck(GeneralItem.DISABLE_NUMBER_ROUNDING, getString(R.string.DisableNumberRounding), disableNumberRounding, "1.23K -> 1,234", linkAlias = "disableNumberRounding", multiline = false))
        items.add(uCheck(GeneralItem.FORMAT_TIME_WITH_SECONDS, getString(R.string.FormatTimeWithSeconds), formatTimeWithSeconds, "12:34 -> 12:34:56", linkAlias = "formatTimeWithSeconds", multiline = false))
        items.add(uCheck(GeneralItem.IN_APP_VIBRATION, getString(R.string.InAppVibration), inAppVibration, linkAlias = "inAppVibration"))
        items.add(uCheck(GeneralItem.CONFIRM_CALLS, getString(R.string.ConfirmCalls), confirmCalls, getString(R.string.ConfirmCallsInfo), linkAlias = "confirmCalls"))
        items.add(uCheck(GeneralItem.CLEAN_URLS, getString(R.string.CleanUrls), cleanUrls, getString(R.string.CleanUrlsInfo), linkAlias = "cleanUrls"))
        items.add(uCheck(GeneralItem.FIX_SOCIAL_LINKS, getString(R.string.WgFixSocialLinks), fixSocialLinks, getString(R.string.WgFixSocialLinksInfo), linkAlias = "fixSocialLinks"))
        items.add(uCheck(GeneralItem.FILTER_ZALGO, getString(R.string.FilterZalgo), filterZalgo, linkAlias = "filterZalgo"))
        items.add(UItem.asShadow(LocaleController.formatString(R.string.FilterZalgoInfo, ZalgoFilter.filter("Z̷͍͌ā̸̜l̸̞̂g̷͍̝o̶̩̓"))))

        items.add(UItem.asHeader(getString(R.string.Notifications)))
        items.add(uCheck(GeneralItem.DISABLE_NOTIFICATION_DELAY, getString(R.string.DisableNotificationDelay), disableNotificationDelay, linkAlias = "disableNotificationDelay"))
        items.add(uCheck(GeneralItem.PERSISTENT_BACKGROUND, getString(R.string.PersistentBackground), persistentBackground, linkAlias = "persistentBackground"))
        items.add(UItem.asShadow(getString(R.string.PersistentBackgroundInfo)))
    }

    private fun fillTranslationItems(items: ArrayList<UItem>) {
        items.add(UItem.asHeader(getString(R.string.TranslateMessages)))
        items.add(uCheck(GeneralItem.SHOW_TRANSLATE_BUTTON, getString(R.string.ShowTranslateButton), contextTranslateValue, linkAlias = "showTranslateButton"))
        items.add(uCheck(GeneralItem.SHOW_TRANSLATE_CHAT_BUTTON, getString(R.string.ShowTranslateChatButton), chatTranslateValue, checkBoxIcon = if (isChatTranslateLocked) R.drawable.permission_locked else 0, linkAlias = "showTranslateChatButton"))
        items.add(uButton(GeneralItem.TRANSLATION_PROVIDERS, getString(R.string.TranslationProvider), value = translationProviders[translationProvider], linkAlias = "translationProvider"))
        items.add(uButton(GeneralItem.TRANSLATION_TARGET_LANGUAGE, getString(R.string.TranslationTarget), value = getCurrentLangName(), linkAlias = "translationTargetLanguage"))
        items.add(uButton(GeneralItem.DO_NOT_TRANSLATE_LANGUAGES, getString(R.string.DoNotTranslate), value = doNotTranslateValue, linkAlias = "doNotTranslateLanguages"))
        items.add(UItem.asShadow(getString(R.string.TranslateMessagesInfo1)))
    }

    private fun fillStorageItems(items: ArrayList<UItem>) {
        items.add(UItem.asHeader(getString(R.string.DownloadSpeedBoost)))
        items.add(UItem.asSlideView(
            GeneralItem.DOWNLOAD_SPEED_BOOST.id,
            arrayOf(
                getString(R.string.BlurOff),
                getString(R.string.SpeedFast),
                getString(R.string.Ultra)
            ),
            downloadSpeedBoost
        ) { downloadSpeedBoost = it }.setLinkAlias("downloadSpeedBoost", this))
        items.add(uCheck(GeneralItem.UPLOAD_SPEED_BOOST, getString(R.string.UploadSpeedBoost), uploadSpeedBoost, linkAlias = "uploadSpeedBoost"))
        items.add(UItem.asShadow(getString(R.string.SpeedBoostInfo)))

        items.add(UItem.asHeader(getString(R.string.StorageSettings)))
        items.add(uButton(GeneralItem.CUSTOM_SAVE_PATH, getString(R.string.CustomSavePath), value = customSavePathDisplayValue, linkAlias = "customSavePath"))
        items.add(UItem.asShadow(customSavePathInfo))
    }

    private fun fillProfileItems(items: ArrayList<UItem>) {
        items.add(UItem.asHeader(getString(R.string.MainTabsProfile)))
        items.add(uCheck(GeneralItem.RELATIVE_LAST_SEEN, getString(R.string.RelativeLastSeen), relativeLastSeen, LocaleController.formatDateOnline(fiveMinutesAgo.toLong(), null, BooleanArray(1)), linkAlias = "relativeLastSeen", multiline = false))
        items.add(uButton(GeneralItem.DEFAULT_PROFILE_TAB, getString(R.string.DefaultProfileTab), value = profileTabs[defaultProfileTab.ordinal], linkAlias = "defaultProfileTab"))
        items.add(uButton(GeneralItem.SHOW_ID_AND_DC, getString(R.string.ShowIdAndDc), value = idOptions[showIdAndDc], linkAlias = "showIdAndDc"))
        items.add(UItem.asShadow(getString(R.string.ShowIdAndDcInfo)))

        items.add(UItem.asHeader(getString(R.string.ArchivedChats)))
        items.add(uCheck(GeneralItem.HIDE_ARCHIVE_FOLDER, getString(R.string.HideArchiveFolder), hideArchiveFolder, linkAlias = "hideArchiveFolder"))
        items.addIf(!hideArchiveFolder, uCheck(GeneralItem.ARCHIVE_ON_PULL, getString(R.string.ArchiveOnPull), archiveOnPull, linkAlias = "archiveOnPull"))
        items.add(uCheck(GeneralItem.DISABLE_UNARCHIVE_SWIPE, getString(R.string.DisableUnarchiveSwipe), disableUnarchiveSwipe, linkAlias = "disableUnarchiveSwipe"))
        items.add(UItem.asShadow(getString(R.string.DisableUnarchiveSwipeInfo)))
    }

    private fun fillIdentityItems(items: ArrayList<UItem>) {
        items.add(UItem.asHeader(getString(R.string.WgPageIdentity)))
        items.add(uCheck(GeneralItem.HIDE_PHONE_NUMBER, getString(R.string.HidePhoneNumber), hidePhoneNumber, linkAlias = "hidePhoneNumber"))
        items.add(uCheck(GeneralItem.HIDE_OTHER_PHONE_NUMBERS, getString(R.string.WgHideOtherPhoneNumbers), hideOtherPhoneNumbers, getString(R.string.WgHideOtherPhoneNumbersInfo), linkAlias = "hideOtherPhoneNumbers"))
        items.add(uCheck(GeneralItem.HIDE_USERNAME, getString(R.string.WgHideUsername), hideUsername, getString(R.string.WgHideUsernameInfo), linkAlias = "hideUsername"))
        items.add(uCheck(GeneralItem.HIDE_OTHER_USERNAMES, getString(R.string.WgHideOtherUsernames), hideOtherUsernames, linkAlias = "hideOtherUsernames"))
        items.add(UItem.asShadow())
    }

    private fun fillDeviceItems(items: ArrayList<UItem>) {
        items.add(UItem.asHeader(getString(R.string.WgDeviceSpoofing)))
        items.add(uCheck(GeneralItem.ALLOW_SAME_PHONE_LOGIN, getString(R.string.WgAllowSamePhoneLogin), allowSamePhoneLogin, getString(R.string.WgAllowSamePhoneLoginInfo), linkAlias = "allowSamePhoneLogin"))
        items.add(uCheck(GeneralItem.BYPASS_EMU_DETECTOR, getString(R.string.WgBypassEmuDetector), bypassEmuDetector, getString(R.string.WgBypassEmuDetectorInfo), linkAlias = "bypassEmuDetector"))
        items.add(uCheck(GeneralItem.NO_SIM_LOGIN, getString(R.string.WgNoSimLogin), noSimLogin, getString(R.string.WgNoSimLoginInfo), linkAlias = "noSimLogin"))
        items.add(uCheck(GeneralItem.DEVICE_SPOOFING, getString(R.string.WgDeviceSpoofing), deviceSpoofingEnabled, getString(R.string.WgDeviceSpoofingInfo), linkAlias = "deviceSpoofing"))
        items.addIf(deviceSpoofingEnabled, uButton(GeneralItem.SPOOF_BRAND, getString(R.string.WgSpoofBrand), value = spoofDeviceBrand.ifEmpty { getString(R.string.WgDefaultSystemValue) }, linkAlias = "spoofBrand"))
        items.addIf(deviceSpoofingEnabled, uButton(GeneralItem.SPOOF_MODEL, getString(R.string.WgSpoofModel), value = spoofDeviceModel.ifEmpty { getString(R.string.WgDefaultSystemValue) }, linkAlias = "spoofModel"))
        items.addIf(deviceSpoofingEnabled, uButton(GeneralItem.SPOOF_SYSTEM, getString(R.string.WgSpoofSystem), value = spoofSystemVersion.ifEmpty { getString(R.string.WgDefaultSystemValue) }, linkAlias = "spoofSystem"))
        items.add(uCheck(GeneralItem.SPOOF_VENDOR, getString(R.string.WgSpoofVendor), spoofVendorPackage, linkAlias = "spoofVendor"))
        items.add(UItem.asShadow())
    }

    private fun fillLockItems(items: ArrayList<UItem>) {
        items.add(UItem.asHeader(getString(R.string.WgChatLocksSection)))
        items.add(uCheck(GeneralItem.LOCK_ARCHIVE, getString(R.string.WgLockArchive), lockArchive, linkAlias = "lockArchive"))
        items.add(uCheck(GeneralItem.LOCK_SECRET, getString(R.string.WgLockSecret), lockSecret, linkAlias = "lockSecret"))
        items.add(uCheck(GeneralItem.LOCK_SAVED, getString(R.string.WgLockSaved), lockSaved, linkAlias = "lockSaved"))
        items.add(uCheck(GeneralItem.LOCK_DELETE, getString(R.string.WgLockDelete), lockDelete, linkAlias = "lockDelete"))
        items.add(uButton(GeneralItem.LOCK_GRACE, getString(R.string.WgLockGrace), value = lockGraceLabel(lockGraceSeconds), linkAlias = "lockGrace"))
        items.add(uCheck(GeneralItem.LOCK_MASKED, getString(R.string.WgLockMasked), lockMasked, linkAlias = "lockMasked"))
        items.add(UItem.asShadow(getString(R.string.WgChatLocksInfo)))
    }

    private fun fillGhostItems(items: ArrayList<UItem>) {
        items.add(UItem.asHeader(getString(R.string.WgGhostSection)))
        items.add(uCheck(GeneralItem.GHOST_MASTER, getString(R.string.WgGhostMaster), GhostController.isMasterActive(), getString(R.string.WgGhostMasterInfo), linkAlias = "ghostMaster"))
        items.add(uCheck(GeneralItem.GHOST_READ, getString(R.string.WgGhostRead), ghostRead, linkAlias = "ghostRead"))
        items.addIf(ghostRead, uCheck(GeneralItem.GHOST_READ_REPLY, getString(R.string.WgGhostReadOnReply), ghostReadOnReply, linkAlias = "ghostReadOnReply"))
        items.addIf(ghostRead, uCheck(GeneralItem.GHOST_READ_MEDIA, getString(R.string.WgGhostReadMedia), ghostReadMedia, linkAlias = "ghostReadMedia"))
        items.addIf(ghostRead, uCheck(GeneralItem.GHOST_MARK_OPTION, getString(R.string.WgGhostMarkOption), ghostMarkAsRead, linkAlias = "ghostMarkAsRead"))
        items.add(uCheck(GeneralItem.GHOST_TYPING, getString(R.string.WgGhostTyping), ghostTyping, linkAlias = "ghostTyping"))
        items.add(uCheck(GeneralItem.GHOST_UPLOAD, getString(R.string.WgGhostUpload), ghostUpload, linkAlias = "ghostUpload"))
        items.add(uCheck(GeneralItem.GHOST_ONLINE, getString(R.string.WgGhostOnline), ghostOnline, linkAlias = "ghostOnline"))
        items.addIf(ghostOnline, uCheck(GeneralItem.GHOST_OFFLINE_SEND, getString(R.string.WgGhostOfflineSend), ghostOfflineAfterSend, linkAlias = "ghostOfflineAfterSend"))
        items.add(uCheck(GeneralItem.GHOST_READ_DATE, getString(R.string.WgGhostReadDate), ghostHideReadDate, linkAlias = "ghostHideReadDate"))
        items.add(uButton(GeneralItem.GHOST_STORIES, getString(R.string.WgGhostStories), value = ghostStoriesLabel(ghostStories), linkAlias = "ghostStories"))
        items.add(UItem.asShadow(getString(R.string.WgGhostInfo)))
    }

    private fun openBatterySettings() {
        val activity = parentActivity ?: return
        try {
            val pkg = activity.packageName
            val pm = activity.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
            val intent = if (pm != null && pm.isIgnoringBatteryOptimizations(pkg)) {
                android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            } else {
                android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    .setData(android.net.Uri.parse("package:$pkg"))
            }
            activity.startActivity(intent)
        } catch (e: Throwable) {
            try {
                activity.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (t: Throwable) {
                org.telegram.messenger.FileLog.e(t)
            }
        }
    }

    private fun fillSimulatorItems(items: ArrayList<UItem>) {
        val sim = ActivitySimulator.getInstance(currentAccount)
        items.add(UItem.asHeader(getString(R.string.WgSimSection)))
        items.add(uCheck(GeneralItem.SIM_RUN, getString(R.string.WgSimRun), sim.isRunning, if (sim.isRunning) LocaleController.formatString(R.string.WgSimRemaining, ActivitySimulatorPolicy.formatRemaining(sim.remainingSeconds())) else null, linkAlias = "simRun"))
        items.add(uButton(GeneralItem.SIM_DURATION, getString(R.string.WgSimDuration), value = simDurationLabel(simQuickDuration), linkAlias = "simQuickDuration"))
        items.add(uCheck(GeneralItem.SIM_SCHEDULE, getString(R.string.WgSimSchedule), sim.scheduleEnabled(), linkAlias = "simSchedule"))
        items.add(uButton(GeneralItem.SIM_TIME, getString(R.string.WgSimStartTime), value = ActivitySimulatorPolicy.formatTime(sim.scheduleHour(), sim.scheduleMinute()), linkAlias = "simStartTime"))
        items.add(uButton(GeneralItem.SIM_SCHEDULE_DURATION, getString(R.string.WgSimScheduleDuration), value = simDurationLabel(sim.scheduleDuration()), linkAlias = "simScheduleDuration"))
        items.add(uButton(GeneralItem.SIM_REPEAT, getString(R.string.WgSimRepeat), value = getString(if (sim.scheduleRepeat() == ActivitySimulatorPolicy.REPEAT_DAILY) R.string.WgSimRepeatDaily else R.string.WgSimRepeatOnce), linkAlias = "simRepeat"))
        items.add(uCheck(GeneralItem.SIM_BREAKS, getString(R.string.WgSimBreaks), simMicroBreaks, linkAlias = "simMicroBreaks"))
        items.add(uCheck(GeneralItem.SIM_NOTIFY, getString(R.string.WgSimNotify), simNotify, linkAlias = "simNotify"))
        items.add(uButton(GeneralItem.SIM_BATTERY, getString(R.string.WgSimBattery), subtext = getString(R.string.WgSimBatteryInfo), linkAlias = "simBattery"))
        items.add(UItem.asShadow(getString(R.string.WgSimInfo)))
    }

    private fun fillStreamerItems(items: ArrayList<UItem>) {
        items.add(UItem.asHeader(getString(R.string.WgStreamerSection)))
        items.add(uCheck(GeneralItem.STREAMER_MASTER, getString(R.string.WgStreamerMaster), streamerMode, getString(R.string.WgStreamerMasterInfo), linkAlias = "streamerMode"))
        items.add(uButton(GeneralItem.STREAMER_NAME, getString(R.string.WgStreamerFakeName), value = StreamerPolicy.fakeName(streamerFakeName), linkAlias = "streamerFakeName"))
        items.add(uCheck(GeneralItem.STREAMER_PHONES, getString(R.string.WgStreamerPhones), streamerPhones, linkAlias = "streamerPhones"))
        items.add(uCheck(GeneralItem.STREAMER_USERNAMES, getString(R.string.WgStreamerUsernames), streamerUsernames, linkAlias = "streamerUsernames"))
        items.add(uCheck(GeneralItem.STREAMER_AVATARS, getString(R.string.WgStreamerAvatars), streamerAvatars, linkAlias = "streamerAvatars"))
        items.add(uCheck(GeneralItem.STREAMER_PREVIEWS, getString(R.string.WgStreamerPreviews), streamerPreviews, linkAlias = "streamerPreviews"))
        items.add(uCheck(GeneralItem.STREAMER_NOTIFICATIONS, getString(R.string.WgStreamerNotifications), streamerNotifications, linkAlias = "streamerNotifications"))
        items.add(uCheck(GeneralItem.STREAMER_IDS, getString(R.string.WgStreamerIds), streamerIds, linkAlias = "streamerIds"))
        items.add(uCheck(GeneralItem.STREAMER_ACCOUNTS, getString(R.string.WgStreamerAccounts), streamerAccounts, linkAlias = "streamerAccounts"))
        items.add(uCheck(GeneralItem.STREAMER_GUARD_CALLS, getString(R.string.WgStreamerGuardCalls), streamerGuardCalls, linkAlias = "streamerGuardCalls"))
        items.add(uCheck(GeneralItem.STREAMER_GUARD_DELETE, getString(R.string.WgStreamerGuardDelete), streamerGuardDelete, linkAlias = "streamerGuardDelete"))
        items.add(UItem.asShadow(getString(R.string.WgStreamerInfo)))
    }

    private fun refreshStreamerViews() {
        com.exteragram.messenger.streamer.StreamerController.refreshUi()
    }

    private fun showStreamerNameDialog() {
        val activity = parentActivity ?: return
        val input = EditTextBoldCursor(activity).apply {
            setText(streamerFakeName)
            setSingleLine(true)
            setPadding(AndroidUtilities.dp(24f), AndroidUtilities.dp(8f), AndroidUtilities.dp(24f), AndroidUtilities.dp(8f))
        }
        AlertDialog.Builder(activity)
            .setTitle(getString(R.string.WgStreamerFakeName))
            .setView(input)
            .setPositiveButton(getString(R.string.Save)) { _, _ ->
                streamerFakeName = StreamerPolicy.fakeName(input.text?.toString())
                refreshStreamerViews()
                listView.adapter?.update(true)
            }
            .setNegativeButton(getString(R.string.Cancel), null)
            .show()
    }

    private fun simDurationLabel(minutes: Int): String {
        val m = ActivitySimulatorPolicy.sanitizeDuration(minutes)
        return if (m % 60 == 0) LocaleController.formatPluralString("Hours", m / 60) else LocaleController.formatPluralString("Minutes", m)
    }

    private fun simDurationOptions(): Array<CharSequence> =
        ActivitySimulatorPolicy.DURATION_MINUTES.map { simDurationLabel(it) as CharSequence }.toTypedArray()

    private fun pickSimStartTime(item: UItem) {
        val activity = parentActivity ?: return
        val sim = ActivitySimulator.getInstance(currentAccount)
        android.app.TimePickerDialog(activity, { _, hour, minute ->
            sim.configureSchedule(hour, minute, sim.scheduleDuration(), sim.scheduleRepeat())
            listView.adapter?.update(true)
        }, sim.scheduleHour(), sim.scheduleMinute(), true).show()
    }

    private fun ghostStoriesLabel(mode: Int): String = when (GhostPolicy.normalizeStoriesMode(mode)) {
        GhostPolicy.STORIES_ALWAYS -> getString(R.string.WgGhostStoriesAlways)
        GhostPolicy.STORIES_PROMPT -> getString(R.string.WgGhostStoriesAsk)
        else -> getString(R.string.WgGhostStoriesOff)
    }

    private fun lockGraceLabel(seconds: Int): String = when {
        seconds <= 0 -> getString(R.string.WgLockGraceOff)
        seconds % 3600 == 0 -> LocaleController.formatPluralString("Hours", seconds / 3600)
        else -> LocaleController.formatPluralString("Minutes", seconds / 60)
    }

    /** Turning a lock on needs a secure device; turning it off needs the device credential. */
    private fun toggleChatLock(item: UItem, current: Boolean, setter: (Boolean) -> Unit) {
        if (!current && !ChatLocks.isDeviceSecure()) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(R.string.WgLockUnavailable)).show()
            return
        }
        val apply = Runnable { toggleBooleanSettingAndRefresh(item) { setter(it) }; ChatLocks.refreshPreviews() }
        if (current) {
            ChatLocks.runProtected(true, getString(R.string.WgLockUnlockTitle), null, apply)
        } else {
            apply.run()
        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id <= 0 || item.id > GeneralItem.entries.size) return
        val clickedItem = GeneralItem.entries[item.id - 1]
        when (clickedItem) {
            GeneralItem.SHOW_TRANSLATE_BUTTON -> {
                toggleBooleanSettingAndRefresh(item) { enabled -> messagesController.translateController.isContextTranslateEnabled = enabled }
                handleContextTranslateClick()
            }
            GeneralItem.SHOW_TRANSLATE_CHAT_BUTTON -> handleChatTranslateClick(item)
            GeneralItem.OPEN_GHOST -> presentFragment(GhostPreferencesActivity())
            GeneralItem.OPEN_TRANSLATION -> presentFragment(TranslationPreferencesActivity())
            GeneralItem.OPEN_STORAGE -> presentFragment(StoragePreferencesActivity())
            GeneralItem.OPEN_PROFILE -> presentFragment(ProfileArchivePreferencesActivity())
            GeneralItem.OPEN_IDENTITY -> presentFragment(IdentityPreferencesActivity())
            GeneralItem.OPEN_PROTECTION -> presentFragment(com.exteragram.messenger.preferences.chats.ContentProtectionPreferencesActivity())
            GeneralItem.OPEN_STREAMER -> presentFragment(StreamerPreferencesActivity())
            GeneralItem.OPEN_LOCKS -> presentFragment(ChatLocksPreferencesActivity())
            GeneralItem.OPEN_SIMULATOR -> presentFragment(SimulatorPreferencesActivity())
            GeneralItem.OPEN_DEVICE -> presentFragment(DeviceSpoofPreferencesActivity())
            GeneralItem.OPEN_LOCAL_BADGES -> presentFragment(LocalBadgesPreferencesActivity())
            GeneralItem.TRANSLATION_PROVIDERS ->
                showListDialog(item, translationProviders, getString(R.string.TranslationProvider), translationProvider) { i ->
                    translationProvider = i
                    TranslatorUtils.ensureTargetLanguageCompatibleWithProvider()
                    parentLayout.rebuildFragments(0)
                }
            GeneralItem.TRANSLATION_TARGET_LANGUAGE ->
                presentFragment(RestrictedLanguagesSelectActivity(RestrictedLanguagesSelectActivity.TYPE_TARGET_LANGUAGE))
            GeneralItem.DO_NOT_TRANSLATE_LANGUAGES ->
                presentFragment(RestrictedLanguagesSelectActivity())
            GeneralItem.DISABLE_NUMBER_ROUNDING ->
                toggleBooleanSettingAndRefresh(item) { disableNumberRounding = it }
            GeneralItem.FORMAT_TIME_WITH_SECONDS -> {
                toggleBooleanSettingAndRefresh(item) { formatTimeWithSeconds = it }
                handleFormatTimeWithSecondsClick()
            }
            GeneralItem.RELATIVE_LAST_SEEN -> toggleBooleanSettingAndRefresh(item) { relativeLastSeen = it }
            GeneralItem.IN_APP_VIBRATION -> toggleBooleanSettingAndRefresh(item) { inAppVibration = it }
            GeneralItem.DISABLE_NOTIFICATION_DELAY -> toggleBooleanSettingAndRefresh(item) { disableNotificationDelay = it }
            GeneralItem.CONFIRM_CALLS -> toggleBooleanSettingAndRefresh(item) { confirmCalls = it }
            GeneralItem.CLEAN_URLS -> toggleBooleanSettingAndRefresh(item) { cleanUrls = it }
            GeneralItem.FIX_SOCIAL_LINKS -> toggleBooleanSettingAndRefresh(item) { fixSocialLinks = it }
            GeneralItem.PERSISTENT_BACKGROUND -> {
                toggleBooleanSettingAndRefresh(item) { persistentBackground = it }
                handlePersistentBackgroundClick()
            }
            GeneralItem.FILTER_ZALGO -> toggleBooleanSettingAndRefresh(item) { filterZalgo = it }
            GeneralItem.UPLOAD_SPEED_BOOST -> toggleBooleanSettingAndRefresh(item) { uploadSpeedBoost = it }
            GeneralItem.CUSTOM_SAVE_PATH -> showCustomSavePathDialog()
            GeneralItem.LOCK_ARCHIVE -> toggleChatLock(item, lockArchive) { lockArchive = it }
            GeneralItem.LOCK_SECRET -> toggleChatLock(item, lockSecret) { lockSecret = it }
            GeneralItem.LOCK_SAVED -> toggleChatLock(item, lockSaved) { lockSaved = it }
            GeneralItem.LOCK_DELETE -> toggleChatLock(item, lockDelete) { lockDelete = it }
            GeneralItem.LOCK_MASKED -> {
                toggleBooleanSettingAndRefresh(item) { lockMasked = it }
                ChatLocks.refreshPreviews()
            }
            GeneralItem.GHOST_MASTER -> toggleBooleanSettingAndRefresh(item) { GhostController.setMaster(it) }
            GeneralItem.GHOST_READ -> toggleBooleanSettingAndRefresh(item) { ghostRead = it }
            GeneralItem.GHOST_READ_REPLY -> toggleBooleanSettingAndRefresh(item) { ghostReadOnReply = it }
            GeneralItem.GHOST_READ_MEDIA -> toggleBooleanSettingAndRefresh(item) { ghostReadMedia = it }
            GeneralItem.GHOST_MARK_OPTION -> toggleBooleanSettingAndRefresh(item) { ghostMarkAsRead = it }
            GeneralItem.GHOST_TYPING -> toggleBooleanSettingAndRefresh(item) { ghostTyping = it }
            GeneralItem.GHOST_UPLOAD -> toggleBooleanSettingAndRefresh(item) { ghostUpload = it }
            GeneralItem.GHOST_ONLINE -> toggleBooleanSettingAndRefresh(item) { ghostOnline = it }
            GeneralItem.GHOST_OFFLINE_SEND -> toggleBooleanSettingAndRefresh(item) { ghostOfflineAfterSend = it }
            GeneralItem.GHOST_READ_DATE -> toggleBooleanSettingAndRefresh(item) { ghostHideReadDate = it }
            GeneralItem.STREAMER_MASTER -> toggleBooleanSettingAndRefresh(item) { streamerMode = it; refreshStreamerViews() }
            GeneralItem.STREAMER_NAME -> showStreamerNameDialog()
            GeneralItem.STREAMER_PHONES -> toggleBooleanSettingAndRefresh(item) { streamerPhones = it; refreshStreamerViews() }
            GeneralItem.STREAMER_USERNAMES -> toggleBooleanSettingAndRefresh(item) { streamerUsernames = it; refreshStreamerViews() }
            GeneralItem.STREAMER_AVATARS -> toggleBooleanSettingAndRefresh(item) { streamerAvatars = it; refreshStreamerViews() }
            GeneralItem.STREAMER_PREVIEWS -> toggleBooleanSettingAndRefresh(item) { streamerPreviews = it; refreshStreamerViews() }
            GeneralItem.STREAMER_NOTIFICATIONS -> toggleBooleanSettingAndRefresh(item) { streamerNotifications = it }
            GeneralItem.STREAMER_IDS -> toggleBooleanSettingAndRefresh(item) { streamerIds = it }
            GeneralItem.STREAMER_ACCOUNTS -> toggleBooleanSettingAndRefresh(item) { streamerAccounts = it }
            GeneralItem.STREAMER_GUARD_CALLS -> toggleBooleanSettingAndRefresh(item) { streamerGuardCalls = it }
            GeneralItem.STREAMER_GUARD_DELETE -> toggleBooleanSettingAndRefresh(item) { streamerGuardDelete = it }
            GeneralItem.SIM_RUN -> {
                val sim = ActivitySimulator.getInstance(currentAccount)
                if (sim.isRunning) sim.stop(false) else sim.start(simQuickDuration)
                listView.adapter?.update(true)
            }
            GeneralItem.SIM_DURATION ->
                showListDialog(item, simDurationOptions(), getString(R.string.WgSimDuration), ActivitySimulatorPolicy.durationIndex(simQuickDuration)) { i ->
                    simQuickDuration = ActivitySimulatorPolicy.DURATION_MINUTES[i]
                }
            GeneralItem.SIM_SCHEDULE -> {
                val sim = ActivitySimulator.getInstance(currentAccount)
                sim.setScheduleEnabled(!sim.scheduleEnabled())
                listView.adapter?.update(true)
            }
            GeneralItem.SIM_TIME -> pickSimStartTime(item)
            GeneralItem.SIM_SCHEDULE_DURATION -> {
                val sim = ActivitySimulator.getInstance(currentAccount)
                showListDialog(item, simDurationOptions(), getString(R.string.WgSimScheduleDuration), ActivitySimulatorPolicy.durationIndex(sim.scheduleDuration())) { i ->
                    sim.configureSchedule(sim.scheduleHour(), sim.scheduleMinute(), ActivitySimulatorPolicy.DURATION_MINUTES[i], sim.scheduleRepeat())
                }
            }
            GeneralItem.SIM_REPEAT -> {
                val sim = ActivitySimulator.getInstance(currentAccount)
                showListDialog(
                    item,
                    arrayOf<CharSequence>(getString(R.string.WgSimRepeatOnce), getString(R.string.WgSimRepeatDaily)),
                    getString(R.string.WgSimRepeat),
                    sim.scheduleRepeat()
                ) { i ->
                    sim.configureSchedule(sim.scheduleHour(), sim.scheduleMinute(), sim.scheduleDuration(), i)
                }
            }
            GeneralItem.SIM_BREAKS -> toggleBooleanSettingAndRefresh(item) { simMicroBreaks = it }
            GeneralItem.SIM_NOTIFY -> toggleBooleanSettingAndRefresh(item) { simNotify = it }
            GeneralItem.SIM_BATTERY -> openBatterySettings()
            GeneralItem.GHOST_STORIES ->
                showListDialog(
                    item,
                    arrayOf<CharSequence>(
                        getString(R.string.WgGhostStoriesOff),
                        getString(R.string.WgGhostStoriesAlways),
                        getString(R.string.WgGhostStoriesAsk)
                    ),
                    getString(R.string.WgGhostStories),
                    GhostPolicy.normalizeStoriesMode(ghostStories)
                ) { i ->
                    ghostStories = i
                }
            GeneralItem.LOCK_GRACE ->
                showListDialog(
                    item,
                    ChatLockPolicy.GRACE_SECONDS.map { lockGraceLabel(it) as CharSequence }.toTypedArray(),
                    getString(R.string.WgLockGrace),
                    ChatLockPolicy.graceIndex(lockGraceSeconds)
                ) { i ->
                    lockGraceSeconds = ChatLockPolicy.GRACE_SECONDS[i]
                }
            GeneralItem.HIDE_OTHER_PHONE_NUMBERS -> toggleBooleanSettingAndRefresh(item) { hideOtherPhoneNumbers = it }
            GeneralItem.HIDE_USERNAME -> toggleBooleanSettingAndRefresh(item) { hideUsername = it }
            GeneralItem.HIDE_OTHER_USERNAMES -> toggleBooleanSettingAndRefresh(item) { hideOtherUsernames = it }
            GeneralItem.HIDE_PHONE_NUMBER -> {
                toggleBooleanSettingAndRefresh(item) { hidePhoneNumber = it }
                handleHidePhoneNumberClick()
            }
            GeneralItem.SHOW_ID_AND_DC ->
                showListDialog(item, idOptions, getString(R.string.ShowIdAndDc), showIdAndDc) { i ->
                    showIdAndDc = i
                    parentLayout.rebuildFragments(0)
                }
            GeneralItem.DEFAULT_PROFILE_TAB ->
                showListDialog(item, profileTabs, getString(R.string.DefaultProfileTab), defaultProfileTab.ordinal) { i ->
                    defaultProfileTab = DefaultProfileTab.entries[i]
                }
            GeneralItem.HIDE_ARCHIVE_FOLDER -> {
                toggleBooleanSettingAndRefresh(item) { hideArchiveFolder = it }
                MessagesController.getInstance(currentAccount).checkArchiveFolder()
            }
            GeneralItem.ARCHIVE_ON_PULL -> toggleBooleanSettingAndRefresh(item) { archiveOnPull = it }
            GeneralItem.DISABLE_UNARCHIVE_SWIPE -> toggleBooleanSettingAndRefresh(item) { disableUnarchiveSwipe = it }
            GeneralItem.ALLOW_SAME_PHONE_LOGIN -> toggleBooleanSettingAndRefresh(item) { allowSamePhoneLogin = it }
            GeneralItem.BYPASS_EMU_DETECTOR -> toggleBooleanSettingAndRefresh(item) { bypassEmuDetector = it }
            GeneralItem.NO_SIM_LOGIN -> toggleBooleanSettingAndRefresh(item) { noSimLogin = it }
            GeneralItem.DEVICE_SPOOFING -> {
                toggleBooleanSettingAndRefresh(item) { deviceSpoofingEnabled = it }
                listView.adapter.update(true)
            }
            GeneralItem.SPOOF_BRAND -> showSpoofTextDialog(getString(R.string.WgSpoofBrand), spoofDeviceBrand) { spoofDeviceBrand = it }
            GeneralItem.SPOOF_MODEL -> showSpoofTextDialog(getString(R.string.WgSpoofModel), spoofDeviceModel) { spoofDeviceModel = it }
            GeneralItem.SPOOF_SYSTEM -> showSpoofTextDialog(getString(R.string.WgSpoofSystem), spoofSystemVersion) { spoofSystemVersion = it }
            GeneralItem.SPOOF_VENDOR -> toggleBooleanSettingAndRefresh(item) { spoofVendorPackage = it }
            else -> {}
        }
    }

    private val doNotTranslateValue: CharSequence
        get() {
            val langCodes = RestrictedLanguagesSelectActivity.getRestrictedLanguages()
            val accusative = BooleanArray(1)
            return langCodes.mapNotNull { lang ->
                TranslateAlert2.capitalFirst(TranslateAlert2.languageName(lang, accusative))
            }.joinToString(", ")
        }

    private val contextTranslateValue: Boolean
        get() = messagesController.translateController.isContextTranslateEnabled

    private fun handleContextTranslateClick() {
        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateSearchSettings)
        parentLayout.rebuildFragments(0)
    }

    private val chatTranslateValue: Boolean
        get() = messagesController.translateController.isChatTranslateEnabled

    private val isChatTranslateLocked: Boolean
        get() = !userConfig.isPremium && !TranslatorUtils.isAlternativeProvider()

    private fun handleChatTranslateClick(item: UItem) {
        if (!item.checked && isChatTranslateLocked) {
            BulletinFactory.of(this).createSimpleBulletin(
                R.raw.msg_translate,
                getString(R.string.ShowTranslateChatButtonLocked),
                getString(R.string.MoreInfo)
            ) { showDialog(PremiumFeatureBottomSheet(this, PremiumPreviewFragment.PREMIUM_FEATURE_TRANSLATIONS, false)) }.show()
            return
        }
        toggleBooleanSettingAndRefresh(item) { enabled -> messagesController.translateController.isChatTranslateEnabled = enabled }
        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateSearchSettings)
        parentLayout.rebuildFragments(0)
    }

    private fun handleFormatTimeWithSecondsClick() {
        LocaleController.getInstance().recreateFormatters()
        parentLayout.rebuildFragments(0)
    }

    private fun handlePersistentBackgroundClick() {
        for (a in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            if (UserConfig.getInstance(a).isClientActivated) {
                ConnectionsManager.getInstance(a).let { it.setPushConnectionEnabled(it.isPushConnectionEnabled) }
            }
        }
        ApplicationLoader.startPushService()
        val activity = parentActivity ?: return
        val powerManager = activity.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager ?: return
        if (persistentBackground && !powerManager.isIgnoringBatteryOptimizations(activity.packageName)) {
            openBatterySettings()
        }
    }

    private fun handleHidePhoneNumberClick() {
        notificationCenter.postNotificationName(NotificationCenter.mainUserInfoChanged)
        parentLayout.rebuildFragments(0)
    }

    private val customSavePathDisplayValue: String
        get() = if (TextUtils.isEmpty(customSavePath)) getString(R.string.CustomSavePathDefault) else customSavePath

    private val customSavePathInfo: String
        get() = if (TextUtils.isEmpty(customSavePath)) getString(R.string.CustomSavePathInfo)
        else LocaleController.formatString(R.string.CustomSavePathInfoFolder, customSavePath)

    private fun showCustomSavePathDialog() {
        context ?: return
        val editText = EditTextBoldCursor(context).apply {
            lineYFix = true
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
            setText(customSavePath)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
            setHintColor(Theme.getColor(Theme.key_groupcreate_hintText, resourceProvider))
            setHintText(getString(R.string.CustomSavePathHint))
            isFocusable = true
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT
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
            addView(editText, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                24f, 0f, 24f, 10f
            ))
        }

        val builder = AlertDialog.Builder(context, resourceProvider).apply {
            setTitle(getString(R.string.CustomSavePath))
            makeCustomMaxHeight()
            setView(container)
            setWidth(AndroidUtilities.dp(292f))
            setPositiveButton(getString(R.string.Done)) { dialogInterface, _ ->
                val value = editText.text?.toString()?.trim() ?: ""
                if (value.isNotEmpty() && !SAVE_PATH_PATTERN.matcher(value).matches()) {
                    AndroidUtilities.shakeView(editText)
                    return@setPositiveButton
                }
                customSavePath = value
                listView.adapter.update(true)
                dialogInterface.dismiss()
            }
            setNegativeButton(getString(R.string.Cancel)) { dialogInterface, _ -> dialogInterface.dismiss() }
        }

        val dialog = builder.create().apply {
            setOnDismissListener { AndroidUtilities.hideKeyboard(editText) }
            setOnShowListener {
                editText.requestFocus()
                editText.setSelection(editText.length())
                AndroidUtilities.showKeyboard(editText)
            }
            setDismissDialogByButtons(false)
        }
        showDialog(dialog)
    }

    private fun showSpoofTextDialog(title: String, currentValue: String, onSave: (String) -> Unit) {
        context ?: return
        val editText = EditTextBoldCursor(context).apply {
            lineYFix = true
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
            setText(currentValue)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
            setHintColor(Theme.getColor(Theme.key_groupcreate_hintText, resourceProvider))
            setHintText(getString(R.string.WgDefaultSystemValue))
            isFocusable = true
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT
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
                onSave(editText.text?.toString()?.trim() ?: "")
                listView.adapter.update(true)
            }
            setNeutralButton(getString(R.string.Reset)) { _, _ ->
                onSave("")
                listView.adapter.update(true)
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

class PrivacyPreferencesActivity : GeneralPreferencesActivity(GeneralPreferencesActivity.SECTION_PRIVACY)
class GhostPreferencesActivity : GeneralPreferencesActivity(GeneralPreferencesActivity.SECTION_GHOST)
class StreamerPreferencesActivity : GeneralPreferencesActivity(GeneralPreferencesActivity.SECTION_STREAMER)
class ChatLocksPreferencesActivity : GeneralPreferencesActivity(GeneralPreferencesActivity.SECTION_LOCKS)
class SimulatorPreferencesActivity : GeneralPreferencesActivity(GeneralPreferencesActivity.SECTION_SIMULATOR)
class DeviceSpoofPreferencesActivity : GeneralPreferencesActivity(GeneralPreferencesActivity.SECTION_DEVICE)
class TranslationPreferencesActivity : GeneralPreferencesActivity(GeneralPreferencesActivity.SECTION_TRANSLATION)
class StoragePreferencesActivity : GeneralPreferencesActivity(GeneralPreferencesActivity.SECTION_STORAGE)
class ProfileArchivePreferencesActivity : GeneralPreferencesActivity(GeneralPreferencesActivity.SECTION_PROFILE)
class IdentityPreferencesActivity : GeneralPreferencesActivity(GeneralPreferencesActivity.SECTION_IDENTITY)
