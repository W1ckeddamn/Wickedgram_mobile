package com.exteragram.messenger.backup;

import com.exteragram.messenger.ghost.GhostPolicy;
import com.exteragram.messenger.simulator.ActivitySimulatorPolicy;
import com.exteragram.messenger.vault.ChatLockPolicy;

/** Numeric user options checked on both export and import, after key and type validation. */
final class BackupOptionPolicy {
    private BackupOptionPolicy() {}

    static boolean acceptsInteger(String key, int value) {
        return switch (key) {
            case "inlineAngleUnit" -> value == 0 || value == 1;
            case "tabCounterMode", "defaultProfileTab", "headerBlurStyle", "inlineMeasureSystem",
                 "lyricsProgress", "lyricsSubtitle", "playerMode", "exportFormat" -> value >= 0 && value <= 2;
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
