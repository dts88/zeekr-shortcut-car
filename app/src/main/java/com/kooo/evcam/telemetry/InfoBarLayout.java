/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import com.kooo.evcam.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class InfoBarLayout {

    public static final String POSITION_ITEM = "POSITION";

    public enum Cell {
        TURN(184, R.string.vi_cell_turn, Signal.INDICATOR, Signal.INDICATOR_DISPLAY, Signal.TURN_LEFT, Signal.TURN_RIGHT,
                Signal.BLIND_SPOT_LEFT, Signal.BLIND_SPOT_RIGHT, Signal.DOOR_WARNING_LEFT, Signal.DOOR_WARNING_RIGHT),
        STEERING(78, R.string.vi_cell_steering, Signal.STEERING),
        GEAR(70, R.string.vi_cell_gear, Signal.GEAR, Signal.DRIVE_MODE),
        PEDALS(170, R.string.vi_cell_pedals, Signal.BRAKE_DEPTH, Signal.THROTTLE_DEPTH, Signal.BRAKE_PEDAL),
        SPEED(172, R.string.vi_cell_speed, Signal.SPEED),
        AUTO_HOLD(70, R.string.vi_cell_auto_hold, Signal.AUTO_HOLD_ACTIVE),
        STOCK_360(80, R.string.vi_cell_stock_360, Signal.STOCK_360),
        SENTRY(80, R.string.vi_cell_sentry, Signal.SENTRY_MODE),
        CABIN(110, R.string.vi_cell_cabin, Signal.DOOR_DRIVER, Signal.DOOR_PASSENGER, Signal.DOOR_REAR_LEFT,
                Signal.DOOR_REAR_RIGHT, Signal.BELT_DRIVER, Signal.BELT_PASSENGER,
                Signal.SEAT_DRIVER, Signal.SEAT_PASSENGER,
                Signal.SEAT_REAR_LEFT, Signal.SEAT_REAR_CENTER, Signal.SEAT_REAR_RIGHT),
        DRL(106, R.string.vi_cell_front_view, Signal.DRL, Signal.FRONT_POSITION_LAMP, Signal.LOW_BEAM,
                Signal.HIGH_BEAM, Signal.HIGH_BEAM_FLASH),
        BEAMS(90, R.string.vi_cell_beams, Signal.LOW_BEAM, Signal.HIGH_BEAM, Signal.HIGH_BEAM_FLASH),
        REAR_LAMPS(106, R.string.vi_cell_rear_lamps, Signal.REAR_POSITION_LAMP, Signal.STOP_LAMP, Signal.REAR_FOG,
                Signal.REVERSE_LAMP),
        ASSIST(200, R.string.vi_cell_assist, Signal.AEB, Signal.FCW, Signal.LDW, Signal.LKA, Signal.LANE_CHANGE_ASSIST, Signal.RCW),
        ODOMETER(160, R.string.vi_cell_odometer, Signal.ODOMETER),
        POSITION(170, R.string.vi_cell_position),
        HORN(80, 0, false);

        public final int width;
        public final int labelRes;
        public final boolean onStrip;
        private final Signal[] signals;

        Cell(int width, int labelRes, Signal... signals) {
            this(width, labelRes, true, signals);
        }

        Cell(int width, int labelRes, boolean onStrip, Signal... signals) {
            this.width = width;
            this.labelRes = labelRes;
            this.onStrip = onStrip;
            this.signals = signals;
        }

        public List<Signal> signals() {
            return Collections.unmodifiableList(Arrays.asList(signals));
        }

        boolean selectedBy(Set<String> selection) {
            if (this == POSITION) {
                return selection.contains(POSITION_ITEM);
            }
            for (Signal s : signals) {
                if (selection.contains(s.name())) {
                    return true;
                }
            }
            return false;
        }
    }

    public static final int MARGIN = 16;
    public static final int GAP = 12;
    public static final int TEXT_WIDTH = 170;

    public static final class Placed {
        public final Cell cell;
        public final Signal text;
        public final int x;
        public final int y;
        public final int width;

        Placed(Cell cell, Signal text, int x, int y, int width) {
            this.cell = cell;
            this.text = text;
            this.x = x;
            this.y = y;
            this.width = width;
        }
    }

    public static final class Arrangement {
        public final List<Placed> cells;
        public final int width;
        public final int height;

        Arrangement(List<Placed> cells, int width, int height) {
            this.cells = cells;
            this.width = width;
            this.height = height;
        }
    }

    static final Cell[][] PANEL_ROWS = {
            {Cell.HORN, Cell.PEDALS},
    };

    private InfoBarLayout() {
    }

    public static Arrangement panel() {
        int widest = 0;
        for (Cell[] row : PANEL_ROWS) {
            widest = Math.max(widest, rowWidth(row));
        }
        int width = widest + 2 * MARGIN;
        List<Placed> placed = new ArrayList<>();
        int y = 0;
        for (Cell[] row : PANEL_ROWS) {
            int x = (width - rowWidth(row)) / 2;
            for (Cell cell : row) {
                placed.add(new Placed(cell, null, x, y, cell.width));
                x += cell.width + GAP;
            }
            y += InfoBar.HEIGHT + GAP;
        }
        return new Arrangement(placed, width, y - GAP);
    }

    public static Arrangement single(Cell cell) {
        return new Arrangement(Collections.singletonList(new Placed(cell, null, 0, 0, cell.width)),
                cell.width, InfoBar.HEIGHT);
    }

    private static int rowWidth(Cell[] row) {
        int w = 0;
        for (Cell cell : row) {
            w += (w == 0 ? 0 : GAP) + cell.width;
        }
        return w;
    }

    public static List<Cell> cellsFor(String item) {
        Set<String> one = Collections.singleton(item);
        List<Cell> cells = new ArrayList<>();
        for (Cell cell : Cell.values()) {
            if (cell.onStrip && cell.selectedBy(one)) {
                cells.add(cell);
            }
        }
        return cells;
    }

    public static boolean hasIcon(Signal signal) {
        return !cellsFor(signal.name()).isEmpty();
    }

    public static Set<String> defaultSelection() {
        Set<String> names = new LinkedHashSet<>();
        for (Cell cell : Cell.values()) {
            if (!cell.onStrip || cell == Cell.ASSIST) {
                continue;
            }
            for (Signal s : cell.signals) {
                if (s.usable()) {
                    names.add(s.name());
                }
            }
        }
        names.add(POSITION_ITEM);
        return names;
    }

    public static List<Placed> fit(int width, Set<String> selection) {
        List<Placed> placed = new ArrayList<>();
        int right = width - MARGIN;
        int x = MARGIN;
        for (Cell cell : Cell.values()) {
            if (!cell.onStrip || !cell.selectedBy(selection)) {
                continue;
            }
            if (x + cell.width > right) {
                return placed;
            }
            placed.add(new Placed(cell, null, x, 0, cell.width));
            x += cell.width + GAP;
        }
        for (Signal signal : Signal.values()) {
            if (!selection.contains(signal.name()) || hasIcon(signal)) {
                continue;
            }
            if (x + TEXT_WIDTH > right) {
                return placed;
            }
            placed.add(new Placed(null, signal, x, 0, TEXT_WIDTH));
            x += TEXT_WIDTH + GAP;
        }
        return placed;
    }
}
