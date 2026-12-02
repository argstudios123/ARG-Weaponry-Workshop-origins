package com.arg_studios.arg_weaponry.item;

import java.util.Locale;


public final class ItemDisplayName {

    private ItemDisplayName() {
    }


    public static String itemKey(String namespace, String path) {
        return "item." + namespace + "." + path;
    }


    public static String humanize(String declared) {
        if (declared == null) {
            return "";
        }
        String trimmed = declared.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        if (looksLikeDisplayName(trimmed)) {
            return trimmed;
        }
        StringBuilder out = new StringBuilder(trimmed.length());
        boolean startOfWord = true;
        for (int index = 0; index < trimmed.length(); index++) {
            char character = trimmed.charAt(index);
            if (character == '_' || character == '-' || character == '/' || character == '.') {
                if (out.length() > 0 && out.charAt(out.length() - 1) != ' ') {
                    out.append(' ');
                }
                startOfWord = true;
                continue;
            }
            if (character == ' ') {
                if (out.length() > 0 && out.charAt(out.length() - 1) != ' ') {
                    out.append(' ');
                }
                startOfWord = true;
                continue;
            }
            out.append(startOfWord ? Character.toUpperCase(character) : character);
            startOfWord = false;
        }
        return out.toString().trim();
    }

    /**
     * @param value a declared name
     * @return whether it already reads like a display name rather than an identifier
     */
    private static boolean looksLikeDisplayName(String value) {
        if (value.indexOf(' ') >= 0) {
            return true;
        }
        for (int index = 1; index < value.length(); index++) {
            if (Character.isUpperCase(value.charAt(index))) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param value any identifier
     * @return the value lower-cased, for deterministic comparisons
     */
    static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
