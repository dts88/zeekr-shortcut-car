/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 calvinbui - https://github.com/calvinbui
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.automation;

final class Steady {

    static final int CONFIRM = 2;

    static final Steady NONE = new Steady(null, 0);

    final Integer value;
    final int count;

    private Steady(Integer value, int count) {
        this.value = value;
        this.count = count;
    }

    Steady next(Integer v) {
        if (v == null) {
            return NONE;
        }
        return v.equals(value) ? new Steady(v, count + 1) : new Steady(v, 1);
    }

    boolean justConfirmed() {
        return count == CONFIRM;
    }

    boolean confirmed() {
        return count >= CONFIRM;
    }
}
