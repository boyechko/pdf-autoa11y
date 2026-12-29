// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.document;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class LanguageTagTest {

    @Test
    void formatsTagsInCanonicalCase() {
        assertEquals("zh-CN", LanguageTag.format("ZH-cn"));
        assertEquals("en", LanguageTag.format("EN"));
        assertEquals("zh-Hant-TW", LanguageTag.format("zh-hant-tw"));
    }

    @Test
    void leavesUnparseableTagAsWritten() {
        assertEquals("not a tag", LanguageTag.format("not a tag"));
    }

    @Test
    void samePrimaryLanguageIgnoresRegionAndCase() {
        assertTrue(LanguageTag.samePrimaryLanguage("ZH", "zh-CN"));
        assertTrue(LanguageTag.samePrimaryLanguage("en-GB", "en-us"));
        assertFalse(LanguageTag.samePrimaryLanguage("en", "zh-CN"));
        assertFalse(LanguageTag.samePrimaryLanguage("en", null));
    }
}
