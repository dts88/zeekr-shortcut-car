/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.automation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Rule {

    public final String id;
    public final String name;
    public final boolean enabled;
    public final Trigger trigger;
    public final List<Condition> conditions;
    public final List<Change> changes;
    public final boolean restore;

    public Rule(String id, String name, boolean enabled, Trigger trigger, List<Condition> conditions,
                List<Change> changes, boolean restore) {
        this.id = id;
        this.name = name;
        this.enabled = enabled;
        this.trigger = trigger;
        this.conditions = Collections.unmodifiableList(new ArrayList<>(conditions));
        this.changes = Collections.unmodifiableList(new ArrayList<>(changes));
        this.restore = restore;
    }

    boolean complete() {
        return id != null && trigger != null && !changes.isEmpty() && (!hasSafetyOff() || trigger.endsWhileLit());
    }

    public boolean hasSafetyOff() {
        for (Change c : changes) {
            if (c.safetyOff()) {
                return true;
            }
        }
        return false;
    }

    public boolean usesPlace(String id) {
        if (id.equals(trigger.place)) {
            return true;
        }
        for (Condition c : conditions) {
            if (c.places.contains(id)) {
                return true;
            }
        }
        return false;
    }

    boolean needsPlace() {
        if (trigger.place != null) {
            return true;
        }
        for (Condition c : conditions) {
            if (c.needsPlace()) {
                return true;
            }
        }
        return false;
    }

    public boolean restores() {
        return (restore || hasSafetyOff()) && trigger.endsWhileLit();
    }

    boolean needsBattery() {
        for (Condition c : conditions) {
            if (c.needsBattery()) {
                return true;
            }
        }
        return false;
    }

    public Rule withEnabled(boolean on) {
        return new Rule(id, name, on, trigger, conditions, changes, restore);
    }
}
