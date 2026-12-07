package com.exteragram.messenger.utils.text;

import java.lang.reflect.Field;

/**
 * Pure Java formatter for unsupported message technical diagnostics (SYS13).
 * Formats TL class, constructor hex ID, flags mask, and media/action class names.
 */
public final class UnsupportedMessageFormatter {

    private UnsupportedMessageFormatter() {
    }

    /** Reads static `constructor` int field via reflection if present on TLObject subclasses; returns 0 otherwise. */
    public static int resolveConstructorId(Object tlObject) {
        if (tlObject == null) {
            return 0;
        }
        try {
            Field f = tlObject.getClass().getField("constructor");
            if (f.getType() == int.class) {
                return f.getInt(null);
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public static String formatTechnicalSummary(
            String messageClass,
            int constructorId,
            int flags,
            String mediaClass,
            String actionClass) {
        String safeClass = messageClass != null && !messageClass.isEmpty() ? messageClass : "unknown";
        String ctorHex = String.format("0x%08x", constructorId);
        String flagsHex = String.format("0x%x", flags);
        StringBuilder sb = new StringBuilder();
        sb.append("[class=").append(safeClass)
                .append(", constructor=").append(ctorHex)
                .append(", flags=").append(flagsHex);
        if (mediaClass != null && !mediaClass.isEmpty()) {
            sb.append(", media=").append(mediaClass);
        }
        if (actionClass != null && !actionClass.isEmpty()) {
            sb.append(", action=").append(actionClass);
        }
        if ((mediaClass == null || mediaClass.isEmpty()) && (actionClass == null || actionClass.isEmpty())) {
            sb.append(", media=none, action=none");
        }
        sb.append(']');
        return sb.toString();
    }

    public static String formatFromObjects(Object messageOwner, int flags, Object media, Object action) {
        String msgClass = messageOwner != null ? messageOwner.getClass().getSimpleName() : "null";
        int ctor = resolveConstructorId(media != null ? media : (action != null ? action : messageOwner));
        String mediaClass = media != null ? media.getClass().getSimpleName() : null;
        String actionClass = action != null ? action.getClass().getSimpleName() : null;
        return formatTechnicalSummary(msgClass, ctor, flags, mediaClass, actionClass);
    }
}
