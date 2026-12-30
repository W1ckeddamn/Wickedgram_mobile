/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.preferences.chats

import android.animation.ValueAnimator
import android.content.Context
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.view.View
import androidx.core.content.ContextCompat
import com.exteragram.messenger.*
import com.exteragram.messenger.ai.AiController
import com.exteragram.messenger.ai.ui.activities.AiPreferencesActivity
import com.exteragram.messenger.camera.CameraXSession
import org.telegram.ui.Components.BulletinFactory
import com.exteragram.messenger.preferences.BasePreferencesActivity
import com.exteragram.messenger.preferences.SwitchGroup
import com.exteragram.messenger.preferences.chats.components.DoubleTapCell
import com.exteragram.messenger.preferences.chats.components.MessagesPreviewCell
import com.exteragram.messenger.preferences.chats.components.SliderPreviewCell
import com.exteragram.messenger.preferences.chats.components.StickerShapeCell
import com.exteragram.messenger.preferences.components.preview.ChatBoxStyleCell
import com.exteragram.messenger.preferences.components.preview.ChatLookPreviewCell
import com.exteragram.messenger.preferences.components.preview.HapticsTryCell
import com.exteragram.messenger.speech.VoiceRecognitionController
import com.exteragram.messenger.speech.ui.RecognitionModelDialogs
import com.exteragram.messenger.translator.TranslatorUtils
import com.exteragram.messenger.utils.chats.DeleteMyMessages
import com.exteragram.messenger.utils.chats.DoubleTapUtils
import com.exteragram.messenger.utils.chats.MessageMenuItem
import com.exteragram.messenger.utils.chats.SwipeAction
import com.exteragram.messenger.utils.ui.PopupUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBarMenuItem
import org.telegram.ui.ActionBar.INavigationLayout.REBUILD_FLAG_REBUILD_LAST
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.TextCell
import org.telegram.ui.Components.ColoredImageSpan
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.Stories.recorder.DualCameraView
import org.telegram.ui.ThemeActivity
import java.util.ArrayList
import androidx.core.content.edit
import com.exteragram.messenger.utils.addIf

/** Hub of the chat settings; [section] picks one of its pages. Pages are separate classes, so search and links can open them. */
open class ChatsPreferencesActivity(private val section: Int = SECTION_HUB) : BasePreferencesActivity() {

    companion object {
        const val SECTION_HUB = 0
        const val SECTION_LOOK = 1
        const val SECTION_MESSAGES = 2
        const val SECTION_STICKERS = 3
        const val SECTION_GESTURES = 4
        const val SECTION_CAMERA = 5
        const val SECTION_MEDIA = 6
        const val SECTION_VOICE = 7
        const val SECTION_PROTECTION = 8
        private const val SWIPE_ACTIONS_SHOWN = 5
        private val glassTransparencyRange = intArrayOf(10, 90)
        private val ringThicknessRange = intArrayOf(2, 8)
        private const val HAPTIC_SAMPLE_EFFECT = 4
        private val hapticStrengths = intArrayOf(25, 50, 75, 100, 150)
        private val languageCodes = listOf("none", "en", "es", "zh", "hi", "fa", "fr", "ru", "pt", "de", "ja", "ko", "it", "uk", "gu", "pl", "nl", "tr", "vi", "cs", "uz", "eo", "kk", "tg", "ca")
    }

    enum class ChatsItem {
        STICKER_SIZE,
        STICKER_TIME,
        REPLY_ELEMENTS,
        REPLY_COLORS,
        REPLY_EMOJI,
        REPLY_BACKGROUND,
        STICKER_SHAPE,
        AI,
        FILTERS_AND_AUTOMATION,
        LOGS_AND_HISTORY,
        VAULT_AND_ANTI_DELETE,
        CHAT_SETTINGS,
        UNLIMITED_RECENT_STICKERS,
        EXTENDED_RECENT_STICKERS,
        CONFIRM_SEND_STICKERS,
        CONFIRM_SEND_GIFS,
        HIDE_REACTIONS,
        DOUBLE_TAP,
        DOUBLE_TAP_ACTION,
        DOUBLE_TAP_ACTION_OUT_OWNER,
        SWIPE_ACTIONS,
        BOTTOM_BUTTON,
        CHAT_PAGE_UP_BUTTON,
        EDIT_TAP,
        REGEX_SEARCH,
        WIDE_POSTS,
        WIDE_POSTS_FEED,
        WIDE_POSTS_CHANNELS,
        AI_FEATURES,
        AI_FEATURES_EDITOR,
        AI_FEATURES_SUMMARIES,
        AI_FEATURES_INSTANT_VIEW_SUMMARIES,
        ADMIN_SHORTCUTS,
        QUICK_TRANSITIONS,
        QUICK_TRANSITION_FOR_CHANNELS,
        QUICK_TRANSITION_FOR_TOPICS,
        DISABLE_GREETING_STICKER,
        AUTO_RUN_WIDGETS,
        HIDE_KEYBOARD_ON_SCROLL,
        ADD_COMMA_AFTER_MENTION,
        ALWAYS_FORWARD_WITHOUT_AUTHOR,
        SILENT_SEND_BY_DEFAULT,
        INLINE_MATH_RESULT,
        HIDE_SEND_AS_PEER,
        MESSAGES_PREVIEW,
        REMOVE_MESSAGE_TAIL,
        REPLACE_EDITED_WITH_ICON,
        SHOW_ONLINE_STATUS,
        HIDE_SHARE_BUTTON,
        SHOW_RESULTS_BEFORE_VOTING,
        MESSAGE_MENU,
        COPY_PHOTO,
        SAVE,
        REPEAT,
        CLEAR,
        HISTORY,
        REPORT,
        GENERATE,
        DETAILS,
        COPY_MARKDOWN,
        PRETTY_JSON,
        GROUP_MESSAGE_MENU,
        MESSAGE_MENU_ORDER,
        GROUPS,
        CHANNELS,
        PRIVATE_CHATS,
        SPEECH_RECOGNITION_LANGUAGE,
        POST_PROCESSING_WITH_AI,
        DELETE_RECOGNITION_MODEL,
        CAMERA_TYPE,
        CAMERA_SETTINGS,
        DUAL_CAMERA,
        EXTENDED_FRAMES_PER_SECOND,
        CAMERA_STABILIZATION,
        CAMERA_MIRROR_MODE,
        VIDEO_MESSAGES_CAMERA,
        REMEMBER_LAST_USED_CAMERA,
        START_WITH_WIDE_ANGLE_CAMERA,
        ZOOM_SLIDER,
        STATIC_ZOOM,
        ALWAYS_SEND_IN_HD,
        HIDE_CAMERA_TILE,
        DOUBLE_TAP_SEEK_DURATION,
        PREFER_ORIGINAL_QUALITY,
        SWIPE_TO_PIP,
        UNMUTE_WITH_VOLUME_BUTTONS,
        PAUSE_ON_MINIMIZE,
        PAUSE_ON_MINIMIZE_VIDEO,
        PAUSE_ON_MINIMIZE_VOICE,
        PAUSE_ON_MINIMIZE_ROUND,
        SHOW_FORWARDS_COUNT,
        BYPASS_CONTENT_PROTECTION,
        ANTI_SCREENSHOT_NOTIFY,
        BLOCK_SCREENSHOTS,
        KEEP_SECRET_MEDIA,
        ALLOW_SECRET_SCREENSHOTS,
        REMOVE_ADS,
        BYPASS_RESTRICTIONS,
        STAY_IN_BANNED_CHATS,
        DISABLE_EMOJI_STATUS,
        DISABLE_PREMIUM_EMOJIS,
        DISABLE_SPOILERS,
        REAL_FORWARDED_TIME,
        HIDE_STICKERS_IN_CHAT,
        PHOTO_MAX_RESOLUTION,
        VOIP_DISABLE_BEEPS,
        STICKER_PACK_OWNER,
        SHOW_UNSUPPORTED_DETAILS,
        CAMERA_PERFORMANCE_MODE,
        CAMERA_ROUND_DISABLE_BLUR,
        MEDIA_GLOW,
        SEND_VIDEO_AS_DOCUMENT,
        AUTOPLAY_NEXT,
        AUTOPLAY_VOICE,
        AUTOPLAY_ROUND,
        AUTOPLAY_MUSIC,
        HIDE_CHAT_SUBTITLE,
        CLEAR_DRAFT_ACTION,
        WEEKDAY_IN_DATE,
        HIDE_SIMILAR_CHANNELS,
        SHOW_JOIN_DATE,
        BIG_REACTIONS,
        SELECTION_NO_LIMIT,
        SLOWMODE_QUEUE,
        MENTION_ALL,
        DELETE_MY_MESSAGES,
        AUTO_CHECK_DELETE_FOR_ALL,
        ALWAYS_SHOW_COPY_CODE,
        CAMERA_DIAGNOSTICS,
        CAMERA_AUTO_TUNE,
        CLEAR_CHAT_CACHE,
        CAMERA_ROUND_SQUARE,
        UNLOCK_STORY_SAVING,
        SWIPE_HIDE_KEYBOARD,
        CHAT_BOX_STYLE,
        HAPTICS_ENABLED,
        HAPTIC_STRENGTH,
        HAPTIC_ACTIONS,
        HAPTICS_TRY,
        CAMERA_ROUND_SENSOR_16_9,
        CHAT_LOOK_PREVIEW,
        GLASS_BUBBLES,
        GLASS_BUBBLES_TRANSPARENCY,
        GLASS_BUBBLES_BORDER,
        LOADER_RING,
        LOADER_RING_THICKNESS,
        LOADER_RING_WAVE,
        OPEN_LOOK,
        OPEN_MESSAGES,
        OPEN_STICKERS,
        OPEN_GESTURES,
        OPEN_CAMERA,
        OPEN_MEDIA,
        OPEN_VOICE,
        QUICK_BAN,
        QUOTE_TRANSCRIPTION,
        DELETE_MINE_IN_CHATS;

        val id: Int = ordinal + 1
    }

    private lateinit var stickerTimeModes: Array<CharSequence>
    private lateinit var doubleTapActions: Array<CharSequence>
    private lateinit var doubleTapOutActions: Array<CharSequence>
    private lateinit var bottomButtonOptions: Array<CharSequence>
    private lateinit var videoMessagesCameraOptions: Array<CharSequence>
    private lateinit var doubleTapSeekDurationOptions: Array<CharSequence>
    private lateinit var cameraTypeOptions: Array<CharSequence>
    private lateinit var recognitionLanguageOptions: Array<CharSequence>
    private lateinit var photoMaxResolutionOptions: Array<CharSequence>
    private lateinit var glowOptions: Array<CharSequence>

    private var resetItem: ActionBarMenuItem? = null
    private var stickerSizeCell: SliderPreviewCell? = null
    private var doubleTapCell: DoubleTapCell? = null
    private var stickerShapeCell: StickerShapeCell? = null
    private var messagesPreviewCell: MessagesPreviewCell? = null
    private var chatLookPreviewCell: ChatLookPreviewCell? = null
    private var chatBoxStyleCell: ChatBoxStyleCell? = null
    private var hapticsTryCell: HapticsTryCell? = null

    private val replyElements =
        SwitchGroup(this, ChatsItem.REPLY_ELEMENTS, R.string.RepliesTitle, linkAlias = "replyElements").apply {
            onChanged(this@ChatsPreferencesActivity::updateReplySettings)
            add(ChatsItem.REPLY_COLORS, R.string.BackgroundColors, ::replyColors)
            add(ChatsItem.REPLY_EMOJI, R.string.Emoji, ::replyEmoji)
            add(ChatsItem.REPLY_BACKGROUND, R.string.ReplyBackground, ::replyBackground)
        }

    private val hideReactions =
        SwitchGroup(this, ChatsItem.HIDE_REACTIONS, R.string.HideReactions, linkAlias = "hideReactions").apply {
            onChanged(this@ChatsPreferencesActivity::updateReplySettings)
            add(ChatsItem.CHANNELS, R.string.ChannelsTab, ::hideReactionsInChannels)
            add(ChatsItem.GROUPS, R.string.SaveToGalleryGroups, ::hideReactionsInGroups)
            add(ChatsItem.PRIVATE_CHATS, R.string.PrivateChats, ::hideReactionsInPrivateChats)
        }

    private val widePosts =
        SwitchGroup(this, ChatsItem.WIDE_POSTS, R.string.WidePosts, linkAlias = "widePosts").apply {
            onChanged { parentLayout.rebuildFragments(if (AndroidUtilities.isTablet()) REBUILD_FLAG_REBUILD_LAST else 0) }
            add(ChatsItem.WIDE_POSTS_FEED, R.string.Feed, ::widePostsInFeed)
            add(ChatsItem.WIDE_POSTS_CHANNELS, R.string.ChannelsTab, ::widePostsInChannels)
        }

    private val aiFeatures =
        SwitchGroup(this, ChatsItem.AI_FEATURES, R.string.AIFeatures, linkAlias = "aiFeatures").apply {
            onChanged { parentLayout.rebuildFragments(0) }
            add(ChatsItem.AI_FEATURES_EDITOR, R.string.AIFeaturesEditor, ::telegramAiEditor)
            add(ChatsItem.AI_FEATURES_SUMMARIES, R.string.AIFeaturesSummaries, ::telegramAiSummaries)
            add(ChatsItem.AI_FEATURES_INSTANT_VIEW_SUMMARIES, R.string.AIFeaturesInstantViewSummaries, ::telegramAiInstantViewSummaries)
        }

    private val quickTransitions =
        SwitchGroup(this, ChatsItem.QUICK_TRANSITIONS, R.string.QuickTransitions, linkAlias = "quickTransitions").apply {
            add(ChatsItem.QUICK_TRANSITION_FOR_CHANNELS, R.string.FilterChannels, ::quickTransitionForChannels)
            add(ChatsItem.QUICK_TRANSITION_FOR_TOPICS, R.string.Topics, ::quickTransitionForTopics)
        }

    private val messageMenu =
        SwitchGroup(this, ChatsItem.MESSAGE_MENU, R.string.MessageMenu, linkAlias = "messageMenu").apply {
            onChanged { parentLayout.rebuildFragments(0) }
            add(ChatsItem.COPY_PHOTO, R.string.CopyPhoto, ::showCopyPhotoButton)
            add(ChatsItem.SAVE, R.string.Save, ::showSaveMessageButton)
            add(ChatsItem.REPEAT, R.string.Repeat, ::showRepeatMessageButton)
            add(ChatsItem.CLEAR, R.string.Clear, ::showClearButton)
            add(ChatsItem.HISTORY, R.string.MessageHistory, ::showHistoryButton)
            add(ChatsItem.REPORT, R.string.ReportChat, ::showReportButton)
            addIf({ AiController.canUseAI() }, ChatsItem.GENERATE, R.string.Generate, ::showGenerateButton)
            add(ChatsItem.DETAILS, R.string.Details, ::showDetailsButton)
            add(ChatsItem.COPY_MARKDOWN, R.string.WgCopyAsMarkdown, ::showCopyMarkdownButton)
            add(ChatsItem.PRETTY_JSON, R.string.WgPrettyJson, ::showPrettyJsonButton)
            add(ChatsItem.QUOTE_TRANSCRIPTION, R.string.WgQuoteTranscription, ::showQuoteTranscriptionButton)
            add(ChatsItem.QUICK_BAN, R.string.WgQuickBan, ::showQuickBanButton)
        }

    private val cameraSettings =
        SwitchGroup(this, ChatsItem.CAMERA_SETTINGS, R.string.ExtendedSettings, linkAlias = "cameraSettings").apply {
            addIf(
                { isSeamlessSwitchingAvailable() }, ChatsItem.DUAL_CAMERA, R.string.SeamlessSwitching,
                { DualCameraView.roundDualAvailableStatic(context) },
                { checked -> MessagesController.getGlobalMainSettings().edit {
                    putBoolean("rounddual_available", checked)
                } }
            )
            add(ChatsItem.EXTENDED_FRAMES_PER_SECOND, R.string.ExtendedFramesPerSecond, ::extendedFramesPerSecond)
            add(ChatsItem.CAMERA_STABILIZATION, R.string.CameraStabilization, ::cameraStabilization)
            addIf({ cameraType != CameraType.CAMERA_2 }, ChatsItem.CAMERA_MIRROR_MODE, R.string.CameraMirrorMode, ::cameraMirrorMode)
            addIf({ cameraType == CameraType.CAMERA_X }, ChatsItem.START_WITH_WIDE_ANGLE_CAMERA, R.string.StartWithWideAngleCamera, ::startWithWideAngleCamera)
            add(ChatsItem.CAMERA_PERFORMANCE_MODE, R.string.WgCameraPerformanceMode, ::cameraPerformanceMode)
            markNew("Camera-ExtendedSettings-StartWithWideAngle")
        }

    private val pauseOnMinimize =
        SwitchGroup(this, ChatsItem.PAUSE_ON_MINIMIZE, R.string.PauseOnMinimize, linkAlias = "pauseOnMinimize").apply {
            add(ChatsItem.PAUSE_ON_MINIMIZE_VIDEO, R.string.PauseOnMinimizeVideo, ::pauseOnMinimizeVideo)
            add(ChatsItem.PAUSE_ON_MINIMIZE_VOICE, R.string.PauseOnMinimizeVoice, ::pauseOnMinimizeVoice)
            add(ChatsItem.PAUSE_ON_MINIMIZE_ROUND, R.string.PauseOnMinimizeRound, ::pauseOnMinimizeRound)
        }

    private val autoplayNext =
        SwitchGroup(this, ChatsItem.AUTOPLAY_NEXT, R.string.WgAutoplayNext, linkAlias = "autoplayNext").apply {
            add(ChatsItem.AUTOPLAY_VOICE, R.string.WgAutoplayVoice, ::autoplayVoice)
            add(ChatsItem.AUTOPLAY_ROUND, R.string.WgAutoplayRound, ::autoplayRound)
            add(ChatsItem.AUTOPLAY_MUSIC, R.string.WgAutoplayMusic, ::autoplayMusic)
        }

    private fun hapticActionTitles(): Array<CharSequence> = arrayOf(
        getString(R.string.WgHapticSendMessage), getString(R.string.WgHapticSendMedia), getString(R.string.WgHapticAttach),
        getString(R.string.WgHapticReaction), getString(R.string.WgHapticSelect), getString(R.string.WgHapticTab),
        getString(R.string.WgHapticArchive), getString(R.string.WgHapticAccount), getString(R.string.WgHapticPhotoDismiss),
        getString(R.string.WgHapticMessageAction), getString(R.string.WgHapticMenu), getString(R.string.WgHapticSwipeReply),
        getString(R.string.WgHapticPhotoSwipe), getString(R.string.WgHapticZoomEdge), getString(R.string.WgHapticSlider),
        getString(R.string.WgHapticTrack), getString(R.string.WgHapticSpeed), getString(R.string.WgHapticError),
        getString(R.string.WgHapticSuccess), getString(R.string.WgHapticIncoming)
    )

    private fun hapticEffectTitles(): Array<CharSequence> = Array(com.exteragram.messenger.utils.ActionHaptics.getEffectCount()) {
        if (it == 0) getString(R.string.WgHapticOff) else org.telegram.messenger.LocaleController.formatString(R.string.WgHapticEffect, it)
    }

    private fun showHapticActionsDialog(item: org.telegram.ui.Components.UItem) {
        val titles = hapticActionTitles()
        val names = com.exteragram.messenger.utils.ActionHaptics.ACTION_NAMES
        val effects = hapticEffectTitles()
        val options = Array<CharSequence>(names.size) { titles[it].toString() + ": " + effects[com.exteragram.messenger.utils.ActionHaptics.getEffect(names[it])] }
        showListDialog(item, options, getString(R.string.WgHapticActions), -1) { actionIndex ->
            val action = names[actionIndex]
            showListDialog(item, effects, titles[actionIndex].toString(), com.exteragram.messenger.utils.ActionHaptics.getEffect(action)) { effect ->
                com.exteragram.messenger.utils.ActionHaptics.setEffect(action, effect)
                com.exteragram.messenger.utils.ActionHaptics.playEffect(listView, effect)
            }
        }
    }

    private fun cameraYesNo(value: Boolean) = getString(if (value) R.string.WgCameraYes else R.string.WgCameraNo)

    private fun showCameraDiagnostics() {
        val activity = parentActivity ?: return
        val report = com.exteragram.messenger.camera.CameraCapabilities.read(activity)
        val text = buildString {
            appendLine(getString(R.string.WgCameraCount) + ": " + report.cameraCount)
            appendLine("Camera2: " + cameraYesNo(report.camera2Available))
            appendLine("4K (2160p): " + cameraYesNo(report.can4K))
            appendLine("60 FPS: " + cameraYesNo(report.can60Fps))
            appendLine(getString(R.string.WgCameraWideAngle) + ": " + cameraYesNo(report.wideAngle))
            appendLine("OIS: " + cameraYesNo(report.opticalStabilization))
            appendLine("EIS: " + cameraYesNo(report.videoStabilization))
            append("HDR (10-bit): " + cameraYesNo(report.hdr))
        }
        val builder = org.telegram.ui.ActionBar.AlertDialog.Builder(activity)
        builder.setTitle(getString(R.string.WgCameraDiagnostics))
        builder.setMessage(text)
        builder.setPositiveButton(getString(R.string.OK), null)
        showDialog(builder.create())
    }

    private fun applyCameraAutoTune() {
        val activity = parentActivity ?: return
        val report = com.exteragram.messenger.camera.CameraCapabilities.read(activity)
        if (!report.camera2Available) {
            return
        }
        cameraType = CameraType.CAMERA_X
        extendedFramesPerSecond = report.can60Fps
        cameraStabilization = report.videoStabilization || report.opticalStabilization
        listView.adapter.update(true)
        BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip, getString(R.string.WgCameraAutoTuneDone)).show()
    }

    override fun initializeOptionStrings() {
        stickerTimeModes = arrayOf(
            getString(R.string.Default),
            getString(R.string.StickerTimeSide),
            getString(R.string.StickerTimeHidden)
        )
        doubleTapActions = DoubleTapUtils.getDoubleTapActions(false)
        doubleTapOutActions = DoubleTapUtils.getDoubleTapActions(true)
        bottomButtonOptions = arrayOf(
            getString(R.string.Hide),
            getString(R.string.ChannelMuteNoCaps),
            getString(R.string.ChannelDiscussNoCaps)
        )
        videoMessagesCameraOptions = arrayOf(
            getString(R.string.VideoMessagesCameraFront),
            getString(R.string.VideoMessagesCameraRear),
            getString(R.string.VideoMessagesCameraAsk)
        )
        doubleTapSeekDurationOptions = arrayOf(
            LocaleController.formatPluralString("Seconds", 5),
            LocaleController.formatPluralString("Seconds", 10),
            LocaleController.formatPluralString("Seconds", 15),
            LocaleController.formatPluralString("Seconds", 30)
        )
        cameraTypeOptions = arrayOf(
            "Camera 1",
            "Camera 2",
            "Camera X"
        )
        recognitionLanguageOptions = languageCodes.map {
            RecognitionModelDialogs.getRecognitionLanguageOption(it)
        }.toTypedArray()
        glowOptions = arrayOf(getString(R.string.WgGlowOff), getString(R.string.WgGlowSoft), getString(R.string.WgGlowMedium), getString(R.string.WgGlowStrong))
        photoMaxResolutionOptions = arrayOf(
            getString(R.string.WgPhotoMax1280),
            getString(R.string.WgPhotoMax2560),
            getString(R.string.WgPhotoMax3840)
        )
    }

    override fun createView(context: Context): View {
        when (section) {
            SECTION_LOOK -> {
                messagesPreviewCell = MessagesPreviewCell(context, parentLayout, MessagesPreviewCell.TYPE_SINGLE)
                chatLookPreviewCell = ChatLookPreviewCell(context)
                chatBoxStyleCell = ChatBoxStyleCell(context) {
                    chatLookPreviewCell?.invalidate()
                    parentLayout.rebuildFragments(0)
                }
            }
            SECTION_STICKERS -> {
                val slider = SliderPreviewCell(
                    parentLayout, context,
                    ChatsItem.STICKER_SIZE.id,
                    4, 20,
                    stickerSize,
                    getString(R.string.StickerSize),
                    getString(R.string.StickerSizeLeft),
                    getString(R.string.StickerSizeRight),
                    false
                )
                slider.setListener { p ->
                    stickerSize = p
                    resetItem?.let { reset ->
                        if (reset.visibility != View.VISIBLE)
                            AndroidUtilities.updateViewVisibilityAnimated(reset, true, 0.5f, true)
                    }
                }
                stickerSizeCell = slider

                stickerShapeCell = object : StickerShapeCell(context) {
                    override fun updateStickerPreview() {
                        parentLayout.rebuildFragments(0)
                        stickerSizeCell?.invalidate()
                    }
                }
            }
            SECTION_GESTURES -> {
                doubleTapCell = DoubleTapCell(context)
                hapticsTryCell = HapticsTryCell(context)
            }
        }

        val contentView = super.createView(context)

        if (section == SECTION_STICKERS) createStickerSizeReset()

        return contentView
    }

    private fun createStickerSizeReset() {
        resetItem = actionBar.createMenu().addItem(0, R.drawable.msg_reset).apply {
            contentDescription = getString(R.string.Reset)
            visibility = if (stickerSize != 12.0f) View.VISIBLE else View.GONE
            tag = null
            setOnClickListener {
                AndroidUtilities.updateViewVisibilityAnimated(it, false, 0.5f, true)
                val animator = ValueAnimator.ofFloat(stickerSize, 12.0f)
                animator.duration = 200
                animator.addUpdateListener { valueAnimator ->
                    val progress = valueAnimator.animatedValue as Float
                    stickerSize = progress
                    stickerSizeCell?.seekBar?.setProgress(progress)
                    stickerSizeCell?.invalidate()
                }
                animator.start()
            }
        }
    }

    override fun getTitle(): String = getString(when (section) {
        SECTION_LOOK -> R.string.WgPageChatLook
        SECTION_MESSAGES -> R.string.WgPageMessages
        SECTION_STICKERS -> R.string.WgPageStickers
        SECTION_GESTURES -> R.string.WgPageGestures
        SECTION_CAMERA -> R.string.WgPageCamera
        SECTION_MEDIA -> R.string.WgPageMedia
        SECTION_VOICE -> R.string.WgPageVoice
        SECTION_PROTECTION -> R.string.WgPageProtection
        else -> R.string.SearchAllChatsShort
    })

    private fun swipeActionsValue(): CharSequence {
        val enabled = SwipeAction.enabled()
        if (enabled.isEmpty()) return getString(R.string.Disable)
        val value = SpannableStringBuilder()
        val shown = enabled.size.coerceAtMost(SWIPE_ACTIONS_SHOWN)

        for (a in 0 until shown) {
            if (a > 0) value.append(' ')
            val icon = ContextCompat.getDrawable(context, enabled[a].iconRes) ?: continue
            val start = value.length
            value.append('*')
            val span = ColoredImageSpan(icon.mutate())
            span.setSize(AndroidUtilities.dp(18f))
            value.setSpan(span, start, value.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        if (enabled.size > shown)
            value.append(" +").append((enabled.size - shown).toString())
        return value
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        when (section) {
            SECTION_LOOK -> fillLookItems(items)
            SECTION_MESSAGES -> fillMessagesItems(items)
            SECTION_STICKERS -> fillStickersItems(items)
            SECTION_GESTURES -> fillGesturesItems(items)
            SECTION_CAMERA -> fillCameraItems(items)
            SECTION_MEDIA -> fillMediaItems(items)
            SECTION_VOICE -> fillVoiceItems(items)
            SECTION_PROTECTION -> fillProtectionItems(items)
            else -> fillHubItems(items)
        }
    }

    private fun fillHubItems(items: ArrayList<UItem>) {
        items.add(uButton(ChatsItem.OPEN_LOOK, getString(R.string.WgPageChatLook), R.drawable.msg_colors, subtext = getString(R.string.WgPageChatLookInfo), linkAlias = "chatLookPage"))
        items.add(uButton(ChatsItem.OPEN_MESSAGES, getString(R.string.WgPageMessages), R.drawable.msg_message, subtext = getString(R.string.WgPageMessagesInfo), linkAlias = "chatMessagesPage"))
        items.add(uButton(ChatsItem.OPEN_STICKERS, getString(R.string.WgPageStickers), R.drawable.msg_sticker, subtext = getString(R.string.WgPageStickersInfo), linkAlias = "chatStickersPage"))
        items.add(uButton(ChatsItem.OPEN_GESTURES, getString(R.string.WgPageGestures), R.drawable.menu_reply, subtext = getString(R.string.WgPageGesturesInfo), linkAlias = "chatGesturesPage"))
        items.add(uButton(ChatsItem.OPEN_CAMERA, getString(R.string.WgPageCamera), R.drawable.msg_camera, subtext = getString(R.string.WgPageCameraInfo), linkAlias = "chatCameraPage"))
        items.add(uButton(ChatsItem.OPEN_MEDIA, getString(R.string.WgPageMedia), R.drawable.msg_video, subtext = getString(R.string.WgPageMediaInfo), linkAlias = "chatMediaPage"))
        items.add(uButton(ChatsItem.OPEN_VOICE, getString(R.string.WgPageVoice), R.drawable.ai_chat, subtext = getString(R.string.WgPageVoiceInfo), linkAlias = "chatVoicePage"))
        items.add(UItem.asShadow())

        items.add(uButton(ChatsItem.FILTERS_AND_AUTOMATION, getString(R.string.WgFiltersAndAutomation), R.drawable.msg_bot, subtext = getString(R.string.WgFiltersAndAutomationInfo), linkAlias = "filtersAndAutomation"))
        items.add(uButton(ChatsItem.LOGS_AND_HISTORY, getString(R.string.WgLogsTitle), R.drawable.msg_log, subtext = getString(R.string.WgLogsInfo), linkAlias = "logsAndHistory"))
        items.add(uButton(ChatsItem.VAULT_AND_ANTI_DELETE, getString(R.string.WgVaultTitle), R.drawable.msg_archive, subtext = getString(R.string.WgVaultInfo), linkAlias = "vaultAndAntiDelete"))
        items.add(UItem.asShadow())

        items.add(uButton(ChatsItem.CHAT_SETTINGS, getString(R.string.ChatSettings), R.drawable.msg_discussion, subtext = getString(R.string.ChatSettingsInfo), searchable = false, linkAlias = "chatSettings"))
        items.add(UItem.asShadow())
    }

    private fun fillLookItems(items: ArrayList<UItem>) {
        items.add(UItem.asHeader(getString(R.string.WgChatLook)))
        items.add(UItem.asCustom(ChatsItem.CHAT_LOOK_PREVIEW.id, chatLookPreviewCell))
        items.add(uCheck(ChatsItem.GLASS_BUBBLES, getString(R.string.WgGlassBubbles), glassBubbles, subtext = getString(R.string.WgGlassBubblesInfo), linkAlias = "glassBubbles"))
        if (glassBubbles) {
            items.add(uSlider(ChatsItem.GLASS_BUBBLES_TRANSPARENCY, getString(R.string.WgGlassBubblesTransparency), glassBubblesTransparency, glassTransparencyRange, "glassBubblesTransparency", { "$it%" }) {
                glassBubblesTransparency = it
                chatLookPreviewCell?.invalidate()
            })
            items.add(uCheck(ChatsItem.GLASS_BUBBLES_BORDER, getString(R.string.WgGlassBubblesBorder), glassBubblesBorder, linkAlias = "glassBubblesBorder"))
        }
        items.add(uCheck(ChatsItem.LOADER_RING, getString(R.string.WgLoaderRing), customLoaderRing, subtext = getString(R.string.WgLoaderRingInfo), linkAlias = "customLoaderRing"))
        if (customLoaderRing) {
            items.add(uSlider(ChatsItem.LOADER_RING_THICKNESS, getString(R.string.WgLoaderRingThickness), loaderRingThickness, ringThicknessRange, "loaderRingThickness", { "$it dp" }) {
                loaderRingThickness = it
                chatLookPreviewCell?.invalidate()
            })
            items.add(uCheck(ChatsItem.LOADER_RING_WAVE, getString(R.string.WgLoaderRingWave), loaderRingWave, linkAlias = "loaderRingWave"))
        }
        items.add(uCheck(ChatsItem.CAMERA_ROUND_SQUARE, getString(R.string.WgCameraRoundSquare), cameraRoundSquare, getString(R.string.WgCameraRoundSquareInfo), linkAlias = "cameraRoundSquare"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.WgChatBoxStyle)))
        items.add(UItem.asCustom(ChatsItem.CHAT_BOX_STYLE.id, chatBoxStyleCell).apply { text = getString(R.string.WgChatBoxStyle) }.setSearchable(this).setLinkAlias("chatBoxStyle", this))
        items.add(uButton(ChatsItem.BOTTOM_BUTTON, getString(R.string.BottomButton), value = bottomButtonOptions[bottomButton], linkAlias = "bottomButton"))
        items.add(uCheck(ChatsItem.CHAT_PAGE_UP_BUTTON, getString(R.string.WgChatPageUpButton), chatPageUpButton, getString(R.string.WgChatPageUpButtonInfo), linkAlias = "chatPageUpButton"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.MessagesChartTitle)))
        items.add(UItem.asCustom(ChatsItem.MESSAGES_PREVIEW.id, messagesPreviewCell))
        items.add(uCheck(ChatsItem.REMOVE_MESSAGE_TAIL, getString(R.string.RemoveMessageTail), removeMessageTail, linkAlias = "removeMessageTail"))
        replyElements.fill(items)
        items.add(uCheck(ChatsItem.REPLACE_EDITED_WITH_ICON, LocaleController.formatString(R.string.ReplaceEditedWithIcon, getString(R.string.EditedMessage)), replaceEditedWithIcon, linkAlias = "replaceEditedWithIcon"))
        items.add(uCheck(ChatsItem.SHOW_ONLINE_STATUS, getString(R.string.ShowOnlineStatus), showOnlineStatus, linkAlias = "showOnlineStatus"))
        items.add(uCheck(ChatsItem.SHOW_FORWARDS_COUNT, getString(R.string.ShowForwardsCount), showForwardsCount, linkAlias = "showForwardsCount"))
        items.add(uCheck(ChatsItem.HIDE_SHARE_BUTTON, LocaleController.formatString(R.string.HideShareButton, getString(R.string.ShareFile)), hideShareButton, linkAlias = "hideShareButton"))
        items.add(uCheck(ChatsItem.WEEKDAY_IN_DATE, getString(R.string.WgWeekdayInDate), showWeekdayInDate, getString(R.string.WgWeekdayInDateInfo), linkAlias = "showWeekdayInDate"))
        items.add(uCheck(ChatsItem.HIDE_CHAT_SUBTITLE, getString(R.string.WgHideChatSubtitle), hideChatSubtitle, getString(R.string.WgHideChatSubtitleInfo), linkAlias = "hideChatSubtitle"))
        widePosts.fill(items)
        items.add(uCheck(ChatsItem.DISABLE_SPOILERS, getString(R.string.WgDisableSpoilers), disableSpoilers, linkAlias = "disableSpoilers"))
        items.add(UItem.asShadow())
    }

    private fun fillMessagesItems(items: ArrayList<UItem>) {
        items.add(UItem.asHeader(getString(R.string.MessageMenu)))
        messageMenu.fill(items)
        items.add(uButton(ChatsItem.MESSAGE_MENU_ORDER, getString(R.string.WgMessageMenuOrder), value = getString(if (MessageMenuItem.isCustom()) R.string.WgMessageMenuOrderCustom else R.string.WgMessageMenuOrderDefault), linkAlias = "messageMenuOrder"))
        items.add(uCheck(ChatsItem.GROUP_MESSAGE_MENU, getString(R.string.GroupMessageMenu), groupMessageMenu, linkAlias = "groupMessageMenu"))
        items.add(UItem.asShadow(getString(R.string.GroupMessageMenuInfo)))

        items.add(UItem.asHeader(getString(R.string.WgSectionSending)))
        items.add(uCheck(ChatsItem.SILENT_SEND_BY_DEFAULT, getString(R.string.WgSilentSendByDefault), silentSendByDefault, getString(R.string.WgSilentSendByDefaultInfo), linkAlias = "silentSendByDefault"))
        items.add(uCheck(ChatsItem.ALWAYS_FORWARD_WITHOUT_AUTHOR, getString(R.string.AlwaysForwardWithoutAuthor), alwaysForwardWithoutAuthor, getString(R.string.AlwaysForwardWithoutAuthorInfo), linkAlias = "alwaysForwardWithoutAuthor"))
        items.add(uCheck(ChatsItem.ADD_COMMA_AFTER_MENTION, getString(R.string.AddCommaAfterMention), addCommaAfterMention, linkAlias = "addCommaAfterMention"))
        items.add(uCheck(ChatsItem.MENTION_ALL, getString(R.string.WgMentionAllSetting), mentionAll, getString(R.string.WgMentionAllSettingInfo), linkAlias = "mentionAll"))
        items.add(uCheck(ChatsItem.SLOWMODE_QUEUE, getString(R.string.WgSlowmodeQueue), slowmodeQueue, getString(R.string.WgSlowmodeQueueInfo), linkAlias = "slowmodeQueue"))
        items.add(uCheck(ChatsItem.CLEAR_DRAFT_ACTION, getString(R.string.WgClearDraftAction), clearDraftAction, getString(R.string.WgClearDraftActionInfo), linkAlias = "clearDraftAction"))
        items.add(uCheck(ChatsItem.HIDE_SEND_AS_PEER, getString(R.string.HideSendAsPeer), hideSendAsPeer, linkAlias = "hideSendAsPeer"))
        items.add(UItem.asShadow(getString(R.string.HideSendAsPeerInfo)))

        items.add(UItem.asHeader(getString(R.string.WgSectionDeleting)))
        items.add(uCheck(ChatsItem.DELETE_MY_MESSAGES, getString(R.string.WgDeleteMineSetting), deleteMyMessages, getString(R.string.WgDeleteMineSettingInfo), linkAlias = "deleteMyMessages"))
        items.add(uButton(ChatsItem.DELETE_MINE_IN_CHATS, getString(R.string.WgDeleteMineInChats), R.drawable.msg_delete, linkAlias = "deleteMineInChats"))
        items.add(uCheck(ChatsItem.AUTO_CHECK_DELETE_FOR_ALL, getString(R.string.WgAutoCheckDeleteForAll), autoCheckDeleteForAll, getString(R.string.WgAutoCheckDeleteForAllInfo), linkAlias = "autoCheckDeleteForAll"))
        items.add(uCheck(ChatsItem.CLEAR_CHAT_CACHE, getString(R.string.WgClearChatCacheSetting), clearChatCache, getString(R.string.WgClearChatCacheSettingInfo), linkAlias = "clearChatCache"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.WgSectionReading)))
        items.add(uCheck(ChatsItem.EDIT_TAP, getString(R.string.WgEditedTap), tapEditedHistory, linkAlias = "tapEditedHistory"))
        items.add(uCheck(ChatsItem.REAL_FORWARDED_TIME, getString(R.string.WgRealForwardedTime), realForwardedTime, linkAlias = "realForwardedTime"))
        items.add(uCheck(ChatsItem.SHOW_RESULTS_BEFORE_VOTING, getString(R.string.ShowPollResultsBeforeVoting), showResultsBeforeVoting, getString(R.string.ShowPollResultsBeforeVotingHint), linkAlias = "showResultsBeforeVoting"))
        items.add(uCheck(ChatsItem.ALWAYS_SHOW_COPY_CODE, getString(R.string.WgAlwaysShowCopyCode), alwaysShowCopyCode, getString(R.string.WgAlwaysShowCopyCodeInfo), linkAlias = "alwaysShowCopyCode"))
        items.add(uCheck(ChatsItem.SHOW_UNSUPPORTED_DETAILS, getString(R.string.WgShowUnsupportedDetails), showUnsupportedDetails, getString(R.string.WgShowUnsupportedDetailsInfo), linkAlias = "showUnsupportedDetails"))
        items.add(uCheck(ChatsItem.AUTO_RUN_WIDGETS, getString(R.string.AutoRunWidgets), autoRunWidgets, getString(R.string.AutoRunWidgetsInfo), linkAlias = "autoRunWidgets"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.WgSectionNavigation)))
        items.add(uCheck(ChatsItem.REGEX_SEARCH, getString(R.string.WgRegexSearch), chatRegexSearch, linkAlias = "chatRegexSearch"))
        items.add(uCheck(ChatsItem.SELECTION_NO_LIMIT, getString(R.string.WgSelectionNoLimit), selectionNoLimit, getString(R.string.WgSelectionNoLimitInfo), linkAlias = "selectionNoLimit"))
        quickTransitions.fill(items)
        items.add(uCheck(ChatsItem.ADMIN_SHORTCUTS, getString(R.string.AdminShortcuts), quickAdminShortcuts, linkAlias = "adminShortcuts"))
        items.add(uCheck(ChatsItem.SHOW_JOIN_DATE, getString(R.string.WgShowJoinDate), showJoinDate, getString(R.string.WgShowJoinDateInfo), linkAlias = "showJoinDate"))
        items.add(uCheck(ChatsItem.HIDE_SIMILAR_CHANNELS, getString(R.string.WgHideSimilarChannels), hideSimilarChannels, getString(R.string.WgHideSimilarChannelsInfo), linkAlias = "hideSimilarChannels"))
        items.add(UItem.asShadow())
    }

    private fun fillStickersItems(items: ArrayList<UItem>) {
        items.add(UItem.asCustom(ChatsItem.STICKER_SIZE.id, stickerSizeCell).setLinkAlias("stickerSize", this))
        items.add(uButton(ChatsItem.MEDIA_GLOW, getString(R.string.WgMediaGlow), value = glowOptions[mediaGlow.coerceIn(0, 3)], linkAlias = "mediaGlow"))
        items.add(uButton(ChatsItem.STICKER_TIME, getString(R.string.StickerTimeMode), value = stickerTimeModes[stickerTimeMode.ordinal], linkAlias = "stickerTime"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.StickerShape)))
        items.add(UItem.asCustom(ChatsItem.STICKER_SHAPE.id, stickerShapeCell).setLinkAlias("stickerShape", this))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.StickersName)))
        items.add(uCheck(ChatsItem.UNLIMITED_RECENT_STICKERS, getString(R.string.UnlimitedRecentStickers), unlimitedRecentStickers, linkAlias = "unlimitedRecentStickers"))
        items.add(uCheck(ChatsItem.EXTENDED_RECENT_STICKERS, getString(R.string.WgExtendedRecentStickers), extendedRecentStickers, getString(R.string.WgExtendedRecentStickersInfo), linkAlias = "extendedRecentStickers"))
        items.add(uCheck(ChatsItem.STICKER_PACK_OWNER, getString(R.string.WgShowStickerPackOwner), showStickerPackOwner, getString(R.string.WgShowStickerPackOwnerInfo), linkAlias = "showStickerPackOwner"))
        items.add(uCheck(ChatsItem.CONFIRM_SEND_STICKERS, getString(R.string.ConfirmSendStickers), confirmSendStickers, getString(R.string.ConfirmSendStickersInfo), linkAlias = "confirmSendStickers"))
        items.add(uCheck(ChatsItem.CONFIRM_SEND_GIFS, getString(R.string.ConfirmSendGifs), confirmSendGifs, getString(R.string.ConfirmSendGifsInfo), linkAlias = "confirmSendGifs"))
        items.add(uCheck(ChatsItem.HIDE_STICKERS_IN_CHAT, getString(R.string.WgHideStickersInChat), hideStickersInChat, linkAlias = "hideStickersInChat"))
        items.add(uCheck(ChatsItem.DISABLE_GREETING_STICKER, getString(R.string.DisableGreetingSticker), disableGreetingSticker, linkAlias = "disableGreetingSticker"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.WgSectionReactions)))
        items.add(uCheck(ChatsItem.BIG_REACTIONS, getString(R.string.WgBigReactions), bigReactions, getString(R.string.WgBigReactionsInfo), linkAlias = "bigReactions"))
        items.add(uCheck(ChatsItem.DISABLE_EMOJI_STATUS, getString(R.string.WgDisableEmojiStatus), disableEmojiStatus, linkAlias = "disableEmojiStatus"))
        items.add(uCheck(ChatsItem.DISABLE_PREMIUM_EMOJIS, getString(R.string.WgDisablePremiumEmojis), disablePremiumEmojis, linkAlias = "disablePremiumEmojis"))
        hideReactions.fill(items)
        items.add(UItem.asShadow(getString(R.string.HideReactionsInfo)))
    }

    private fun fillGesturesItems(items: ArrayList<UItem>) {
        items.add(UItem.asHeader(getString(R.string.Gestures)))
        items.add(UItem.asCustom(ChatsItem.DOUBLE_TAP.id, doubleTapCell))
        items.add(uButton(ChatsItem.DOUBLE_TAP_ACTION, getString(R.string.DoubleTapIncoming), value = DoubleTapUtils.getDoubleTapActionLabel(doubleTapAction, false), linkAlias = "doubleTapIncoming"))
        items.add(uButton(ChatsItem.DOUBLE_TAP_ACTION_OUT_OWNER, getString(R.string.DoubleTapOutgoing), value = DoubleTapUtils.getDoubleTapActionLabel(doubleTapActionOutOwner, true), linkAlias = "doubleTapOutgoing"))
        items.add(uButton(ChatsItem.SWIPE_ACTIONS, getString(R.string.SwipeActions), value = swipeActionsValue(), linkAlias = "swipeActions"))
        items.add(UItem.asShadow(getString(R.string.DoubleTapInfo)))

        items.add(UItem.asHeader(getString(R.string.WgSectionKeyboard)))
        items.add(uCheck(ChatsItem.SWIPE_HIDE_KEYBOARD, getString(R.string.WgSwipeHideKeyboard), swipeHideKeyboard, getString(R.string.WgSwipeHideKeyboardInfo), linkAlias = "swipeHideKeyboard"))
        items.add(uCheck(ChatsItem.HIDE_KEYBOARD_ON_SCROLL, getString(R.string.HideKeyboardOnScroll), hideKeyboardOnScroll, linkAlias = "hideKeyboardOnScroll"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.WgHapticsSection)))
        items.add(uCheck(ChatsItem.HAPTICS_ENABLED, getString(R.string.WgHaptics), hapticsEnabled, getString(R.string.WgHapticsInfo), linkAlias = "hapticsEnabled"))
        if (hapticsEnabled) {
            items.add(UItem.asCustom(ChatsItem.HAPTICS_TRY.id, hapticsTryCell))
            items.add(uSlider(ChatsItem.HAPTIC_STRENGTH, getString(R.string.WgHapticStrength), hapticStrength, hapticStrengths, "hapticStrength", { "$it%" }) {
                hapticStrength = it
                com.exteragram.messenger.utils.ActionHaptics.playEffect(listView, HAPTIC_SAMPLE_EFFECT)
            })
            items.add(uButton(ChatsItem.HAPTIC_ACTIONS, getString(R.string.WgHapticActions), linkAlias = "hapticActions"))
            items.add(UItem.asShadow(getString(R.string.WgHapticsTryInfo)))
        } else {
            items.add(UItem.asShadow())
        }
    }

    private fun fillCameraItems(items: ArrayList<UItem>) {
        items.add(UItem.asHeader(getString(R.string.VoipCamera)))
        items.add(uButton(ChatsItem.CAMERA_TYPE, getString(R.string.CameraType), value = cameraTypeOptions[cameraType.ordinal], linkAlias = "cameraType"))
        items.add(uButton(ChatsItem.CAMERA_DIAGNOSTICS, getString(R.string.WgCameraDiagnostics), linkAlias = "cameraDiagnostics"))
        items.add(uButton(ChatsItem.CAMERA_AUTO_TUNE, getString(R.string.WgCameraAutoTune), linkAlias = "cameraAutoTune"))
        if (cameraType != CameraType.CAMERA_1) {
            cameraSettings.fill(items)
            if (!isSeamlessSwitchingAvailable())
                MessagesController.getGlobalMainSettings().edit { putBoolean("rounddual_available", false) }
        }
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.WgSectionRoundVideos)))
        items.add(uButton(ChatsItem.VIDEO_MESSAGES_CAMERA, getString(R.string.VideoMessagesCamera), value = videoMessagesCameraOptions[videoMessagesCamera.ordinal], linkAlias = "videoMessagesCamera"))
        items.addIf(videoMessagesCamera != VideoMessagesCamera.ASK, uCheck(ChatsItem.REMEMBER_LAST_USED_CAMERA, getString(R.string.RememberLastUsedCamera), rememberLastUsedCamera, getString(R.string.RememberLastUsedCameraInfo), linkAlias = "rememberLastUsedCamera"))
        items.add(uCheck(ChatsItem.CAMERA_ROUND_DISABLE_BLUR, getString(R.string.WgCameraRoundDisableBlur), cameraRoundDisableBlur, getString(R.string.WgCameraRoundDisableBlurInfo), linkAlias = "cameraRoundDisableBlur"))
        items.add(uCheck(ChatsItem.CAMERA_ROUND_SENSOR_16_9, getString(R.string.WgCameraRoundSensor169), cameraRoundSensor16to9, getString(R.string.WgCameraRoundSensor169Info), linkAlias = "cameraRoundSensor16to9"))
        items.add(uCheck(ChatsItem.ZOOM_SLIDER, getString(R.string.ZoomSlider), zoomSlider, getString(R.string.ZoomSliderInfo), linkAlias = "zoomSlider"))
        items.add(uCheck(ChatsItem.STATIC_ZOOM, getString(R.string.StaticZoom), staticZoom, linkAlias = "staticZoom"))
        items.add(UItem.asShadow(getString(R.string.StaticZoomInfo)))
    }

    private fun fillMediaItems(items: ArrayList<UItem>) {
        items.add(UItem.asHeader(getString(R.string.AutoDownloadPhotos)))
        items.add(uCheck(ChatsItem.ALWAYS_SEND_IN_HD, getString(R.string.AlwaysSendInHD), alwaysSendInHD, linkAlias = "alwaysSendInHD"))
        items.add(uButton(ChatsItem.PHOTO_MAX_RESOLUTION, getString(R.string.WgPhotoMaxResolution), value = photoMaxResolutionOptions.getOrElse(photoMaxResolution) { photoMaxResolutionOptions[0] }, linkAlias = "photoMaxResolution"))
        items.add(uCheck(ChatsItem.HIDE_CAMERA_TILE, getString(R.string.HideCameraTile), hideCameraTile, linkAlias = "hideCameraTile"))
        items.add(UItem.asShadow(getString(R.string.HideCameraTileInfo)))

        items.add(UItem.asHeader(getString(R.string.AutoDownloadVideos)))
        items.add(uButton(ChatsItem.DOUBLE_TAP_SEEK_DURATION, getString(R.string.DoubleTapSeekDuration), value = doubleTapSeekDurationOptions[doubleTapSeekDuration], linkAlias = "doubleTapSeekDuration"))
        items.add(uCheck(ChatsItem.PREFER_ORIGINAL_QUALITY, getString(R.string.PreferOriginalQuality), preferOriginalQuality, linkAlias = "preferOriginalQuality"))
        items.add(uCheck(ChatsItem.SEND_VIDEO_AS_DOCUMENT, getString(R.string.WgSendVideoAsDocument), sendVideoAsDocument, getString(R.string.WgSendVideoAsDocumentInfo), linkAlias = "sendVideoAsDocument"))
        items.add(uCheck(ChatsItem.SWIPE_TO_PIP, getString(R.string.SwipeToPip), swipeToPip, linkAlias = "swipeToPip"))
        items.add(uCheck(ChatsItem.UNMUTE_WITH_VOLUME_BUTTONS, getString(R.string.UnmuteWithVolumeButtons), unmuteWithVolumeButtons, getString(R.string.UnmuteWithVolumeButtonsInfo), linkAlias = "unmuteWithVolumeButtons"))
        pauseOnMinimize.fill(items)
        autoplayNext.fill(items)
        items.add(UItem.asShadow(getString(R.string.WgAutoplayNextInfo)))
    }

    private fun fillVoiceItems(items: ArrayList<UItem>) {
        items.add(uButton(ChatsItem.AI, getString(R.string.AIChat), R.drawable.ai_chat, subtext = getString(R.string.AIChatInfo), linkAlias = "aiChat"))
        items.add(uButton(ChatsItem.INLINE_MATH_RESULT, getString(R.string.InlineMathResult), R.drawable.msg_calculator, subtext = getString(R.string.InlineMathResultInfo), linkAlias = "inlineMathResult"))
        aiFeatures.fill(items)
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.PremiumPreviewVoiceToText)))
        items.add(uButton(ChatsItem.SPEECH_RECOGNITION_LANGUAGE, getString(R.string.RecognitionLanguage), value = TranslatorUtils.getLanguageTitleSystem(recognitionLanguage), linkAlias = "recognitionLanguage"))
        items.addIf(AiController.canUseAI() && VoiceRecognitionController.isCustomRecognitionEnabled(), uCheck(ChatsItem.POST_PROCESSING_WITH_AI, getString(R.string.PostProcessingWithAi), postprocessingWithAi, getString(R.string.PostProcessingWithAiInfo), linkAlias = "postprocessingWithAi"))
        items.addIf(downloadedRecognitionModels.isNotEmpty(), uButton(ChatsItem.DELETE_RECOGNITION_MODEL, getString(R.string.DeleteRecognitionModel), icon = R.drawable.msg_delete, red = true, linkAlias = "deleteRecognitionModel"))
        items.add(UItem.asShadow(getString(R.string.RecognitionInfo)))

        items.add(UItem.asHeader(getString(R.string.Calls)))
        items.add(uCheck(ChatsItem.VOIP_DISABLE_BEEPS, getString(R.string.WgVoipDisableBeeps), voipDisableBeeps, linkAlias = "voipDisableBeeps"))
        items.add(UItem.asShadow())
    }

    private fun fillProtectionItems(items: ArrayList<UItem>) {
        items.add(UItem.asHeader(getString(R.string.WgSectionProtectedContent)))
        items.add(uCheck(ChatsItem.BYPASS_CONTENT_PROTECTION, getString(R.string.WgBypassContentProtection), bypassContentProtection, getString(R.string.WgBypassContentProtectionInfo), linkAlias = "bypassContentProtection"))
        items.add(uCheck(ChatsItem.KEEP_SECRET_MEDIA, getString(R.string.WgKeepSecretMedia), keepSecretMedia, getString(R.string.WgKeepSecretMediaInfo), linkAlias = "keepSecretMedia"))
        items.add(uCheck(ChatsItem.UNLOCK_STORY_SAVING, getString(R.string.WgUnlockStorySaving), unlockStorySaving, getString(R.string.WgUnlockStorySavingInfo), linkAlias = "unlockStorySaving"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.WgSectionScreenshots)))
        items.add(uCheck(ChatsItem.ALLOW_SECRET_SCREENSHOTS, getString(R.string.WgAllowSecretScreenshots), allowSecretScreenshots, getString(R.string.WgAllowSecretScreenshotsInfo), linkAlias = "allowSecretScreenshots"))
        items.add(uCheck(ChatsItem.ANTI_SCREENSHOT_NOTIFY, getString(R.string.WgAntiScreenshotNotify), antiScreenshotNotify, getString(R.string.WgAntiScreenshotNotifyInfo), linkAlias = "antiScreenshotNotify"))
        items.add(uCheck(ChatsItem.BLOCK_SCREENSHOTS, getString(R.string.WgBlockScreenshots), blockScreenshots, getString(R.string.WgBlockScreenshotsInfo), linkAlias = "blockScreenshots"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.WgSectionRestrictions)))
        items.add(uCheck(ChatsItem.BYPASS_RESTRICTIONS, getString(R.string.WgBypassRestrictions), bypassRestrictions, getString(R.string.WgBypassRestrictionsInfo), linkAlias = "bypassRestrictions"))
        items.add(uCheck(ChatsItem.STAY_IN_BANNED_CHATS, getString(R.string.WgStayInBannedChats), stayInBannedChats, getString(R.string.WgStayInBannedChatsInfo), linkAlias = "stayInBannedChats"))
        items.add(uCheck(ChatsItem.REMOVE_ADS, getString(R.string.WgRemoveAds), removeAds, getString(R.string.WgRemoveAdsInfo), linkAlias = "removeAds"))
        items.add(UItem.asShadow())
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id <= 0 || item.id > ChatsItem.entries.size) return
        val clickedItem = ChatsItem.entries[item.id - 1]
        when (clickedItem) {
            ChatsItem.STICKER_TIME ->
                showListDialog(item, stickerTimeModes, getString(R.string.StickerTimeMode), stickerTimeMode.ordinal) { i ->
                    stickerTimeMode = StickerTimeMode.entries[i]
                    stickerSizeCell?.invalidate()
                    parentLayout.rebuildFragments(0)
                }
            ChatsItem.REPLY_ELEMENTS, ChatsItem.REPLY_COLORS, ChatsItem.REPLY_EMOJI, ChatsItem.REPLY_BACKGROUND -> replyElements.onClick(item)
            ChatsItem.OPEN_LOOK -> presentFragment(ChatLookPreferencesActivity())
            ChatsItem.OPEN_MESSAGES -> presentFragment(ChatMessagesPreferencesActivity())
            ChatsItem.OPEN_STICKERS -> presentFragment(ChatStickersPreferencesActivity())
            ChatsItem.OPEN_GESTURES -> presentFragment(ChatGesturesPreferencesActivity())
            ChatsItem.OPEN_CAMERA -> presentFragment(ChatCameraPreferencesActivity())
            ChatsItem.OPEN_MEDIA -> presentFragment(ChatMediaPreferencesActivity())
            ChatsItem.OPEN_VOICE -> presentFragment(ChatVoicePreferencesActivity())
            ChatsItem.AI -> presentFragment(AiPreferencesActivity())
            ChatsItem.INLINE_MATH_RESULT -> presentFragment(InlineResultsPreferencesActivity())
            ChatsItem.FILTERS_AND_AUTOMATION -> presentFragment(com.exteragram.messenger.preferences.automation.AutomationPreferencesActivity())
            ChatsItem.LOGS_AND_HISTORY -> presentFragment(com.exteragram.messenger.preferences.logs.LogsPreferencesActivity())
            ChatsItem.VAULT_AND_ANTI_DELETE -> presentFragment(com.exteragram.messenger.preferences.vault.VaultPreferencesActivity())
            ChatsItem.BYPASS_CONTENT_PROTECTION -> toggleBooleanSettingAndRefresh(item) { bypassContentProtection = it }
            ChatsItem.UNLOCK_STORY_SAVING -> toggleBooleanSettingAndRefresh(item) { unlockStorySaving = it }
            ChatsItem.SWIPE_HIDE_KEYBOARD -> toggleBooleanSettingAndRefresh(item) { swipeHideKeyboard = it }
            ChatsItem.HAPTICS_ENABLED -> toggleBooleanSettingAndRefresh(item) { hapticsEnabled = it }
            ChatsItem.HAPTIC_ACTIONS -> showHapticActionsDialog(item)
            ChatsItem.CAMERA_ROUND_SENSOR_16_9 -> toggleBooleanSettingAndRefresh(item) { cameraRoundSensor16to9 = it }
            ChatsItem.EXTENDED_RECENT_STICKERS -> toggleBooleanSettingAndRefresh(item) { extendedRecentStickers = it }
            ChatsItem.KEEP_SECRET_MEDIA -> toggleBooleanSettingAndRefresh(item) { keepSecretMedia = it }
            ChatsItem.ALLOW_SECRET_SCREENSHOTS -> toggleBooleanSettingAndRefresh(item) { allowSecretScreenshots = it }
            ChatsItem.REMOVE_ADS -> toggleBooleanSettingAndRefresh(item) { removeAds = it }
            ChatsItem.BYPASS_RESTRICTIONS -> toggleBooleanSettingAndRefresh(item) { bypassRestrictions = it }
            ChatsItem.STAY_IN_BANNED_CHATS -> toggleBooleanSettingAndRefresh(item) { stayInBannedChats = it }
            ChatsItem.ANTI_SCREENSHOT_NOTIFY -> toggleBooleanSettingAndRefresh(item) { antiScreenshotNotify = it }
            ChatsItem.BLOCK_SCREENSHOTS -> {
                toggleBooleanSettingAndRefresh(item) { blockScreenshots = it }
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetPasscode)
            }
            ChatsItem.CHAT_SETTINGS -> presentFragment(ThemeActivity(ThemeActivity.THEME_TYPE_BASIC))
            ChatsItem.UNLIMITED_RECENT_STICKERS ->
                toggleBooleanSettingAndRefresh(item) { unlimitedRecentStickers = it }
            ChatsItem.STICKER_PACK_OWNER ->
                toggleBooleanSettingAndRefresh(item) { showStickerPackOwner = it }
            ChatsItem.CONFIRM_SEND_STICKERS ->
                toggleBooleanSettingAndRefresh(item) { confirmSendStickers = it }
            ChatsItem.CONFIRM_SEND_GIFS ->
                toggleBooleanSettingAndRefresh(item) { confirmSendGifs = it }
            ChatsItem.HIDE_REACTIONS, ChatsItem.CHANNELS, ChatsItem.GROUPS, ChatsItem.PRIVATE_CHATS -> hideReactions.onClick(item)
            ChatsItem.DOUBLE_TAP_ACTION ->
                showListDialog(item, doubleTapActions, DoubleTapUtils.getDoubleTapIcons(false), getString(R.string.DoubleTapIncoming), doubleTapAction,
                    { i ->
                        doubleTapAction = i
                        handleDoubleTapActionButtonClick(false)
                    })
            ChatsItem.DOUBLE_TAP_ACTION_OUT_OWNER ->
                showListDialog(item, doubleTapOutActions, DoubleTapUtils.getDoubleTapIcons(true), getString(R.string.DoubleTapOutgoing), doubleTapActionOutOwner,
                    { i ->
                        doubleTapActionOutOwner = i
                        handleDoubleTapActionButtonClick(true)
                    })
            ChatsItem.MESSAGE_MENU_ORDER -> presentFragment(MessageMenuOrderActivity())
            ChatsItem.SWIPE_ACTIONS -> presentFragment(SwipeActionsPreferencesActivity())
            ChatsItem.BOTTOM_BUTTON ->
                showListDialog(item, bottomButtonOptions, getString(R.string.BottomButton), bottomButton) { i ->
                    bottomButton = i
                    parentLayout.rebuildFragments(0)
                }
            ChatsItem.WIDE_POSTS, ChatsItem.WIDE_POSTS_FEED, ChatsItem.WIDE_POSTS_CHANNELS -> widePosts.onClick(item)
            ChatsItem.AI_FEATURES, ChatsItem.AI_FEATURES_EDITOR, ChatsItem.AI_FEATURES_SUMMARIES, ChatsItem.AI_FEATURES_INSTANT_VIEW_SUMMARIES -> aiFeatures.onClick(item)
            ChatsItem.ADMIN_SHORTCUTS -> toggleBooleanSettingAndRefresh(item) { quickAdminShortcuts = it }
            ChatsItem.QUICK_TRANSITIONS, ChatsItem.QUICK_TRANSITION_FOR_CHANNELS, ChatsItem.QUICK_TRANSITION_FOR_TOPICS -> quickTransitions.onClick(item)
            ChatsItem.DISABLE_GREETING_STICKER -> toggleBooleanSettingAndRefresh(item) { disableGreetingSticker = it }
            ChatsItem.AUTO_RUN_WIDGETS -> toggleBooleanSettingAndRefresh(item) { autoRunWidgets = it }
            ChatsItem.HIDE_KEYBOARD_ON_SCROLL -> toggleBooleanSettingAndRefresh(item) { hideKeyboardOnScroll = it }
            ChatsItem.ADD_COMMA_AFTER_MENTION -> toggleBooleanSettingAndRefresh(item) { addCommaAfterMention = it }
            ChatsItem.ALWAYS_FORWARD_WITHOUT_AUTHOR -> toggleBooleanSettingAndRefresh(item) { alwaysForwardWithoutAuthor = it }
            ChatsItem.HIDE_SEND_AS_PEER -> toggleBooleanSettingAndRefresh(item) { hideSendAsPeer = it }
            ChatsItem.REPLACE_EDITED_WITH_ICON -> {
                toggleBooleanSettingAndRefresh(item) { replaceEditedWithIcon = it }
                messagesPreviewCell?.refreshMessages()
            }
            ChatsItem.SHOW_ONLINE_STATUS -> {
                toggleBooleanSettingAndRefresh(item) { showOnlineStatus = it }
                messagesPreviewCell?.refreshMessages()
            }
            ChatsItem.SHOW_FORWARDS_COUNT -> {
                toggleBooleanSettingAndRefresh(item) { showForwardsCount = it }
                messagesPreviewCell?.refreshMessages()
                parentLayout.rebuildFragments(if (AndroidUtilities.isTablet()) REBUILD_FLAG_REBUILD_LAST else 0)
            }
            ChatsItem.REMOVE_MESSAGE_TAIL -> {
                toggleBooleanSettingAndRefresh(item) { removeMessageTail = it }
                Theme.chat_msgInDrawable = null
                Theme.createChatResources(parentActivity, false)
                messagesPreviewCell?.refreshMessages()
            }
            ChatsItem.SHOW_RESULTS_BEFORE_VOTING -> {
                toggleBooleanSettingAndRefresh(item) { showResultsBeforeVoting = it }
                parentLayout.rebuildFragments(0)
            }
            ChatsItem.HIDE_SHARE_BUTTON -> {
                toggleBooleanSettingAndRefresh(item) { hideShareButton = it }
                messagesPreviewCell?.refreshMessages()
            }
            ChatsItem.MESSAGE_MENU, ChatsItem.COPY_PHOTO, ChatsItem.SAVE, ChatsItem.REPEAT, ChatsItem.CLEAR, ChatsItem.HISTORY, ChatsItem.REPORT, ChatsItem.GENERATE, ChatsItem.DETAILS, ChatsItem.COPY_MARKDOWN, ChatsItem.PRETTY_JSON, ChatsItem.QUOTE_TRANSCRIPTION, ChatsItem.QUICK_BAN -> messageMenu.onClick(item)
            ChatsItem.REGEX_SEARCH -> toggleBooleanSettingAndRefresh(item) { chatRegexSearch = it }
            ChatsItem.EDIT_TAP -> toggleBooleanSettingAndRefresh(item) { tapEditedHistory = it }
            ChatsItem.CHAT_PAGE_UP_BUTTON -> {
                toggleBooleanSettingAndRefresh(item) { chatPageUpButton = it }
                parentLayout.rebuildFragments(0)
            }
            ChatsItem.SILENT_SEND_BY_DEFAULT -> toggleBooleanSettingAndRefresh(item) { silentSendByDefault = it }
            ChatsItem.GROUP_MESSAGE_MENU -> toggleBooleanSettingAndRefresh(item) { groupMessageMenu = it }
            ChatsItem.SPEECH_RECOGNITION_LANGUAGE -> handleSpeechRecognitionLanguageClick(item)
            ChatsItem.POST_PROCESSING_WITH_AI -> toggleBooleanSettingAndRefresh(item) { postprocessingWithAi = it }
            ChatsItem.DELETE_RECOGNITION_MODEL -> handleDeleteRecognitionModelClick()
            ChatsItem.CAMERA_TYPE -> showListDialog(item, cameraTypeOptions, getString(R.string.CameraType), cameraType.ordinal) { i -> cameraType = CameraType.entries[i] }
            ChatsItem.CAMERA_SETTINGS, ChatsItem.DUAL_CAMERA, ChatsItem.EXTENDED_FRAMES_PER_SECOND, ChatsItem.CAMERA_STABILIZATION,
            ChatsItem.CAMERA_MIRROR_MODE, ChatsItem.START_WITH_WIDE_ANGLE_CAMERA, ChatsItem.CAMERA_PERFORMANCE_MODE -> cameraSettings.onClick(item)
            ChatsItem.CLEAR_CHAT_CACHE -> toggleBooleanSettingAndRefresh(item) { clearChatCache = it }
            ChatsItem.CAMERA_DIAGNOSTICS -> showCameraDiagnostics()
            ChatsItem.CAMERA_AUTO_TUNE -> applyCameraAutoTune()
            ChatsItem.MEDIA_GLOW -> showListDialog(item, glowOptions, getString(R.string.WgMediaGlow), mediaGlow.coerceIn(0, 3)) { mediaGlow = it }
            ChatsItem.CAMERA_ROUND_DISABLE_BLUR -> toggleBooleanSettingAndRefresh(item) { cameraRoundDisableBlur = it }
            ChatsItem.CAMERA_ROUND_SQUARE -> {
                toggleBooleanSettingAndRefresh(item) { cameraRoundSquare = it }
                chatLookPreviewCell?.invalidate()
            }
            ChatsItem.GLASS_BUBBLES -> {
                toggleBooleanSettingAndRefresh(item) { glassBubbles = it }
                chatLookPreviewCell?.invalidate()
                parentLayout.rebuildFragments(0)
            }
            ChatsItem.GLASS_BUBBLES_BORDER -> {
                toggleBooleanSettingAndRefresh(item) { glassBubblesBorder = it }
                chatLookPreviewCell?.invalidate()
            }
            ChatsItem.LOADER_RING -> {
                toggleBooleanSettingAndRefresh(item) { customLoaderRing = it }
                chatLookPreviewCell?.invalidate()
            }
            ChatsItem.LOADER_RING_WAVE -> {
                toggleBooleanSettingAndRefresh(item) { loaderRingWave = it }
                chatLookPreviewCell?.invalidate()
            }
            ChatsItem.HIDE_CHAT_SUBTITLE -> toggleBooleanSettingAndRefresh(item) { hideChatSubtitle = it }
            ChatsItem.CLEAR_DRAFT_ACTION -> toggleBooleanSettingAndRefresh(item) { clearDraftAction = it }
            ChatsItem.WEEKDAY_IN_DATE -> toggleBooleanSettingAndRefresh(item) { showWeekdayInDate = it }
            ChatsItem.HIDE_SIMILAR_CHANNELS -> toggleBooleanSettingAndRefresh(item) { hideSimilarChannels = it }
            ChatsItem.SHOW_JOIN_DATE -> toggleBooleanSettingAndRefresh(item) { showJoinDate = it }
            ChatsItem.BIG_REACTIONS -> toggleBooleanSettingAndRefresh(item) { bigReactions = it }
            ChatsItem.SELECTION_NO_LIMIT -> toggleBooleanSettingAndRefresh(item) { selectionNoLimit = it }
            ChatsItem.SLOWMODE_QUEUE -> toggleBooleanSettingAndRefresh(item) { slowmodeQueue = it }
            ChatsItem.MENTION_ALL -> toggleBooleanSettingAndRefresh(item) { mentionAll = it }
            ChatsItem.DELETE_MINE_IN_CHATS -> DeleteMyMessages.pick(this, emptyList())
            ChatsItem.DELETE_MY_MESSAGES -> toggleBooleanSettingAndRefresh(item) { deleteMyMessages = it }
            ChatsItem.AUTO_CHECK_DELETE_FOR_ALL -> toggleBooleanSettingAndRefresh(item) { autoCheckDeleteForAll = it }
            ChatsItem.ALWAYS_SHOW_COPY_CODE -> {
                toggleBooleanSettingAndRefresh(item) { alwaysShowCopyCode = it }
                parentLayout.rebuildFragments(0)
            }
            ChatsItem.SHOW_UNSUPPORTED_DETAILS -> {
                toggleBooleanSettingAndRefresh(item) { showUnsupportedDetails = it }
                parentLayout.rebuildFragments(0)
            }
            ChatsItem.SEND_VIDEO_AS_DOCUMENT -> toggleBooleanSettingAndRefresh(item) { sendVideoAsDocument = it }
            ChatsItem.AUTOPLAY_NEXT, ChatsItem.AUTOPLAY_VOICE, ChatsItem.AUTOPLAY_ROUND, ChatsItem.AUTOPLAY_MUSIC -> autoplayNext.onClick(item)
            ChatsItem.VIDEO_MESSAGES_CAMERA -> showListDialog(item, videoMessagesCameraOptions, getString(R.string.VideoMessagesCamera), videoMessagesCamera.ordinal) { i -> videoMessagesCamera = VideoMessagesCamera.entries[i] }
            ChatsItem.REMEMBER_LAST_USED_CAMERA -> toggleBooleanSettingAndRefresh(item) { rememberLastUsedCamera = it }
            ChatsItem.ZOOM_SLIDER -> toggleBooleanSettingAndRefresh(item) { zoomSlider = it }
            ChatsItem.STATIC_ZOOM -> toggleBooleanSettingAndRefresh(item) { staticZoom = it }
            ChatsItem.VOIP_DISABLE_BEEPS -> toggleBooleanSettingAndRefresh(item) { voipDisableBeeps = it }
            ChatsItem.ALWAYS_SEND_IN_HD -> toggleBooleanSettingAndRefresh(item) { alwaysSendInHD = it }
            ChatsItem.PHOTO_MAX_RESOLUTION -> showListDialog(item, photoMaxResolutionOptions, getString(R.string.WgPhotoMaxResolution), photoMaxResolution) { photoMaxResolution = it }
            ChatsItem.HIDE_STICKERS_IN_CHAT -> {
                toggleBooleanSettingAndRefresh(item) { hideStickersInChat = it }
                parentLayout.rebuildFragments(0)
            }
            ChatsItem.DISABLE_SPOILERS -> {
                toggleBooleanSettingAndRefresh(item) { disableSpoilers = it }
                parentLayout.rebuildFragments(0)
            }
            ChatsItem.REAL_FORWARDED_TIME -> {
                toggleBooleanSettingAndRefresh(item) { realForwardedTime = it }
                parentLayout.rebuildFragments(0)
            }
            ChatsItem.DISABLE_EMOJI_STATUS -> {
                toggleBooleanSettingAndRefresh(item) { disableEmojiStatus = it }
                parentLayout.rebuildFragments(0)
            }
            ChatsItem.DISABLE_PREMIUM_EMOJIS -> {
                toggleBooleanSettingAndRefresh(item) { disablePremiumEmojis = it }
                parentLayout.rebuildFragments(0)
            }
            ChatsItem.HIDE_CAMERA_TILE -> toggleBooleanSettingAndRefresh(item) { hideCameraTile = it }
            ChatsItem.DOUBLE_TAP_SEEK_DURATION -> showListDialog(item, doubleTapSeekDurationOptions, getString(R.string.DoubleTapSeekDuration), doubleTapSeekDuration) { doubleTapSeekDuration = it }
            ChatsItem.PREFER_ORIGINAL_QUALITY -> toggleBooleanSettingAndRefresh(item) { preferOriginalQuality = it }
            ChatsItem.SWIPE_TO_PIP -> toggleBooleanSettingAndRefresh(item) { swipeToPip = it }
            ChatsItem.UNMUTE_WITH_VOLUME_BUTTONS -> toggleBooleanSettingAndRefresh(item) { unmuteWithVolumeButtons = it }
            ChatsItem.PAUSE_ON_MINIMIZE, ChatsItem.PAUSE_ON_MINIMIZE_VIDEO, ChatsItem.PAUSE_ON_MINIMIZE_VOICE, ChatsItem.PAUSE_ON_MINIMIZE_ROUND -> pauseOnMinimize.onClick(item)
            else -> {}
        }
    }

    private fun updateReplySettings() {
        stickerSizeCell?.invalidate()
        messagesPreviewCell?.invalidate()
        parentLayout.rebuildFragments(0)
    }

    private fun handleDoubleTapActionButtonClick(outOwner: Boolean) = doubleTapCell?.apply {
        updateIcons(if (outOwner) 2 else 1, true)
        invalidate()
    }

    private fun isSeamlessSwitchingAvailable(): Boolean =
        cameraType == CameraType.CAMERA_X
                && CameraXSession.isSeamlessSwitchingAvailable(context)
                || cameraType == CameraType.CAMERA_2
                && DualCameraView.dualAvailableStatic(context)

    private fun handleSpeechRecognitionLanguageClick(item: UItem) {
        PopupUtils.showDialog(recognitionLanguageOptions, null, getString(R.string.RecognitionLanguage), languageCodes.indexOf(recognitionLanguage), context) { i ->
            val old = recognitionLanguage
            val newValue = languageCodes[i]
            if (old == newValue) return@showDialog

            val onDownloaded = Runnable {
                recognitionLanguage = newValue
                val view = listView.findViewByItemId(item.id)
                if (view is TextCell)
                    view.setValue(TranslatorUtils.getLanguageTitleSystem(newValue), true)
                listView.adapter.update(true)
            }

            if (newValue != "none" && downloadedRecognitionModels.none { model -> model.language == newValue }) {
                val model = VoiceRecognitionController.getInstance()
                    .listAvailableModels("vosk")
                    .firstOrNull { m -> m.language == newValue }
                    ?: return@showDialog

                RecognitionModelDialogs.showDownloadDialog(this, newValue, model, onDownloaded)
            } else {
                onDownloaded.run()
            }
        }
    }

    private val downloadedRecognitionModels: List<VoiceRecognitionController.RecognitionModel>
        get() = VoiceRecognitionController.getInstance().listDownloadedModels("vosk")

    private fun handleDeleteRecognitionModelClick() {
        RecognitionModelDialogs.showDeleteFlow(this, downloadedRecognitionModels) { model ->
            if (recognitionLanguage == model.language) recognitionLanguage = "none"
            listView.adapter.update(true)
        }
    }
}

class ChatLookPreferencesActivity : ChatsPreferencesActivity(ChatsPreferencesActivity.SECTION_LOOK)
class ChatMessagesPreferencesActivity : ChatsPreferencesActivity(ChatsPreferencesActivity.SECTION_MESSAGES)
class ChatStickersPreferencesActivity : ChatsPreferencesActivity(ChatsPreferencesActivity.SECTION_STICKERS)
class ChatGesturesPreferencesActivity : ChatsPreferencesActivity(ChatsPreferencesActivity.SECTION_GESTURES)
class ChatCameraPreferencesActivity : ChatsPreferencesActivity(ChatsPreferencesActivity.SECTION_CAMERA)
class ChatMediaPreferencesActivity : ChatsPreferencesActivity(ChatsPreferencesActivity.SECTION_MEDIA)
class ChatVoicePreferencesActivity : ChatsPreferencesActivity(ChatsPreferencesActivity.SECTION_VOICE)
class ContentProtectionPreferencesActivity : ChatsPreferencesActivity(ChatsPreferencesActivity.SECTION_PROTECTION)
