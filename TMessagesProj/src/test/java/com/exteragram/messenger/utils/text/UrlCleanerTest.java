package com.exteragram.messenger.utils.text;

public final class UrlCleanerTest {
    public static void main(String[] args) {
        check(UrlCleaner.cleanUrl(null) == null, "null stays null");
        check("tg://resolve?domain=test&utm_source=1".equals(UrlCleaner.cleanUrl("tg://resolve?domain=test&utm_source=1")), "non-http scheme untouched");
        check("https://example.com/path".equals(UrlCleaner.cleanUrl("https://example.com/path")), "url without query untouched");

        check(
            "https://example.com/post".equals(UrlCleaner.cleanUrl("https://example.com/post?utm_source=tg&utm_medium=social&fbclid=123")),
            "all tracking params removed without trailing ?"
        );
        check(
            "https://example.com/watch?v=dQw4w9WgXcQ&t=42".equals(UrlCleaner.cleanUrl("https://example.com/watch?v=dQw4w9WgXcQ&si=abc123&t=42&gclid=xyz")),
            "non-tracking params preserved in order"
        );
        check(
            "https://example.com/post?id=7#comments".equals(UrlCleaner.cleanUrl("https://example.com/post?id=7&utm_custom=foo&igshid=bar#comments")),
            "fragment preserved after stripping utm_ and igshid"
        );
        check(
            "https://example.com/#section?utm_source=keep".equals(UrlCleaner.cleanUrl("https://example.com/#section?utm_source=keep")),
            "question mark inside fragment not treated as query"
        );
        check(
            "https://example.com/item?keep=1".equals(UrlCleaner.cleanUrl("https://example.com/item?UTM_CAMPAIGN=Spring&keep=1&_hsenc=abc&_hsmi=def&ysclid=111")),
            "case-insensitive tracking param matching"
        );

        check(UrlCleaner.cleanUrls(null) == null, "cleanUrls null");
        CharSequence plainNoUrl = "hello world";
        check(UrlCleaner.cleanUrls(plainNoUrl) == plainNoUrl, "text without urls returns same instance");

        String sentence = "Look at https://example.com/a?utm_source=tg&x=1, and (https://youtu.be/abc?si=track) or https://en.wikipedia.org/wiki/Foo_(bar)?fbclid=1.";
        String expectedSentence = "Look at https://example.com/a?x=1, and (https://youtu.be/abc) or https://en.wikipedia.org/wiki/Foo_(bar).";
        check(
            expectedSentence.contentEquals(UrlCleaner.cleanUrls(sentence)),
            "prose punctuation and balanced parens preserved"
        );

        String html = "<a href=\"https://example.com/p?utm_source=tg&k=2\">link</a>";
        String expectedHtml = "<a href=\"https://example.com/p?k=2\">link</a>";
        check(
            expectedHtml.contentEquals(UrlCleaner.cleanUrls(html)),
            "html attribute quotes not swallowed"
        );

        System.out.println("UrlCleaner: 12 assertions passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
