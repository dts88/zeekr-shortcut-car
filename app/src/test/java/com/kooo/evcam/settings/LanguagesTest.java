/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Locale;

public class LanguagesTest {

    @Test
    public void followSystemMeansNoLocaleAtAll() {
        assertTrue(Languages.tagsFor(Languages.AUTO).isEmpty());
    }

    @Test
    public void explicitChoicesMapToLanguageTags() {
        assertEquals("zh-CN", Languages.tagsFor(Languages.CHINESE));
        assertEquals("en", Languages.tagsFor(Languages.ENGLISH));
        assertEquals("ms", Languages.tagsFor(Languages.MALAY));
        assertEquals("ar-u-nu-latn", Languages.tagsFor(Languages.ARABIC));
    }

    @Test
    public void arabicWritesDigits0to9() {
        assertNotEquals("2026", String.format(Locale.forLanguageTag("ar-EG"), "%d", 2026));
        assertEquals("2026", String.format(Locale.forLanguageTag(Languages.tagsFor(Languages.ARABIC)), "%d", 2026));
    }

    @Test
    public void followingAnArabicSystemStillWritesDigits0to9() {
        assertEquals("", Languages.tagsFor(Languages.AUTO, Locale.US));
        assertEquals("", Languages.tagsFor(Languages.AUTO, Locale.forLanguageTag("zh-CN")));
        assertEquals("", Languages.tagsFor(Languages.AUTO, null));
        String tags = Languages.tagsFor(Languages.AUTO, Locale.forLanguageTag("ar-EG"));
        assertEquals("ar-EG-u-nu-latn", tags);
        assertEquals("12.5", String.format(Locale.forLanguageTag(tags), "%.1f", 12.5));
        assertEquals("en", Languages.tagsFor(Languages.ENGLISH, Locale.forLanguageTag("ar-EG")));
        assertEquals("ar-u-nu-latn", Languages.tagsFor(Languages.ARABIC, Locale.US));
    }

    @Test
    public void followingAnUntranslatedSystemUsesEnglish() {
        assertEquals("en", Languages.tagsFor(Languages.AUTO, Locale.FRANCE));
        assertEquals("en", Languages.tagsFor(Languages.AUTO, Locale.forLanguageTag("fa-IR")));
        assertEquals("en", Languages.tagsFor(Languages.AUTO, Locale.forLanguageTag("he-IL")));
        assertEquals("", Languages.tagsFor(Languages.AUTO, Locale.forLanguageTag("ms-MY")));
        assertEquals("", Languages.tagsFor(Languages.AUTO, Locale.forLanguageTag("zh-TW")));
        assertEquals("zh-CN", Languages.tagsFor(Languages.CHINESE, Locale.FRANCE));
        assertEquals("", Languages.digits0to9(Locale.forLanguageTag("he-IL")));
    }

    @Test
    public void unknownValuesFallBackToFollowingTheSystem() {
        assertTrue(Languages.tagsFor("fr").isEmpty());
        assertTrue(Languages.tagsFor("").isEmpty());
        assertTrue(Languages.tagsFor(null).isEmpty());
    }

    @Test
    public void theModesAreExactlyTheOnesInTheSetting() {
        String[] values = SettingsRegistry.LANGUAGE.values();
        assertEquals(5, values.length);
        assertEquals(Languages.AUTO, values[0]);
        assertEquals(Languages.CHINESE, values[1]);
        assertEquals(Languages.ENGLISH, values[2]);
        assertEquals(Languages.MALAY, values[3]);
        assertEquals(Languages.ARABIC, values[4]);
        assertEquals(Languages.AUTO, SettingsRegistry.LANGUAGE.defaultValue);
    }
}
