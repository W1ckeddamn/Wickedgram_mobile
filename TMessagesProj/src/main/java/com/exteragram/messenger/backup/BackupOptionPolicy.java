package com.exteragram.messenger.backup;

import com.exteragram.messenger.ghost.GhostPolicy;
import com.exteragram.messenger.simulator.ActivitySimulatorPolicy;
import com.exteragram.messenger.vault.ChatLockPolicy;
import com.exteragram.messenger.vault.VaultPolicy;

/** Numeric user options checked on both export and import, after key and type validation. */
final class BackupOptionPolicy {
    /** All bits of ExportSettings.types and ExportSettings.MediaSettings.types. */
    static final int EXPORT_CHAT_TYPES = 0x1fff;
    static final int EXPORT_MEDIA_TYPES = 0x7f;
    /** Number of QuickActions.Action entries. */
    static final int QUICK_ACTIONS = 5;
    static final long MAX_EXPORT_FILE_SIZE = 4000L * 1024 * 1024;

    private BackupOptionPolicy() {}

    static boolean acceptsLong(String key, long value) {
        return key.equals("exportSizeLimit") && value > 0 && value <= MAX_EXPORT_FILE_SIZE;
    }

    /** Settings that delete Vault files; a backup must not apply them to an archive that already has files. */
    static boolean deletesArchive(String key) {
        return key.equals("vaultTtlDays") || key.equals("vaultMaxSizeGb");
    }

    static boolean acceptsInteger(String key, int value) {
        return switch (key) {
            case "inlineAngleUnit" -> value == 0 || value == 1;
            case "tabCounterMode", "defaultProfileTab", "headerBlurStyle", "inlineMeasureSystem",
                 "lyricsProgress", "lyricsSubtitle", "playerMode" -> value >= 0 && value <= 2;
            case "exportFormat" -> value >= 0 && value <= 4;
            case "folderSwipeShrink" -> value >= 2 && value <= 20;
            case "hapticStrength" -> value >= 25 && value <= 150;
            case "glassBubblesTransparency" -> value >= 10 && value <= 90;
            case "loaderRingThickness" -> value >= 2 && value <= 8;
            case "folderSwipeSpring", "deletedMarkColor", "vaultBackgroundArchiverMode" -> value == 0 || value == 1;
            case "chatBoxStyle", "photoMaxResolution", "deletedMarkIcon" -> value >= 0 && value <= 2;
            case "vaultPreset" -> value >= VaultPolicy.PRESET_SMART && value <= VaultPolicy.PRESET_CUSTOM;
            case "deletedMarkAlpha" -> value >= 25 && value <= 255;
            case "vaultAutoDownloadMaxSizeMb" -> value >= 0 && value <= 100;
            // An undecided limit is not a choice, so it never travels in a backup.
            case "vaultTtlDays", "vaultMaxSizeGb" -> value >= 0 && value <= 365;
            case "exportTypes", "exportFullChats" -> value >= 0 && value <= EXPORT_CHAT_TYPES;
            case "exportMediaTypes" -> value >= 0 && value <= EXPORT_MEDIA_TYPES;
            case "quickActions" -> value >= 0 && value < 1 << QUICK_ACTIONS;
            case "mediaGlow" -> value >= 0 && value <= 3;
            case "selectionAnimationSpeed" -> value >= 0 && value <= 4;
            case "ghostStories" -> value == GhostPolicy.normalizeStoriesMode(value);
            case "simQuickDuration" -> ActivitySimulatorPolicy.durationIndex(value) >= 0;
            case "lockGraceSeconds" -> value == ChatLockPolicy.sanitizeGrace(value);
            default -> false;
        };
    }

    // TabletSplitUiHelper caps the fraction at 60% and applies device-specific pane minima.
    static boolean acceptsTabletFraction(float value) {
        return value > 0f && value <= 0.6f;
    }
}
