/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DeveloperModeTest {

    @Test
    public void startsLocked() {
        assertFalse(DeveloperMode.isUnlocked());
    }

    @Test
    public void onlyTheRightPasswordIsAccepted() {
        assertTrue(DeveloperMode.isPassword("6651"));
        assertFalse(DeveloperMode.isPassword("0000"));
        assertFalse(DeveloperMode.isPassword(""));
        assertFalse(DeveloperMode.isPassword(null));
    }

    @Test
    public void aWrongPasswordChangesNothing() {
        assertFalse(DeveloperMode.unlock(null, "0000"));
        assertFalse(DeveloperMode.unlock(null, null));
        assertFalse(DeveloperMode.isUnlocked());
    }
}
