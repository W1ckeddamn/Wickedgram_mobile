import com.exteragram.messenger.vault.EditDiffModel;
import com.exteragram.messenger.vault.StealthPolicy;
import com.exteragram.messenger.vault.VaultPolicy;
import com.exteragram.messenger.vault.VaultPolicy.ChatKind;
import com.exteragram.messenger.vault.VaultPolicy.ChatOverride;
import com.exteragram.messenger.vault.VaultPolicy.MediaKind;
import com.exteragram.messenger.vault.VaultPolicy.PolicyConfig;
import com.exteragram.messenger.vault.VaultPolicy.VaultFileMeta;

import java.util.Arrays;
import java.util.List;

public final class VaultCoreTest {

    private static int checks = 0;

    public static void main(String[] args) {
        testPresetsAndScopes();
        testOverridesAndWifiAndSize();
        testRotationTtlAndQuota();
        testEditDiffModel();
        testStealthPolicy();
        System.out.println("Vault core: " + checks + " behavioral assertions passed");
    }

    private static void testPresetsAndScopes() {
        PolicyConfig smart = VaultPolicy.configForPreset(VaultPolicy.PRESET_SMART);
        check(VaultPolicy.isAntiDeleteActive(smart, null, ChatKind.DM, false, false), true, "Smart enables DM");
        check(VaultPolicy.isAntiDeleteActive(smart, null, ChatKind.GROUP, false, false), true, "Smart enables Group");
        check(VaultPolicy.isAntiDeleteActive(smart, null, ChatKind.CHANNEL, false, false), false, "Smart skips Channel");
        check(VaultPolicy.isAntiDeleteActive(smart, null, ChatKind.BOT, false, false), false, "Smart skips Bot");
        check(VaultPolicy.isAntiDeleteActive(smart, null, ChatKind.DM, true, false), false, "Smart skips Archived by default");

        smart.archiveChannelComments = true;
        check(VaultPolicy.isAntiDeleteActive(smart, null, ChatKind.CHANNEL, false, true), true, "Channel comments included when enabled");
        check(VaultPolicy.canVaultMedia(smart, null, ChatKind.GROUP, MediaKind.PHOTO, 1024L, false, true, true), true, "Channel comments media vaulted when enabled");

        PolicyConfig dmsOnly = VaultPolicy.configForPreset(VaultPolicy.PRESET_DMS_ONLY);
        dmsOnly.archiveChannelComments = true;
        check(VaultPolicy.isAntiDeleteActive(dmsOnly, null, ChatKind.GROUP, false, true), true, "Channel comments work even when scopeGroups is off");
        check(VaultPolicy.canVaultMedia(dmsOnly, null, ChatKind.GROUP, MediaKind.PHOTO, 1024L, false, true, true), true, "Channel comments media work when scopeGroups is off");
    }

    private static void testOverridesAndWifiAndSize() {
        PolicyConfig saver = VaultPolicy.configForPreset(VaultPolicy.PRESET_STORAGE_SAVER);
        // Sticker always excluded
        check(VaultPolicy.canVaultMedia(saver, null, ChatKind.DM, MediaKind.STICKER, 1024L, false, false, true), false, "Sticker never vaulted");
        // Video disabled by Storage Saver, Photo > 5MB rejected
        check(VaultPolicy.canVaultMedia(saver, null, ChatKind.DM, MediaKind.VIDEO, 1024L, false, false, true), false, "Saver rejects video globally");
        check(VaultPolicy.canVaultMedia(saver, null, ChatKind.DM, MediaKind.PHOTO, 6L * 1024 * 1024, false, false, true), false, "Saver 5MB cap enforced");
        check(VaultPolicy.canVaultMedia(saver, null, ChatKind.DM, MediaKind.PHOTO, 2L * 1024 * 1024, false, false, true), true, "Saver allows 2MB photo");

        // Per-chat ALWAYS override rescues channel & video up to override size, unless Wi-Fi lock blocks
        ChatOverride always = new ChatOverride();
        always.mode = VaultPolicy.MODE_ALWAYS;
        always.allowVideo = true;
        always.maxSizeMb = 20;
        check(VaultPolicy.isAntiDeleteActive(saver, always, ChatKind.CHANNEL, true, false), true, "ALWAYS overrides channel+archived");
        check(VaultPolicy.canVaultMedia(saver, always, ChatKind.CHANNEL, MediaKind.VIDEO, 15L * 1024 * 1024, true, false, true), true, "ALWAYS allows 15MB video");

        saver.onlyWifi = true;
        check(VaultPolicy.canVaultMedia(saver, always, ChatKind.CHANNEL, MediaKind.VIDEO, 15L * 1024 * 1024, true, false, false), false, "Wi-Fi guard still blocks on cellular");

        ChatOverride never = new ChatOverride();
        never.mode = VaultPolicy.MODE_NEVER;
        check(VaultPolicy.isAntiDeleteActive(saver, never, ChatKind.DM, false, false), false, "NEVER blocks DM anti-delete");
        check(VaultPolicy.canVaultMedia(saver, never, ChatKind.DM, MediaKind.PHOTO, 1024L, false, false, true), false, "NEVER blocks DM vault");
    }

    private static void testRotationTtlAndQuota() {
        check(VaultPolicy.initialMaxSizeGb(VaultPolicy.LIMIT_UNDECIDED, true), 2, "New installation gets the default limit");
        check(VaultPolicy.initialMaxSizeGb(VaultPolicy.LIMIT_UNDECIDED, false), VaultPolicy.LIMIT_UNDECIDED, "Existing archive waits for an answer");
        check(VaultPolicy.initialMaxSizeGb(0, true), 0, "Chosen unlimited is kept");
        check(VaultPolicy.computeRotationDeletions(Arrays.asList(new VaultFileMeta("a", 9L << 30, 1L, false)), 2L, 0, VaultPolicy.LIMIT_UNDECIDED).size(), 0, "Undecided limit deletes nothing");
        long day = 24L * 3600L * 1000L;
        long now = 100L * day;
        VaultFileMeta oldUnprotected = new VaultFileMeta("old.jpg", 600L * 1024 * 1024, now - 10 * day, false);
        VaultFileMeta oldProtected = new VaultFileMeta("prot.jpg", 900L * 1024 * 1024, now - 20 * day, true);
        VaultFileMeta midUnprotected = new VaultFileMeta("mid.mp4", 700L * 1024 * 1024, now - 2 * day, false);
        VaultFileMeta newUnprotected = new VaultFileMeta("new.mp4", 600L * 1024 * 1024, now - day, false);

        // TTL=7d removes oldUnprotected; remaining sum = 900 + 700 + 600 = 2200MB > 1GB (1024MB)
        // Quota 1GB evicts midUnprotected (700MB) leaving 1500MB, then evicts newUnprotected (600MB) leaving 900MB <= 1024MB, NEVER touching oldProtected!
        List<VaultFileMeta> deletions = VaultPolicy.computeRotationDeletions(
                Arrays.asList(oldUnprotected, oldProtected, midUnprotected, newUnprotected),
                now,
                7,
                1
        );
        check(deletions.size(), 3, "TTL + Quota evicts 3 unprotected files, preserves protected");
        for (VaultFileMeta d : deletions) {
            check("prot.jpg".equals(d.name), false, "Protected file is never evicted");
        }
    }

    private static void testEditDiffModel() {
        check(EditDiffModel.resolveOldVersionDate(1000, 900, 1000), 999, "Equal version dates disambiguated cleanly");
        check(EditDiffModel.isMeaningfulEdit("hi", "hi", 10, 10, true, false, false), false, "No-op update ignored");
        check(EditDiffModel.isMeaningfulEdit("hi", "hello", 10, 10, true, false, false), true, "Text edit detected");
        check(EditDiffModel.isMeaningfulEdit("hi", "hi", 10, 10, false, true, true), true, "Replaced media detected");

        List<EditDiffModel.DiffSegment> segs = EditDiffModel.computeWordDiff("hello old world", "hello new bright world");
        StringBuilder reconstructedOld = new StringBuilder();
        StringBuilder reconstructedNew = new StringBuilder();
        int deletes = 0;
        int inserts = 0;
        for (EditDiffModel.DiffSegment seg : segs) {
            if (seg.kind != EditDiffModel.KIND_INSERT) reconstructedOld.append(seg.text);
            if (seg.kind != EditDiffModel.KIND_DELETE) reconstructedNew.append(seg.text);
            if (seg.kind == EditDiffModel.KIND_DELETE) deletes++;
            if (seg.kind == EditDiffModel.KIND_INSERT) inserts++;
        }
        check(reconstructedOld.toString(), "hello old world", "Word diff preserves old string");
        check(reconstructedNew.toString(), "hello new bright world", "Word diff preserves new string");
        check(deletes > 0 && inserts > 0, true, "Word diff emits delete & insert segments");
    }

    private static void testStealthPolicy() {
        // Locked Stealth build (stealthBuild=true, stealthUnlocked=false)
        check(StealthPolicy.isMasked(true, false), true, "Locked stealth build is masked");
        check(StealthPolicy.isMasked(true, true), false, "Unlocked stealth build is not masked");
        check(StealthPolicy.isMasked(false, false), false, "Non-stealth build is never masked");

        // Anti-delete: captures silently when locked, hidden from chat UI until unlocked
        check(StealthPolicy.shouldCaptureAntiDelete(true), true, "Anti-delete captures silently while locked");
        check(StealthPolicy.shouldCaptureAntiDelete(false), false, "Anti-delete respects disabled chat");
        check(StealthPolicy.shouldKeepDeletedVisibleInChat(true, false, true), false, "Locked stealth hides deleted msgs in chat");
        check(StealthPolicy.shouldKeepDeletedVisibleInChat(true, true, true), true, "Unlocked stealth shows deleted msgs in chat");
        check(StealthPolicy.shouldShowDeletedHighlight(true, false, true), false, "Locked stealth hides deleted badge");
        check(StealthPolicy.shouldShowDeletedHighlight(true, true, true), true, "Unlocked stealth shows deleted badge");

        // View-once / TTL media: visually burns in locked stealth while silently archiving into Vault
        check(StealthPolicy.shouldKeepSecretMediaInUi(true, false, true), false, "Locked stealth burns TTL visually");
        check(StealthPolicy.shouldArchiveSecretMediaSilently(true, false), true, "Locked stealth still archives TTL via keepSecretMedia");
        check(StealthPolicy.shouldArchiveSecretMediaSilently(false, true), true, "Locked stealth still archives TTL via antiDelete");
        check(StealthPolicy.shouldArchiveSecretMediaSilently(false, false), false, "Disabled capture does not archive TTL");
        check(StealthPolicy.shouldKeepSecretMediaInUi(true, true, true), true, "Unlocked stealth keeps TTL alive visually");

        // Hardening vs visual giveaways on lock screen / viewers
        check(StealthPolicy.shouldAllowSecretScreenshots(true, false, true), false, "Locked stealth restores FLAG_SECURE");
        check(StealthPolicy.shouldBypassContentProtection(true, false, true), false, "Locked stealth enforces noforwards");
        check(StealthPolicy.shouldShufflePinButtons(true, false, true), false, "Locked stealth keeps standard keypad");
        check(StealthPolicy.shouldShowBadPinToast(true, false, true), false, "Locked stealth suppresses custom PIN toasts");
        check(StealthPolicy.shouldKeepDuressArmed(true, false), true, "Duress PIN remains armed while stealth locked");
        check(StealthPolicy.shouldKeepDuressArmed(false, true), true, "Kaboom wipe remains armed while stealth locked");
    }

    private static void check(Object actual, Object expected, String msg) {
        if (actual == null ? expected != null : !actual.equals(expected)) {
            throw new AssertionError(msg + ": expected=[" + expected + "] actual=[" + actual + "]");
        }
        checks++;
    }
}
