package com.exteragram.messenger.automation;

import android.text.TextUtils;

import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Shared integration facade for message suppression, text extraction, and URL entity extraction. */
public final class AutomationFacade {

    private AutomationFacade() {
    }

    public static boolean isMessageHiddenInChat(MessageObject msg) {
        if (msg == null || msg.isSponsored()) {
            return false;
        }
        int account = msg.currentAccount;
        if (ShadowbanController.getInstance(account).isMessageShadowBanned(msg)) {
            return true;
        }
        if (com.exteragram.messenger.ExteraConfig.getHideStickersInChat() && (msg.isSticker() || msg.isAnimatedSticker())) {
            return true;
        }
        return ContentFilterController.getInstance(account).isMessageFiltered(msg);
    }

    public static boolean shouldSuppressNotification(int account, MessageObject msg) {
        if (msg == null || msg.isOut() || msg.isOutOwner()) {
            return false;
        }
        if (ShadowbanController.getInstance(account).isMessageShadowBanned(msg)) {
            return true;
        }
        return ContentFilterController.getInstance(account).isMessageFiltered(msg);
    }

    public static String extractText(MessageObject msg) {
        if (msg == null) {
            return "";
        }
        if (!TextUtils.isEmpty(msg.messageText)) {
            return msg.messageText.toString();
        }
        if (msg.messageOwner != null && !TextUtils.isEmpty(msg.messageOwner.message)) {
            return msg.messageOwner.message;
        }
        return "";
    }

    public static String extractCaption(MessageObject msg) {
        if (msg == null) {
            return "";
        }
        if (!TextUtils.isEmpty(msg.caption)) {
            return msg.caption.toString();
        }
        return "";
    }

    public static List<String> extractUrls(MessageObject msg, String text) {
        if (msg == null || msg.messageOwner == null || msg.messageOwner.entities == null || msg.messageOwner.entities.isEmpty()) {
            return Collections.emptyList();
        }
        ArrayList<String> urls = null;
        ArrayList<TLRPC.MessageEntity> entities = msg.messageOwner.entities;
        for (int i = 0; i < entities.size(); i++) {
            TLRPC.MessageEntity entity = entities.get(i);
            if (entity instanceof TLRPC.TL_messageEntityTextUrl && !TextUtils.isEmpty(entity.url)) {
                if (urls == null) urls = new ArrayList<>();
                urls.add(entity.url);
            } else if (entity instanceof TLRPC.TL_messageEntityUrl && text != null) {
                if (entity.offset >= 0 && entity.offset + entity.length <= text.length()) {
                    if (urls == null) urls = new ArrayList<>();
                    urls.add(text.substring(entity.offset, entity.offset + entity.length));
                }
            }
        }
        return urls != null ? urls : Collections.emptyList();
    }
}
