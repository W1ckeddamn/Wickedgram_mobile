package com.exteragram.messenger.utils.media;

import com.exteragram.messenger.utils.chats.ChatSendPolicy;
import com.exteragram.messenger.utils.text.UnsupportedMessageFormatter;

public final class Batch2MediaTest {

    public static final class DummyMediaUnsupported {
        public static final int constructor = 0x9f84f49e;
    }

    public static final class DummyMessage {
        public static final int constructor = 0x9815cec8;
    }

    private static int passed = 0;

    private static void check(boolean cond, String label) {
        if (!cond) {
            throw new AssertionError("Assertion failed: " + label);
        }
        passed++;
    }

    private static void eq(Object actual, Object expected, String label) {
        if (actual == null ? expected != null : !actual.equals(expected)) {
            throw new AssertionError("Assertion failed [" + label + "]: expected=" + expected + ", actual=" + actual);
        }
        passed++;
    }

    public static void main(String[] args) {
        // CAM19: shouldSendVideoAsDocument (tri-state + Stealth lock)
        check(!ChatSendPolicy.shouldSendVideoAsDocument(true, false, ChatSendPolicy.VIDEO_DOC_DEFAULT), "video doc global off");
        check(ChatSendPolicy.shouldSendVideoAsDocument(true, true, ChatSendPolicy.VIDEO_DOC_DEFAULT), "video doc global on");
        check(ChatSendPolicy.shouldSendVideoAsDocument(true, false, ChatSendPolicy.VIDEO_DOC_ALWAYS), "video doc per-chat always");
        check(!ChatSendPolicy.shouldSendVideoAsDocument(true, true, ChatSendPolicy.VIDEO_DOC_NEVER), "video doc per-chat never");
        check(!ChatSendPolicy.shouldSendVideoAsDocument(false, true, ChatSendPolicy.VIDEO_DOC_ALWAYS), "video doc locked stealth");

        // MUS10: isAutoplayAllowed (voice / round / music split + Stealth lock restores true)
        check(ChatSendPolicy.isAutoplayAllowed(true, false, true, true, false, false), "autoplay voice on");
        check(!ChatSendPolicy.isAutoplayAllowed(true, false, true, false, true, true), "autoplay voice off");
        check(ChatSendPolicy.isAutoplayAllowed(true, true, false, false, true, false), "autoplay round on");
        check(!ChatSendPolicy.isAutoplayAllowed(true, true, false, true, false, true), "autoplay round off");
        check(ChatSendPolicy.isAutoplayAllowed(true, false, false, false, false, true), "autoplay music on");
        check(!ChatSendPolicy.isAutoplayAllowed(true, false, false, true, true, false), "autoplay music off");
        check(ChatSendPolicy.isAutoplayAllowed(false, true, false, false, false, false), "autoplay unlocked=false restores stock true");
        check(ChatSendPolicy.isAutoplayAllowed(false, false, false, false, false, false), "autoplay music unlocked=false restores stock true");

        // PRIV24: StickerOwnerExtractor (64-bit heuristic + _by_ fallback)
        long highId = (123456789L << 32);
        eq(StickerOwnerExtractor.extractOwnerId(highId), 123456789L, "extractOwnerId basic");
        long bit31Id = ((0x00000001L) << 32) | (0x3fL << 16);
        eq(StickerOwnerExtractor.extractOwnerId(bit31Id), 1L | 0x80000000L, "extractOwnerId bit 31 heuristic");
        long extra32Id = (5L << 32) | (1L << 24);
        eq(StickerOwnerExtractor.extractOwnerId(extra32Id), 5L + 0x100000000L, "extractOwnerId upper offset heuristic");
        eq(StickerOwnerExtractor.extractByUsername("Animals_by_fStikBot"), "fStikBot", "extractByUsername standard");
        eq(StickerOwnerExtractor.extractByUsername("Pack_BY_My_Bot_1"), "My_Bot_1", "extractByUsername uppercase separator");
        check(StickerOwnerExtractor.extractByUsername("PlainPackName") == null, "extractByUsername missing");
        check(StickerOwnerExtractor.extractByUsername("Bad_by_user-name") == null, "extractByUsername invalid chars rejected");
        StickerOwnerExtractor.Resolution res = StickerOwnerExtractor.resolve(highId, "CoolPack_by_CreatorBot");
        eq(res.ownerId, 123456789L, "resolve ownerId");
        eq(res.fallbackUsername, "CreatorBot", "resolve fallbackUsername");

        // SYS13: UnsupportedMessageFormatter
        eq(UnsupportedMessageFormatter.resolveConstructorId(new DummyMediaUnsupported()), 0x9f84f49e, "resolveConstructorId media");
        String summary = UnsupportedMessageFormatter.formatFromObjects(
                new DummyMessage(),
                0x42,
                new DummyMediaUnsupported(),
                null);
        eq(summary, "[class=DummyMessage, constructor=0x9f84f49e, flags=0x42, media=DummyMediaUnsupported]", "formatFromObjects media");
        String noMediaAction = UnsupportedMessageFormatter.formatTechnicalSummary("TL_messageService", 0x9815cec8, 0, null, null);
        eq(noMediaAction, "[class=TL_messageService, constructor=0x9815cec8, flags=0x0, media=none, action=none]", "formatTechnicalSummary empty");

        System.out.println("Batch 2 core: " + passed + " behavioral assertions passed");
    }
}
