package com.campushub.common.validation;

import java.util.regex.Pattern;

public final class TextRules {

    public static final String NAME_PATTERN = "^[^\\p{Z}\\p{Cc}](?:[^\\p{Cc}\\p{Zl}\\p{Zp}]*[^\\p{Z}\\p{Cc}])?$";
    private static final Pattern CONTENT_CHARACTER = Pattern.compile("[^\\p{Z}\\p{Cc}\\p{Cf}]");

    private TextRules() {
    }

    public static boolean hasContent(String text) {
        return text != null && CONTENT_CHARACTER.matcher(text).find();
    }
}
