/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.kooo.evcam.R;
import com.kooo.evcam.button.SentrySwitch;
import com.kooo.evcam.camera.CameraKeeper;
import com.kooo.evcam.telemetry.Telemetry;

import java.util.Locale;

public final class RecordButtonUi {

    public enum State { IDLE, UNAVAILABLE, PREPARING, RECORDING, WAITING }

    private static final long MORPH_MS = Motion.MEDIUM;
    private static final long PULSE_MS = 600;
    private static final long WAITING_PULSE_MS = 1_600;
    private static final long FLASH_MS = Motion.SLOW;

    private enum SentryKey { HIDDEN, OFFERED, TURNING_ON, LIT, TURNING_OFF }

    private static final long SENTRY_LIGHT_MS = 5 * Motion.SLOW;
    private static final long SENTRY_UNLIGHT_MS = Motion.SLOW;
    private static final long SENTRY_LIT_HOLD_MS = 2 * Motion.SLOW;
    static final float SENTRY_SWEEP_BY = 0.54f;
    static final int SENTRY_SWEEPS = 3;
    static final float SENTRY_BAND = 0.5f;
    static final float SENTRY_FILL_BY = 0.72f;
    static final float SENTRY_RAYS_FROM = 0.66f;
    static final float SENTRY_RAYS_BY = 0.92f;
    private static final float SENTRY_SWELL_FROM = 0.66f;
    private static final float SENTRY_SWELL = 0.12f;
    private static final float ICON_UNITS = 24f;
    private static final float LAMP_LEFT = 9.1f;
    private static final float LAMP_RIGHT = 14.9f;
    private static final float RAYS_LEFT_IN = 5.3f;
    private static final float RAYS_LEFT_OUT = 1.4f;
    private static final float RAYS_TOP_IN = 4.7f;
    private static final float RAYS_TOP_OUT = 0.6f;
    static final float SENTRY_CANCEL_UNTIL = 0.5f;

    private static final float SPLIT_PAD_START_DP = 4f;
    private static final float SPLIT_TEXT_GAP_DP = 4f;
    private static final float SPLIT_PAD_END_DP = 8f;
    private static final int COMPACT_TITLE_MIN_SP = 18;

    private final View root;
    private final Context context;
    private final MaterialCardView card;
    private final CircularProgressIndicator ring;
    private final View dot;
    private final TextView title;
    private final TextView detail;
    private final View hint;
    private final GradientDrawable dotShape;
    private final float density;

    private final RecordKeyRow row;
    private final View sentryKey;
    private final View sentryIcon;
    private final ImageView sentryLampOn;
    private final ImageView sentryRaysOn;
    private final Rect sentryClip = new Rect();
    private final View sentryLabel;
    private final View content;
    private final View texts;
    private final int padStart;
    private final int padEnd;
    private final int textGap;
    private final float titlePx;
    private final TextPaint fitPaint = new TextPaint();
    private SentryKey sentry = SentryKey.HIDDEN;
    private boolean compact;
    private long recordedMs;
    private ValueAnimator lightAnimator;
    private float lightTarget;
    private float lit;
    private long litAt;
    private boolean pendingLeave;
    private final Runnable sentryLeave = this::leaveNow;

    private State state;
    private float morph;
    private int segmentMinutes = 1;

    private ValueAnimator morphAnimator;
    private ValueAnimator pulseAnimator;
    private ValueAnimator backgroundAnimator;
    private ValueAnimator flashAnimator;

    public RecordButtonUi(View root) {
        this.root = root;
        this.context = root.getContext();
        this.density = context.getResources().getDisplayMetrics().density;
        this.card = root instanceof MaterialCardView ? (MaterialCardView) root : null;
        this.ring = root.findViewById(R.id.record_ring);
        this.dot = root.findViewById(R.id.record_dot);
        this.title = root.findViewById(R.id.record_title);
        this.detail = root.findViewById(R.id.record_detail);
        this.hint = root.findViewById(R.id.record_hint);
        this.content = root.findViewById(R.id.record_content);
        this.texts = root.findViewById(R.id.record_texts);
        this.padStart = content == null ? 0 : content.getPaddingStart();
        this.padEnd = content == null ? 0 : content.getPaddingEnd();
        this.textGap = texts != null && texts.getLayoutParams() instanceof ViewGroup.MarginLayoutParams
                ? ((ViewGroup.MarginLayoutParams) texts.getLayoutParams()).getMarginStart() : 0;
        this.titlePx = title == null ? 0f : title.getTextSize();
        this.row = root.getParent() instanceof RecordKeyRow ? (RecordKeyRow) root.getParent() : null;
        this.sentryKey = row == null ? null : row.findViewById(R.id.btn_sentry_on);
        this.sentryIcon = sentryKey == null ? null : sentryKey.findViewById(R.id.sentry_key_icon);
        this.sentryLampOn = sentryKey == null ? null : sentryKey.findViewById(R.id.sentry_key_lamp_on);
        this.sentryRaysOn = sentryKey == null ? null : sentryKey.findViewById(R.id.sentry_key_rays_on);
        this.sentryLabel = sentryKey == null ? null : sentryKey.findViewById(R.id.sentry_key_label);
        if (sentryKey != null) {
            title.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (r - l != or - ol) {
                    title.post(this::fitTitle);
                }
            });
            row.setOnSplitListener(this::onSplit);
            sentryKey.setOnClickListener(v -> onSentryKeyTapped());
            ColorStateList base = ColorStateList.valueOf(color(R.color.text_primary));
            ColorStateList red = ColorStateList.valueOf(color(R.color.recording));
            for (int id : new int[] {R.id.sentry_key_rays, R.id.sentry_key_body, R.id.sentry_key_lamp}) {
                ImageViewCompat.setImageTintList(sentryKey.findViewById(id), base);
            }
            ImageViewCompat.setImageTintList(sentryLampOn, red);
            ImageViewCompat.setImageTintList(sentryRaysOn, red);
            applyLit(0f);
            if (hint instanceof ScreenOffHintView) {
                ((ScreenOffHintView) hint).setOnJudged(this::judgeSentry);
            }
        }
        if (dot != null) {
            dotShape = new GradientDrawable();
            dotShape.setColor(color(R.color.recording));
            dot.setBackground(dotShape);
            applyMorph(0f);
        } else {
            dotShape = null;
        }
        render(State.IDLE, false);
    }

    public void setSegmentMinutes(int minutes) {
        segmentMinutes = Math.max(1, minutes);
        if (state == State.IDLE) {
            showIdleDetail();
        }
    }

    public State getState() {
        return state;
    }

    public void setState(State next) {
        if (next != null && next != state) {
            render(next, true);
        }
    }

    public void setSegmentProgress(long elapsedMs, long segmentMs) {
        if (state != State.RECORDING || segmentMs <= 0) {
            return;
        }
        long clamped = Math.max(0, Math.min(elapsedMs, segmentMs));
        if (ring != null && !ring.isIndeterminate()) {
            ring.setProgressCompat((int) (clamped * 1000 / segmentMs), true);
        }
    }

    public void setRecordedTime(long totalMs) {
        recordedMs = Math.max(0, totalMs);
        if (state == State.RECORDING) {
            showRecorded();
        }
    }

    private void showRecorded() {
        setDetail(context.getString(R.string.record_recording_detail, clock(recordedMs)));
    }

    public void flashSegment() {
        if (state != State.RECORDING || dot == null) {
            return;
        }
        if (ring != null && !ring.isIndeterminate()) {
            ring.setProgressCompat(0, false);
        }
        if (flashAnimator != null) {
            flashAnimator.cancel();
        }
        flashAnimator = ValueAnimator.ofFloat(1f, 0.45f, 1f);
        flashAnimator.setDuration(FLASH_MS);
        flashAnimator.addUpdateListener(a -> dot.setAlpha((float) a.getAnimatedValue()));
        flashAnimator.start();
    }

    private void render(State next, boolean animate) {
        state = next;
        if (next == State.IDLE || next == State.UNAVAILABLE || next == State.PREPARING) {
            recordedMs = 0;
        }
        if (hint != null) {
            hint.setVisibility(next == State.RECORDING || next == State.WAITING ? View.VISIBLE : View.GONE);
        }
        int description = next == State.IDLE ? R.string.record_start
                : next == State.UNAVAILABLE ? R.string.record_unavailable
                : R.string.record_stop;
        root.setContentDescription(context.getString(description));
        if (dotShape != null) {
            dotShape.setColor(color(next == State.UNAVAILABLE || next == State.WAITING
                    ? R.color.text_tertiary : R.color.recording));
        }
        switch (next) {
            case PREPARING:
                setIndeterminate(true);
                morphTo(1f, animate);
                startPulse(PULSE_MS);
                backgroundTo(R.color.recording_quiet, animate);
                setTitle(R.string.record_preparing);
                setDetail("");
                break;
            case RECORDING:
                stopPulse();
                setIndeterminate(false);
                if (ring != null) {
                    ring.setProgressCompat(0, false);
                }
                morphTo(1f, animate);
                backgroundTo(R.color.recording_quiet, animate);
                setTitle(R.string.record_stop);
                showRecorded();
                break;
            case WAITING:
                setIndeterminate(false);
                if (ring != null) {
                    ring.setProgressCompat(0, animate);
                }
                morphTo(1f, animate);
                startPulse(WAITING_PULSE_MS);
                backgroundTo(R.color.sunken, animate);
                setTitle(R.string.record_waiting_cameras);
                setDetail(context.getString(R.string.record_waiting_detail));
                break;
            case UNAVAILABLE:
                stopPulse();
                setIndeterminate(false);
                if (ring != null) {
                    ring.setProgressCompat(0, animate);
                }
                morphTo(0f, animate);
                backgroundTo(R.color.sunken, animate);
                setTitle(R.string.record_unavailable);
                setDetail(context.getString(R.string.record_unavailable_detail));
                break;
            case IDLE:
            default:
                stopPulse();
                setIndeterminate(false);
                if (ring != null) {
                    ring.setProgressCompat(0, animate);
                }
                morphTo(0f, animate);
                backgroundTo(R.color.sunken, animate);
                setTitle(R.string.record_start);
                showIdleDetail();
                break;
        }
        if (next != State.RECORDING) {
            setSentryKey(false, false);
        } else if (hint != null && hint.isShown()) {
            judgeSentry();
        }
    }

    private void judgeSentry() {
        if (sentryKey == null) {
            return;
        }
        boolean recording = state == State.RECORDING;
        Telemetry telemetry = Telemetry.get();
        Integer reading = telemetry.carLinkConnected()
                ? com.kooo.evcam.telemetry.Sentry.forDecisions(telemetry.latest().sentry) : null;
        setSentryKey(recording && CameraKeeper.get(context).onlySentryMissing(),
                recording && reading != null && (reading == 1 || reading == 2));
    }

    public void setSentryKey(boolean offered, boolean sentryOn) {
        if (sentryKey == null) {
            return;
        }
        if (offered) {
            if (sentry == SentryKey.TURNING_ON) {
                return;
            }
            cancelPendingLeave();
            if (sentry != SentryKey.OFFERED) {
                showSentry(SentryKey.OFFERED);
            }
            row.splitTo(true, true);
            return;
        }
        if (sentryOn) {
            if (sentry == SentryKey.HIDDEN || sentry == SentryKey.TURNING_OFF) {
                return;
            }
            if (sentry != SentryKey.LIT) {
                showSentry(SentryKey.LIT);
            }
            if (!pendingLeave) {
                leaveAfterLit();
            }
            return;
        }
        cancelPendingLeave();
        if (sentry != SentryKey.HIDDEN) {
            sentry = SentryKey.HIDDEN;
            sentryKey.setClickable(false);
        }
        row.splitTo(false, true);
    }

    private void leaveAfterLit() {
        pendingLeave = true;
        sentryKey.removeCallbacks(sentryLeave);
        if (lightAnimator != null) {
            return;
        }
        long shown = SystemClock.uptimeMillis() - litAt;
        sentryKey.postDelayed(sentryLeave, Math.max(0, SENTRY_LIT_HOLD_MS - shown));
    }

    private void leaveNow() {
        pendingLeave = false;
        row.splitTo(false, true);
    }

    private void cancelPendingLeave() {
        pendingLeave = false;
        sentryKey.removeCallbacks(sentryLeave);
    }

    static boolean withinReach(boolean leaving, float split) {
        return !leaving || split >= SENTRY_CANCEL_UNTIL;
    }

    private void onSentryKeyTapped() {
        if (sentry == SentryKey.OFFERED) {
            showSentry(SentryKey.TURNING_ON);
            SentrySwitch.turn(context, true, done -> settleSentry(SentryKey.TURNING_ON));
        } else if (sentry == SentryKey.LIT) {
            cancelPendingLeave();
            row.splitTo(true, true);
            showSentry(SentryKey.TURNING_OFF);
            SentrySwitch.turn(context, false, done -> settleSentry(SentryKey.TURNING_OFF));
        }
    }

    private void settleSentry(SentryKey waited) {
        if (sentry != waited) {
            return;
        }
        if (!row.isOpen()) {
            sentry = SentryKey.HIDDEN;
            return;
        }
        showSentry(waited == SentryKey.TURNING_ON ? SentryKey.OFFERED : SentryKey.LIT);
        Telemetry.get().reconcileNow(false, this::judgeSentry);
    }

    private void showSentry(SentryKey next) {
        boolean fresh = sentry == SentryKey.HIDDEN;
        sentry = next;
        sentryKey.setClickable(next == SentryKey.OFFERED || next == SentryKey.LIT);
        float dim = next == SentryKey.TURNING_ON || next == SentryKey.TURNING_OFF ? 0.5f : 1f;
        sentryIcon.setAlpha(dim);
        sentryLabel.setAlpha(dim);
        if (next == SentryKey.LIT) {
            lightTo(1f);
        } else if (next == SentryKey.OFFERED) {
            if (fresh) {
                if (lightAnimator != null) {
                    lightAnimator.cancel();
                }
                applyLit(0f);
            } else {
                lightTo(0f);
            }
        }
    }

    private void lightTo(float target) {
        if (lightAnimator != null) {
            if (lightTarget == target) {
                return;
            }
            lightAnimator.cancel();
        }
        boolean up = target >= 1f;
        float end = up ? 1f : SENTRY_SWEEP_BY;
        if (lit == target || (!up && lit <= end)) {
            applyLit(target);
            return;
        }
        lightTarget = target;
        ValueAnimator animator = ValueAnimator.ofFloat(lit, end);
        animator.setDuration(Math.max(1, up ? Math.round(SENTRY_LIGHT_MS * (1f - lit))
                : Math.round(SENTRY_UNLIGHT_MS * (lit - end) / (1f - end))));
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> applyLit((float) a.getAnimatedValue()));
        animator.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (lightAnimator == animation) {
                    lightAnimator = null;
                }
                if (cancelled) {
                    return;
                }
                applyLit(target);
                if (target >= 1f) {
                    litAt = SystemClock.uptimeMillis();
                    if (pendingLeave) {
                        sentryKey.postDelayed(sentryLeave, SENTRY_LIT_HOLD_MS);
                    }
                }
            }
        });
        lightAnimator = animator;
        animator.start();
    }

    private void applyLit(float value) {
        lit = Math.max(0f, Math.min(1f, value));
        int width = sentryIcon.getLayoutParams().width;
        int height = sentryIcon.getLayoutParams().height;
        float unit = width / ICON_UNITS;

        float lampLeft = LAMP_LEFT * unit;
        float lampWidth = (LAMP_RIGHT - LAMP_LEFT) * unit;
        lampWindow(lit, lampSpan);
        showThrough(sentryLampOn, lampLeft + lampSpan[0] * lampWidth, 0f, lampLeft + lampSpan[1] * lampWidth, height);

        float grow = part(lit, SENTRY_RAYS_FROM, SENTRY_RAYS_BY);
        float left = RAYS_LEFT_IN + (RAYS_LEFT_OUT - RAYS_LEFT_IN) * grow;
        float top = RAYS_TOP_IN + (RAYS_TOP_OUT - RAYS_TOP_IN) * grow;
        if (grow <= 0f) {
            sentryRaysOn.setVisibility(View.INVISIBLE);
        } else {
            showThrough(sentryRaysOn, left * unit, top * unit, (ICON_UNITS - left) * unit, height);
        }

        float swell = 1f + SENTRY_SWELL * (float) Math.sin(Math.PI * part(lit, SENTRY_SWELL_FROM, 1f));
        sentryIcon.setScaleX(swell);
        sentryIcon.setScaleY(swell);
    }

    private final float[] lampSpan = new float[2];

    static void lampWindow(float lit, float[] out) {
        float from;
        float to;
        if (lit <= 0f) {
            from = 0f;
            to = 0f;
        } else if (lit < SENTRY_SWEEP_BY) {
            float turns = lit / SENTRY_SWEEP_BY * SENTRY_SWEEPS;
            float within = turns - (float) Math.floor(turns);
            to = within * (1f + SENTRY_BAND);
            from = to - SENTRY_BAND;
        } else {
            from = 0f;
            to = part(lit, SENTRY_SWEEP_BY, SENTRY_FILL_BY);
        }
        out[0] = Math.max(0f, Math.min(1f, from));
        out[1] = Math.max(0f, Math.min(1f, to));
    }

    private void showThrough(View layer, float left, float top, float right, float bottom) {
        sentryClip.set(Math.round(left), Math.round(top), Math.round(right), Math.round(bottom));
        if (sentryClip.isEmpty()) {
            layer.setVisibility(View.INVISIBLE);
            return;
        }
        layer.setClipBounds(sentryClip);
        layer.setVisibility(View.VISIBLE);
    }

    static float part(float t, float from, float to) {
        return Math.max(0f, Math.min(1f, (t - from) / (to - from)));
    }

    private void onSplit(float split) {
        if (content != null) {
            content.setPaddingRelative(padStart - Math.round(SPLIT_PAD_START_DP * density * split),
                    content.getPaddingTop(), padEnd - Math.round(SPLIT_PAD_END_DP * density * split),
                    content.getPaddingBottom());
        }
        if (texts != null && texts.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) texts.getLayoutParams();
            int gap = textGap - Math.round(SPLIT_TEXT_GAP_DP * density * split);
            if (params.getMarginStart() != gap) {
                params.setMarginStart(gap);
                texts.setLayoutParams(params);
            }
        }
        if (sentry == SentryKey.LIT && !withinReach(!row.isOpen(), split)) {
            sentry = SentryKey.HIDDEN;
            sentryKey.setClickable(false);
        }
        boolean narrow = split > 0f;
        if (narrow == compact) {
            return;
        }
        compact = narrow;
        fitTitle();
    }

    private void showIdleDetail() {
        setDetail(context.getString(R.string.record_idle_detail, segmentMinutes));
    }

    private void setTitle(int res) {
        if (title != null) {
            title.setText(res);
            fitTitle();
        }
    }

    private void fitTitle() {
        if (title == null || titlePx <= 0f) {
            return;
        }
        float size = titlePx;
        int room = title.getWidth() - title.getPaddingStart() - title.getPaddingEnd();
        if (compact && room > 0 && title.length() > 0) {
            fitPaint.set(title.getPaint());
            fitPaint.setTextSize(titlePx);
            float need = fitPaint.measureText(title.getText(), 0, title.length());
            if (need > room) {
                float smallest = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, COMPACT_TITLE_MIN_SP,
                        context.getResources().getDisplayMetrics());
                size = Math.max(smallest, (float) Math.floor(titlePx * room / need));
                fitPaint.setTextSize(size);
                while (size > smallest && fitPaint.measureText(title.getText(), 0, title.length()) > room) {
                    size -= 1f;
                    fitPaint.setTextSize(size);
                }
            }
        }
        if (Math.abs(title.getTextSize() - size) > 0.5f) {
            title.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        }
    }

    private void setDetail(CharSequence text) {
        if (detail != null) {
            detail.setText(text);
        }
    }

    private void setIndeterminate(boolean on) {
        if (ring == null || ring.isIndeterminate() == on) {
            return;
        }
        int visibility = ring.getVisibility();
        ring.setVisibility(View.INVISIBLE);
        ring.setIndeterminate(on);
        ring.setVisibility(visibility);
    }

    private void morphTo(float target, boolean animate) {
        if (dotShape == null) {
            return;
        }
        if (morphAnimator != null) {
            morphAnimator.cancel();
        }
        if (!animate) {
            applyMorph(target);
            return;
        }
        morphAnimator = ValueAnimator.ofFloat(morph, target);
        morphAnimator.setDuration(MORPH_MS);
        morphAnimator.setInterpolator(new PathInterpolator(0.4f, 0f, 0.2f, 1f));
        morphAnimator.addUpdateListener(a -> applyMorph((float) a.getAnimatedValue()));
        morphAnimator.start();
    }

    private void applyMorph(float t) {
        morph = t;
        float scale = 1f - 0.23f * t;
        dotShape.setCornerRadius((13f - 6.5f * t) * density);
        dot.setScaleX(scale);
        dot.setScaleY(scale);
    }

    private void startPulse(long periodMs) {
        if (dot == null || (pulseAnimator != null && pulseAnimator.getDuration() == periodMs)) {
            return;
        }
        stopPulse();
        pulseAnimator = ValueAnimator.ofFloat(1f, 0.35f);
        pulseAnimator.setDuration(periodMs);
        pulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
        pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnimator.addUpdateListener(a -> dot.setAlpha((float) a.getAnimatedValue()));
        pulseAnimator.start();
    }

    private void stopPulse() {
        if (pulseAnimator != null) {
            pulseAnimator.cancel();
            pulseAnimator = null;
        }
        if (dot != null) {
            dot.setAlpha(1f);
        }
    }

    private void backgroundTo(int colorRes, boolean animate) {
        if (card == null) {
            return;
        }
        int to = color(colorRes);
        int from = card.getCardBackgroundColor().getDefaultColor();
        if (backgroundAnimator != null) {
            backgroundAnimator.cancel();
        }
        if (!animate || from == to) {
            card.setCardBackgroundColor(to);
            return;
        }
        backgroundAnimator = ValueAnimator.ofObject(new ArgbEvaluator(), from, to);
        backgroundAnimator.setDuration(MORPH_MS);
        backgroundAnimator.addUpdateListener(
                a -> card.setCardBackgroundColor((int) a.getAnimatedValue()));
        backgroundAnimator.start();
    }

    private int color(int res) {
        return ContextCompat.getColor(context, res);
    }

    static String clock(long ms) {
        long seconds = ms / 1000;
        long hours = seconds / 3600;
        return hours > 0
                ? String.format(Locale.US, "%d:%02d:%02d", hours, seconds / 60 % 60, seconds % 60)
                : String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60);
    }
}
