package com.tenpearls.contactmanagement.common.util;

import java.util.Locale;
import java.util.regex.Pattern;

public final class LoginIdentifiers {

    public static final String PHONE_PATTERN = "^\\+?[0-9]{7,15}$";

    private static final Pattern PHONE_SEPARATORS = Pattern.compile("[\\s().-]");

    private LoginIdentifiers() {
    }

    public static String normalizeEmail(String email) {
        if (email == null) {
            return null;
        }

        String normalized = email.trim().toLowerCase(Locale.ROOT);
        return normalized.isEmpty() ? null : normalized;
    }

    public static String normalizePhone(String phone) {
        if (phone == null) {
            return null;
        }

        String normalized = PHONE_SEPARATORS.matcher(phone).replaceAll("").trim();
        return normalized.isEmpty() ? null : normalized;
    }

    public static String normalize(String identifier) {
        if (identifier == null) {
            return null;
        }

        String trimmed = identifier.trim();
        if (trimmed.isEmpty()) {
            return null;
        }

        return isEmail(trimmed) ? normalizeEmail(trimmed) : normalizePhone(trimmed);
    }

    public static boolean isEmail(String identifier) {
        return identifier != null && identifier.contains("@");
    }
}
