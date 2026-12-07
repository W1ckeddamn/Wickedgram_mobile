package com.exteragram.messenger.utils.text;

import android.text.TextUtils;

import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.List;

/** Bridges TLRPC.Message / MessageObject entities into MessageMarkdownFormatter (MSG20). */
public final class TelegramMarkdownBridge {

    private TelegramMarkdownBridge() {
    }

    public static String toMarkdown(MessageObject msg, CharSequence fallbackText) {
        String text = null;
        ArrayList<TLRPC.MessageEntity> entities = null;
        if (msg != null && msg.messageOwner != null && !TextUtils.isEmpty(msg.messageOwner.message)) {
            text = msg.messageOwner.message;
            entities = msg.messageOwner.entities;
        } else if (!TextUtils.isEmpty(fallbackText)) {
            text = fallbackText.toString();
        }
        if (TextUtils.isEmpty(text)) {
            return "";
        }
        if (entities == null || entities.isEmpty()) {
            return text;
        }
        List<MessageMarkdownFormatter.Span> spans = new ArrayList<>(entities.size());
        for (int i = 0; i < entities.size(); i++) {
            TLRPC.MessageEntity e = entities.get(i);
            if (e == null) {
                continue;
            }
            MessageMarkdownFormatter.SpanType type = mapType(e);
            if (type == null) {
                continue;
            }
            String extra = "";
            if (type == MessageMarkdownFormatter.SpanType.PRE) {
                extra = e.language != null ? e.language : "";
            } else if (type == MessageMarkdownFormatter.SpanType.TEXT_URL) {
                extra = e.url != null ? e.url : "";
            } else if (e instanceof TLRPC.TL_messageEntityMentionName mention) {
                extra = String.valueOf(mention.user_id);
            }
            spans.add(new MessageMarkdownFormatter.Span(e.offset, e.length, type, extra));
        }
        return MessageMarkdownFormatter.toMarkdown(text, spans);
    }

    private static MessageMarkdownFormatter.SpanType mapType(TLRPC.MessageEntity e) {
        if (e instanceof TLRPC.TL_messageEntityBold) return MessageMarkdownFormatter.SpanType.BOLD;
        if (e instanceof TLRPC.TL_messageEntityItalic) return MessageMarkdownFormatter.SpanType.ITALIC;
        if (e instanceof TLRPC.TL_messageEntityStrike) return MessageMarkdownFormatter.SpanType.STRIKE;
        if (e instanceof TLRPC.TL_messageEntityUnderline) return MessageMarkdownFormatter.SpanType.UNDERLINE;
        if (e instanceof TLRPC.TL_messageEntitySpoiler) return MessageMarkdownFormatter.SpanType.SPOILER;
        if (e instanceof TLRPC.TL_messageEntityCode) return MessageMarkdownFormatter.SpanType.CODE;
        if (e instanceof TLRPC.TL_messageEntityPre) return MessageMarkdownFormatter.SpanType.PRE;
        if (e instanceof TLRPC.TL_messageEntityTextUrl) return MessageMarkdownFormatter.SpanType.TEXT_URL;
        if (e instanceof TLRPC.TL_messageEntityMentionName) return MessageMarkdownFormatter.SpanType.MENTION_NAME;
        if (e instanceof TLRPC.TL_messageEntityBlockquote) return MessageMarkdownFormatter.SpanType.BLOCKQUOTE;
        return null;
    }
}
