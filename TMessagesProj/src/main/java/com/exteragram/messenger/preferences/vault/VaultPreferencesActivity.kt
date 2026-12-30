package com.exteragram.messenger.preferences.vault

import android.content.DialogInterface
import android.content.Intent
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.GradientDrawable
import android.os.Environment
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import kotlin.math.roundToInt
import com.exteragram.messenger.*
import com.exteragram.messenger.preferences.BasePreferencesActivity
import com.exteragram.messenger.vault.BackgroundArchiver
import com.exteragram.messenger.vault.VaultManager
import com.exteragram.messenger.vault.VaultPolicy
import com.exteragram.messenger.vault.VaultPreferences
import com.exteragram.messenger.vault.VaultRotator
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayList
import java.util.Date
import java.util.Locale

/** Unified settings hub for Anti-Delete, Edit History, Media Vault, Scopes, Archiver, Retention, and Export (8A). */
class VaultPreferencesActivity : BasePreferencesActivity() {

    enum class VaultItem {
        DASHBOARD,
        PRESET,
        SAVE_ANTI_DELETE,
        SAVE_EDIT_HISTORY,
        SHOW_EDIT_HISTORY_BTN,
        HIGHLIGHT_DELETED,
        DELETED_ICON,
        DELETED_COLOR,
        DELETED_OPACITY,
        SCOPE_DMS,
        SCOPE_GROUPS,
        SCOPE_CHANNELS,
        SCOPE_BOTS,
        SCOPE_ARCHIVED,
        SCOPE_COMMENTS,
        SAVE_PHOTOS,
        SAVE_VIDEOS,
        SAVE_VOICE,
        SAVE_FILES,
        AUTO_DOWNLOAD,
        ONLY_WIFI,
        MAX_SIZE_MB,
        BACKGROUND_ARCHIVER,
        ARCHIVER_MODE,
        TTL_DAYS,
        MAX_SIZE_GB,
        OPEN_GALLERY,
        EXCEPTIONS,
        DEEP_SCAN,
        EXPORT_ZIP,
        RUN_CLEANUP,
        CLEAR_ALL;

        val id: Int = ordinal + 1
    }

    private var statsText: String = ""
    private var lastFilesCount: Int = 0
    private var lastBytesCount: Long = 0L

    private var dashboardRoot: FrameLayout? = null
    private var dashboardPresetChip: TextView? = null
    private var dashboardStatsLabel: TextView? = null
    private var dashboardQuotaLabel: TextView? = null
    private var dashboardQuotaPercent: TextView? = null
    private var dashboardProgressFill: View? = null

    override fun getTitle(): String = getString(R.string.WgVaultTitle)

    override fun onResume() {
        super.onResume()
        refreshStats()
    }

    private fun refreshStats() {
        VaultManager.getInstance(currentAccount).getVaultStatsAsync { stats ->
            if (stats != null) {
                lastFilesCount = stats.totalFiles
                lastBytesCount = stats.totalBytes
                statsText = formatString(
                    R.string.WgVaultGalleryStats,
                    stats.totalFiles,
                    AndroidUtilities.formatFileSize(stats.totalBytes),
                )
                askSizeLimit(stats.totalFiles, stats.totalBytes)
            }
            if (fragmentView != null) {
                listView.adapter?.update(true)
            }
        }
    }

    private var sizeLimitAsked = false

    /** An archive that existed before the default limit is never trimmed without an answer. */
    private fun askSizeLimit(files: Int, bytes: Long) {
        val activity = parentActivity ?: return
        if (sizeLimitAsked || isPaused || files == 0 || vaultMaxSizeGb != VaultPolicy.LIMIT_UNDECIDED) return
        sizeLimitAsked = true
        val limit = formatString(R.string.WgVaultGbCount, VaultPolicy.DEFAULT_MAX_SIZE_GB)
        showDialog(
            AlertDialog.Builder(activity, resourceProvider)
                .setTitle(getString(R.string.WgVaultLimitAskTitle))
                .setMessage(formatString(R.string.WgVaultLimitAskText, AndroidUtilities.formatFileSize(bytes), limit))
                .setPositiveButton(formatString(R.string.WgVaultLimitAskSet, limit)) { _, _ ->
                    vaultMaxSizeGb = VaultPolicy.DEFAULT_MAX_SIZE_GB
                    listView.adapter?.update(true)
                }
                .setNegativeButton(getString(R.string.WgVaultUnlimited)) { _, _ ->
                    vaultMaxSizeGb = 0
                    listView.adapter?.update(true)
                }
                .create()
        )
    }

    private fun getOrCreateDashboardView(presetLabel: String): View {
        val ctx = context ?: ApplicationLoader.applicationContext
        val existing = dashboardRoot
        if (existing != null) {
            updateDashboardContent(presetLabel)
            return existing
        }

        val outer = FrameLayout(ctx).apply {
            setPadding(dp(14f), dp(12f), dp(14f), dp(6f))
        }

        val accentColor = Theme.getColor(Theme.key_featuredStickers_addButton, resourceProvider)
        val onAccentColor = Theme.getColor(Theme.key_featuredStickers_buttonText, resourceProvider)
        val surfaceColor = Theme.getColor(Theme.key_windowBackgroundWhite, resourceProvider)
        val borderColor = Theme.getColor(Theme.key_divider, resourceProvider)
        val titleColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourceProvider)
        val subColor = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourceProvider)
        val trackColor = Theme.getColor(Theme.key_windowBackgroundGray, resourceProvider)

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(16f), dp(16f), dp(14f))
            background = GradientDrawable().apply {
                cornerRadius = dp(16f).toFloat()
                setColor(surfaceColor)
                setStroke(dp(0.75f).coerceAtLeast(1), ColorUtils.setAlphaComponent(borderColor, 0x55))
            }
        }

        val headerRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val badgeCircle = FrameLayout(ctx).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColor)
            }
        }
        val badgeIcon = ImageView(ctx).apply {
            setImageResource(R.drawable.msg_archive)
            setColorFilter(onAccentColor, PorterDuff.Mode.SRC_IN)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
        }
        badgeCircle.addView(badgeIcon, LayoutHelper.createFrame(24, 24, Gravity.CENTER))
        headerRow.addView(badgeCircle, LayoutHelper.createLinear(44, 44))

        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }
        val titleLine = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleTxt = TextView(ctx).apply {
            text = getString(R.string.WgVaultTitle)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
            typeface = AndroidUtilities.bold()
            setTextColor(titleColor)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        titleLine.addView(titleTxt, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f))

        val chip = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f)
            typeface = AndroidUtilities.bold()
            setTextColor(accentColor)
            setPadding(dp(8f), dp(3f), dp(8f), dp(3f))
            background = Theme.createRoundRectDrawable(dp(8f), ColorUtils.setAlphaComponent(accentColor, 0x1F))
            maxLines = 1
        }
        dashboardPresetChip = chip
        titleLine.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 8f, 0f, 0f, 0f))
        titleCol.addView(titleLine, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        val statsLbl = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f)
            setTextColor(subColor)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        dashboardStatsLabel = statsLbl
        titleCol.addView(statsLbl, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 2f, 0f, 0f))
        headerRow.addView(titleCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 12, 0, 0, 0))
        card.addView(headerRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        val quotaHeader = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val qLeft = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f)
            setTextColor(subColor)
        }
        dashboardQuotaLabel = qLeft
        quotaHeader.addView(qLeft, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f))

        val qRight = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f)
            typeface = AndroidUtilities.bold()
            setTextColor(accentColor)
        }
        dashboardQuotaPercent = qRight
        quotaHeader.addView(qRight, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT))
        card.addView(quotaHeader, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 14f, 0f, 0f))

        val progressTrack = FrameLayout(ctx).apply {
            background = Theme.createRoundRectDrawable(dp(4f), trackColor)
            clipToOutline = true
        }
        val fill = View(ctx)
        dashboardProgressFill = fill
        progressTrack.addView(fill, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT.toFloat()))
        card.addView(progressTrack, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 7, 0f, 6f, 0f, 0f))

        val actionsRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        actionsRow.addView(
            buildDashboardButton(
                iconRes = R.drawable.msg_gallery,
                label = getString(R.string.WgVaultOpenGallery),
                bgColor = accentColor,
                fgColor = onAccentColor,
            ) {
                presentFragment(VaultViewerActivity())
            },
            LayoutHelper.createLinear(0, 38, 1f),
        )
        actionsRow.addView(
            buildDashboardButton(
                iconRes = R.drawable.msg_clearcache,
                label = getString(R.string.WgVaultDashboardCleanupBtn),
                bgColor = trackColor,
                fgColor = titleColor,
            ) {
                runCleanupAction()
            },
            LayoutHelper.createLinear(0, 38, 1f, 10, 0, 0, 0),
        )
        card.addView(actionsRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 14f, 0f, 0f))

        outer.addView(card, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT.toFloat()))
        dashboardRoot = outer
        updateDashboardContent(presetLabel)
        return outer
    }

    private fun buildDashboardButton(
        iconRes: Int,
        label: String,
        bgColor: Int,
        fgColor: Int,
        onClick: () -> Unit,
    ): View {
        val ctx = context ?: ApplicationLoader.applicationContext
        val btn = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(10f), 0, dp(10f), 0)
            val pressed = ColorUtils.blendARGB(bgColor, fgColor, 0.14f)
            background = Theme.createSimpleSelectorRoundRectDrawable(dp(10f), bgColor, pressed)
            setOnClickListener { onClick() }
        }
        val iv = ImageView(ctx).apply {
            setImageResource(iconRes)
            setColorFilter(fgColor, PorterDuff.Mode.SRC_IN)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
        }
        btn.addView(iv, LayoutHelper.createLinear(18, 18))
        val tv = TextView(ctx).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f)
            typeface = AndroidUtilities.bold()
            setTextColor(fgColor)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        btn.addView(tv, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 6f, 0f, 0f, 0f))
        return btn
    }

    private fun updateDashboardContent(presetLabel: String) {
        dashboardPresetChip?.text = presetLabel
        val sizeFormatted = AndroidUtilities.formatFileSize(lastBytesCount)
        dashboardStatsLabel?.text = if (statsText.isNotEmpty()) {
            statsText
        } else {
            formatString(R.string.WgVaultGalleryStats, lastFilesCount, sizeFormatted)
        }
        val quotaLabel = if (vaultMaxSizeGb <= 0) getString(R.string.WgVaultUnlimited) else formatString(R.string.WgVaultGbCount, vaultMaxSizeGb)
        dashboardQuotaLabel?.text = "${getString(R.string.WgVaultMaxSizeGb)}: $quotaLabel"

        val quotaBytes = if (vaultMaxSizeGb > 0) vaultMaxSizeGb.toLong() * 1024L * 1024L * 1024L else 0L
        val ratio = when {
            quotaBytes <= 0L -> if (lastBytesCount > 0L) 0.18f else 0f
            lastBytesCount <= 0L -> 0f
            else -> (lastBytesCount.toFloat() / quotaBytes.toFloat()).coerceIn(0.03f, 1f)
        }
        val pct = if (quotaBytes > 0L) ((lastBytesCount.toDouble() / quotaBytes.toDouble()) * 100.0).toInt().coerceIn(0, 100) else -1
        val accentColor = Theme.getColor(Theme.key_featuredStickers_addButton, resourceProvider)
        val warnColor = Theme.getColor(Theme.key_text_RedRegular, resourceProvider)
        val fillColor = if (pct >= 85) warnColor else accentColor
        dashboardQuotaPercent?.text = if (pct >= 0) "$pct%" else sizeFormatted
        dashboardQuotaPercent?.setTextColor(fillColor)

        dashboardProgressFill?.let { fill ->
            fill.background = Theme.createRoundRectDrawable(dp(4f), fillColor)
            val parent = fill.parent as? View
            val width = parent?.width ?: 0
            if (width > 0) {
                val targetW = if (ratio <= 0f) 0 else (width * ratio).toInt().coerceAtLeast(dp(6f))
                if (fill.layoutParams.width != targetW) {
                    fill.layoutParams.width = targetW
                    fill.requestLayout()
                }
            } else {
                fill.post {
                    val w = (fill.parent as? View)?.width ?: return@post
                    val targetW = if (ratio <= 0f) 0 else (w * ratio).toInt().coerceAtLeast(dp(6f))
                    fill.layoutParams.width = targetW
                    fill.requestLayout()
                }
            }
        }
    }

    private fun runCleanupAction() {
        VaultRotator.runRotation(currentAccount) { freed, deleted ->
            VaultManager.getInstance(currentAccount).pruneOrphanDatabaseEntries { orphans ->
                val totalDeleted = deleted + (orphans ?: 0)
                refreshStats()
                if (fragmentView != null) {
                    BulletinFactory.of(this).createSimpleBulletin(
                        R.raw.chats_infotip,
                        formatString(R.string.WgVaultCleanupResult, AndroidUtilities.formatFileSize(freed), totalDeleted),
                    ).show()
                }
            }
        }
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val presetLabels = arrayOf(
            getString(R.string.WgVaultPresetSmart),
            getString(R.string.WgVaultPresetDms),
            getString(R.string.WgVaultPresetAll),
            getString(R.string.WgVaultPresetSaver),
            getString(R.string.WgVaultPresetCustom),
        )
        val iconLabels = arrayOf(
            getString(R.string.WgDeletedMarkTrash),
            getString(R.string.WgDeletedMarkCross),
            getString(R.string.WgDeletedMarkEye),
        )
        val colorLabels = arrayOf(
            getString(R.string.WgDeletedMarkColorTheme),
            getString(R.string.WgDeletedMarkColorRed),
        )
        val archiverLabels = arrayOf(
            getString(R.string.WgVaultArchiverNewOnly),
            getString(R.string.WgVaultArchiverFullSync),
        )

        val presetName = presetLabels.getOrElse(vaultPreset) { presetLabels[0] }
        val dashboardItem = UItem.asCustom(VaultItem.DASHBOARD.id, getOrCreateDashboardView(presetName))
        dashboardItem.transparent = true
        items.add(dashboardItem)

        items.add(UItem.asHeader(getString(R.string.WgVaultPresetHeader)))
        items.add(
            uButton(
                VaultItem.PRESET,
                getString(R.string.WgVaultPreset),
                R.drawable.msg_folders,
                value = presetName,
                linkAlias = "vaultPreset",
            )
        )
        items.add(UItem.asShadow(getString(R.string.WgVaultInfo)))

        items.add(UItem.asHeader(getString(R.string.WgVaultCoreHeader)))
        items.add(uCheck(VaultItem.SAVE_ANTI_DELETE, getString(R.string.WgSaveAntiDeleteText), saveAntiDeleteText, getString(R.string.WgSaveAntiDeleteTextInfo), icon = R.drawable.msg_delete, linkAlias = "saveAntiDeleteText"))
        items.add(uCheck(VaultItem.SAVE_EDIT_HISTORY, getString(R.string.WgSaveEditHistory), saveEditHistory, getString(R.string.WgSaveEditHistoryInfo), icon = R.drawable.msg_log, linkAlias = "saveEditHistory"))
        items.add(uCheck(VaultItem.SHOW_EDIT_HISTORY_BTN, getString(R.string.WgShowEditHistoryButton), showEditHistoryButton, getString(R.string.WgShowEditHistoryButtonInfo), icon = R.drawable.msg_photoeditor, linkAlias = "showEditHistoryButton"))
        items.add(uCheck(VaultItem.HIGHLIGHT_DELETED, getString(R.string.WgHighlightDeletedMessages), highlightDeletedMessages, getString(R.string.WgHighlightDeletedMessagesInfo), icon = R.drawable.msg_stats, linkAlias = "highlightDeletedMessages"))
        if (highlightDeletedMessages) {
            items.add(uButton(VaultItem.DELETED_ICON, getString(R.string.WgDeletedMarkIcon), R.drawable.msg_delete, value = iconLabels.getOrElse(deletedMarkIcon) { iconLabels[0] }, linkAlias = "deletedMarkIcon"))
            items.add(uButton(VaultItem.DELETED_COLOR, getString(R.string.WgDeletedMarkColor), R.drawable.msg_photoeditor, value = colorLabels.getOrElse(deletedMarkColor) { colorLabels[0] }, linkAlias = "deletedMarkColor"))
            val opacityPercent = ((deletedMarkAlpha.coerceIn(25, 255) * 100f) / 255f).roundToInt()
            items.add(uButton(VaultItem.DELETED_OPACITY, getString(R.string.WgDeletedMarkOpacity), R.drawable.msg_stats, value = "$opacityPercent%", linkAlias = "deletedMarkAlpha"))
        }
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.WgVaultScopesHeader)))
        items.add(uCheck(VaultItem.SCOPE_DMS, getString(R.string.WgVaultScopeDms), vaultScopeDms, icon = R.drawable.msg_folders_private, linkAlias = "vaultScopeDms"))
        items.add(uCheck(VaultItem.SCOPE_GROUPS, getString(R.string.WgVaultScopeGroups), vaultScopeGroups, icon = R.drawable.msg_folders_groups, linkAlias = "vaultScopeGroups"))
        items.add(uCheck(VaultItem.SCOPE_CHANNELS, getString(R.string.WgVaultScopeChannels), vaultScopeChannels, icon = R.drawable.msg_folders_channels, linkAlias = "vaultScopeChannels"))
        items.add(uCheck(VaultItem.SCOPE_BOTS, getString(R.string.WgVaultScopeBots), vaultSaveForBots, icon = R.drawable.msg_folders_bots, linkAlias = "vaultSaveForBots"))
        items.add(uCheck(VaultItem.SCOPE_ARCHIVED, getString(R.string.WgVaultScopeArchived), vaultScopeArchived, icon = R.drawable.msg_folders_archive, linkAlias = "vaultScopeArchived"))
        items.add(uCheck(VaultItem.SCOPE_COMMENTS, getString(R.string.WgVaultScopeComments), vaultArchiveChannelComments, icon = R.drawable.msg_discussion, linkAlias = "vaultArchiveChannelComments"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.WgVaultMediaHeader)))
        items.add(uCheck(VaultItem.SAVE_PHOTOS, getString(R.string.WgVaultSavePhotos), vaultSavePhotos, icon = R.drawable.msg_photos, linkAlias = "vaultSavePhotos"))
        items.add(uCheck(VaultItem.SAVE_VIDEOS, getString(R.string.WgVaultSaveVideos), vaultSaveVideos, icon = R.drawable.msg_video, linkAlias = "vaultSaveVideos"))
        items.add(uCheck(VaultItem.SAVE_VOICE, getString(R.string.WgVaultSaveVoiceRounds), vaultSaveVoiceRounds, icon = R.drawable.msg_filled_data_music, linkAlias = "vaultSaveVoiceRounds"))
        items.add(uCheck(VaultItem.SAVE_FILES, getString(R.string.WgVaultSaveFiles), vaultSaveFiles, icon = R.drawable.msg_round_file_s, linkAlias = "vaultSaveFiles"))
        items.add(uCheck(VaultItem.AUTO_DOWNLOAD, getString(R.string.WgVaultAutoDownload), vaultAutoDownload, getString(R.string.WgVaultAutoDownloadInfo), icon = R.drawable.msg_download_settings, linkAlias = "vaultAutoDownload"))
        if (vaultAutoDownload) {
            items.add(uCheck(VaultItem.ONLY_WIFI, getString(R.string.WgVaultOnlyWifi), vaultAutoDownloadOnlyWifi, icon = R.drawable.msg_download_settings, linkAlias = "vaultAutoDownloadOnlyWifi"))
            val mbValue = if (vaultAutoDownloadMaxSizeMb <= 0) getString(R.string.WgVaultUnlimited) else "${vaultAutoDownloadMaxSizeMb} MB"
            items.add(uButton(VaultItem.MAX_SIZE_MB, getString(R.string.WgVaultMaxSizeMb), R.drawable.msg_download_settings, value = mbValue, linkAlias = "vaultMaxSizeMb"))
        }
        items.add(uCheck(VaultItem.BACKGROUND_ARCHIVER, getString(R.string.WgVaultBackgroundArchiver), vaultBackgroundArchiverEnabled, icon = R.drawable.msg_archive, linkAlias = "vaultBackgroundArchiverEnabled"))
        if (vaultBackgroundArchiverEnabled) {
            items.add(uButton(VaultItem.ARCHIVER_MODE, getString(R.string.WgVaultArchiverMode), R.drawable.msg_archive, value = archiverLabels.getOrElse(vaultBackgroundArchiverMode) { archiverLabels[0] }, linkAlias = "vaultArchiverMode"))
        }
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.WgVaultRetentionHeader)))
        val ttlVal = if (vaultTtlDays <= 0) getString(R.string.WgVaultTtlForever) else formatString(R.string.WgVaultDaysCount, vaultTtlDays)
        val gbVal = if (vaultMaxSizeGb <= 0) getString(R.string.WgVaultUnlimited) else formatString(R.string.WgVaultGbCount, vaultMaxSizeGb)
        items.add(uButton(VaultItem.TTL_DAYS, getString(R.string.WgVaultTtlDays), R.drawable.msg_autodelete, value = ttlVal, linkAlias = "vaultTtlDays"))
        items.add(uButton(VaultItem.MAX_SIZE_GB, getString(R.string.WgVaultMaxSizeGb), R.drawable.msg_stats, value = gbVal, linkAlias = "vaultMaxSizeGb"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.WgVaultToolsHeader)))
        items.add(uButton(VaultItem.OPEN_GALLERY, getString(R.string.WgVaultOpenGallery), R.drawable.msg_gallery, value = statsText, linkAlias = "vaultOpenGallery"))
        val excCount = VaultPreferences.getInstance(currentAccount).dialogsWithOverrides.size
        items.add(uButton(VaultItem.EXCEPTIONS, getString(R.string.WgVaultExceptions), R.drawable.msg_folders, value = excCount.toString(), linkAlias = "vaultExceptions"))
        items.add(uButton(VaultItem.DEEP_SCAN, getString(R.string.WgVaultDeepScan), R.drawable.msg_search, linkAlias = "vaultDeepScan"))
        items.add(uButton(VaultItem.EXPORT_ZIP, getString(R.string.WgVaultExportZip), R.drawable.msg_share, linkAlias = "vaultExportZip"))
        items.add(uButton(VaultItem.RUN_CLEANUP, getString(R.string.WgVaultRunCleanup), R.drawable.msg_clearcache, linkAlias = "vaultRunCleanup"))
        items.add(uButton(VaultItem.CLEAR_ALL, getString(R.string.WgVaultClearAll), R.drawable.msg_delete, red = true, linkAlias = "vaultClearAll"))
        items.add(UItem.asShadow())
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val id = item.id
        if (id <= 0 || id > VaultItem.entries.size) return
        val act = parentActivity ?: return
        when (VaultItem.entries[id - 1]) {
            VaultItem.DASHBOARD -> Unit
            VaultItem.PRESET -> {
                val labels = arrayOf<CharSequence>(
                    getString(R.string.WgVaultPresetSmart),
                    getString(R.string.WgVaultPresetDms),
                    getString(R.string.WgVaultPresetAll),
                    getString(R.string.WgVaultPresetSaver),
                )
                AlertDialog.Builder(act, resourceProvider)
                    .setTitle(getString(R.string.WgVaultPreset))
                    .setItems(labels) { _, which ->
                        VaultPreferences.applyPreset(which)
                        listView.adapter?.update(true)
                    }
                    .show()
            }
            VaultItem.SAVE_ANTI_DELETE -> {
                toggleBooleanSettingAndRefresh(item) { checked -> saveAntiDeleteText = checked }
            }
            VaultItem.SAVE_EDIT_HISTORY -> {
                toggleBooleanSettingAndRefresh(item) { checked -> saveEditHistory = checked }
            }
            VaultItem.SHOW_EDIT_HISTORY_BTN -> {
                toggleBooleanSettingAndRefresh(item) { checked -> showEditHistoryButton = checked }
            }
            VaultItem.HIGHLIGHT_DELETED -> {
                toggleBooleanSettingAndRefresh(item) { checked -> highlightDeletedMessages = checked }
            }
            VaultItem.DELETED_ICON -> {
                val labels = arrayOf<CharSequence>(
                    getString(R.string.WgDeletedMarkTrash),
                    getString(R.string.WgDeletedMarkCross),
                    getString(R.string.WgDeletedMarkEye),
                )
                AlertDialog.Builder(act, resourceProvider)
                    .setTitle(getString(R.string.WgDeletedMarkIcon))
                    .setItems(labels) { _, which ->
                        deletedMarkIcon = which
                        listView.adapter?.update(true)
                    }
                    .show()
            }
            VaultItem.DELETED_COLOR -> {
                val labels = arrayOf<CharSequence>(
                    getString(R.string.WgDeletedMarkColorTheme),
                    getString(R.string.WgDeletedMarkColorRed),
                )
                AlertDialog.Builder(act, resourceProvider)
                    .setTitle(getString(R.string.WgDeletedMarkColor))
                    .setItems(labels) { _, which ->
                        deletedMarkColor = which
                        listView.adapter?.update(true)
                    }
                    .show()
            }
            VaultItem.DELETED_OPACITY -> {
                val alphaVals = intArrayOf(255, 191, 128, 64)
                val labels = arrayOf<CharSequence>("100%", "75%", "50%", "25%")
                AlertDialog.Builder(act, resourceProvider)
                    .setTitle(getString(R.string.WgDeletedMarkOpacity))
                    .setItems(labels) { _, which ->
                        deletedMarkAlpha = alphaVals[which]
                        listView.adapter?.update(true)
                    }
                    .show()
            }
            VaultItem.SCOPE_DMS -> {
                markCustomAndRefresh(item) { checked -> vaultScopeDms = checked }
            }
            VaultItem.SCOPE_GROUPS -> {
                markCustomAndRefresh(item) { checked -> vaultScopeGroups = checked }
            }
            VaultItem.SCOPE_CHANNELS -> {
                markCustomAndRefresh(item) { checked -> vaultScopeChannels = checked }
            }
            VaultItem.SCOPE_BOTS -> {
                markCustomAndRefresh(item) { checked -> vaultSaveForBots = checked }
            }
            VaultItem.SCOPE_ARCHIVED -> {
                markCustomAndRefresh(item) { checked -> vaultScopeArchived = checked }
            }
            VaultItem.SCOPE_COMMENTS -> {
                markCustomAndRefresh(item) { checked -> vaultArchiveChannelComments = checked }
            }
            VaultItem.SAVE_PHOTOS -> {
                markCustomAndRefresh(item) { checked -> vaultSavePhotos = checked }
            }
            VaultItem.SAVE_VIDEOS -> {
                markCustomAndRefresh(item) { checked -> vaultSaveVideos = checked }
            }
            VaultItem.SAVE_VOICE -> {
                markCustomAndRefresh(item) { checked -> vaultSaveVoiceRounds = checked }
            }
            VaultItem.SAVE_FILES -> {
                markCustomAndRefresh(item) { checked -> vaultSaveFiles = checked }
            }
            VaultItem.AUTO_DOWNLOAD -> {
                toggleBooleanSettingAndRefresh(item) { checked -> vaultAutoDownload = checked }
            }
            VaultItem.ONLY_WIFI -> {
                toggleBooleanSettingAndRefresh(item) { checked -> vaultAutoDownloadOnlyWifi = checked }
            }
            VaultItem.MAX_SIZE_MB -> {
                val vals = intArrayOf(5, 20, 50, 100, 0)
                val labels = arrayOf<CharSequence>("5 MB", "20 MB", "50 MB", "100 MB", getString(R.string.WgVaultUnlimited))
                AlertDialog.Builder(act, resourceProvider)
                    .setTitle(getString(R.string.WgVaultMaxSizeMb))
                    .setItems(labels) { _, which ->
                        vaultAutoDownloadMaxSizeMb = vals[which]
                        vaultPreset = VaultPolicy.PRESET_CUSTOM
                        listView.adapter?.update(true)
                    }
                    .show()
            }
            VaultItem.BACKGROUND_ARCHIVER -> {
                toggleBooleanSettingAndRefresh(item) { checked ->
                    vaultBackgroundArchiverEnabled = checked
                    if (checked && vaultBackgroundArchiverActivationTime == 0L) {
                        vaultBackgroundArchiverActivationTime = System.currentTimeMillis() / 1000L
                    }
                    if (checked && vaultBackgroundArchiverMode == VaultPolicy.ARCHIVER_FULL_SYNC) {
                        BackgroundArchiver.getInstance(currentAccount).triggerSync(true)
                    }
                }
            }
            VaultItem.ARCHIVER_MODE -> {
                val labels = arrayOf<CharSequence>(
                    getString(R.string.WgVaultArchiverNewOnly),
                    getString(R.string.WgVaultArchiverFullSync),
                )
                AlertDialog.Builder(act, resourceProvider)
                    .setTitle(getString(R.string.WgVaultArchiverMode))
                    .setItems(labels) { _, which ->
                        vaultBackgroundArchiverMode = which
                        if (vaultBackgroundArchiverEnabled && which == VaultPolicy.ARCHIVER_FULL_SYNC) {
                            BackgroundArchiver.getInstance(currentAccount).triggerSync(true)
                        }
                        listView.adapter?.update(true)
                    }
                    .show()
            }
            VaultItem.TTL_DAYS -> {
                val vals = intArrayOf(0, 7, 30, 60, 90)
                val labels = arrayOf<CharSequence>(
                    getString(R.string.WgVaultTtlForever),
                    formatString(R.string.WgVaultDaysCount, 7),
                    formatString(R.string.WgVaultDaysCount, 30),
                    formatString(R.string.WgVaultDaysCount, 60),
                    formatString(R.string.WgVaultDaysCount, 90),
                )
                AlertDialog.Builder(act, resourceProvider)
                    .setTitle(getString(R.string.WgVaultTtlDays))
                    .setItems(labels) { _, which ->
                        vaultTtlDays = vals[which]
                        listView.adapter?.update(true)
                    }
                    .show()
            }
            VaultItem.MAX_SIZE_GB -> {
                val vals = intArrayOf(0, 2, 5, 10, 20)
                val labels = arrayOf<CharSequence>(
                    getString(R.string.WgVaultUnlimited),
                    formatString(R.string.WgVaultGbCount, 2),
                    formatString(R.string.WgVaultGbCount, 5),
                    formatString(R.string.WgVaultGbCount, 10),
                    formatString(R.string.WgVaultGbCount, 20),
                )
                AlertDialog.Builder(act, resourceProvider)
                    .setTitle(getString(R.string.WgVaultMaxSizeGb))
                    .setItems(labels) { _, which ->
                        vaultMaxSizeGb = vals[which]
                        listView.adapter?.update(true)
                    }
                    .show()
            }
            VaultItem.OPEN_GALLERY -> presentFragment(VaultViewerActivity())
            VaultItem.EXCEPTIONS -> presentFragment(VaultExceptionsActivity())
            VaultItem.DEEP_SCAN -> {
                val limits = intArrayOf(500, 1000, 5000, 0)
                val labels = arrayOf<CharSequence>(
                    getString(R.string.WgVaultScan500),
                    getString(R.string.WgVaultScan1000),
                    getString(R.string.WgVaultScan5000),
                    getString(R.string.WgVaultScanAll),
                )
                AlertDialog.Builder(act, resourceProvider)
                    .setTitle(getString(R.string.WgVaultDeepScan))
                    .setItems(labels) { _, which ->
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip, getString(R.string.WgVaultScanStarted)).show()
                        BackgroundArchiver.getInstance(currentAccount).forceDeepScanAll(limits[which]) { prog ->
                            if (prog != null && prog.completed) {
                                refreshStats()
                                if (fragmentView != null) {
                                    BulletinFactory.of(this).createSimpleBulletin(
                                        R.raw.chats_infotip,
                                        formatString(R.string.WgVaultScanDone, prog.mediaEnqueued),
                                    ).show()
                                }
                            }
                        }
                    }
                    .show()
            }
            VaultItem.EXPORT_ZIP -> exportAllToZip()
            VaultItem.RUN_CLEANUP -> runCleanupAction()
            VaultItem.CLEAR_ALL -> {
                val msg = if (lastFilesCount > 0) {
                    formatString(R.string.WgVaultClearConfirmDetailed, lastFilesCount, AndroidUtilities.formatFileSize(lastBytesCount))
                } else {
                    getString(R.string.WgVaultClearConfirm)
                }
                AlertDialog.Builder(act, resourceProvider)
                    .setTitle(getString(R.string.WgVaultClearAll))
                    .setMessage(msg)
                    .setPositiveButton(getString(R.string.Delete)) { _: DialogInterface?, _: Int ->
                        VaultManager.getInstance(currentAccount).clearVault(0L) {
                            refreshStats()
                            if (fragmentView != null) {
                                BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, getString(R.string.WgLogsCleared)).show()
                            }
                        }
                    }
                    .setNegativeButton(getString(R.string.Cancel), null)
                    .show()
            }
        }
    }

    private inline fun markCustomAndRefresh(item: UItem, crossinline setter: (Boolean) -> Unit) {
        vaultPreset = VaultPolicy.PRESET_CUSTOM
        toggleBooleanSettingAndRefresh(item) { checked ->
            setter(checked)
        }
    }

    private fun exportAllToZip() {
        val vault = VaultManager.getInstance(currentAccount)
        vault.getVaultRecords(0L) { records ->
            val files = ArrayList<File>()
            records?.forEach { rec ->
                val f = File(rec.vaultPath)
                if (f.exists() && f.length() > 0L) {
                    files.add(f)
                }
            }
            if (files.isEmpty()) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.WgVaultEmpty)).show()
                return@getVaultRecords
            }
            val act = parentActivity ?: return@getVaultRecords
            val outDir = act.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: File(ApplicationLoader.getFilesDirFixed(), "exports").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val destZip = File(outDir, "wickedgram_vault_$stamp.zip")
            vault.exportVaultToZip(destZip, files, null) { outFile ->
                if (outFile == null || !outFile.exists()) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.WgAvatarHistorySaveFailed)).show()
                    return@exportVaultToZip
                }
                BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip, formatString(R.string.WgVaultZipExported, outFile.name)).show()
                try {
                    val uri = FileProvider.getUriForFile(act, "${ApplicationLoader.getApplicationId()}.provider", outFile)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/zip"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    act.startActivity(Intent.createChooser(intent, getString(R.string.WgVaultExportZip)))
                } catch (e: Exception) {
                    FileLog.e(e)
                }
            }
        }
    }
}
