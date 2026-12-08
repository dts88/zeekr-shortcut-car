/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.R;
import com.kooo.evcam.settings.LicensePlate;

import java.util.List;
import java.util.Locale;

public final class InfoBarRenderer {

    public static final int HEIGHT = InfoBar.HEIGHT;

    private static final int BG = 0xFF2A2C30;
    private static final int DIVIDER = 0xFF34373B;
    private static final int TRACK = 0xFF3A3D42;
    private static final int ON = 0xFFF26B38;
    private static final int WARN = 0xFFF0555A;
    private static final int GO = 0xFF5BD37A;
    private static final int OFF = 0xFF7C8087;
    private static final int UNKNOWN_FILL = 0xFF3D4046;
    private static final int UNKNOWN_LINE = 0xFF8A8D93;
    private static final int SLASH = 0xFFF0F1F2;
    private static final int TEXT = 0xFFF0F1F2;
    private static final int TEXT_DIM = 0xFFA3A6AB;
    private static final int LEFT_YELLOW = 0xFFFFD54F;
    private static final int OUTLINE = 0xFFA3A6AB;
    private static final int LAMP_CORE = 0xFFFFF3EA;
    private static final int TAIL_DIM = 0xFFA8323A;
    private static final int TAIL_BRIGHT = 0xFFFF5A5F;
    private static final int MODE_COMFORT = 0xFF4DA3FF;
    private static final int MODE_SNOW = 0xFFF0F1F2;
    private static final int MODE_OTHER = 0xFFB07CFF;
    private static final int INDICATOR = 0xFF22E36B;

    private static final String[] ASSIST_LABELS = {"AEB", "FCW", "LDW", "LKA", "BSD", "RCW"};

    private static final float STEER_DIGIT_ROOM = 56f;

    private static final int BEAM_OFF = 0, BEAM_LOW = 1, BEAM_HIGH = 2;

    private static final int HIGH_BEAM_BLOOM_PASSES = 3;

    private static final float PLATE_HALF = 13f, PLATE_TOP = 70f, PLATE_BOTTOM = 80f;
    private static final float PLATE_ROOM = 24f;
    private static final float PLATE_TEXT_SIZE = 14f;
    private static final int PLATE_WEIGHT = 500;

    private static final int[] DOOR_BITS = {VehicleState.FRONT_LEFT, VehicleState.FRONT_RIGHT,
            VehicleState.REAR_LEFT, VehicleState.REAR_RIGHT};
    private static final int[] SEAT_BITS = {VehicleState.FRONT_LEFT, VehicleState.FRONT_RIGHT,
            VehicleState.REAR_LEFT, VehicleState.REAR_CENTER, VehicleState.REAR_RIGHT};
    private static final float[] SEAT_DX = {-14f, 14f, -18f, 0f, 18f};
    private static final float[] SEAT_DY = {-18f, -18f, 18f, 18f, 18f};

    private final int width;
    private final int logicalWidth;
    private final float scale;
    private final boolean strip;
    private List<InfoBarLayout.Placed> cells;
    private final Context context;
    private final String none;
    private int fittedSelection;
    private java.util.Set<String> selected;
    private final Bitmap bitmap;
    private final Canvas canvas;
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mono = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint plate = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String plateDigits = "";
    private final Path path = new Path();
    private final Path innerPath = new Path();
    private final RectF rect = new RectF();
    private final BlurMaskFilter highBeamBloom = new BlurMaskFilter(10f, BlurMaskFilter.Blur.NORMAL);
    private long lastVersion = -1;
    private boolean drawnOnce;

    public InfoBarRenderer(Context context, int width) {
        this(com.kooo.evcam.settings.Languages.localized(context),
                InfoBarLayout.fit(Math.max(2, width), InfoBar.selection(context)),
                Math.max(2, width), HEIGHT, 1f, true);
        fittedSelection = InfoBar.selectionVersion();
        selected = InfoBar.selection(context);
        readPlate();
    }

    public InfoBarRenderer(Context context, InfoBarLayout.Arrangement arrangement, float scale) {
        this(context, arrangement.cells, arrangement.width, arrangement.height, scale, false);
    }

    private InfoBarRenderer(Context context, List<InfoBarLayout.Placed> cells, int logicalWidth,
                            int logicalHeight, float scale, boolean strip) {
        this.context = strip ? context : null;
        this.none = context.getString(R.string.vi_v_none);
        this.cells = cells;
        this.logicalWidth = logicalWidth;
        this.scale = scale;
        this.strip = strip;
        this.width = Math.max(2, Math.round(logicalWidth * scale));
        this.bitmap = Bitmap.createBitmap(this.width, Math.max(2, Math.round(logicalHeight * scale)),
                Bitmap.Config.ARGB_8888);
        this.canvas = new Canvas(bitmap);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
        glow.setStrokeCap(Paint.Cap.ROUND);
        glow.setStrokeJoin(Paint.Join.ROUND);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        mono.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        plate.setTypeface(Typeface.create(Typeface.DEFAULT, PLATE_WEIGHT, false));
        plate.setColor(TEXT);
        plate.setTextAlign(Paint.Align.CENTER);
        plate.setTextSize(PLATE_TEXT_SIZE);
    }

    private void readPlate() {
        if (context == null) {
            return;
        }
        plateDigits = LicensePlate.infoBarDigits(new AppConfig(context).getLicensePlate());
        plate.setTextScaleX(1f);
        if (plateDigits.isEmpty()) {
            return;
        }
        float w = plate.measureText(plateDigits);
        if (w > PLATE_ROOM) {
            plate.setTextScaleX(PLATE_ROOM / w);
            w = plate.measureText(plateDigits);
            if (w > PLATE_ROOM) {
                plate.setTextScaleX(plate.getTextScaleX() * PLATE_ROOM / w);
            }
        }
    }

    public int width() {
        return width;
    }

    public Bitmap bitmap() {
        return bitmap;
    }

    public int cellCount() {
        return cells.size();
    }

    public boolean renderIfDue(VehicleState state) {
        boolean refit = false;
        if (strip && context != null) {
            int selection = InfoBar.selectionVersion();
            if (selection != fittedSelection) {
                selected = InfoBar.selection(context);
                cells = InfoBarLayout.fit(logicalWidth, selected);
                fittedSelection = selection;
                refit = true;
            }
        }
        if (drawnOnce && !refit && state.version == lastVersion) {
            return false;
        }
        draw(state);
        lastVersion = state.version;
        drawnOnce = true;
        return true;
    }

    public void recycle() {
        if (!bitmap.isRecycled()) {
            bitmap.recycle();
        }
    }

    private void draw(VehicleState s) {
        canvas.drawColor(BG);
        canvas.save();
        canvas.scale(scale, scale);
        if (strip) {
            fill.setColor(DIVIDER);
            canvas.drawRect(0, 0, logicalWidth, 2, fill);
        }
        for (InfoBarLayout.Placed placed : cells) {
            canvas.save();
            canvas.translate(placed.x, placed.y);
            if (placed.cell != null) {
                drawCell(placed.cell, s);
            } else {
                drawText(placed.text, placed.width, s.readings);
            }
            canvas.restore();
        }
        canvas.restore();
    }

    private void drawCell(InfoBarLayout.Cell cell, VehicleState s) {
        float cx = cell.width / 2f;
        float cy = HEIGHT / 2f;
        switch (cell) {
            case TURN:
                drawIndicators(cell.width, s.turnSignal, s.hazard,
                        lampBorder(lamp(s, Signal.BLIND_SPOT_LEFT), lamp(s, Signal.DOOR_WARNING_LEFT)),
                        lampBorder(lamp(s, Signal.BLIND_SPOT_RIGHT), lamp(s, Signal.DOOR_WARNING_RIGHT)));
                break;
            case STEERING:
                drawSteering(cx, cy, s.steeringDegrees);
                break;
            case GEAR:
                drawGear(cx, cy, s.gear, selected == null || selected.contains(Signal.DRIVE_MODE.name())
                        ? s.driveMode : null);
                break;
            case PEDALS:
                drawPedals(cell.width, s.brake, s.throttle);
                break;
            case SPEED:
                drawSpeed(cx, cy, s.speedKmh);
                break;
            case AUTO_HOLD:
                drawAutoHold(cx, cy, s.autoHold);
                break;
            case STOCK_360:
                drawStock360(cx, cy, s.stockSurroundShown);
                break;
            case SENTRY:
                drawSentry(cx, cy, s.sentry);
                break;
            case CABIN:
                drawCabin(cx, cy, s);
                break;
            case DRL:
                drawFrontView(cx, s.daytimeRunningLights, s.lowBeam, s.highBeam);
                break;
            case BEAMS:
                drawBeams(s.lowBeam, s.highBeam);
                break;
            case REAR_LAMPS:
                drawRearLamps(cx, s.rearPositionLamps, s.stopLamps, s.fogLights, s.reverseLamps);
                break;
            case ASSIST:
                drawAssist(new Boolean[]{s.aeb, s.forwardCollisionWarning,
                        s.laneDepartureWarning, s.laneKeepingAid, s.blindSpotAssist, s.rearCollisionWarning});
                break;
            case HORN:
                drawHorn(cx, cy, s.horn);
                break;
            case ODOMETER:
                drawOdometer(cx, cy, s.odometerKm);
                break;
            case POSITION:
                drawPosition(cx, cy, s.latitude, s.longitude);
                break;
            default:
                break;
        }
    }

    private static int lineTone(Boolean on) {
        if (on == null) {
            return UNKNOWN_LINE;
        }
        return on ? ON : OFF;
    }

    private void solid(Path p, Boolean on, boolean warn) {
        if (on == null) {
            fill.setColor(UNKNOWN_FILL);
            canvas.drawPath(p, fill);
            stroke.setColor(UNKNOWN_LINE);
            stroke.setStrokeWidth(4f);
            canvas.drawPath(p, stroke);
        } else {
            fill.setColor(on ? (warn ? WARN : ON) : OFF);
            canvas.drawPath(p, fill);
        }
    }

    private void solidRect(float l, float t, float r, float b, float radius, Boolean on, boolean warn) {
        rect.set(l, t, r, b);
        path.reset();
        path.addRoundRect(rect, radius, radius, Path.Direction.CW);
        solid(path, on, warn);
    }

    private void slash(float x0, float y0, float x1, float y1) {
        stroke.setColor(SLASH);
        stroke.setStrokeWidth(6f);
        canvas.drawLine(x0, y0, x1, y1, stroke);
    }

    private void line(float x0, float y0, float x1, float y1, float w, int color) {
        stroke.setColor(color);
        stroke.setStrokeWidth(w);
        canvas.drawLine(x0, y0, x1, y1, stroke);
    }

    private void centeredText(String s, float cx, float baseline, float size, int color, Paint paint) {
        paint.setTextSize(size);
        paint.setColor(color);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(s, cx, baseline, paint);
    }

    private Boolean lamp(VehicleState s, Signal signal) {
        return selected == null || selected.contains(signal.name()) ? s.mirrorLamps.get(signal) : null;
    }

    static int lampBorder(Boolean blindSpot, Boolean doorWarning) {
        if (Boolean.TRUE.equals(doorWarning)) {
            return WARN;
        }
        return Boolean.TRUE.equals(blindSpot) ? LEFT_YELLOW : 0;
    }

    private void drawIndicators(int cellWidth, Integer signal, Boolean hazard, int leftBorder, int rightBorder) {
        boolean unknown = signal == null && hazard == null;
        boolean haz = Boolean.TRUE.equals(hazard);
        Boolean leftOn = unknown ? null : (haz || (signal != null && signal == VehicleState.TURN_LEFT));
        Boolean rightOn = unknown ? null : (haz || (signal != null && signal == VehicleState.TURN_RIGHT));
        float cx = cellWidth / 2f;
        indicatorArrow(cellWidth, true, leftOn, leftBorder);
        indicatorArrow(cellWidth, false, rightOn, rightBorder);
        hazardMark(cx, HEIGHT / 2f, unknown ? null : haz);
        if (unknown) {
            slash(cx - 60, 88, cx + 60, 12);
        }
    }

    private void indicatorArrow(int cellWidth, boolean left, Boolean on, int border) {
        float cy = HEIGHT / 2f;
        float tip = left ? 10f : cellWidth - 10f;
        float d = left ? 1f : -1f;
        path.reset();
        path.moveTo(tip, cy);
        path.lineTo(tip + d * 24, cy - 23);
        path.lineTo(tip + d * 24, cy - 10);
        path.lineTo(tip + d * 43, cy - 10);
        path.lineTo(tip + d * 43, cy + 10);
        path.lineTo(tip + d * 24, cy + 10);
        path.lineTo(tip + d * 24, cy + 23);
        path.close();
        if (border != 0) {
            stroke.setColor(border);
            stroke.setStrokeWidth(6f);
            canvas.drawPath(path, stroke);
            fill.setColor(on == null ? UNKNOWN_FILL : on ? LAMP_CORE : BG);
            canvas.drawPath(path, fill);
        } else if (on == null) {
            fill.setColor(UNKNOWN_FILL);
            canvas.drawPath(path, fill);
            stroke.setColor(UNKNOWN_LINE);
            stroke.setStrokeWidth(4f);
            canvas.drawPath(path, stroke);
        } else if (!on) {
            stroke.setColor(OFF);
            stroke.setStrokeWidth(6f);
            canvas.drawPath(path, stroke);
        } else {
            lampGlow(path, INDICATOR, 8f);
            stroke.setColor(INDICATOR);
            stroke.setStrokeWidth(6f);
            canvas.drawPath(path, stroke);
            fill.setColor(LAMP_CORE);
            canvas.drawPath(path, fill);
        }
    }

    private void hazardMark(float cx, float cy, Boolean on) {
        triangle(path, cx, cy - 31, cy + 29, 34.64f);
        triangle(innerPath, cx, cy - 7, cy + 17, 13.86f);
        if (on == null) {
            fill.setColor(UNKNOWN_FILL);
            canvas.drawPath(path, fill);
            stroke.setColor(UNKNOWN_LINE);
        } else if (!on) {
            stroke.setColor(OFF);
        } else {
            lampGlow(path, WARN, 12f);
            fill.setColor(WARN);
            canvas.drawPath(path, fill);
            stroke.setColor(LAMP_CORE);
        }
        stroke.setStrokeWidth(6f);
        canvas.drawPath(path, stroke);
        canvas.drawPath(innerPath, stroke);
    }

    private static void triangle(Path p, float cx, float top, float bottom, float half) {
        p.reset();
        p.moveTo(cx, top);
        p.lineTo(cx + half, bottom);
        p.lineTo(cx - half, bottom);
        p.close();
    }

    private void lampGlow(Path p, int color, float width) {
        glow.setStyle(Paint.Style.FILL_AND_STROKE);
        glow.setStrokeWidth(width);
        glow.setColor(color);
        glow.setAlpha(200);
        glow.setMaskFilter(new BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL));
        canvas.drawPath(p, glow);
        glow.setMaskFilter(null);
    }

    private void drawSteering(float cx, float cy, Float degrees) {
        int ring = degrees == null ? UNKNOWN_LINE : ON;
        float r = 34f;
        canvas.save();
        if (degrees != null) {
            canvas.rotate(degrees, cx, cy);
        }
        stroke.setColor(ring);
        stroke.setStrokeWidth(7f);
        canvas.drawCircle(cx, cy, r, stroke);
        float inner = 22f;
        canvas.drawLine(cx - r, cy, cx - inner, cy, stroke);
        canvas.drawLine(cx + r, cy, cx + inner, cy, stroke);
        canvas.drawLine(cx, cy + r, cx, cy + inner, stroke);
        canvas.restore();
        if (degrees == null) {
            centeredText(none, cx, cy + 11, 32f, TEXT_DIM, text);
            slash(cx - 34, cy + 34, cx + 34, cy - 34);
            return;
        }
        int color = degrees < 0 ? LEFT_YELLOW : TEXT;
        String digits = String.format(Locale.US, "%d", Math.abs(Math.round(degrees)));
        float cellWidth = cx * 2f;
        text.setTextSize(32f);
        float tw = text.measureText(digits);
        float size = tw > STEER_DIGIT_ROOM ? 32f * STEER_DIGIT_ROOM / tw : 32f;
        text.setTextSize(size);
        float half = text.measureText(digits) / 2f;
        text.setTextAlign(Paint.Align.CENTER);
        haloText(digits, cx, cy + 11, color);
        float degX = cx + half + 2f;
        text.setTextSize(20f);
        float dw = text.measureText("°");
        float degRoom = cellWidth - degX;
        if (dw > degRoom) {
            text.setTextSize(20f * degRoom / dw);
        }
        text.setTextAlign(Paint.Align.LEFT);
        haloText("°", degX, cy, color);
    }

    private void haloText(String s, float x, float baseline, int color) {
        text.setStyle(Paint.Style.STROKE);
        text.setStrokeWidth(4f);
        text.setStrokeJoin(Paint.Join.ROUND);
        text.setColor(BG);
        canvas.drawText(s, x, baseline, text);
        text.setStyle(Paint.Style.FILL);
        text.setColor(color);
        canvas.drawText(s, x, baseline, text);
    }

    private void drawHorn(float cx, float cy, Boolean on) {
        int color = lineTone(on);
        path.reset();
        path.moveTo(cx - 30, cy - 9);
        path.lineTo(cx - 14, cy - 9);
        path.lineTo(cx + 4, cy - 22);
        path.lineTo(cx + 4, cy + 22);
        path.lineTo(cx - 14, cy + 9);
        path.lineTo(cx - 30, cy + 9);
        path.close();
        if (Boolean.TRUE.equals(on)) {
            fill.setColor(ON);
            canvas.drawPath(path, fill);
        } else {
            if (on == null) {
                fill.setColor(UNKNOWN_FILL);
                canvas.drawPath(path, fill);
            }
            stroke.setColor(color);
            stroke.setStrokeWidth(on == null ? 4f : 6f);
            canvas.drawPath(path, stroke);
        }
        stroke.setColor(color);
        stroke.setStrokeWidth(6f);
        for (int i = 0; i < 2; i++) {
            float r = 14 + i * 12;
            rect.set(cx + 4 - r, cy - r, cx + 4 + r, cy + r);
            canvas.drawArc(rect, -40, 80, false, stroke);
        }
        if (on == null) {
            slash(cx - 30, cy + 30, cx + 30, cy - 30);
        }
    }

    private void drawGear(float cx, float cy, String gear, Integer driveMode) {
        boolean known = gear != null && !gear.isEmpty();
        int mode = known ? driveModeColor(driveMode) : 0;
        rect.set(cx - 24, cy - 24, cx + 24, cy + 24);
        if (mode != 0 && driveMode == Signal.DRIVE_MODE_SPORT) {
            glowOutline(rect, 9, mode);
        }
        stroke.setColor(!known ? UNKNOWN_LINE : mode != 0 ? mode : ON);
        stroke.setStrokeWidth(6f);
        canvas.drawRoundRect(rect, 9, 9, stroke);
        if (known) {
            centeredText(gear, cx, cy + 13, 36f, TEXT, text);
        } else {
            slash(cx - 24, cy + 24, cx + 24, cy - 24);
        }
    }

    private static int driveModeColor(Integer driveMode) {
        if (driveMode == null) {
            return 0;
        }
        if (driveMode == Signal.DRIVE_MODE_COMFORT) {
            return MODE_COMFORT;
        }
        if (driveMode == Signal.DRIVE_MODE_STANDARD) {
            return ON;
        }
        if (driveMode == Signal.DRIVE_MODE_SPORT) {
            return TAIL_BRIGHT;
        }
        if (driveMode == Signal.DRIVE_MODE_SNOW) {
            return MODE_SNOW;
        }
        return MODE_OTHER;
    }

    private void glowOutline(android.graphics.RectF r, float radius, int color) {
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeWidth(12f);
        glow.setColor(color);
        glow.setAlpha(200);
        glow.setMaskFilter(new BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL));
        canvas.drawRoundRect(r, radius, radius, glow);
        glow.setMaskFilter(null);
    }

    private void drawPedals(int cellWidth, Float brake, Float throttle) {
        drawDepthBar(cellWidth, 14f, brake, WARN);
        drawDepthBar(cellWidth, 62f, throttle, GO);
    }

    private void drawDepthBar(int cellWidth, float top, Float value, int color) {
        float bottom = top + 24f;
        String number = value == null ? none : String.format(Locale.US, "%d", Math.round(value * 100f));
        text.setTextSize(30f);
        text.setColor(value == null ? TEXT_DIM : TEXT);
        text.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(number, 52f, bottom - 1f, text);
        float left = 62f;
        float right = cellWidth - 8f;
        rect.set(left, top, right, bottom);
        fill.setColor(TRACK);
        canvas.drawRoundRect(rect, 6, 6, fill);
        if (value != null) {
            float w = (right - left) * Math.max(0f, Math.min(1f, value));
            if (w > 0f) {
                rect.set(left, top, left + Math.max(w, 8f), bottom);
                fill.setColor(color);
                canvas.drawRoundRect(rect, 6, 6, fill);
            }
        } else {
            float mid = (left + right) / 2f;
            slash(mid - 12, bottom - 2, mid + 12, top + 2);
        }
    }

    private void drawSpeed(float cx, float cy, Float kmh) {
        float cellWidth = cx * 2f;
        String number = kmh == null ? none : String.format(Locale.US, "%d", Math.round(kmh));
        text.setTextSize(64f);
        float room = cellWidth - 60f;
        float tw = text.measureText(number);
        if (tw > room) {
            text.setTextSize(64f * room / tw);
        }
        text.setColor(kmh == null ? TEXT_DIM : TEXT);
        text.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(number, cellWidth - 60f, 72f, text);
        text.setTextSize(22f);
        float uw = text.measureText("km/h");
        if (uw > 52f) {
            text.setTextSize(22f * 52f / uw);
        }
        text.setColor(TEXT_DIM);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("km/h", cellWidth - 52f, 72f, text);
        if (kmh == null) {
            slash(cx - 34, cy + 34, cx + 34, cy - 34);
        }
    }

    private void drawAutoHold(float cx, float cy, Boolean on) {
        int color = lineTone(on);
        stroke.setColor(color);
        stroke.setStrokeWidth(6f);
        canvas.drawCircle(cx, cy, 25, stroke);
        centeredText("A", cx, cy + 12, 32f, color, text);
        if (on == null) {
            slash(cx - 25, cy + 25, cx + 25, cy - 25);
        }
    }

    private void drawSentry(float cx, float cy, Integer code) {
        path.reset();
        path.moveTo(cx, cy - 30);
        path.lineTo(cx + 24, cy - 21);
        path.lineTo(cx + 24, cy + 1);
        path.quadTo(cx + 24, cy + 21, cx, cy + 31);
        path.quadTo(cx - 24, cy + 21, cx - 24, cy + 1);
        path.lineTo(cx - 24, cy - 21);
        path.close();
        boolean on = code != null && code > 0;
        if (code == null) {
            fill.setColor(UNKNOWN_FILL);
            canvas.drawPath(path, fill);
            stroke.setColor(UNKNOWN_LINE);
            stroke.setStrokeWidth(4f);
            canvas.drawPath(path, stroke);
            slash(cx - 30, cy + 30, cx + 30, cy - 30);
            return;
        }
        if (!on) {
            stroke.setColor(OFF);
            stroke.setStrokeWidth(6f);
            canvas.drawPath(path, stroke);
            return;
        }
        if (Sentry.triggered(code)) {
            boolean alarm = code == Sentry.ALARM;
            fill.setColor(alarm ? WARN : LEFT_YELLOW);
            canvas.drawPath(path, fill);
            fill.setColor(alarm ? TEXT : BG);
            rect.set(cx - 4.5f, cy - 19, cx + 4.5f, cy + 5);
            canvas.drawRoundRect(rect, 4.5f, 4.5f, fill);
            canvas.drawCircle(cx, cy + 14, 5, fill);
            return;
        }
        fill.setColor(ON);
        canvas.drawPath(path, fill);
        if (code == 2) {
            path.reset();
            path.moveTo(cx - 15, cy);
            path.quadTo(cx, cy - 13, cx + 15, cy);
            path.quadTo(cx, cy + 13, cx - 15, cy);
            path.close();
            fill.setColor(LAMP_CORE);
            canvas.drawPath(path, fill);
            fill.setColor(BG);
            canvas.drawCircle(cx, cy, 5, fill);
        }
    }

    private void drawStock360(float cx, float cy, Boolean shown) {
        int color = lineTone(shown);
        solidRect(cx - 9, cy - 15, cx + 9, cy + 15, 5, shown, false);
        stroke.setColor(color);
        stroke.setStrokeWidth(6f);
        rect.set(cx - 27, cy - 27, cx + 27, cy + 27);
        for (int start = -160; start < 200; start += 90) {
            canvas.drawArc(rect, start, 50, false, stroke);
        }
        if (shown == null) {
            slash(cx - 28, cy + 28, cx + 28, cy - 28);
        }
    }

    private void drawCabin(float cx, float cy, VehicleState s) {
        Integer doors = s.doorsOpen;
        boolean anySeat = false;
        for (int bit : SEAT_BITS) {
            if (s.seat(bit) != VehicleState.SEAT_UNKNOWN) {
                anySeat = true;
                break;
            }
        }
        boolean unknown = doors == null && !anySeat;
        stroke.setColor(unknown ? UNKNOWN_LINE : OUTLINE);
        stroke.setStrokeWidth(6f);
        rect.set(cx - 32, cy - 40, cx + 32, cy + 40);
        canvas.drawRoundRect(rect, 16, 16, stroke);

        for (int i = 0; i < 4; i++) {
            boolean left = i % 2 == 0;
            boolean front = i < 2;
            Boolean open = doors == null ? null : (doors & DOOR_BITS[i]) != 0;
            float hx = left ? cx - 32 : cx + 32;
            float hy = front ? cy - 28 : cy + 4;
            canvas.save();
            if (Boolean.TRUE.equals(open)) {
                canvas.rotate(left ? 40f : -40f, hx, hy);
            }
            solidRect(left ? hx - 9 : hx, hy, left ? hx : hx + 9, hy + 24, 3, open, true);
            canvas.restore();
        }

        for (int i = 0; i < SEAT_BITS.length; i++) {
            drawSeat(cx + SEAT_DX[i], cy + SEAT_DY[i], s.seat(SEAT_BITS[i]));
        }
        if (unknown) {
            slash(cx - 34, cy + 34, cx + 34, cy - 34);
        }
    }

    private void drawSeat(float x, float y, int state) {
        rect.set(x - 8, y - 8, x + 8, y + 8);
        switch (state) {
            case VehicleState.SEAT_BELTED:
                stroke.setColor(OUTLINE);
                stroke.setStrokeWidth(4f);
                canvas.drawRoundRect(rect, 3, 3, stroke);
                line(x - 5, y - 5, x + 5, y + 5, 4f, OUTLINE);
                break;
            case VehicleState.SEAT_UNBELTED:
                fill.setColor(WARN);
                canvas.drawRoundRect(rect, 3, 3, fill);
                break;
            case VehicleState.SEAT_OCCUPIED:
                fill.setColor(OUTLINE);
                canvas.drawRoundRect(rect, 3, 3, fill);
                break;
            case VehicleState.SEAT_EMPTY:
                stroke.setColor(OFF);
                stroke.setStrokeWidth(4f);
                canvas.drawRoundRect(rect, 3, 3, stroke);
                break;
            default:
                fill.setColor(UNKNOWN_FILL);
                canvas.drawRoundRect(rect, 3, 3, fill);
                stroke.setColor(UNKNOWN_LINE);
                stroke.setStrokeWidth(4f);
                canvas.drawRoundRect(rect, 3, 3, stroke);
                line(x - 5, y + 5, x + 5, y - 5, 4f, SLASH);
                break;
        }
    }

    private void drawFrontView(float cx, Boolean drl, Boolean low, Boolean high) {
        boolean unknown = drl == null && low == null && high == null;
        boolean stripsOn = Boolean.TRUE.equals(drl);
        int beam = Boolean.TRUE.equals(high) ? BEAM_HIGH : (Boolean.TRUE.equals(low) ? BEAM_LOW : BEAM_OFF);
        int lampOff = unknown ? UNKNOWN_FILL : OFF;
        path.reset();
        path.moveTo(cx - 45, 86);
        path.lineTo(cx - 43, 50);
        path.quadTo(cx - 41, 44, cx - 35, 42);
        path.lineTo(cx - 23, 22);
        path.quadTo(cx - 21, 20, cx - 17, 20);
        path.lineTo(cx + 17, 20);
        path.quadTo(cx + 21, 20, cx + 23, 22);
        path.lineTo(cx + 35, 42);
        path.quadTo(cx + 41, 44, cx + 43, 50);
        path.lineTo(cx + 45, 86);
        path.close();
        stroke.setColor(unknown ? UNKNOWN_LINE : OUTLINE);
        stroke.setStrokeWidth(5f);
        canvas.drawPath(path, stroke);
        path.reset();
        path.moveTo(cx - 29, 42);
        path.lineTo(cx - 19, 26);
        path.lineTo(cx + 19, 26);
        path.lineTo(cx + 29, 42);
        path.close();
        stroke.setColor(unknown ? UNKNOWN_LINE : OFF);
        stroke.setStrokeWidth(4f);
        canvas.drawPath(path, stroke);
        fill.setColor(UNKNOWN_FILL);
        rect.set(cx - 49, 84, cx - 31, 92);
        canvas.drawRoundRect(rect, 3, 3, fill);
        rect.set(cx + 31, 84, cx + 49, 92);
        canvas.drawRoundRect(rect, 3, 3, fill);
        rect.set(cx - 13, 70, cx + 13, 80);
        canvas.drawRoundRect(rect, 2, 2, fill);
        rect.set(cx - 41, 49, cx + 41, 59);
        canvas.drawRoundRect(rect, 3, 3, fill);
        fill.setColor(unknown ? UNKNOWN_LINE : OFF);
        rect.set(cx - 4, 50, cx + 4, 58);
        canvas.drawRoundRect(rect, 1.5f, 1.5f, fill);
        float t = 66f;
        float b = 72f;
        for (int d = -1; d <= 1; d += 2) {
            float ml = d < 0 ? cx - 39 : cx + 23;
            float mr = d < 0 ? cx - 23 : cx + 39;
            if (beam == BEAM_HIGH) {
                glow.setStyle(Paint.Style.FILL);
                glow.setColor(LAMP_CORE);
                glow.setAlpha(255);
                glow.setMaskFilter(highBeamBloom);
                rect.set(ml - 4, t - 6, mr + 4, b + 6);
                for (int i = 0; i < HIGH_BEAM_BLOOM_PASSES; i++) {
                    canvas.drawRoundRect(rect, 6, 6, glow);
                }
                glow.setMaskFilter(null);
            }
            if (beam != BEAM_OFF) {
                glowRect(ml - 2, t - 2, mr + 2, b + 2, 3, LAMP_CORE);
            }
        }
        for (int d = -1; d <= 1; d += 2) {
            float sl = d < 0 ? cx - 42 : cx + 9;
            float sr = d < 0 ? cx - 9 : cx + 42;
            if (stripsOn) {
                glowRect(sl - 2, 55, sr + 2, 65, 4, LAMP_CORE);
            }
            lamp(sl, 57, sr, 63, 3, stripsOn ? LAMP_CORE : lampOff);
        }
        for (int d = -1; d <= 1; d += 2) {
            float ml = d < 0 ? cx - 39 : cx + 23;
            float mr = d < 0 ? cx - 23 : cx + 39;
            lamp(ml, t, mr, b, 2, beam != BEAM_OFF ? LAMP_CORE : lampOff);
        }
        if (!plateDigits.isEmpty()) {
            canvas.save();
            canvas.clipRect(cx - PLATE_HALF, PLATE_TOP, cx + PLATE_HALF, PLATE_BOTTOM);
            canvas.drawText(plateDigits, cx, PLATE_BOTTOM, plate);
            canvas.restore();
        }
        if (unknown) {
            slash(cx - 45, 88, cx + 45, 14);
        }
    }

    private void drawBeams(Boolean low, Boolean high) {
        boolean lowOn = Boolean.TRUE.equals(low);
        boolean highOn = Boolean.TRUE.equals(high);
        drawHeadlamp(low == null && high == null, lowOn || highOn, highOn ? (lowOn ? 2 : 4) : 0);
    }

    private void drawHeadlamp(boolean unknown, boolean lit, int straight) {
        path.reset();
        path.moveTo(60, 20);
        rect.set(34, 20, 86, 80);
        path.arcTo(rect, -90, 180, false);
        path.close();
        if (unknown) {
            fill.setColor(UNKNOWN_FILL);
            canvas.drawPath(path, fill);
            stroke.setColor(UNKNOWN_LINE);
            stroke.setStrokeWidth(4f);
            canvas.drawPath(path, stroke);
        } else if (lit) {
            fill.setColor(ON);
            canvas.drawPath(path, fill);
        } else {
            stroke.setColor(OFF);
            stroke.setStrokeWidth(6f);
            canvas.drawPath(path, stroke);
        }
        int color = unknown ? UNKNOWN_LINE : (lit ? LAMP_CORE : OFF);
        for (int i = 0; i < 4; i++) {
            float y = 28 + i * 14;
            float y1 = i < straight ? y : y + 10;
            if (lit) {
                glowLine(50, y, 12, y1);
            }
            line(50, y, 12, y1, 6f, color);
        }
        if (unknown) {
            slash(14, 86, 84, 14);
        }
    }

    private void drawRearLamps(float cx, Boolean position, Boolean stop, Boolean fog, Boolean reverse) {
        canvas.save();
        canvas.translate(cx - 75f, 0f);
        boolean unknown = position == null && stop == null && fog == null && reverse == null;
        boolean braking = Boolean.TRUE.equals(stop);
        boolean fogOn = Boolean.TRUE.equals(fog);
        boolean reversing = Boolean.TRUE.equals(reverse);
        path.reset();
        path.moveTo(30, 86);
        path.lineTo(32, 50);
        path.quadTo(34, 44, 40, 42);
        path.lineTo(52, 22);
        path.quadTo(54, 20, 58, 20);
        path.lineTo(92, 20);
        path.quadTo(96, 20, 98, 22);
        path.lineTo(110, 42);
        path.quadTo(116, 44, 118, 50);
        path.lineTo(120, 86);
        path.close();
        stroke.setColor(unknown ? UNKNOWN_LINE : OUTLINE);
        stroke.setStrokeWidth(5f);
        canvas.drawPath(path, stroke);
        path.reset();
        path.moveTo(46, 42);
        path.lineTo(56, 26);
        path.lineTo(94, 26);
        path.lineTo(104, 42);
        path.close();
        stroke.setColor(unknown ? UNKNOWN_LINE : OFF);
        stroke.setStrokeWidth(4f);
        canvas.drawPath(path, stroke);
        fill.setColor(UNKNOWN_FILL);
        rect.set(26, 84, 44, 92);
        canvas.drawRoundRect(rect, 3, 3, fill);
        rect.set(106, 84, 124, 92);
        canvas.drawRoundRect(rect, 3, 3, fill);
        if (braking) {
            glowRect(58, 27, 92, 35, 3, TAIL_BRIGHT);
        }
        lamp(60, 28, 90, 34, 2, braking ? TAIL_BRIGHT : UNKNOWN_FILL);
        if (braking) {
            glowRect(32, 48, 118, 64, 6, TAIL_BRIGHT);
            lamp(34, 50, 116, 62, 4, TAIL_BRIGHT);
        } else {
            lamp(34, 52, 116, 59, 3, Boolean.TRUE.equals(position) ? TAIL_DIM : UNKNOWN_FILL);
        }
        float[][] sides = {{38, 52}, {98, 84}};
        for (float[] side : sides) {
            float fx = side[0];
            float rx = side[1];
            if (fogOn) {
                glowRect(fx - 2, 68, fx + 16, 82, 4, TAIL_BRIGHT);
            }
            lamp(fx, 70, fx + 14, 80, 3, fogOn ? TAIL_BRIGHT : UNKNOWN_FILL);
            if (reversing) {
                glowRect(rx - 2, 68, rx + 16, 82, 4, LAMP_CORE);
            }
            lamp(rx, 70, rx + 14, 80, 3, reversing ? LAMP_CORE : UNKNOWN_FILL);
        }
        if (unknown) {
            slash(30, 88, 120, 14);
        }
        canvas.restore();
    }

    private void lamp(float l, float t, float r, float b, float radius, int color) {
        rect.set(l, t, r, b);
        fill.setColor(color);
        canvas.drawRoundRect(rect, radius, radius, fill);
    }

    private void glowRect(float l, float t, float r, float b, float radius, int color) {
        glow.setStyle(Paint.Style.FILL);
        glow.setColor(color);
        glow.setAlpha(170);
        glow.setMaskFilter(new BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL));
        rect.set(l, t, r, b);
        canvas.drawRoundRect(rect, radius, radius, glow);
        glow.setMaskFilter(null);
    }

    private void glowLine(float x0, float y0, float x1, float y1) {
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeWidth(11f);
        glow.setColor(ON);
        glow.setAlpha(200);
        glow.setMaskFilter(new BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL));
        canvas.drawLine(x0, y0, x1, y1, glow);
        glow.setMaskFilter(null);
    }

    private void drawAssist(Boolean[] states) {
        float badgeW = 58f;
        float badgeH = 36f;
        float gap = 6f;
        float x0 = 7f;
        for (int i = 0; i < ASSIST_LABELS.length; i++) {
            float left = x0 + (i % 3) * (badgeW + gap);
            float top = i < 3 ? 10f : 54f;
            Boolean on = states[i];
            rect.set(left, top, left + badgeW, top + badgeH);
            if (on == null) {
                fill.setColor(UNKNOWN_FILL);
                canvas.drawRoundRect(rect, 9, 9, fill);
                stroke.setColor(UNKNOWN_LINE);
                stroke.setStrokeWidth(4f);
            } else {
                stroke.setColor(on ? ON : OFF);
                stroke.setStrokeWidth(5f);
            }
            canvas.drawRoundRect(rect, 9, 9, stroke);
            centeredText(ASSIST_LABELS[i], left + badgeW / 2f, top + 25f, 20f,
                    on == null ? UNKNOWN_LINE : (on ? ON : OFF), text);
            if (on == null) {
                line(left + 5, top + badgeH - 5, left + badgeW - 5, top + 5, 5f, SLASH);
            }
        }
    }

    private void drawOdometer(float cx, float cy, Float km) {
        String label = km == null ? none + " km" : String.format(Locale.US, "%d km", Math.round(km));
        mono.setTextSize(28f);
        mono.setColor(km == null ? TEXT_DIM : TEXT);
        mono.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(label, 4, 61, mono);
        if (km == null) {
            slash(cx - 28, cy + 28, cx + 28, cy - 28);
        }
    }

    private void drawText(Signal signal, int cellWidth, Readings readings) {
        if (context == null) {
            return;
        }
        Object value = readings == null ? null : readings.get(signal);
        float room = cellWidth - 8;
        text.setTextAlign(Paint.Align.LEFT);
        text.setTextSize(22f);
        text.setColor(TEXT_DIM);
        canvas.drawText(fit(context.getString(signal.labelRes), room, text), 4, 36, text);
        text.setTextSize(30f);
        text.setColor(value == null ? TEXT_DIM : TEXT);
        canvas.drawText(fit(SignalText.text(context, signal, value), room, text), 4, 76, text);
        if (value == null) {
            float cx = cellWidth / 2f;
            float cy = HEIGHT / 2f;
            slash(cx - 28, cy + 28, cx + 28, cy - 28);
        }
    }

    private static String fit(String s, float room, Paint paint) {
        if (paint.measureText(s) <= room) {
            return s;
        }
        int end = s.length();
        while (end > 1 && paint.measureText(s, 0, end) + paint.measureText("…") > room) {
            end--;
        }
        return s.substring(0, end) + "…";
    }

    private void drawPosition(float cx, float cy, Double lat, Double lon) {
        boolean known = lat != null && lon != null;
        mono.setTextSize(26f);
        mono.setColor(known ? TEXT : TEXT_DIM);
        mono.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(known ? String.format(Locale.US, "%.6f", lat) : none, 4, 44, mono);
        canvas.drawText(known ? String.format(Locale.US, "%.6f", lon) : none, 4, 78, mono);
        if (!known) {
            slash(cx - 28, cy + 28, cx + 28, cy - 28);
        }
    }
}
