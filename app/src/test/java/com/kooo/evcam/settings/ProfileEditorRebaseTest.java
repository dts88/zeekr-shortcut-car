/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

public class ProfileEditorRebaseTest {

    private static Map<String, String> map(String... pairs) {
        Map<String, String> out = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            out.put(pairs[i], pairs[i + 1]);
        }
        return out;
    }

    @Test
    public void anOutsideChangeSurvivesAnEditHere() {
        Map<String, String> base = map("cam.cabin1.enabled", "true", "cam.composite.record.bitrate", "medium");
        Map<String, String> stored = map("cam.cabin1.enabled", "false", "cam.composite.record.bitrate", "medium");
        Map<String, String> mine = map("cam.cabin1.enabled", "true", "cam.composite.record.bitrate", "high");

        Map<String, String> out = ProfileEditorFragment.rebase(stored, base, mine);
        assertEquals("false", out.get("cam.cabin1.enabled"));
        assertEquals("high", out.get("cam.composite.record.bitrate"));
    }

    @Test
    public void anEditHereWinsOnTheSameKey() {
        Map<String, String> base = map("cam.composite.record.bitrate", "medium");
        Map<String, String> stored = map("cam.composite.record.bitrate", "low");

        assertEquals("high", ProfileEditorFragment.rebase(stored, base,
                map("cam.composite.record.bitrate", "high")).get("cam.composite.record.bitrate"));
        assertEquals("low", ProfileEditorFragment.rebase(stored, base,
                map("cam.composite.record.bitrate", "medium")).get("cam.composite.record.bitrate"));
    }

    @Test
    public void addedAndRemovedKeysFollowThisPage() {
        Map<String, String> base = map("a", "1", "gone", "x");
        Map<String, String> stored = map("a", "1", "gone", "x", "theirs", "y");
        Map<String, String> mine = map("a", "1", "added", "z");

        Map<String, String> out = ProfileEditorFragment.rebase(stored, base, mine);
        assertEquals("z", out.get("added"));
        assertFalse(out.containsKey("gone"));
        assertEquals("y", out.get("theirs"));
    }
}
