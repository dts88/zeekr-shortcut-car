/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.EnumSet;
import java.util.Set;

public final class CameraNeeds {

    public enum Holder {
        PREVIEW,
        RECORDING,
        MIRROR,
        PHOTO,
        SIDE_VIEW
    }

    private static final CameraNeeds CURRENT = new CameraNeeds();

    public static CameraNeeds current() {
        return CURRENT;
    }

    private final Set<Holder> holders = EnumSet.noneOf(Holder.class);


    public interface Listener {
        void onNeedsChanged();
    }

    private volatile Listener listener;

    public synchronized void setListener(Listener listener) {
        this.listener = listener;
    }

    public void claim(Holder holder) {
        boolean changed;
        synchronized (this) {
            changed = holders.add(holder);
        }
        if (changed) {
            notifyChanged();
        }
    }

    public void release(Holder holder) {
        boolean changed;
        synchronized (this) {
            changed = holders.remove(holder);
        }
        if (changed) {
            notifyChanged();
        }
    }

    private void notifyChanged() {
        Listener l = listener;
        if (l != null) {
            l.onNeedsChanged();
        }
    }

    public synchronized boolean isHeld(Holder holder) {
        return holders.contains(holder);
    }

    public synchronized boolean heldByAnyone() {
        return !holders.isEmpty();
    }

    public synchronized boolean heldByAnyoneExcept(Holder holder) {
        for (Holder held : holders) {
            if (held != holder) {
                return true;
            }
        }
        return false;
    }

    public synchronized String describe() {
        StringBuilder sb = new StringBuilder();
        for (Holder held : holders) {
            if (sb.length() > 0) {
                sb.append('+');
            }
            sb.append(held);
        }
        return sb.length() == 0 ? "(none)" : sb.toString();
    }
}
