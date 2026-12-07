package com.exteragram.messenger.utils.text;

import com.exteragram.messenger.utils.chats.ChatSendPolicy;

import java.util.Arrays;
import java.util.List;

public final class Batch1TextTest {

    private static int checks = 0;

    public static void main(String[] args) {
        testSocialLinkFixer();
        testMarkdownFormatter();
        testJsonPrettyPrinter();
        testChatSendPolicy();
        System.out.println("Batch 1 core: " + checks + " behavioral assertions passed");
    }

    private static void testSocialLinkFixer() {
        check(SocialLinkFixer.rewriteText("Look https://x.com/user/status/123?s=20!"),
                "Look https://fixupx.com/user/status/123?s=20!", "Rewrites x.com status URL preserving query & trailing punct");
        check(SocialLinkFixer.rewriteText("https://mobile.twitter.com/a/status/42"),
                "https://fxtwitter.com/a/status/42", "Rewrites mobile.twitter.com status");
        check(SocialLinkFixer.rewriteText("https://x.com/home"),
                "https://x.com/home", "Leaves non-status x.com path untouched");
        check(SocialLinkFixer.rewriteText("https://www.instagram.com/reel/AbCd123/"),
                "https://ddinstagram.com/reel/AbCd123/", "Rewrites Instagram reel");
        check(SocialLinkFixer.rewriteText("https://vt.tiktok.com/ZS999/"),
                "https://vxtiktok.com/ZS999/", "Rewrites TikTok short link");
        check(SocialLinkFixer.rewriteText("https://www.pixiv.net/en/artworks/987654"),
                "https://phixiv.net/en/artworks/987654", "Rewrites Pixiv artwork");
        check(SocialLinkFixer.rewriteText("https://example.com/status/1"),
                "https://example.com/status/1", "Leaves unrelated domains untouched");
        java.util.List<SocialLinkFixer.TextEntityRange> ranges = Arrays.asList(
                new SocialLinkFixer.TextEntityRange(0, 26),
                new SocialLinkFixer.TextEntityRange(27, 4)
        );
        String shifted = SocialLinkFixer.rewriteTextWithEntities("https://x.com/u/status/123 bold", ranges);
        check(shifted, "https://fixupx.com/u/status/123 bold", "Shifts URL + trailing entity offsets accurately");
        check(ranges.get(0).length, 31, "URL entity length expanded by +5");
        check(ranges.get(1).offset, 32, "Trailing bold entity offset shifted by +5");
    }

    private static void testMarkdownFormatter() {
        List<MessageMarkdownFormatter.Span> spans = Arrays.asList(
                new MessageMarkdownFormatter.Span(0, 5, MessageMarkdownFormatter.SpanType.BOLD, ""),
                new MessageMarkdownFormatter.Span(6, 4, MessageMarkdownFormatter.SpanType.TEXT_URL, "https://example.com"),
                new MessageMarkdownFormatter.Span(11, 6, MessageMarkdownFormatter.SpanType.SPOILER, ""),
                new MessageMarkdownFormatter.Span(18, 4, MessageMarkdownFormatter.SpanType.CODE, "")
        );
        check(MessageMarkdownFormatter.toMarkdown("Hello link secret code", spans),
                "**Hello** [link](https://example.com) ||secret|| `code`", "Formats bold, link, spoiler, code");

        List<MessageMarkdownFormatter.Span> quoteAndPre = Arrays.asList(
                new MessageMarkdownFormatter.Span(0, 11, MessageMarkdownFormatter.SpanType.BLOCKQUOTE, ""),
                new MessageMarkdownFormatter.Span(12, 10, MessageMarkdownFormatter.SpanType.PRE, "java")
        );
        check(MessageMarkdownFormatter.toMarkdown("line1\nline2\nint x = 1;", quoteAndPre),
                "> line1\n> line2\n```java\nint x = 1;\n```", "Formats multiline blockquote and fenced pre");
    }

    private static void testJsonPrettyPrinter() {
        check(JsonPrettyPrinter.isLikelyJson("{\"ok\":true,\"items\":[1,2]}"), true, "Accepts valid JSON object");
        check(JsonPrettyPrinter.isLikelyJson("{\"ok\":broken}"), false, "Rejects malformed JSON");
        check(JsonPrettyPrinter.isLikelyJson("plain text"), false, "Rejects plain text");
        String pretty = JsonPrettyPrinter.prettyPrint("{\"a\":1,\"b\":[true,null]}");
        check(pretty != null && pretty.contains("  \"a\": 1,\n"), true, "Pretty prints JSON with indentation");
        List<JsonPrettyPrinter.Token> tokens = JsonPrettyPrinter.tokenize(pretty);
        check(tokens.stream().anyMatch(t -> t.kind == JsonPrettyPrinter.TokenKind.KEY && t.text.equals("\"a\"")),
                true, "Classifies JSON object keys separately from string values");
    }

    private static void testChatSendPolicy() {
        check(ChatSendPolicy.shouldSendSilent(false, ChatSendPolicy.SILENT_DEFAULT), false, "Default follows false");
        check(ChatSendPolicy.shouldSendSilent(true, ChatSendPolicy.SILENT_DEFAULT), true, "Default follows true");
        check(ChatSendPolicy.shouldSendSilent(true, ChatSendPolicy.SILENT_NEVER), false, "Always loud overrides global silent");
        check(ChatSendPolicy.shouldSendSilent(false, ChatSendPolicy.SILENT_ALWAYS), true, "Always silent overrides global loud");
        check(ChatSendPolicy.computeSelectionDelta(100L, ChatSendPolicy.SPEED_INSTANT), 1.0f, "Instant completes immediately");
        check(ChatSendPolicy.computeSelectionDelta(100L, ChatSendPolicy.SPEED_2X), 1.0f, "2x runs twice as fast as 1x");
    }

    private static void check(Object actual, Object expected, String msg) {
        checks++;
        if ((actual == null && expected != null) || (actual != null && !actual.equals(expected))) {
            throw new AssertionError(msg + ": expected=[" + expected + "] actual=[" + actual + "]");
        }
    }
}
