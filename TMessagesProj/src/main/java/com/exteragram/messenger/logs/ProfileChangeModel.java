package com.exteragram.messenger.logs;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Pure Java profile field normalization and diffing for user profile change logs. */
public final class ProfileChangeModel {

    public static final String FIELD_NAME = "name";
    public static final String FIELD_USERNAME = "username";
    public static final String FIELD_PHONE = "phone";
    public static final String FIELD_BIO = "bio";
    public static final String FIELD_BIRTHDAY = "birthday";
    public static final String FIELD_GIFTS = "gifts";

    public static final class ProfileChangeEntry {
        public final String field;
        public final String oldValue;
        public final String newValue;
        public final long dateSeconds;

        public ProfileChangeEntry(String field, String oldValue, String newValue, long dateSeconds) {
            this.field = field != null ? field : "";
            this.oldValue = oldValue != null ? oldValue : "";
            this.newValue = newValue != null ? newValue : "";
            this.dateSeconds = Math.max(0L, dateSeconds);
        }
    }

    private ProfileChangeModel() {
    }

    public static String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    public static String joinName(String firstName, String lastName) {
        String first = normalize(firstName);
        String last = normalize(lastName);
        if (first.isEmpty()) {
            return last;
        }
        if (last.isEmpty()) {
            return first;
        }
        return first + " " + last;
    }

    public static List<ProfileChangeEntry> diffBasicFields(
            String oldName,
            String newName,
            String oldUsername,
            String newUsername,
            String oldPhone,
            String newPhone,
            long dateSeconds) {
        ArrayList<ProfileChangeEntry> changes = new ArrayList<>();
        addIfChanged(changes, FIELD_NAME, normalize(oldName), normalize(newName), dateSeconds);
        addIfChanged(changes, FIELD_USERNAME, normalize(oldUsername), normalize(newUsername), dateSeconds);
        addIfChanged(changes, FIELD_PHONE, normalize(oldPhone), normalize(newPhone), dateSeconds);
        return changes;
    }

    public static List<ProfileChangeEntry> diffFullFields(
            String oldBio,
            String newBio,
            String oldBirthday,
            String newBirthday,
            int oldGiftsCount,
            int newGiftsCount,
            long dateSeconds) {
        ArrayList<ProfileChangeEntry> changes = new ArrayList<>();
        addIfChanged(changes, FIELD_BIO, normalize(oldBio), normalize(newBio), dateSeconds);
        addIfChanged(changes, FIELD_BIRTHDAY, normalize(oldBirthday), normalize(newBirthday), dateSeconds);
        if (oldGiftsCount != newGiftsCount && (oldGiftsCount > 0 || newGiftsCount > 0)) {
            changes.add(new ProfileChangeEntry(
                    FIELD_GIFTS,
                    String.valueOf(Math.max(0, oldGiftsCount)),
                    String.valueOf(Math.max(0, newGiftsCount)),
                    dateSeconds
            ));
        }
        return changes;
    }

    private static void addIfChanged(
            List<ProfileChangeEntry> out,
            String field,
            String oldVal,
            String newVal,
            long dateSeconds) {
        if (!Objects.equals(oldVal, newVal) && (!oldVal.isEmpty() || !newVal.isEmpty())) {
            out.add(new ProfileChangeEntry(field, oldVal, newVal, dateSeconds));
        }
    }
}
