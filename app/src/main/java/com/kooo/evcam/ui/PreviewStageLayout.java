/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.content.Context;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import com.kooo.evcam.R;
import com.kooo.evcam.zeekr.FourLaneContainer;

public class PreviewStageLayout extends FrameLayout {

    public enum Arrangement {
        SINGLE,
        SIDE_BY_SIDE,
        THREE_BY_TWO
    }

    private static final float SURROUND_SHARE = 22f;
    private static final float CABIN_SHARE = 14f;

    private static final int LANE_FRONT = 0;
    private static final int LANE_REAR = 1;
    private static final int LANE_LEFT = 2;
    private static final int LANE_RIGHT = 3;

    private final Rect surroundRect = new Rect();
    private final Rect cabinRect = new Rect();
    private final int gutter;
    private View surround;
    private ViewGroup cabins;

    public PreviewStageLayout(Context context) {
        this(context, null);
    }

    public PreviewStageLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        gutter = getResources().getDimensionPixelSize(R.dimen.gutter);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        surround = findViewById(R.id.composite_wrapper);
        View column = findViewById(R.id.cabin_column);
        cabins = column instanceof ViewGroup ? (ViewGroup) column : null;
    }

    public Arrangement arrangement() {
        return arrangementOf(shown(surround), shownCabins());
    }

    public static Arrangement arrangementOf(boolean surround, int cabins) {
        if (!surround || cabins <= 0) {
            return Arrangement.SINGLE;
        }
        return cabins == 1 ? Arrangement.THREE_BY_TWO : Arrangement.SIDE_BY_SIDE;
    }

    public static void place(Arrangement arrangement, int width, int height, int gutter,
                             Rect surroundOut, Rect cabinsOut) {
        switch (arrangement) {
            case THREE_BY_TWO:
                surroundOut.set(0, 0, width, height);
                cabinsOut.set(Math.round(width / 3f), 0, width, Math.round(height / 2f));
                break;
            case SIDE_BY_SIDE:
                int surroundWidth = Math.round((width - gutter) * SURROUND_SHARE / (SURROUND_SHARE + CABIN_SHARE));
                surroundOut.set(0, 0, surroundWidth, height);
                cabinsOut.set(surroundWidth + gutter, 0, width, height);
                break;
            default:
                surroundOut.set(0, 0, width, height);
                cabinsOut.set(0, 0, width, height);
        }
    }

    public static float[] threeByTwoCell(int laneIndex) {
        float third = 1f / 3f;
        switch (laneIndex) {
            case LANE_FRONT:
                return new float[]{0f, 0f, third, 0.5f};
            case LANE_LEFT:
                return new float[]{0f, 0.5f, third, 0.5f};
            case LANE_REAR:
                return new float[]{third, 0.5f, third, 0.5f};
            case LANE_RIGHT:
                return new float[]{2f * third, 0.5f, third, 0.5f};
            default:
                return null;
        }
    }

    public static boolean placeThreeByTwo(FourLaneContainer.Cell cell) {
        float[] place = threeByTwoCell(cell.laneIndex);
        if (place == null) {
            return false;
        }
        cell.x = place[0];
        cell.y = place[1];
        cell.width = place[2];
        cell.height = place[3];
        cell.fit = FourLaneContainer.ScaleMode.FILL;
        cell.fitCorrected = FourLaneContainer.ScaleMode.FILL;
        return true;
    }

    private static boolean shown(View view) {
        return view != null && view.getVisibility() == VISIBLE;
    }

    private int shownCabins() {
        if (!shown(cabins)) {
            return 0;
        }
        int count = 0;
        for (int i = 0; i < cabins.getChildCount(); i++) {
            if (cabins.getChildAt(i).getVisibility() == VISIBLE) {
                count++;
            }
        }
        return count;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(width, height);
        place(arrangement(), width, height, gutter, surroundRect, cabinRect);
        measureIn(surround, surroundRect);
        measureIn(cabins, cabinRect);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        layoutIn(surround, surroundRect);
        layoutIn(cabins, cabinRect);
    }

    private static void measureIn(View child, Rect rect) {
        if (child != null && child.getVisibility() != GONE) {
            child.measure(MeasureSpec.makeMeasureSpec(rect.width(), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(rect.height(), MeasureSpec.EXACTLY));
        }
    }

    private static void layoutIn(View child, Rect rect) {
        if (child != null && child.getVisibility() != GONE) {
            child.layout(rect.left, rect.top, rect.right, rect.bottom);
        }
    }
}
