/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.automation;

public final class Change {

    public final Setting setting;
    public final String value;

    private Change(Setting setting, String value) {
        this.setting = setting;
        this.value = value;
    }

    public static Change of(Setting setting, String value) {
        return setting != null && !setting.readOnly() && setting.code(value) != null ? new Change(setting, value) : null;
    }

    public int code() {
        return setting.code(value);
    }

    public boolean safetyOff() {
        return setting.isSafetyOff(value);
    }

    public String describe() {
        return setting.key + "=" + value;
    }
}
