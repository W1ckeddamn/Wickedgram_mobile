package com.exteragram.messenger.backup;

import java.util.Set;

public final class BackupOptionPolicyTest {
    private static int checks;

    public static void main(String[] args) {
        range("tabCounterMode", 2);
        range("defaultProfileTab", 2);
        range("headerBlurStyle", 2);
        range("selectionAnimationSpeed", 4);
        range("mediaGlow", 3);
        range("ghostStories", 2);
        range("lyricsProgress", 2);
        range("lyricsSubtitle", 2);
        range("playerMode", 2);
        range("inlineMeasureSystem", 2);
        range("inlineAngleUnit", 1);
        range("exportFormat", 4);
        range("folderSwipeSpring", 1);
        range("deletedMarkColor", 1);
        range("vaultBackgroundArchiverMode", 1);
        range("chatBoxStyle", 2);
        range("photoMaxResolution", 2);
        range("deletedMarkIcon", 2);
        range("vaultPreset", 4);
        range("vaultAutoDownloadMaxSizeMb", 100);
        range("vaultTtlDays", 365);
        range("vaultMaxSizeGb", 365);
        range("exportTypes", 0x1fff);
        range("exportFullChats", 0x1fff);
        range("exportMediaTypes", 0x7f);
        bounds("folderSwipeShrink", 2, 20);
        bounds("hapticStrength", 25, 150);
        bounds("glassBubblesTransparency", 10, 90);
        bounds("loaderRingThickness", 2, 8);
        bounds("deletedMarkAlpha", 25, 255);
        longs();

        // These options store actual units, not selector positions or arbitrary durations.
        choices("simQuickDuration", Set.of(15, 30, 60, 120, 240, 480));
        choices("lockGraceSeconds", Set.of(0, 60, 300, 900, 3600));
        for (String key : new String[]{"", "unknown", "playerMode ", "ghoststories", "simDuration",
                "updateScheduleTimestamp", "logRetentionDays", "tabletLeftFraction"}) {
            test(key, 0, false);
            test(key, 1, false);
        }
        for (float fraction : new float[]{0.01f, 0.35f, 0.6f}) {
            assert BackupOptionPolicy.acceptsTabletFraction(fraction) : fraction;
            checks++;
        }
        for (float fraction : new float[]{-1f, 0f, Math.nextUp(0.6f), 1f, Float.NaN,
                Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY}) {
            assert !BackupOptionPolicy.acceptsTabletFraction(fraction) : fraction;
            checks++;
        }
        System.out.println("Backup option validation passed (" + checks + " checks)");
    }

    private static void range(String key, int max) {
        test(key, Integer.MIN_VALUE, false);
        test(key, -1, false);
        for (int i = 0; i <= max; i++) test(key, i, true);
        test(key, max + 1, false);
        test(key, Integer.MAX_VALUE, false);
    }

    private static void bounds(String key, int min, int max) {
        for (int n = min - 2; n <= max + 2; n++) test(key, n, n >= min && n <= max);
        test(key, Integer.MIN_VALUE, false);
        test(key, Integer.MAX_VALUE, false);
    }

    private static void longs() {
        long max = 4000L * 1024 * 1024;
        assert BackupOptionPolicy.acceptsLong("exportSizeLimit", 1) && BackupOptionPolicy.acceptsLong("exportSizeLimit", max);
        assert !BackupOptionPolicy.acceptsLong("exportSizeLimit", 0) && !BackupOptionPolicy.acceptsLong("exportSizeLimit", max + 1);
        assert !BackupOptionPolicy.acceptsLong("vaultBackgroundArchiverActivationTime", 1);
        assert BackupOptionPolicy.deletesArchive("vaultTtlDays") && BackupOptionPolicy.deletesArchive("vaultMaxSizeGb");
        assert !BackupOptionPolicy.deletesArchive("vaultPreset");
        checks += 5;
    }

    private static void choices(String key, Set<Integer> values) {
        for (int n = -1; n <= 3601; n++) test(key, n, values.contains(n));
        test(key, Integer.MIN_VALUE, false);
        test(key, Integer.MAX_VALUE, false);
    }

    private static void test(String key, int n, boolean expected) {
        assert BackupOptionPolicy.acceptsInteger(key, n) == expected : key + "=" + n;
        checks++;
    }
}
