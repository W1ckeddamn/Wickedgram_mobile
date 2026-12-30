/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

@file:JvmName("ExteraConfig")

package com.exteragram.messenger

import android.app.Activity
import android.content.SharedPreferences
import android.util.Pair
import androidx.core.content.edit
import com.exteragram.messenger.logs.LogRetentionPolicy
import com.exteragram.messenger.vault.VaultPolicy
import com.exteragram.messenger.backup.PreferencesUtils
import com.exteragram.messenger.backup.PreferencesUtils.BackupItem
import com.exteragram.messenger.TabIconsMode.TITLES_ONLY
import com.exteragram.messenger.config.BooleanPref
import com.exteragram.messenger.config.EnumPref
import com.exteragram.messenger.config.FloatPref
import com.exteragram.messenger.config.IntegerPref
import com.exteragram.messenger.config.LongPref
import com.exteragram.messenger.config.NullableStringPref
import com.exteragram.messenger.config.PrefEnum
import com.exteragram.messenger.config.SHOW
import com.exteragram.messenger.config.SanitizedIntegerPref
import com.exteragram.messenger.config.StringPref
import com.exteragram.messenger.config.StringSetPref
import com.exteragram.messenger.config.allDelegates
import com.exteragram.messenger.config.registeredKeys
import com.exteragram.messenger.config.setMode
import com.exteragram.messenger.drawer.loadMainMenuLayout
import com.exteragram.messenger.export.ExportSettings
import com.exteragram.messenger.icons.loadIconPacksLayout
import com.exteragram.messenger.plugins.PluginsController
import com.exteragram.messenger.translator.TranslatorUtils
import com.exteragram.messenger.utils.StealthMode
import com.exteragram.messenger.utils.chats.DoubleTapUtils
import com.exteragram.messenger.utils.network.RemoteUtils
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.BuildConfig
import org.telegram.messenger.BuildVars
import com.exteragram.messenger.drawer.MainMenuItem
import com.exteragram.messenger.drawer.mainMenuLayout
import com.exteragram.messenger.drawer.saveMainMenuLayout
import org.telegram.messenger.FileLog
import org.telegram.messenger.SharedConfig
import org.telegram.ui.web.SearchEngine
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

val GSON: Gson = Gson()

const val PLACEHOLDERS = "exteraGramPlaceholders"

private const val DEFAULT_BOT_ID = 8083294286L
private const val DEFAULT_BOT_NAME = "exteraAuthBot"
private const val DEFAULT_SECTION_RADIUS_DP = 20
const val SECTION_RADIUS_MAX_DP = 28

enum class CameraType(override val prefId: Int) : PrefEnum {
    CAMERA_1(0),
    CAMERA_2(1),
    CAMERA_X(2)
}

enum class IconPackType(override val prefId: Int) : PrefEnum {
    DEFAULT(0),
    SOLAR(1),
    REMIX(2)
}

enum class TabIconsMode(override val prefId: Int) : PrefEnum {
    ICONS_AND_TITLES(0),
    TITLES_ONLY(1),
    ICONS_ONLY(2)
}

enum class TabCounterMode(override val prefId: Int) : PrefEnum {
    ALL(0),
    UNMUTED(1),
    HIDDEN(2)
}

enum class DividerStyle(override val prefId: Int) : PrefEnum {
    HIDDEN(0),
    LINE(1),
    SEGMENTS(2)
}

enum class AvatarCornerType {
    DEFAULT,
    FORUM,
    COMMUNITY
}

enum class GlassOutlineStyle(override val prefId: Int) : PrefEnum {
    GLARE(0),
    SOLID(1),
    HIDDEN(2)
}

enum class HeaderBlurStyle(override val prefId: Int) : PrefEnum {
    DEFAULT(0),
    PROGRESSIVE(1),
    FADE(2)
}

enum class TransitionAnimation(override val prefId: Int) : PrefEnum {
    DEFAULT(0),
    AOSP(1),
    SPRING(2)
}

enum class StickerTimeMode(override val prefId: Int) : PrefEnum {
    DEFAULT(0),
    SIDE(1),
    HIDDEN(2)
}

enum class VideoMessagesCamera(override val prefId: Int) : PrefEnum {
    FRONT(0),
    REAR(1),
    ASK(2)
}

enum class AngleUnit(override val prefId: Int) : PrefEnum {
    DEGREES(0),
    RADIANS(1)
}

enum class MeasureSystem(override val prefId: Int) : PrefEnum {
    AUTO(0),
    METRIC(1),
    IMPERIAL(2)
}

enum class DefaultProfileTab(override val prefId: Int) : PrefEnum {
    DEFAULT(0),
    MEDIA(1),
    COMMON_GROUPS(2)
}

enum class ProxyDisableCondition(val flag: Int) {
    VPN(1 shl 0),
    MOBILE_DATA(1 shl 1),
    WIFI(1 shl 2)
}

@Volatile
private var currentApiBot: Pair<Long, String>? = null
private var apiBotListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

private fun ensureApiBotListener() {
    if (apiBotListener != null) return
    try {
        RemoteUtils.initCached()
        val prefs = RemoteUtils.sharedPreferences ?: return
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (RemoteUtils.EXTERA_API_BOT == key)
                currentApiBot = null
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        apiBotListener = listener
    } catch (e: Exception) {
        FileLog.e(e)
    }
}

fun getApiBotInfo(): Pair<Long, String> {
    currentApiBot?.let { return it }
    synchronized(sync) {
        currentApiBot?.let { return it }
        ensureApiBotListener()
        val botInfo = RemoteUtils.getStringConfigValue(
            RemoteUtils.EXTERA_API_BOT,
            "$DEFAULT_BOT_ID:$DEFAULT_BOT_NAME"
        )
        try {
            if (botInfo != null) {
                val parts = botInfo.split(":", limit = 2)
                if (parts.size == 2) {
                    return Pair(parts[0].toLong(), parts[1]).also { currentApiBot = it }
                }
            }
        } catch (e: Exception) {
            FileLog.e(e)
        }
        return Pair(DEFAULT_BOT_ID, DEFAULT_BOT_NAME).also { currentApiBot = it }
    }
}

const val CONFIG_NAME = "exteraconfig"
val preferences: SharedPreferences = PreferencesUtils.getPreferences(CONFIG_NAME)
val editor: SharedPreferences.Editor = preferences.edit()

private val sync = Any()
private var configLoaded = false

val backupKeys: Array<BackupItem> get() = registeredKeys.toTypedArray()

// General
var translationProvider by IntegerPref(0, stealthValue = 0)
var disableNumberRounding by BooleanPref(false, stealthValue = false)
var formatTimeWithSeconds by BooleanPref(false, stealthValue = false)
var relativeLastSeen by BooleanPref(false, stealthValue = false)
var inAppVibration by BooleanPref(true)
var disableNotificationDelay by BooleanPref(false)
var filterZalgo by BooleanPref(true, stealthValue = false)
var persistentBackground by BooleanPref(false)
var downloadSpeedBoost by IntegerPref(0)
var uploadSpeedBoost by BooleanPref(false)
var hidePhoneNumber by BooleanPref(false, stealthValue = false)
var hideOtherPhoneNumbers by BooleanPref(false, stealthValue = false)
var hideUsername by BooleanPref(false, stealthValue = false)
var cameraRoundSquare by BooleanPref(false, stealthValue = false)
var cameraRoundSensor16to9 by BooleanPref(false, stealthValue = false)
var unlockStorySaving by BooleanPref(false, stealthValue = false)
var swipeHideKeyboard by BooleanPref(false, stealthValue = false)
var hapticsEnabled by BooleanPref(false, stealthValue = false)
var folderSwipe by BooleanPref(false, stealthValue = false)
var folderSwipeShrink by IntegerPref(8)
var folderSwipeSpring by IntegerPref(0)
var hapticStrength by IntegerPref(100)
var hapticEffects by StringPref("")
var hideOtherUsernames by BooleanPref(false, stealthValue = false)
var clearChatCache by BooleanPref(false, stealthValue = false)
// Chat locks (PRIV22/PRIV23): background protection, so no stealthValue.
var lockArchive by BooleanPref(false)
var lockSecret by BooleanPref(false)
var lockSaved by BooleanPref(false)
var lockDelete by BooleanPref(false)
var lockMasked by BooleanPref(false)
var lockGraceSeconds by IntegerPref(0)
var lockedChats by StringPref("")
// Ghost Mode (PRIV01-PRIV11): background protection, so no stealthValue.
var ghostRead by BooleanPref(false)
var ghostReadOnReply by BooleanPref(true)
var ghostReadMedia by BooleanPref(true)
var ghostMarkAsRead by BooleanPref(true)
var ghostTyping by BooleanPref(false)
var ghostUpload by BooleanPref(false)
var ghostOnline by BooleanPref(false)
var ghostOfflineAfterSend by BooleanPref(false)
var ghostHideReadDate by BooleanPref(false)
var ghostStories by IntegerPref(0)
var ghostChats by StringPref("")
// Activity simulator (BG01-BG04): background feature, no stealthValue; per-account schedule and session live in the simulator's own prefs.
var simNotify by BooleanPref(true)
// Streamer Mode (STR01-STR10): user-controlled masking, so no stealthValue.
var streamerMode by BooleanPref(false)
var streamerFakeName by StringPref("Streamer")
var streamerPhones by BooleanPref(true)
var streamerUsernames by BooleanPref(true)
var streamerAvatars by BooleanPref(true)
var streamerPreviews by BooleanPref(true)
var streamerNotifications by BooleanPref(true)
var streamerIds by BooleanPref(true)
var streamerAccounts by BooleanPref(true)
var streamerGuardCalls by BooleanPref(true)
var streamerGuardDelete by BooleanPref(true)
var simMicroBreaks by BooleanPref(true)
var simQuickDuration by IntegerPref(60)
var showIdAndDc by IntegerPref(1, stealthValue = 0)
var defaultProfileTab by EnumPref(DefaultProfileTab.DEFAULT, stealthValue = DefaultProfileTab.DEFAULT)
var hideArchiveFolder by BooleanPref(false)
var archiveOnPull by BooleanPref(false)
var disableUnarchiveSwipe by BooleanPref(true, stealthValue = false)
var doNotUseProxy by IntegerPref(0)
var confirmCalls by BooleanPref(false, stealthValue = false)
var cleanUrls by BooleanPref(false, stealthValue = false)
var fixSocialLinks by BooleanPref(false, stealthValue = false)

fun isProxyDisabledOn(condition: ProxyDisableCondition) = (doNotUseProxy and condition.flag) != 0

fun setProxyDisabledOn(condition: ProxyDisableCondition, disable: Boolean) {
    doNotUseProxy = if (disable) doNotUseProxy or condition.flag else doNotUseProxy and condition.flag.inv()
}

var customSavePath by StringPref(StealthMode.storageName(), stealthValue = StealthMode.storageName())

var doNotMarkAsNew = ArrayList<String>()
var newFeaturesShowedAt = HashMap<String, Long>()

// Icon Packs
var iconPack by EnumPref(IconPackType.DEFAULT)
var editingIconPackId by NullableStringPref(null)

// Appearance
var avatarCorners by FloatPref(28.0f, stealthValue = 28.0f)
var singleCornerRadius by BooleanPref(false, stealthValue = false)
var dividerStyle by EnumPref(DividerStyle.LINE, stealthValue = DividerStyle.LINE)
var forceSnow by BooleanPref(false, stealthValue = false)
var hideActionBarStatus by BooleanPref(false, stealthValue = false)
var centerTitle by BooleanPref(false, stealthValue = false)
var hideStories by BooleanPref(false, stealthValue = false)
var hideStoriesProfile by BooleanPref(false, stealthValue = false)
var hideStoriesPosting by BooleanPref(false, stealthValue = false)
var hideFloatingButton by BooleanPref(false, stealthValue = false)
var hideDialogsSearchBar by BooleanPref(false, stealthValue = false)
var senderMiniAvatars by BooleanPref(true, stealthValue = false)
var titleText by IntegerPref(0, stealthValue = 0)
var tabIcons by EnumPref(TITLES_ONLY, stealthValue = TITLES_ONLY)
var tabCounterMode by EnumPref(TabCounterMode.ALL, stealthValue = TabCounterMode.ALL)
var hideAllChats by BooleanPref(false, stealthValue = false)

var squareFab by BooleanPref(true, stealthValue = false)
var sectionRadius by FloatPref(DEFAULT_SECTION_RADIUS_DP.toFloat(), stealthValue = 12f)
private var sectionsSeparatedHeadersPreference by BooleanPref(true, "sectionsSeparatedHeaders", stealthValue = false)
var sectionsSeparatedHeaders: Boolean
    get() = if (!StealthMode.isUnlocked()) false else (dividerStyle == DividerStyle.SEGMENTS || sectionsSeparatedHeadersPreference)
    set(value) {
        sectionsSeparatedHeadersPreference = if (dividerStyle == DividerStyle.SEGMENTS) true else value
    }
var newLoadingStyle by BooleanPref(true, stealthValue = false)
var newSliderStyle by BooleanPref(true, stealthValue = false)
var newSwitchStyle by BooleanPref(true, stealthValue = false)
var newChatHeaderStyle by BooleanPref(false, stealthValue = false)
var newNavigationBarStyle by BooleanPref(false, stealthValue = false)
var newFabStyle by BooleanPref(false, stealthValue = false)
var newProfileActionsStyle by BooleanPref(false, stealthValue = false)
var newPlayerStyle by BooleanPref(false, stealthValue = false)
var customPlaylistsEnabled by BooleanPref(false, stealthValue = false)
var showMusicTab by BooleanPref(false, stealthValue = false)
var showArchiveTab by BooleanPref(false, stealthValue = false)
var customLoaderRing by BooleanPref(false, stealthValue = false)
var glassBubbles by BooleanPref(false, stealthValue = false)
var chatBoxStyle by IntegerPref(0, stealthValue = 0)
var glassBubblesTransparency by IntegerPref(30)
var glassBubblesBorder by BooleanPref(false, stealthValue = false)
var loaderRingThickness by IntegerPref(4)
var loaderRingWave by BooleanPref(false, stealthValue = false)
var playerCoverColors by BooleanPref(false, stealthValue = false)
var playerMiniCoverColors by BooleanPref(false, stealthValue = false)
var lyricsOnline by BooleanPref(false)
var lyricsProviders by StringSetPref(setOf("lrclib", "lrcmux"))
var lyricsProgress by IntegerPref(1)
var lyricsSubtitle by IntegerPref(1)
var playerMotionCovers by BooleanPref(false)
var playerSpotifyCanvas by BooleanPref(false)
var playerYandexCanvas by BooleanPref(false)
var playerRhythmBackground by BooleanPref(true, stealthValue = false)
var playerParticles by BooleanPref(false, stealthValue = false)
var playerSpeedPitch by BooleanPref(false, stealthValue = false)
var playerMode by IntegerPref(0)

var tabletMode by IntegerPref(0)
var tabletLeftFraction by FloatPref(0.35f)
var useSystemFonts by BooleanPref(true, stealthValue = false)
var gooeyAvatarAnimation by BooleanPref(true, stealthValue = false)
var selectionAnimationSpeed by IntegerPref(1, stealthValue = 1)
var customThemes by BooleanPref(true, stealthValue = false)
var predictiveBackIntensity by FloatPref(1.0f)
var transitionAnimation by EnumPref(TransitionAnimation.SPRING, stealthValue = TransitionAnimation.DEFAULT)
val springAnimations get() = transitionAnimation == TransitionAnimation.SPRING
val aospTransitions get() = transitionAnimation == TransitionAnimation.AOSP
val springSwipeback get() = transitionAnimation != TransitionAnimation.DEFAULT

// Blur Preferences
var glassOutlineStyle by EnumPref(GlassOutlineStyle.GLARE, stealthValue = GlassOutlineStyle.HIDDEN)
var glassMessageMenu by BooleanPref(true, stealthValue = false)
var headerBlurStyle by EnumPref(HeaderBlurStyle.PROGRESSIVE, stealthValue = HeaderBlurStyle.DEFAULT)

// Event icon style
var eventType by IntegerPref(0, stealthValue = 0)
var navigationDrawer by BooleanPref(false, stealthValue = false)
var immersiveDrawerAnimation by BooleanPref(false, stealthValue = false)
var hideNavigationBarLabels by BooleanPref(false, stealthValue = false)

var showFeedTab by BooleanPref(false, stealthValue = false)
var showFeedUnreadCounter by BooleanPref(true)

// Chats
var stickerSize by FloatPref(12.0f)
var stickerTimeMode by EnumPref(StickerTimeMode.DEFAULT, stealthValue = StickerTimeMode.DEFAULT)
var replyColors by BooleanPref(true)
var replyEmoji by BooleanPref(true)
var replyBackground by BooleanPref(true)
var stickerShape by IntegerPref(1, stealthValue = 0)
var unlimitedRecentStickers by BooleanPref(false, stealthValue = false)
var extendedRecentStickers by BooleanPref(false, stealthValue = false)
var hideReactionsInPrivateChats by BooleanPref(false, stealthValue = false)
var hideReactionsInChannels by BooleanPref(false, stealthValue = false)
var hideReactionsInGroups by BooleanPref(false, stealthValue = false)
var doubleTapAction by SanitizedIntegerPref(1, sanitize = DoubleTapUtils::sanitizeSetting, stealthValue = 1)
var doubleTapActionOutOwner by SanitizedIntegerPref(1, sanitize = DoubleTapUtils::sanitizeSetting, stealthValue = 1)
var swipeActions by StringPref(DoubleTapUtils.ACTION_REPLY.toString(), stealthValue = DoubleTapUtils.ACTION_REPLY.toString())
var swipeActionsLoop by BooleanPref(false, stealthValue = false)
var swipeActionsReversed by BooleanPref(false, stealthValue = false)
var bottomButton by IntegerPref(2, stealthValue = 0)
var chatPageUpButton by BooleanPref(false, stealthValue = false)
var silentSendByDefault by BooleanPref(false, stealthValue = false)
var showCopyMarkdownButton by BooleanPref(true, stealthValue = false)
var showPrettyJsonButton by BooleanPref(true, stealthValue = false)
var showQuickBanButton by BooleanPref(true, stealthValue = false)
var showQuoteTranscriptionButton by BooleanPref(true, stealthValue = false)
var chatRegexPresets by StringPref("", stealthValue = "")
var tapEditedHistory by BooleanPref(true, stealthValue = false)
var chatRegexSearch by BooleanPref(true, stealthValue = false)
var widePostsInFeed by BooleanPref(true)
var widePostsInChannels by BooleanPref(false, stealthValue = false)
var telegramAiEditor by BooleanPref(true)
var telegramAiSummaries by BooleanPref(true)
var telegramAiInstantViewSummaries by BooleanPref(true)
var quickAdminShortcuts by BooleanPref(true, stealthValue = false)
var quickTransitionForChannels by BooleanPref(true)
var quickTransitionForTopics by BooleanPref(true)
var disableGreetingSticker by BooleanPref(false, stealthValue = false)
var confirmSendStickers by BooleanPref(false, stealthValue = false)
var confirmSendGifs by BooleanPref(false, stealthValue = false)
var alwaysForwardWithoutAuthor by BooleanPref(false, stealthValue = false)
var autoRunWidgets by BooleanPref(false, stealthValue = false)
var hideKeyboardOnScroll by BooleanPref(true, stealthValue = false)
var addCommaAfterMention by BooleanPref(true)
var inlineResults by BooleanPref(true, stealthValue = false)
var inlineMathResult by BooleanPref(true, stealthValue = false)
var inlineCurrencyRates by BooleanPref(true, stealthValue = false)
var inlineUnitConversion by BooleanPref(true, stealthValue = false)
var inlineTimeZones by BooleanPref(false, stealthValue = false)
var inlineTargetCurrency by StringPref("")
var inlineAngleUnit by EnumPref(AngleUnit.DEGREES)
var inlineMeasureSystem by EnumPref(MeasureSystem.AUTO)
var inlineDigitGrouping by BooleanPref(true)
var disableMarkdown by BooleanPref(false, stealthValue = false)
var hideSendAsPeer by BooleanPref(false, stealthValue = false)
var removeMessageTail by BooleanPref(true, stealthValue = false)
var replaceEditedWithIcon by BooleanPref(true, stealthValue = false)
var showOnlineStatus by BooleanPref(false, stealthValue = false)
var showForwardsCount by BooleanPref(false, stealthValue = false)
var hideShareButton by BooleanPref(true, stealthValue = false)
var showResultsBeforeVoting by BooleanPref(false, stealthValue = false)
var showCopyPhotoButton by BooleanPref(true, stealthValue = false)
var showSaveMessageButton by BooleanPref(false, stealthValue = false)
var showRepeatMessageButton by BooleanPref(false, stealthValue = false)
var showClearButton by BooleanPref(true, stealthValue = true)
var showHistoryButton by BooleanPref(false, stealthValue = false)
var showReportButton by BooleanPref(true, stealthValue = false)
var showGenerateButton by BooleanPref(true, stealthValue = false)
var showDetailsButton by BooleanPref(false, stealthValue = false)
var groupMessageMenu by BooleanPref(true, stealthValue = false)
/** Names of [com.exteragram.messenger.utils.chats.MessageMenuItem] in the chosen order; empty means the default one. */
var messageMenuOrder by StringPref("", stealthValue = "")
var recognitionLanguage by StringPref("none")
var postprocessingWithAi by BooleanPref(false, stealthValue = false)

var cameraType by EnumPref(if (SharedConfig.getDevicePerformanceClass() == SharedConfig.PERFORMANCE_CLASS_HIGH) CameraType.CAMERA_X else CameraType.CAMERA_1)
var extendedFramesPerSecond by BooleanPref(false)
var cameraStabilization by BooleanPref(false)
var cameraMirrorMode by BooleanPref(true)
var videoMessagesCamera by EnumPref(
    VideoMessagesCamera.FRONT
)
var rememberLastUsedCamera by BooleanPref(false)
var startWithWideAngleCamera by BooleanPref(false)
var zoomSlider by BooleanPref(true, stealthValue = false)
var staticZoom by BooleanPref(false, stealthValue = false)
var alwaysSendInHD by BooleanPref(true, stealthValue = false)
var hideCameraTile by BooleanPref(false, stealthValue = false)

var doubleTapSeekDuration by IntegerPref(1)
var preferOriginalQuality by BooleanPref(false)
var swipeToPip by BooleanPref(false)
var unmuteWithVolumeButtons by BooleanPref(false)
var pauseOnMinimizeVideo by BooleanPref(true)
var pauseOnMinimizeVoice by BooleanPref(false)
var pauseOnMinimizeRound by BooleanPref(false)

var messageExportWatermark by BooleanPref(true, stealthValue = false)
var messageExportSource by BooleanPref(true)
var messageExportAuthors by BooleanPref(false)
var messageExportTime by BooleanPref(true)

// Other
/** Bits of [com.exteragram.messenger.utils.QuickActions.Action] shown in the menu of the app icon. */
var quickActions by IntegerPref(0b111)

/** Opt-in: badges and "now playing" fetched from the exteraGram server reveal which profiles you open. */
var exteraServerRequests by BooleanPref(false)
var enableAdBlock by BooleanPref(true)

// Data export
var exportTypes by IntegerPref(ExportSettings.DefaultTypes)
var exportFullChats by IntegerPref(ExportSettings.DefaultFullChats)
var exportMediaTypes by IntegerPref(ExportSettings.MediaSettings.Photo)
var exportSizeLimit by LongPref(8L * 1024 * 1024)
var exportFormat by EnumPref(ExportSettings.Format.Html)
var exportFolder by StringPref("")

// Updates
var updateScheduleTimestamp by LongPref(0L)
var sdkUpdateScheduleTimestamp by LongPref(0L)

// Misc
var targetLang by StringPref(TranslatorUtils.TARGET_LANG_FOLLOW_APP)
var flashWarmth by FloatPref(0.5f)
var flashIntensity by FloatPref(1f)

val yandexSearchEngine = SearchEngine(
    "Yandex",
    "https://mini.ya.ru/",
    "https://ya.ru/search/?text=",
    "https://suggestqueries.google.com/complete/search?client=chrome&q=", // Yandex suggestions are paid, so Google
    "https://yandex.ru/legal/confidential"
)

var pluginsEngine = false
var pluginsDevMode by BooleanPref(false)
var pluginsSafeMode by BooleanPref(false)
var pluginsCompactView by BooleanPref(false)
var pluginsPySdkAutoUpdate by BooleanPref(false)
var pluginsPySdkBetaVersions by BooleanPref(false)
var pluginsDisableArtOpts by BooleanPref(false)
var pluginsUnknownSources by BooleanPref(false)
var pluginsStaticAnalysis by BooleanPref(true)
var pinnedPlugins by StringSetPref(emptySet())
var useSystemIconShape by BooleanPref(true)

// Activity logs, read dates, profile & avatar history (8B)
var trackOnlineStatus by BooleanPref(false)
var trackSelfActivity by BooleanPref(false)
var notifyOnUserOnline by BooleanPref(false)
var notifyAllContactsOnline by BooleanPref(false)
var trackReadDate by BooleanPref(false)
var profileHistoryEnabled by BooleanPref(false)
var avatarHistoryEnabled by BooleanPref(false)
// Days to keep activity, read-time and profile-change logs; 0 keeps them forever, undecided asks on the Logs screen.
var logRetentionDays by IntegerPref(LogRetentionPolicy.UNDECIDED)
var showRealName by BooleanPref(false, stealthValue = false)

// Vault, Anti-Delete & Edit History (8A)
var vaultPreset by IntegerPref(0)
var saveAntiDeleteText by BooleanPref(false)
var highlightDeletedMessages by BooleanPref(true, stealthValue = false)
var deletedMarkIcon by IntegerPref(0)
var deletedMarkColor by IntegerPref(0)
var deletedMarkAlpha by IntegerPref(255)
var saveEditHistory by BooleanPref(false)
var showEditHistoryButton by BooleanPref(true, stealthValue = false)
var vaultSaveForBots by BooleanPref(false)
var vaultScopeDms by BooleanPref(true)
var vaultScopeGroups by BooleanPref(true)
var vaultScopeChannels by BooleanPref(false)
var vaultScopeArchived by BooleanPref(false)
var vaultArchiveChannelComments by BooleanPref(false)
var vaultSavePhotos by BooleanPref(true)
var vaultSaveVideos by BooleanPref(true)
var vaultSaveVoiceRounds by BooleanPref(true)
var vaultSaveFiles by BooleanPref(false)
var vaultAutoDownload by BooleanPref(false)
var vaultAutoDownloadOnlyWifi by BooleanPref(false)
var vaultAutoDownloadMaxSizeMb by IntegerPref(50)
var vaultBackgroundArchiverEnabled by BooleanPref(false)
var vaultBackgroundArchiverMode by IntegerPref(0)
var vaultBackgroundArchiverActivationTime by LongPref(0L)
var vaultTtlDays by IntegerPref(0)
var vaultMaxSizeGb by IntegerPref(VaultPolicy.LIMIT_UNDECIDED)
var exportLocalVaultHistory by BooleanPref(false)

// Content protection bypass & screen capture privacy (PRIV18 / STR09)
var bypassContentProtection by BooleanPref(false, stealthValue = false)
var antiScreenshotNotify by BooleanPref(false)
var blockScreenshots by BooleanPref(false)

// Telegraher Packet 1: Hardcore privacy, TTL media & Anti-Ads
var shufflePinButtons by BooleanPref(false, stealthValue = false)
var fastPinRetry by BooleanPref(false)
var kaboomOnFailedPin by BooleanPref(false)
var disablePasscodeBiometrics by BooleanPref(false)
var extendedPinLength by BooleanPref(false)
var keepSecretMedia by BooleanPref(false)
var allowSecretScreenshots by BooleanPref(false, stealthValue = false)
var removeAds by BooleanPref(false)

// Telegraher Packet 2: Anti-ban, Anti-detect & Spoofing
var bypassRestrictions by BooleanPref(false)
var stayInBannedChats by BooleanPref(false)
var allowSamePhoneLogin by BooleanPref(false)
var bypassEmuDetector by BooleanPref(false)
var noSimLogin by BooleanPref(false)
var deviceSpoofingEnabled by BooleanPref(false)
var spoofDeviceBrand by StringPref("")
var spoofDeviceModel by StringPref("")
var spoofSystemVersion by StringPref("")
var spoofVendorPackage by BooleanPref(false)

// Telegraher Packet 3: Customization & QoL
var voipDisableBeeps by BooleanPref(false, stealthValue = false)
var disableEmojiStatus by BooleanPref(false, stealthValue = false)
var disablePremiumEmojis by BooleanPref(false, stealthValue = false)
var disableSpoilers by BooleanPref(false, stealthValue = false)
var realForwardedTime by BooleanPref(false, stealthValue = false)
var hideStickersInChat by BooleanPref(false, stealthValue = false)
var showStickerPackOwner by BooleanPref(false, stealthValue = false)
var cameraRoundDisableBlur by BooleanPref(false, stealthValue = false)
var mediaGlow by IntegerPref(0, stealthValue = 0)
var cameraPerformanceMode by BooleanPref(false, stealthValue = false)
var sendVideoAsDocument by BooleanPref(false, stealthValue = false)
var autoplayVoice by BooleanPref(true, stealthValue = true)
var autoplayRound by BooleanPref(true, stealthValue = true)
var autoplayMusic by BooleanPref(true, stealthValue = true)
var showUnsupportedDetails by BooleanPref(false, stealthValue = false)
var pinDownloads by BooleanPref(false, stealthValue = false)
var hideChatSubtitle by BooleanPref(false, stealthValue = false)
var clearDraftAction by BooleanPref(false, stealthValue = false)
var rememberLastFolder by BooleanPref(false, stealthValue = false)
var showWeekdayInDate by BooleanPref(false, stealthValue = false)
var hideSimilarChannels by BooleanPref(false, stealthValue = false)
var showJoinDate by BooleanPref(false, stealthValue = false)
var bigReactions by BooleanPref(false, stealthValue = false)
var selectionNoLimit by BooleanPref(false, stealthValue = false)
var slowmodeQueue by BooleanPref(false, stealthValue = false)
var mentionAll by BooleanPref(false, stealthValue = false)
var deleteMyMessages by BooleanPref(false, stealthValue = false)
var autoCheckDeleteForAll by BooleanPref(false, stealthValue = false)
var alwaysShowCopyCode by BooleanPref(false, stealthValue = false)
var photoMaxResolution by IntegerPref(0)

fun init() {
    loadConfig()
    startServices()
}

// todo: remove after 2-3 updates
private fun migrateProxyConditions() {
    if (!preferences.contains("doNotUseProxyWithVpn")) return
    if (preferences.getBoolean("doNotUseProxyWithVpn", false)) {
        setProxyDisabledOn(ProxyDisableCondition.VPN, true)
    }
    editor.remove("doNotUseProxyWithVpn").apply()
}

private fun migrateTelegramAiInstantViewSummaries() {
    if (preferences.contains("telegramAiInstantViewSummaries")) return
    telegramAiInstantViewSummaries = telegramAiSummaries
}

private fun migrateInlineCurrencyRates() {
    if (preferences.contains("inlineCurrencyRates")) return
    inlineCurrencyRates = inlineMathResult
}

private fun migrateInlineResults() {
    if (preferences.contains("inlineResults")) return
    inlineResults = inlineMathResult || inlineCurrencyRates
    if (!inlineResults) {
        inlineMathResult = true
        inlineCurrencyRates = true
    }
}

private fun migrateTransitionAnimation() {
    if (!preferences.contains("springAnimations") && !preferences.contains("aospTransitions")) return
    transitionAnimation = when {
        preferences.getBoolean("aospTransitions", false) -> TransitionAnimation.AOSP
        preferences.getBoolean("springAnimations", true) -> TransitionAnimation.SPRING
        else -> TransitionAnimation.DEFAULT
    }
    editor.remove("springAnimations").remove("aospTransitions").apply()
}

private fun migrateStickerTimeMode() {
    if (!preferences.contains("hideStickerTime")) return
    if (preferences.getBoolean("hideStickerTime", false))
        stickerTimeMode = StickerTimeMode.HIDDEN
    editor.remove("hideStickerTime").apply()
}

private fun migrateTabCounterMode() {
    if (!preferences.contains("tabCounter")) return
    if (!preferences.getBoolean("tabCounter", true))
        tabCounterMode = TabCounterMode.HIDDEN
    editor.remove("tabCounter").apply()
}

fun loadConfig() {
    synchronized(sync) {
        if (configLoaded) return

        setMode(preferences.getInt("bottomNavigationBarMode", SHOW))

        loadIconPacksLayout()

        doNotMarkAsNew = preferences.getString("doNotMarkAsNew", null)
            ?.let { GSON.fromJson(it, object : TypeToken<ArrayList<String>>() {}.type) }
            ?: ArrayList()

        newFeaturesShowedAt = preferences.getString("newFeaturesShowedAt", null)
            ?.let { GSON.fromJson(it, object : TypeToken<HashMap<String, Long>>() {}.type) }
            ?: HashMap()

        loadMainMenuLayout()

        if (!PluginsController.isPluginEngineSupported()) {
            pluginsEngine = false
            if (preferences.getBoolean("pluginsEngine", false))
                editor.putBoolean("pluginsEngine", false).apply()
        } else {
            pluginsEngine = preferences.getBoolean("pluginsEngine", false)
        }

        migrateProxyConditions()
        migrateTelegramAiInstantViewSummaries()
        migrateStickerTimeMode()
        migrateTransitionAnimation()
        migrateTabCounterMode()
        migrateInlineCurrencyRates()
        migrateInlineResults()

        TranslatorUtils.ensureTargetLanguageCompatibleWithProvider()

        if (BuildConfig.STEALTH_BUILD && preferences.getInt("stealthDefaultsVersion", 0) < STEALTH_DEFAULTS_VERSION) {
            applyStealthStockDefaults()
            editor.putInt("stealthDefaultsVersion", STEALTH_DEFAULTS_VERSION)
                .putBoolean("stealthDefaultsApplied", true)
                .apply()
        }

        configLoaded = true
    }
}

private const val STEALTH_DEFAULTS_VERSION = 5

private fun applyStealthStockDefaults() {
    titleText = 0
    showIdAndDc = 0
    tabIcons = TITLES_ONLY
    tabCounterMode = TabCounterMode.ALL
    squareFab = false
    sectionRadius = 12f
    dividerStyle = DividerStyle.LINE
    sectionsSeparatedHeaders = false
    newLoadingStyle = false
    newSliderStyle = false
    newSwitchStyle = false
    newChatHeaderStyle = false
    newNavigationBarStyle = false
    newFabStyle = false
    newProfileActionsStyle = false
    newPlayerStyle = false
    senderMiniAvatars = false
    stickerShape = 0
    disableUnarchiveSwipe = false
    filterZalgo = false
    useSystemFonts = false
    gooeyAvatarAnimation = false
    customThemes = false
    glassMessageMenu = false
    glassOutlineStyle = GlassOutlineStyle.HIDDEN
    headerBlurStyle = HeaderBlurStyle.DEFAULT
    showFeedTab = false
    navigationDrawer = false
    immersiveDrawerAnimation = false
    hideShareButton = false
    groupMessageMenu = false
    replaceEditedWithIcon = false
    removeMessageTail = false
    inlineResults = false
    alwaysSendInHD = false
    showCopyPhotoButton = false
    showReportButton = false
    showGenerateButton = false
    showDetailsButton = false
    showCopyMarkdownButton = true
    showPrettyJsonButton = true
    showQuickBanButton = true
    showQuoteTranscriptionButton = true
    fixSocialLinks = false
    silentSendByDefault = false
    exteraServerRequests = false
    chatPageUpButton = false
    selectionAnimationSpeed = 1
    quickAdminShortcuts = false
    hideKeyboardOnScroll = false
    playerRhythmBackground = false
    bottomButton = 0
    doubleTapAction = 1
    doubleTapActionOutOwner = 1
    swipeActions = DoubleTapUtils.ACTION_REPLY.toString()

    saveAntiDeleteText = false
    highlightDeletedMessages = false
    saveEditHistory = false
    showEditHistoryButton = false
    vaultAutoDownload = false
    vaultBackgroundArchiverEnabled = false
    trackOnlineStatus = false
    trackSelfActivity = false
    notifyOnUserOnline = false
    notifyAllContactsOnline = false
    trackReadDate = false
    profileHistoryEnabled = false
    avatarHistoryEnabled = false
    showRealName = false

    bypassContentProtection = false
    antiScreenshotNotify = false
    blockScreenshots = false

    shufflePinButtons = false
    fastPinRetry = false
    kaboomOnFailedPin = false
    disablePasscodeBiometrics = false
    extendedPinLength = false
    keepSecretMedia = false
    allowSecretScreenshots = false
    removeAds = false

    bypassRestrictions = false
    stayInBannedChats = false
    allowSamePhoneLogin = false
    bypassEmuDetector = false
    noSimLogin = false
    deviceSpoofingEnabled = false
    spoofDeviceBrand = ""
    spoofDeviceModel = ""
    spoofSystemVersion = ""
    spoofVendorPackage = false

    voipDisableBeeps = false
    disableEmojiStatus = false
    disablePremiumEmojis = false
    disableSpoilers = false
    realForwardedTime = false
    hideStickersInChat = false
    showStickerPackOwner = false
    cameraRoundDisableBlur = false
    cameraPerformanceMode = false
    sendVideoAsDocument = false
    autoplayVoice = true
    autoplayRound = true
    autoplayMusic = true
    showUnsupportedDetails = false
    pinDownloads = false
    hideChatSubtitle = false
    clearDraftAction = false
    rememberLastFolder = false
    showWeekdayInDate = false
    hideSimilarChannels = false
    showJoinDate = false
    bigReactions = false
    selectionNoLimit = false
    slowmodeQueue = false
    mentionAll = false
    deleteMyMessages = false
    autoCheckDeleteForAll = false
    alwaysShowCopyCode = false
    hideOtherPhoneNumbers = false
    hideUsername = false
    cameraRoundSquare = false
    unlockStorySaving = false
    swipeHideKeyboard = false
    hapticsEnabled = false
    folderSwipe = false
    customLoaderRing = false
    glassBubbles = false
    chatBoxStyle = 0
    glassBubblesTransparency = 30
    glassBubblesBorder = false
    loaderRingThickness = 4
    loaderRingWave = false
    extendedRecentStickers = false
    cameraRoundSensor16to9 = false
    folderSwipeShrink = 8
    folderSwipeSpring = 0
    hapticStrength = 100
    hapticEffects = ""
    hideOtherUsernames = false
    clearChatCache = false
    photoMaxResolution = 0

    var menuChanged = mainMenuLayout.remove(MainMenuItem.FEED.id)
    menuChanged = menuChanged or mainMenuLayout.remove(MainMenuItem.PLUGINS.id)
    if (menuChanged) {
        saveMainMenuLayout()
    }
}

fun reloadConfig() {
    synchronized(sync) {
        configLoaded = false
        allDelegates.forEach { it.invalidate() }
        loadConfig()
    }
}

@JvmOverloads
fun getAvatarCorners(size: Float, px: Boolean = false, forum: Boolean = false): Int =
    getAvatarCorners(size, px, if (forum) AvatarCornerType.FORUM else AvatarCornerType.DEFAULT)

@JvmOverloads
fun getAvatarCorners(size: Float, px: Boolean, type: AvatarCornerType, allowSingleRadius: Boolean = true): Int {
    if (avatarCorners == 0f) return 0
    var radius = avatarCorners * size / 56.0f
    if (!px) radius = dp(radius).toFloat()
    if (!singleCornerRadius || !allowSingleRadius) {
        radius = when (type) {
            AvatarCornerType.DEFAULT -> radius
            AvatarCornerType.FORUM -> ((radius.toInt() * 42) shr 6).toFloat()
            AvatarCornerType.COMMUNITY -> radius * 40.0f / 72.0f
        }
    }
    return ceil(radius.toDouble()).toInt().coerceAtLeast(0)
}

fun getAvatarSquareness(): Float = (1.0f - avatarCorners / 28.0f).coerceIn(0.0f, 1.0f)

fun getOnlineDotOuterRadius(): Int = dp(7.0f + 2.0f * getAvatarSquareness())

fun getOnlineDotInnerRadius(): Int = dp(5.0f + getAvatarSquareness())

fun getOnlineDotOffset(baseOffset: Float, outerRadius: Float): Float {
    val target = (outerRadius / sqrt(2.0)).toFloat()
    return baseOffset + (target - baseOffset) * getAvatarSquareness()
}

fun getSectionRadiusDp(): Int = sanitizeSectionRadius(sectionRadius).roundToInt()

private fun sanitizeSectionRadius(value: Float): Float
    = if (value.isFinite()) value.coerceIn(0f, SECTION_RADIUS_MAX_DP.toFloat()) else DEFAULT_SECTION_RADIUS_DP.toFloat()

private fun systemConfigPrefs(): SharedPreferences =
    ApplicationLoader.applicationContext.getSharedPreferences("systemConfig", Activity.MODE_PRIVATE)

fun toggleLogging() {
    BuildVars.LOGS_ENABLED = !BuildVars.LOGS_ENABLED
    systemConfigPrefs().edit { putBoolean("logsEnabled", BuildVars.LOGS_ENABLED) }
    if (!BuildVars.LOGS_ENABLED) FileLog.cleanupLogs()
}

fun getLogging(): Boolean = systemConfigPrefs().getBoolean("logsEnabled", false)

fun setLogging(enabled: Boolean) {
    BuildVars.LOGS_ENABLED = enabled
    systemConfigPrefs().edit { putBoolean("logsEnabled", enabled) }
    if (!enabled) FileLog.cleanupLogs()
}

fun getCurrentLangName(): String = TranslatorUtils.getTargetLanguageTitle()

fun getDoubleTapSeekDurationMillis(): Int = when (doubleTapSeekDuration) {
    0, 1, 2 -> (doubleTapSeekDuration + 1) * 5000
    else -> 30000
}
