// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.document;

import java.util.Locale;

/** BCP 47 language tags, as found in /Lang, which are case-insensitive. */
public final class LanguageTag {
    private static final String UNDETERMINED = "und";

    private LanguageTag() {}

    /** Returns the tag in canonical case (e.g. {@code zh-CN}), or as written if unparseable. */
    public static String format(String tag) {
        String formatted = Locale.forLanguageTag(tag).toLanguageTag();
        return UNDETERMINED.equals(formatted) ? tag : formatted;
    }

    /** True if both tags name the same primary language, e.g. {@code zh} and {@code zh-CN}. */
    public static boolean samePrimaryLanguage(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        String primary = Locale.forLanguageTag(a).getLanguage();
        return !primary.isEmpty() && primary.equals(Locale.forLanguageTag(b).getLanguage());
    }
}
