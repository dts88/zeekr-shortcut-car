/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.kooo.evcam.R;
import com.kooo.evcam.blackbox.BlackBox;

public final class ReturnNotice {

    public static final int SECONDS = 5;
    private static final long TICK_MS = 1_000L;

    public interface Host {
        boolean leave();
    }

    private enum State { OFF, COUNTING, LEFT }

    private final Host host;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private final Runnable leaveIfStillAway = this::leaveIfStillAway;
    private State state = State.OFF;
    private int left;
    private boolean ticking;
    private boolean swallowing;
    private View banner;
    private TextView text;

    public ReturnNotice(Host host) {
        this.host = host;
    }

    public void show(ViewGroup stage, int seconds) {
        stopTicking();
        handler.removeCallbacks(leaveIfStillAway);
        detach(false);
        View view = LayoutInflater.from(stage.getContext()).inflate(R.layout.layout_return_notice, stage, false);
        view.setLayoutDirection(view.getResources().getConfiguration().getLayoutDirection());
        stage.addView(view);
        banner = view;
        text = view.findViewById(R.id.return_notice_text);
        left = Math.max(1, Math.min(seconds, SECONDS));
        state = State.COUNTING;
        render();
        BlackBox.noteImportant("回到前台的提示：主界面是应用带到前面的，" + left + " 秒没人碰屏幕就退回后台");
    }

    public void start() {
        if (state == State.COUNTING && !ticking) {
            ticking = true;
            handler.postDelayed(tick, TICK_MS);
        }
    }

    public boolean stay(String how) {
        if (state != State.COUNTING) {
            return false;
        }
        stopTicking();
        state = State.OFF;
        detach(true);
        BlackBox.noteImportant("回到前台的提示：有人要它留下（" + how + "），主界面留在前面");
        return true;
    }

    public boolean takes(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (state == State.LEFT) {
                state = State.OFF;
            }
            swallowing = stay("touch");
            return swallowing;
        }
        boolean was = swallowing;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            swallowing = false;
        }
        return was;
    }

    public void paused(boolean rebuilding) {
        if (state != State.COUNTING) {
            return;
        }
        stopTicking();
        if (rebuilding) {
            return;
        }
        detach(false);
        state = State.LEFT;
        handler.post(leaveIfStillAway);
    }

    public void resumed() {
        if (state == State.LEFT) {
            state = State.OFF;
        }
    }

    public boolean visiting() {
        return state != State.OFF;
    }

    public int secondsLeft() {
        return state == State.COUNTING ? left : 0;
    }

    public void drop() {
        handler.removeCallbacksAndMessages(null);
        ticking = false;
        swallowing = false;
        detach(false);
        state = State.OFF;
    }

    private void tick() {
        ticking = false;
        if (state != State.COUNTING) {
            return;
        }
        left--;
        if (left > 0) {
            render();
            start();
            return;
        }
        detach(false);
        state = State.LEFT;
        BlackBox.noteImportant("回到前台的提示：" + SECONDS + " 秒没人碰屏幕，主界面退回后台");
        if (!host.leave()) {
            state = State.OFF;
        }
    }

    private void leaveIfStillAway() {
        if (state != State.LEFT) {
            return;
        }
        BlackBox.noteImportant("回到前台的提示：还在数时界面被盖住或离开了，主界面退回后台");
        if (!host.leave()) {
            state = State.OFF;
        }
    }

    private void stopTicking() {
        handler.removeCallbacks(tick);
        ticking = false;
    }

    private void render() {
        if (text != null) {
            text.setText(text.getResources().getQuantityString(R.plurals.return_notice_text, left, left));
        }
    }

    private void detach(boolean fade) {
        View view = banner;
        banner = null;
        text = null;
        if (view == null) {
            return;
        }
        view.animate().cancel();
        if (fade && MotionPolicy.decorative(view.getContext())) {
            view.animate().alpha(0f).setDuration(Motion.FAST).setInterpolator(Motion.exit())
                    .withEndAction(() -> remove(view)).start();
        } else {
            remove(view);
        }
    }

    private static void remove(View view) {
        if (view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
    }
}
