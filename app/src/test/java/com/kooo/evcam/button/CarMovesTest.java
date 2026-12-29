/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 jlunnn - https://github.com/jlunnn
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.button;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.kooo.evcam.telemetry.CarAccess;
import com.kooo.evcam.telemetry.CarNames;
import com.kooo.evcam.telemetry.Signal;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;

public class CarMovesTest {

    private static final int ALL = 0x80000000;
    private static final int DRIVER = 1;
    private static final int PASSENGER = 4;
    private static final int ROW_2_LEFT = 0x10;
    private static final int ROW_2_RIGHT = 0x40;

    private static final int HEAT = 0x1000;
    private static final int VENT = 0x2000;
    private static final int MASSAGE_SWITCH = 0x3000;
    private static final int MASSAGE = 0x3100;
    private static final int CIRCULATION = 0x4000;
    private static final int POWER_SAVING = 0x5000;
    private static final int LOCK = 0x6000;
    private static final int DAY_LIGHT = 0x7000;
    private static final int POSITION_LIGHT = 0x7100;
    private static final int FRAGRANCE_SWITCH = 0x8000;
    private static final int FRAGRANCE_LEVEL = 0x8100;
    private static final int FRAGRANCE_SLOT = 0x8200;
    private static final int FRAGRANCE_TYPE = 0x8300;
    private static final int VIEW_360 = 0x9000;
    private static final int MIRROR = 0xA000;
    private static final int SENTRY = 0xB000;
    private static final int TEMP = 0xC000;
    private static final int CLIMATE_POWER = 0xC100;
    private static final int AMBIENT_ON = 0xD000;
    private static final int AMBIENT_MODE = 0xD300;
    private static final int AMBIENT_THEME = 0xD400;
    private static final int ROW_1 = 0x8;
    private static final int ROW_2 = 0x80;
    private static final int AUTO = 0xC200;
    private static final int AC_SWITCH = 0xC300;
    private static final int FAN_SPEED = 0xC400;
    private static final int AUTO_FAN = 0xC500;
    private static final int BLOWING = 0xC600;
    private static final int SWEEPING = 0xC700;
    private static final int AIRVENT = 0xC800;
    private static final int RAPID_COOL = 0xC900;
    private static final int SUSPENSION = 0xCA00;
    private static final int REGEN = 0xCC00;
    private static final int WINDOW_POS = 0xCD00;
    private static final int DEFROST_FRONT = 0xCE00;
    private static final int HILL_DESCENT = 0xCF00;
    private static final int PEB = 0xD500;
    private static final int TAILGATE = 0xD600;
    private static final int PARK_COMFORT = 0xD700;
    private static final int PEB_ON = 0xD501;
    private static final int GEAR_P = 0x00200230;
    private static final int GEAR_D = 0x00200220;
    private static final int AMBIENT_MAIN = 0xD100;
    private static final int AMBIENT_TOP = 0xD200;

    private static class FakeCar implements CarAccess {
        final Map<String, Integer> values = new HashMap<>();
        final List<String> writes = new ArrayList<>();
        boolean acceptZoned = true;
        boolean acceptPlain = true;
        boolean applies = true;
        Float speed;
        final Map<String, String> statuses = new HashMap<>();

        void set(int id, int zone, int value) {
            values.put(id + "@" + zone, value);
        }

        Integer get(int id, int zone) {
            return values.get(id + "@" + zone);
        }

        final Map<String, Float> floats = new HashMap<>();
        final Map<Integer, Integer> configs = new HashMap<>();

        @Override
        public Integer config(int n) {
            return configs.get(n);
        }

        @Override
        public Float readFloat(int id, int zone) {
            return floats.get(id + "@" + zone);
        }

        @Override
        public boolean writeFloat(int id, int zone, float value) {
            writes.add(id + "@" + zone + "=" + value);
            if (!acceptZoned) {
                return false;
            }
            if (applies) {
                floats.put(id + "@" + zone, value);
            }
            return true;
        }

        @Override
        public Integer read(int id) {
            return values.get(String.valueOf(id));
        }

        @Override
        public Integer read(int id, int zone) {
            return values.get(id + "@" + zone);
        }

        @Override
        public boolean write(int id, int value) {
            writes.add(id + "=" + value);
            if (!acceptPlain) {
                return false;
            }
            if (applies) {
                values.put(String.valueOf(id), value);
            }
            return true;
        }

        @Override
        public boolean write(int id, int zone, int value) {
            writes.add(id + "@" + zone + "=" + value);
            if (!acceptZoned) {
                return false;
            }
            if (applies) {
                values.put(id + "@" + zone, value);
            }
            return true;
        }

        @Override
        public String status(int id, int zone) {
            String key = id + "@" + zone;
            return statuses.containsKey(key) ? statuses.get(key) : "active";
        }

        @Override
        public Float sensor(int type) {
            return type == Signal.SPEED.id ? speed : null;
        }

        Integer gearEvent = GEAR_P;

        @Override
        public Integer sensorEvent(int type) {
            return type == Signal.GEAR.id ? gearEvent : null;
        }
    }

    private static final CarMoves.Names NAMES = new CarMoves.Names() {
        private final Map<String, Integer> functions = new HashMap<>();

        {
            functions.put("IHvac.HVAC_FUNC_SEAT_HEATING", HEAT);
            functions.put("IHvac.HVAC_FUNC_SEAT_VENTILATION", VENT);
            functions.put("IHvac.HVAC_FUNC_SEAT_MASSAGE_SWITCH", MASSAGE_SWITCH);
            functions.put("IHvac.HVAC_FUNC_SEAT_MASSAGE", MASSAGE);
            functions.put("IHvac.HVAC_FUNC_CIRCULATION", CIRCULATION);
            functions.put("IVehicle.SETTING_FUNC_POWER_SAVING_MODE", POWER_SAVING);
            functions.put("ISafety.SETTING_FUNC_CENTRAL_LOCK", LOCK);
            functions.put("ILamp.BCM_FUNC_AUX_DAY_TI_RUNNG_LI_SWITCH", DAY_LIGHT);
            functions.put("ILamp.BCM_FUNC_AUX_POSN_LAMP_SWITCH", POSITION_LIGHT);
            functions.put("IHvac.HVAC_FUNC_AIR_FRAGRANCE_SWITCH", FRAGRANCE_SWITCH);
            functions.put("IFragrance.HVAC_FUNC_AIR_FRAGRANCE_LEVEL", FRAGRANCE_LEVEL);
            functions.put("IFragrance.HVAC_FUNC_AIR_FRAGRANCE_SLOT", FRAGRANCE_SLOT);
            functions.put("IFragrance.HVAC_FUNC_AIR_FRAGRANCE_TYPE_ID", FRAGRANCE_TYPE);
            functions.put("IPAS.PAS_FUNC_PAC_ACTIVATION", VIEW_360);
            functions.put("IBcm.BCM_FUNC_FOLD_REAR_MIRROR", MIRROR);
            functions.put("IVehicle.SETTING_FUNC_VSTD_MODE_STS", SENTRY);
            functions.put("IHvac.HVAC_FUNC_TEMP", TEMP);
            functions.put("IHvac.HVAC_FUNC_POWER", CLIMATE_POWER);
            functions.put("IAmbienceLight.SETTING_FUNC_AMBIENCE_LIGHT_MAINZONES", AMBIENT_ON);
            functions.put("IAmbienceLight.SETTING_FUNC_AMBIENCE_LIGHT_MAINCOLOR", AMBIENT_MODE);
            functions.put("IAmbienceLight.SETTING_FUNC_AMBIENCE_LIGHT_THEME_COLOR", AMBIENT_THEME);
            functions.put("IHvac.HVAC_FUNC_AUTO", AUTO);
            functions.put("IHvac.HVAC_FUNC_AC", AC_SWITCH);
            functions.put("IHvac.HVAC_FUNC_FAN_SPEED", FAN_SPEED);
            functions.put("IHvac.HVAC_FUNC_AUTO_FAN_SETTING", AUTO_FAN);
            functions.put("IHvac.HVAC_FUNC_BLOWING_MODE", BLOWING);
            functions.put("IHvac.HVAC_FUNC_SWEEPING_MODE", SWEEPING);
            functions.put("IHvac.HVAC_FUNC_SEAT_AIRVENT_SWITCH", AIRVENT);
            functions.put("IHvac.HVAC_FUNC_RAPID_COOLG_REQ", RAPID_COOL);
            functions.put("IVehicle.SETTING_FUNC_SUSPENSION_HEIGHT_ADJUST", SUSPENSION);
            functions.put("IVehicle.SETTING_FUNC_ENERGY_REGENERATION", REGEN);
            functions.put("IBcm.BCM_FUNC_WINDOW_POS", WINDOW_POS);
            functions.put("IHvac.HVAC_FUNC_DEFROST_FRONT_MAX", DEFROST_FRONT);
            functions.put("IADAS.SETTING_FUNC_HDC_SWITCH", HILL_DESCENT);
            functions.put("IADAS.SETTING_FUNC_PEB_MODE", PEB);
            functions.put("IVehicle.PEB_MODE_PEB", PEB_ON);
            functions.put("IBcm.BCM_FUN_TAILGATE_PERC", TAILGATE);
            functions.put("IVehicle.SETTING_FUNC_PARK_COMFORT_MODE_TIMER", PARK_COMFORT);
            functions.put("IAmbienceLight.SETTING_FUNC_AMBIENCE_LIGHT_MAINZONES_COLOR_SET", AMBIENT_MAIN);
            functions.put("IAmbienceLight.SETTING_FUNC_AMBIENCE_LIGHT_TOPZONES_COLOR_SET", AMBIENT_TOP);
        }

        @Override
        public Integer function(String iface, String field) {
            return functions.get(iface + "." + field);
        }

        @Override
        public int zone(String name) {
            switch (name) {
                case CarNames.DRIVER:
                    return DRIVER;
                case CarNames.PASSENGER:
                    return PASSENGER;
                case CarNames.ROW_2_LEFT:
                    return ROW_2_LEFT;
                case CarNames.ROW_2_RIGHT:
                    return ROW_2_RIGHT;
                case CarNames.ROW_1:
                    return ROW_1;
                case CarNames.ROW_2:
                    return ROW_2;
                default:
                    return ALL;
            }
        }
    };

    private final Map<String, Integer> memory = new HashMap<>();

    private CarMoves.Result run(FakeCar fake, CarMoves.Job job) {
        return run(fake, job, ms -> { });
    }

    private CarMoves.Result run(FakeCar fake, CarMoves.Job job, CarMoves.Sleeper sleeper) {
        CarMoves.Car car = new CarMoves.Car(fake, NAMES, sleeper, new CarMoves.Memory() {
            @Override
            public int get(String key, int fallback) {
                Integer v = memory.get(key);
                return v == null ? fallback : v;
            }

            @Override
            public void put(String key, int value) {
                memory.put(key, value);
            }
        }, null);
        return job.run(car);
    }

    private static CarMoves.Car car(FakeCar fake) {
        return new CarMoves.Car(fake, NAMES, ms -> { }, null, null);
    }

    @Test
    public void fanStepsWithinItsTableAndOpensTheClimate() {
        FakeCar f = new FakeCar();
        f.set(AUTO, ROW_1, 0);
        f.set(CLIMATE_POWER, ROW_1, 0);
        f.set(FAN_SPEED, ROW_1, 0);
        assertEquals(CarMoves.Result.DONE, KnobTurn.FAN.dial.turn(car(f), 2));
        assertEquals(Integer.valueOf(FAN_SPEED + 2), f.get(FAN_SPEED, ROW_1));
        assertEquals(Integer.valueOf(1), f.get(CLIMATE_POWER, ROW_1));
        assertEquals(CarMoves.Result.DONE, KnobTurn.FAN.dial.turn(car(f), 20));
        assertEquals(Integer.valueOf(FAN_SPEED + 9), f.get(FAN_SPEED, ROW_1));
        int writes = f.writes.size();
        assertEquals(CarMoves.Result.DONE, KnobTurn.FAN.dial.turn(car(f), 1));
        assertEquals(writes, f.writes.size());
    }

    @Test
    public void autoClimateTurnsTheAutoFanTable() {
        FakeCar f = new FakeCar();
        f.set(AUTO, ROW_1, 1);
        f.set(AUTO_FAN, ROW_1, AUTO_FAN + 1);
        assertEquals(CarMoves.Result.DONE, KnobTurn.FAN.dial.turn(car(f), 1));
        assertEquals(Integer.valueOf(AUTO_FAN + 2), f.get(AUTO_FAN, ROW_1));
        f.set(AUTO, ROW_2, 1);
        f.set(AUTO_FAN, ROW_2, AUTO_FAN + 4);
        f.set(CLIMATE_POWER, ROW_2, 1);
        assertEquals(CarMoves.Result.DONE, KnobTurn.REAR_FAN.dial.turn(car(f), -1));
        assertEquals(Integer.valueOf(0), f.get(AUTO_FAN, ROW_2));
        assertEquals(Integer.valueOf(0), f.get(CLIMATE_POWER, ROW_2));
    }

    @Test
    public void anUnknownValueGoesToTheFirst() {
        FakeCar f = new FakeCar();
        f.set(CIRCULATION, ALL, 99);
        assertEquals(CarMoves.Result.DONE, KnobTurn.CIRCULATION.dial.turn(car(f), 1));
        assertEquals(Integer.valueOf(CIRCULATION + 3), f.get(CIRCULATION, ALL));
    }

    @Test
    public void airDirectionPreparesTheVents() {
        FakeCar f = new FakeCar();
        f.set(CLIMATE_POWER, ROW_1, 0);
        f.set(CLIMATE_POWER, DRIVER, 0);
        f.set(BLOWING, DRIVER, BLOWING + 2);
        f.set(SWEEPING, DRIVER, 0);
        assertEquals(CarMoves.Result.DONE, KnobTurn.DRIVER_SWEEP.dial.turn(car(f), 1));
        assertEquals(Integer.valueOf(1), f.get(SWEEPING, DRIVER));
        assertEquals(Integer.valueOf(1), f.get(CLIMATE_POWER, ROW_1));
        assertEquals(Integer.valueOf(0), f.get(CLIMATE_POWER, DRIVER));
        assertEquals(Integer.valueOf(BLOWING + 3), f.get(BLOWING, DRIVER));
        assertEquals(Integer.valueOf(1), f.get(AIRVENT, DRIVER));
    }

    @Test
    public void massageUsesItsSwitch() {
        FakeCar f = new FakeCar();
        f.set(MASSAGE_SWITCH, DRIVER, 0);
        f.set(MASSAGE, DRIVER, MASSAGE + 2);
        assertEquals(CarMoves.Result.DONE, KnobTurn.DRIVER_MASSAGE.dial.turn(car(f), 1));
        assertEquals(Integer.valueOf(1), f.get(MASSAGE_SWITCH, DRIVER));
        assertEquals(Integer.valueOf(MASSAGE + 1), f.get(MASSAGE, DRIVER));
        assertEquals(CarMoves.Result.DONE, KnobTurn.DRIVER_MASSAGE.dial.turn(car(f), -1));
        assertEquals(Integer.valueOf(0), f.get(MASSAGE_SWITCH, DRIVER));
        assertEquals(Integer.valueOf(MASSAGE + 1), f.get(MASSAGE, DRIVER));
    }

    @Test
    public void suspensionNeedsTheCarToSayActive() {
        FakeCar f = new FakeCar();
        f.statuses.put(SUSPENSION + "@" + ALL, "notavailable");
        f.set(SUSPENSION, ALL, SUSPENSION + 3);
        assertEquals(CarMoves.Result.UNAVAILABLE, KnobTurn.SUSPENSION.dial.turn(car(f), -1));
        assertTrue(f.writes.isEmpty());
        f.statuses.remove(SUSPENSION + "@" + ALL);
        assertEquals(CarMoves.Result.DONE, KnobTurn.SUSPENSION.dial.turn(car(f), -1));
        assertEquals(Integer.valueOf(SUSPENSION + 2), f.get(SUSPENSION, ALL));
        assertEquals(Signal.DRIVE_MODE.id + "=" + (Signal.DRIVE_MODE.id + 0x40), f.writes.get(0));
    }

    @Test
    public void energyRecoveryNeedsTheCarToSayActive() {
        FakeCar f = new FakeCar();
        f.statuses.put(REGEN + "@" + ALL, "notactive");
        f.set(REGEN, ALL, 0);
        assertEquals(CarMoves.Result.UNAVAILABLE, KnobTurn.REGEN.dial.turn(car(f), 1));
        assertTrue(f.writes.isEmpty());
    }

    @Test
    public void driveModesFollowTheCarConfig() {
        int[] here = KnobDials.driveModeList(n -> n == 605 || n == 607 || n == 608 || n == 610 ? 1 : 0).steps;
        assertTrue(java.util.Arrays.equals(new int[] {0x03, 0x02, 0x01, 0x09, 0x40}, here));
        int[] unknown = KnobDials.driveModeList(n -> -1).steps;
        assertTrue(java.util.Arrays.equals(new int[] {0x03, 0x02, 0x01, 0x47, 0x0D, 0x0A, 0x09, 0x0B, 0x40}, unknown));
    }

    @Test
    public void driveModeStepsWithThePlainWrite() {
        FakeCar f = new FakeCar();
        int id = Signal.DRIVE_MODE.id;
        f.values.put(String.valueOf(id), id + 3);
        assertEquals(CarMoves.Result.DONE, KnobTurn.DRIVE_MODE.dial.turn(car(f), 1));
        assertEquals(Integer.valueOf(id + 2), f.values.get(String.valueOf(id)));
        assertEquals(id + "=" + (id + 2), f.writes.get(0));
    }

    @Test
    public void windowsSkipTheOnesTheCarCannotMove() {
        FakeCar f = new FakeCar();
        f.statuses.put(WINDOW_POS + "@" + 0x100, "notavailable");
        f.statuses.put(WINDOW_POS + "@" + 0x200, "notavailable");
        assertEquals(CarMoves.Result.DONE, KnobTurn.WINDOWS_VENT.dial.turn(car(f), 1));
        assertEquals(Float.valueOf(12f), f.floats.get(WINDOW_POS + "@" + 0x10));
        assertEquals(Float.valueOf(12f), f.floats.get(WINDOW_POS + "@" + 0x20));
        assertNull(f.floats.get(WINDOW_POS + "@" + 0x100));
        f.statuses.put(WINDOW_POS + "@" + 0x10, "notavailable");
        f.statuses.put(WINDOW_POS + "@" + 0x20, "notavailable");
        assertEquals(CarMoves.Result.UNAVAILABLE, KnobTurn.WINDOWS.dial.turn(car(f), -1));
    }

    @Test
    public void togglesFollowTheDirection() {
        FakeCar f = new FakeCar();
        f.set(AC_SWITCH, ALL, 0);
        assertEquals(CarMoves.Result.DONE, KnobTurn.AC.dial.turn(car(f), 1));
        assertEquals(Integer.valueOf(1), f.get(AC_SWITCH, ALL));
        f.set(RAPID_COOL, ALL, 1);
        assertEquals(CarMoves.Result.DONE, KnobTurn.RAPID_COOL.dial.turn(car(f), 1));
        assertEquals(Integer.valueOf(0), f.get(RAPID_COOL, ALL));
    }

    @Test
    public void oneZoneTemperatureLeavesTheClimateAlone() {
        FakeCar f = new FakeCar();
        f.floats.put(TEMP + "@" + DRIVER, 22f);
        f.set(CLIMATE_POWER, DRIVER, 0);
        assertEquals(CarMoves.Result.DONE, KnobTurn.DRIVER_TEMP.dial.turn(car(f), 2));
        assertEquals(Float.valueOf(23f), f.floats.get(TEMP + "@" + DRIVER));
        assertEquals(Integer.valueOf(0), f.get(CLIMATE_POWER, DRIVER));
        assertNull(f.get(CLIMATE_POWER, ROW_1));
        assertNull(f.floats.get(TEMP + "@" + PASSENGER));
    }

    @Test
    public void knobFragranceNeedsAFittedSlot() {
        assertEquals(CarMoves.Result.NOT_FITTED, KnobTurn.FRAGRANCE.dial.turn(car(new FakeCar()), 1));
    }

    @Test
    public void shownValuesWithoutLabels() {
        FakeCar f = new FakeCar();
        f.floats.put(TEMP + "@" + DRIVER, 22.5f);
        assertEquals("22.5\u00b0", KnobTurn.TEMPERATURE.dial.shown(car(f), null, 0));
        assertEquals("+5", KnobTurn.VOLUME.dial.shown(car(f), null, 8));
        assertEquals("-2", KnobTurn.VOLUME.dial.shown(car(f), null, -2));
        assertNull(KnobTurn.VOLUME.dial.shown(car(f), null, 0));
    }

    private static int glow(FakeCar fake) {
        return CarMoves.glow(new CarMoves.Car(fake, NAMES, ms -> { }, null, null));
    }

    @Test
    public void glowNeedsTheLightOn() {
        FakeCar car = new FakeCar();
        car.values.put(String.valueOf(AMBIENT_MAIN), 0xFF00FFCB);
        assertEquals(-1, glow(car));
        car.values.put(String.valueOf(AMBIENT_ON), 0);
        assertEquals(-1, glow(car));
        car.values.put(String.valueOf(AMBIENT_ON), 1);
        assertEquals(0x00FFCB, glow(car));
    }

    @Test
    public void glowFollowsTheThemeAndKeepsTheColorForMusic() {
        FakeCar car = new FakeCar();
        car.values.put(String.valueOf(AMBIENT_ON), 1);
        car.values.put(String.valueOf(AMBIENT_MAIN), 0xFF00FFCB);
        car.values.put(String.valueOf(AMBIENT_MODE), AMBIENT_MODE + 3);
        assertEquals(0x00FFCB, glow(car));
        car.values.put(String.valueOf(AMBIENT_MODE), AMBIENT_MODE + 1);
        car.values.put(String.valueOf(AMBIENT_THEME), 3);
        assertEquals(0x78E8C9, glow(car));
        car.values.put(String.valueOf(AMBIENT_THEME), 9);
        assertEquals(0xE9947D, glow(car));
        car.values.put(String.valueOf(AMBIENT_MODE), AMBIENT_MODE + 4);
        assertEquals(CarMoves.KEEP_TINT, glow(car));
        car.values.put(String.valueOf(AMBIENT_ON), 0);
        assertEquals(-1, glow(car));
    }

    @Test
    public void glowFallsBackToTheTop() {
        FakeCar car = new FakeCar();
        car.values.put(String.valueOf(AMBIENT_ON), 1);
        car.values.put(String.valueOf(AMBIENT_TOP), 0xFF123456);
        assertEquals(0x123456, glow(car));
        car.values.put(String.valueOf(AMBIENT_MAIN), 255);
        assertEquals(0x123456, glow(car));
        car.values.remove(String.valueOf(AMBIENT_TOP));
        assertEquals(-1, glow(car));
    }

    @Test
    public void temperatureStepsHalfADegreeWithinItsRange() {
        assertEquals(22.5f, CarMoves.nextTemperature(22f, 1), 0.001f);
        assertEquals(21f, CarMoves.nextTemperature(22f, -2), 0.001f);
        assertEquals(28.5f, CarMoves.nextTemperature(28f, 5), 0.001f);
        assertEquals(15.5f, CarMoves.nextTemperature(16f, -3), 0.001f);
        assertEquals(22.5f, CarMoves.nextTemperature(22.3f, 0), 0.001f);
    }

    @Test
    public void temperatureWritesBothFrontZonesAndOpensTheClimateFirst() {
        FakeCar car = new FakeCar();
        car.floats.put(TEMP + "@" + DRIVER, 22f);
        car.set(CLIMATE_POWER, ROW_1, 0);
        car.set(CLIMATE_POWER, DRIVER, 0);
        car.set(CLIMATE_POWER, PASSENGER, 0);
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.temperature(2)));
        assertEquals(Float.valueOf(23f), car.floats.get(TEMP + "@" + DRIVER));
        assertEquals(Float.valueOf(23f), car.floats.get(TEMP + "@" + PASSENGER));
        assertEquals(Integer.valueOf(1), car.get(CLIMATE_POWER, ROW_1));
        assertEquals(Integer.valueOf(0), car.get(CLIMATE_POWER, DRIVER));
        assertEquals(Integer.valueOf(0), car.get(CLIMATE_POWER, PASSENGER));
        int power = car.writes.indexOf(CLIMATE_POWER + "@" + ROW_1 + "=1");
        assertTrue(power >= 0 && power < car.writes.indexOf(TEMP + "@" + DRIVER + "=23.0"));

        FakeCar on = new FakeCar();
        on.floats.put(TEMP + "@" + DRIVER, 22f);
        on.set(CLIMATE_POWER, ROW_1, 1);
        assertEquals(CarMoves.Result.DONE, run(on, CarMoves.temperature(1)));
        assertFalse(on.writes.contains(CLIMATE_POWER + "@" + ROW_1 + "=1"));
    }

    @Test
    public void temperatureLeavesTheCarAloneWhenItCannotOrNeedNot() {
        FakeCar unread = new FakeCar();
        assertEquals(CarMoves.Result.UNAVAILABLE, run(unread, CarMoves.temperature(1)));
        assertTrue(unread.writes.isEmpty());

        FakeCar top = new FakeCar();
        top.floats.put(TEMP + "@" + DRIVER, 28.5f);
        assertEquals(CarMoves.Result.DONE, run(top, CarMoves.temperature(1)));
        assertTrue(top.writes.isEmpty());

        FakeCar stuck = new FakeCar();
        stuck.applies = false;
        stuck.floats.put(TEMP + "@" + DRIVER, 22f);
        assertEquals(CarMoves.Result.NO_CHANGE, run(stuck, CarMoves.temperature(-1)));
    }

    @Test
    public void toggleSwapsZeroAndOne() {
        FakeCar car = new FakeCar();
        car.set(LOCK, ALL, 0);
        CarMoves.Job lock = CarMoves.toggleAny("SETTING_FUNC_CENTRAL_LOCK", CarNames.ALL, "IVehicle", "ISafety");
        assertEquals(CarMoves.Result.DONE, run(car, lock));
        assertEquals(Integer.valueOf(1), car.get(LOCK, ALL));
        assertEquals(CarMoves.Result.DONE, run(car, lock));
        assertEquals(Integer.valueOf(0), car.get(LOCK, ALL));
    }

    @Test
    public void toggleLeavesOtherValuesAlone() {
        FakeCar car = new FakeCar();
        car.set(LOCK, ALL, 2);
        assertEquals(CarMoves.Result.UNAVAILABLE,
                run(car, CarMoves.toggleAny("SETTING_FUNC_CENTRAL_LOCK", CarNames.ALL, "ISafety")));
        assertTrue(car.writes.isEmpty());
    }

    @Test
    public void aMissingFunctionIsUnavailable() {
        FakeCar car = new FakeCar();
        assertEquals(CarMoves.Result.UNAVAILABLE,
                run(car, CarMoves.toggle("IBcm", "BCM_FUNC_CHARGING_CAP", CarNames.ROW_2)));
        assertTrue(car.writes.isEmpty());
    }

    @Test
    public void mirrorsWriteWhatTheyReadAndCountAChange() {
        FakeCar car = new FakeCar();
        car.applies = false;
        car.set(MIRROR, ALL, 1);
        assertEquals(CarMoves.Result.NO_CHANGE, run(car, CarMoves.mirrors()));
        assertEquals(MIRROR + "@" + ALL + "=1", car.writes.get(0));
        car.writes.clear();
        car.set(MIRROR, ALL, 2);
        assertEquals(CarMoves.Result.UNAVAILABLE, run(car, CarMoves.mirrors()));
        assertTrue(car.writes.isEmpty());
    }

    @Test
    public void mirrorsCountAFlippedReading() {
        FakeCar car = new FakeCar() {
            @Override
            public boolean write(int id, int zone, int value) {
                writes.add(id + "@" + zone + "=" + value);
                set(id, zone, value == 1 ? 0 : 1);
                return true;
            }
        };
        car.set(MIRROR, ALL, 0);
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.mirrors()));
        assertEquals(Integer.valueOf(1), car.get(MIRROR, ALL));
    }

    @Test
    public void levelsGoOffThreeTwoOne() {
        FakeCar car = new FakeCar();
        CarMoves.Job heat = CarMoves.levels("IHvac", "HVAC_FUNC_SEAT_HEATING", CarNames.DRIVER);
        car.set(HEAT, DRIVER, 0);
        int[] expected = {HEAT + 3, HEAT + 2, HEAT + 1, 0, HEAT + 3};
        for (int want : expected) {
            assertEquals(CarMoves.Result.DONE, run(car, heat));
            assertEquals(Integer.valueOf(want), car.get(HEAT, DRIVER));
        }
        car.set(HEAT, DRIVER, 255);
        run(car, heat);
        assertEquals(Integer.valueOf(HEAT + 3), car.get(HEAT, DRIVER));
    }

    @Test
    public void anAcceptedWriteThatChangesNothingIsReported() {
        FakeCar car = new FakeCar();
        car.applies = false;
        car.set(HEAT, PASSENGER, 0);
        assertEquals(CarMoves.Result.NO_CHANGE,
                run(car, CarMoves.levels("IHvac", "HVAC_FUNC_SEAT_HEATING", CarNames.PASSENGER)));
    }

    @Test
    public void aRefusedWriteIsUnavailable() {
        FakeCar car = new FakeCar();
        car.acceptZoned = false;
        car.set(VENT, DRIVER, 0);
        assertEquals(CarMoves.Result.UNAVAILABLE,
                run(car, CarMoves.levels("IHvac", "HVAC_FUNC_SEAT_VENTILATION", CarNames.DRIVER)));
    }

    @Test
    public void wholeCarFallsBackToNoZone() {
        FakeCar car = new FakeCar();
        car.acceptZoned = false;
        car.values.put(String.valueOf(VIEW_360), 0);
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.onUnlessOn("IPAS", "PAS_FUNC_PAC_ACTIVATION", CarNames.ALL)));
        assertEquals(Integer.valueOf(1), car.read(VIEW_360));
        assertEquals(VIEW_360 + "@" + ALL + "=1", car.writes.get(0));
        assertEquals(VIEW_360 + "=1", car.writes.get(1));
    }

    @Test
    public void sentryOnOnlyTurnsOn() {
        FakeCar car = new FakeCar();
        car.set(SENTRY, ALL, 0);
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.sentryOn()));
        assertEquals(Integer.valueOf(1), car.get(SENTRY, ALL));
        assertEquals(SENTRY + "@" + ALL + "=1", car.writes.get(0));
        for (int already : new int[] {1, 2}) {
            car.writes.clear();
            car.set(SENTRY, ALL, already);
            assertEquals(CarMoves.Result.DONE, run(car, CarMoves.sentryOn()));
            assertTrue("已经开着（" + already + "）不写", car.writes.isEmpty());
            assertEquals(Integer.valueOf(already), car.get(SENTRY, ALL));
        }
        car.set(SENTRY, ALL, 0);
        car.applies = false;
        assertEquals(CarMoves.Result.NO_CHANGE, run(car, CarMoves.sentryOn()));
        car.acceptZoned = false;
        car.acceptPlain = false;
        assertEquals(CarMoves.Result.UNAVAILABLE, run(car, CarMoves.sentryOn()));
    }

    @Test
    public void sentryOffOnlyTurnsOff() {
        FakeCar car = new FakeCar();
        car.set(SENTRY, ALL, 1);
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.sentryOff()));
        assertEquals(Integer.valueOf(0), car.get(SENTRY, ALL));
        assertEquals(SENTRY + "@" + ALL + "=0", car.writes.get(0));
        car.writes.clear();
        assertEquals("已经关着不写", CarMoves.Result.DONE, run(car, CarMoves.sentryOff()));
        assertTrue(car.writes.isEmpty());
        car.set(SENTRY, ALL, 2);
        assertEquals("布防的那个值不写", CarMoves.Result.UNAVAILABLE, run(car, CarMoves.sentryOff()));
        assertTrue(car.writes.isEmpty());
        car.set(SENTRY, ALL, 1);
        car.applies = false;
        assertEquals(CarMoves.Result.NO_CHANGE, run(car, CarMoves.sentryOff()));
    }

    @Test
    public void sentryToggleFlipsTheSameSwitch() {
        FakeCar car = new FakeCar();
        car.set(SENTRY, ALL, 1);
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.sentryToggle()));
        assertEquals(Integer.valueOf(0), car.get(SENTRY, ALL));
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.sentryToggle()));
        assertEquals(Integer.valueOf(1), car.get(SENTRY, ALL));
    }

    @Test
    public void onUnlessOnTurnsOffOnlyWhenOn() {
        FakeCar car = new FakeCar();
        CarMoves.Job view = CarMoves.onUnlessOn("IPAS", "PAS_FUNC_PAC_ACTIVATION", CarNames.ALL);
        car.set(VIEW_360, ALL, 1);
        run(car, view);
        assertEquals(Integer.valueOf(0), car.get(VIEW_360, ALL));
        car.set(VIEW_360, ALL, 255);
        run(car, view);
        assertEquals(Integer.valueOf(1), car.get(VIEW_360, ALL));
    }

    @Test
    public void massageStartsAtThreeAndSwitchesOffAfterOne() {
        FakeCar car = new FakeCar();
        CarMoves.Job massage = CarMoves.massage(CarNames.DRIVER);
        car.set(MASSAGE_SWITCH, DRIVER, 0);
        assertEquals(CarMoves.Result.DONE, run(car, massage));
        assertEquals(Integer.valueOf(1), car.get(MASSAGE_SWITCH, DRIVER));
        assertEquals(Integer.valueOf(MASSAGE + 3), car.get(MASSAGE, DRIVER));
        run(car, massage);
        assertEquals(Integer.valueOf(MASSAGE + 2), car.get(MASSAGE, DRIVER));
        run(car, massage);
        assertEquals(Integer.valueOf(MASSAGE + 1), car.get(MASSAGE, DRIVER));
        run(car, massage);
        assertEquals(Integer.valueOf(0), car.get(MASSAGE_SWITCH, DRIVER));
    }

    @Test
    public void circulationGoesAutoOutsideInside() {
        FakeCar car = new FakeCar();
        CarMoves.Job circulation = CarMoves.circulation();
        car.set(CIRCULATION, ALL, CIRCULATION + 3);
        int[] expected = {CIRCULATION + 2, CIRCULATION + 1, CIRCULATION + 3};
        for (int want : expected) {
            run(car, circulation);
            assertEquals(Integer.valueOf(want), car.get(CIRCULATION, ALL));
        }
        car.set(CIRCULATION, ALL, 0);
        run(car, circulation);
        assertEquals(Integer.valueOf(CIRCULATION + 2), car.get(CIRCULATION, ALL));
    }

    @Test
    public void rearSeatsHeatTogether() {
        FakeCar car = new FakeCar();
        car.set(HEAT, ROW_2_LEFT, HEAT + 3);
        car.set(HEAT, ROW_2_RIGHT, 0);
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.rearSeatsHeat()));
        assertEquals(Integer.valueOf(HEAT + 2), car.get(HEAT, ROW_2_LEFT));
        assertEquals(Integer.valueOf(HEAT + 2), car.get(HEAT, ROW_2_RIGHT));
    }

    @Test
    public void drivingLightsFollowThePositionLamp() {
        FakeCar car = new FakeCar();
        car.set(POSITION_LIGHT, ALL, 1);
        car.set(DAY_LIGHT, ALL, 1);
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.drivingLights()));
        assertEquals(Integer.valueOf(0), car.get(POSITION_LIGHT, ALL));
        assertEquals(Integer.valueOf(0), car.get(DAY_LIGHT, ALL));
    }

    @Test
    public void fragranceNeedsAFittedSlot() {
        FakeCar car = new FakeCar();
        car.set(FRAGRANCE_TYPE, FRAGRANCE_SLOT + 1, 0);
        car.set(FRAGRANCE_TYPE, FRAGRANCE_SLOT + 2, 255);
        assertEquals(CarMoves.Result.NOT_FITTED, run(car, CarMoves.fragrance()));
        assertTrue(car.writes.isEmpty());
    }

    @Test
    public void fragranceTurnsOnAtTheLightestThenSteps() {
        FakeCar car = new FakeCar();
        car.set(FRAGRANCE_TYPE, FRAGRANCE_SLOT + 2, 7);
        car.set(FRAGRANCE_SLOT, FRAGRANCE_SLOT + 2, 1);
        car.set(FRAGRANCE_SWITCH, 0, 0);
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.fragrance()));
        assertEquals(Integer.valueOf(1), car.get(FRAGRANCE_SWITCH, 0));
        assertEquals(Integer.valueOf(FRAGRANCE_LEVEL + 1), car.get(FRAGRANCE_LEVEL, FRAGRANCE_SLOT + 2));
        car.set(FRAGRANCE_LEVEL, FRAGRANCE_SLOT + 2, FRAGRANCE_LEVEL + 3);
        run(car, CarMoves.fragrance());
        assertEquals(Integer.valueOf(0), car.get(FRAGRANCE_LEVEL, FRAGRANCE_SLOT + 2));
        assertEquals(Integer.valueOf(0), car.get(FRAGRANCE_SWITCH, 0));
    }

    @Test
    public void sportRemembersTheModeItLeft() {
        FakeCar car = new FakeCar();
        int id = Signal.DRIVE_MODE.id;
        car.values.put(String.valueOf(id), Signal.DRIVE_MODE_COMFORT);
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.sport()));
        assertEquals(Integer.valueOf(Signal.DRIVE_MODE_SPORT), car.read(id));
        run(car, CarMoves.sport());
        assertEquals(Integer.valueOf(Signal.DRIVE_MODE_COMFORT), car.read(id));

        memory.clear();
        car.values.put(String.valueOf(id), Signal.DRIVE_MODE_SPORT);
        run(car, CarMoves.sport());
        assertEquals(Integer.valueOf(Signal.DRIVE_MODE_STANDARD), car.read(id));
    }

    @Test
    public void driveModeWritesWithoutAZone() {
        FakeCar car = new FakeCar();
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.driveMode(Signal.DRIVE_MODE_SPORT)));
        assertEquals(Signal.DRIVE_MODE.id + "=" + Signal.DRIVE_MODE_SPORT, car.writes.get(0));
    }

    private static CarMoves.Job automation(CarMoves.Target target, int value, BiPredicate<Integer, String> stillWanted) {
        return CarMoves.automationJob(target, value, stillWanted, new Integer[1]);
    }

    private static CarMoves.Job automation(CarMoves.Target target, int value) {
        return automation(target, value, (ignition, gear) -> true);
    }

    @Test
    public void driveModeIsWrittenOnlyWhenTheCarIsInAnotherMode() {
        FakeCar car = new FakeCar();
        car.values.put(String.valueOf(Signal.DRIVE_MODE.id), Signal.DRIVE_MODE_COMFORT);
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.DRIVE_MODE, Signal.DRIVE_MODE_COMFORT)));
        assertTrue(car.writes.isEmpty());

        car.values.put(String.valueOf(Signal.DRIVE_MODE.id), Signal.DRIVE_MODE_STANDARD);
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.DRIVE_MODE, Signal.DRIVE_MODE_COMFORT)));
        assertEquals(Signal.DRIVE_MODE.id + "=" + Signal.DRIVE_MODE_COMFORT, car.writes.get(0));
        assertEquals(Signal.DRIVE_MODE_COMFORT, (int) car.read(Signal.DRIVE_MODE.id));

        FakeCar unread = new FakeCar();
        assertEquals(CarMoves.Result.DONE, run(unread, automation(CarMoves.Target.DRIVE_MODE, Signal.DRIVE_MODE_SPORT)));
        assertEquals(1, unread.writes.size());

        FakeCar refusing = new FakeCar();
        refusing.acceptPlain = false;
        assertEquals(CarMoves.Result.UNAVAILABLE,
                run(refusing, automation(CarMoves.Target.DRIVE_MODE, Signal.DRIVE_MODE_SPORT)));
        FakeCar ignoring = new FakeCar();
        ignoring.applies = false;
        assertEquals(CarMoves.Result.NO_CHANGE,
                run(ignoring, automation(CarMoves.Target.DRIVE_MODE, Signal.DRIVE_MODE_SPORT)));
    }

    @Test
    public void automationAsksAgainJustBeforeWriting() {
        FakeCar car = new FakeCar();
        car.values.put(String.valueOf(Signal.DRIVE_MODE.id), Signal.DRIVE_MODE_STANDARD);
        assertEquals(CarMoves.Result.MOVING,
                run(car, automation(CarMoves.Target.DRIVE_MODE, Signal.DRIVE_MODE_COMFORT, (ignition, gear) -> false)));
        assertTrue(car.writes.isEmpty());
        assertEquals(Signal.DRIVE_MODE_STANDARD, (int) car.read(Signal.DRIVE_MODE.id));

        car.values.put(String.valueOf(Signal.DRIVE_MODE.id), Signal.DRIVE_MODE_COMFORT);
        assertEquals(CarMoves.Result.DONE,
                run(car, automation(CarMoves.Target.DRIVE_MODE, Signal.DRIVE_MODE_COMFORT, (ignition, gear) -> false)));
        assertTrue(car.writes.isEmpty());
    }

    @Test
    public void automationDoesNotReadTheCarBetweenAskingAndWriting() {
        boolean[] inPark = {true};
        List<String> order = new ArrayList<>();
        FakeCar car = new FakeCar() {
            @Override
            public Integer read(int id) {
                order.add("read");
                return super.read(id);
            }

            @Override
            public Integer sensorEvent(int type) {
                order.add("gear");
                return super.sensorEvent(type);
            }

            @Override
            public boolean write(int id, int value) {
                order.add("write");
                return super.write(id, value);
            }
        };
        car.values.put(String.valueOf(Signal.DRIVE_MODE.id), Signal.DRIVE_MODE_STANDARD);
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.DRIVE_MODE, Signal.DRIVE_MODE_COMFORT,
                (ignition, gear) -> {
                    order.add("ask");
                    return inPark[0] && "P".equals(gear);
                })));
        assertEquals("写之前：读驾驶模式、现读点火、现读挡位、问、写",
                Arrays.asList("read", "read", "gear", "ask", "write"), order.subList(0, 5));

        FakeCar shifting = new FakeCar() {
            @Override
            public Integer read(int id) {
                inPark[0] = false;
                return super.read(id);
            }
        };
        shifting.values.put(String.valueOf(Signal.DRIVE_MODE.id), Signal.DRIVE_MODE_STANDARD);
        assertEquals(CarMoves.Result.MOVING, run(shifting,
                automation(CarMoves.Target.DRIVE_MODE, Signal.DRIVE_MODE_COMFORT, (ignition, gear) -> inPark[0])));
        assertTrue(shifting.writes.isEmpty());
    }

    @Test
    public void automationAsksWithTheGearReadFromTheCar() {
        List<String> asked = new ArrayList<>();
        FakeCar car = new FakeCar();
        car.values.put(String.valueOf(Signal.DRIVE_MODE.id), Signal.DRIVE_MODE_STANDARD);
        car.values.put(String.valueOf(Signal.IGNITION.id), Signal.IGNITION_ON);
        CarMoves.Job job = automation(CarMoves.Target.DRIVE_MODE, Signal.DRIVE_MODE_COMFORT, (ignition, gear) -> {
            asked.add(String.valueOf(gear));
            assertEquals("现读的点火也交过来", Signal.IGNITION_ON, (int) ignition);
            return "P".equals(gear);
        });
        car.gearEvent = GEAR_D;
        assertEquals(CarMoves.Result.MOVING, run(car, job));
        car.gearEvent = null;
        assertEquals(CarMoves.Result.MOVING, run(car, job));
        car.gearEvent = 255;
        assertEquals(CarMoves.Result.MOVING, run(car, job));
        assertTrue(car.writes.isEmpty());
        car.gearEvent = GEAR_P;
        assertEquals(CarMoves.Result.DONE, run(car, job));
        assertEquals(1, car.writes.size());
        assertEquals(Arrays.asList("D", "null", "null", "P"), asked);
    }

    @Test
    public void theValueBeforeTheWriteIsHandedBack() {
        FakeCar car = new FakeCar();
        car.values.put(String.valueOf(Signal.DRIVE_MODE.id), Signal.DRIVE_MODE_STANDARD);
        Integer[] before = new Integer[1];
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.automationJob(CarMoves.Target.DRIVE_MODE,
                Signal.DRIVE_MODE_COMFORT, (ignition, gear) -> true, before)));
        assertEquals(Signal.DRIVE_MODE_STANDARD, (int) before[0]);
    }

    @Test
    public void restoreWritesBackOnlyWhatIsStillOurs() {
        FakeCar car = new FakeCar();
        car.values.put(String.valueOf(Signal.DRIVE_MODE.id), Signal.DRIVE_MODE_COMFORT);
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.restoreJob(CarMoves.Target.DRIVE_MODE,
                Signal.DRIVE_MODE_COMFORT, Signal.DRIVE_MODE_STANDARD)));
        assertEquals(Signal.DRIVE_MODE_STANDARD, (int) car.read(Signal.DRIVE_MODE.id));

        FakeCar changed = new FakeCar();
        changed.values.put(String.valueOf(Signal.DRIVE_MODE.id), Signal.DRIVE_MODE_SPORT);
        assertEquals(CarMoves.Result.DONE, run(changed, CarMoves.restoreJob(CarMoves.Target.DRIVE_MODE,
                Signal.DRIVE_MODE_COMFORT, Signal.DRIVE_MODE_STANDARD)));
        assertTrue(changed.writes.isEmpty());
    }

    private static FakeCar climateJustOn() {
        FakeCar car = new FakeCar();
        car.set(CIRCULATION, ALL, CIRCULATION + 3);
        car.set(CLIMATE_POWER, ROW_1, 1);
        car.set(CLIMATE_POWER, ROW_2, 0);
        car.set(DEFROST_FRONT, ALL, 0);
        return car;
    }

    @Test
    public void circulationAndRearClimateAreRestored() {
        FakeCar car = climateJustOn();
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.CIRCULATION, CarMoves.CIRCULATION_INNER)));
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.REAR_CLIMATE, 1)));
        assertEquals(CIRCULATION + 1, (int) car.get(CIRCULATION, ALL));
        assertEquals(1, (int) car.get(CLIMATE_POWER, ROW_2));
        assertEquals(2, car.writes.size());

        car.writes.clear();
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.CIRCULATION, CarMoves.CIRCULATION_INNER)));
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.REAR_CLIMATE, 1)));
        assertTrue(car.writes.isEmpty());
    }

    @Test
    public void onlyWhatIsAskedForIsTouched() {
        FakeCar car = climateJustOn();
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.CIRCULATION, CarMoves.CIRCULATION_OUTER)));
        assertEquals(CIRCULATION + 2, (int) car.get(CIRCULATION, ALL));
        assertEquals(0, (int) car.get(CLIMATE_POWER, ROW_2));

        FakeCar rearOnly = climateJustOn();
        assertEquals(CarMoves.Result.DONE, run(rearOnly, automation(CarMoves.Target.REAR_CLIMATE, 1)));
        assertEquals(CIRCULATION + 3, (int) rearOnly.get(CIRCULATION, ALL));
        assertEquals(1, (int) rearOnly.get(CLIMATE_POWER, ROW_2));

        assertEquals(CarMoves.Result.DONE, run(rearOnly, automation(CarMoves.Target.REAR_CLIMATE, 0)));
        assertEquals(0, (int) rearOnly.get(CLIMATE_POWER, ROW_2));
        rearOnly.set(CIRCULATION, ALL, CIRCULATION + 1);
        assertEquals(CarMoves.Result.DONE, run(rearOnly, automation(CarMoves.Target.CIRCULATION, CarMoves.CIRCULATION_AUTO)));
        assertEquals(CIRCULATION + 3, (int) rearOnly.get(CIRCULATION, ALL));
    }

    @Test
    public void innerCirculationIsLeftAloneUnlessFrontDefrostReadsOff() {
        FakeCar defrosting = climateJustOn();
        defrosting.set(DEFROST_FRONT, ALL, 1);
        assertEquals(CarMoves.Result.DONE,
                run(defrosting, automation(CarMoves.Target.CIRCULATION, CarMoves.CIRCULATION_INNER)));
        assertEquals(CIRCULATION + 3, (int) defrosting.get(CIRCULATION, ALL));
        assertEquals(CarMoves.Result.DONE, run(defrosting, automation(CarMoves.Target.REAR_CLIMATE, 1)));
        assertEquals(1, (int) defrosting.get(CLIMATE_POWER, ROW_2));

        FakeCar unreadable = climateJustOn();
        unreadable.values.remove(DEFROST_FRONT + "@" + ALL);
        assertEquals(CarMoves.Result.DONE,
                run(unreadable, automation(CarMoves.Target.CIRCULATION, CarMoves.CIRCULATION_INNER)));
        assertTrue(unreadable.writes.isEmpty());

        defrosting.set(CIRCULATION, ALL, CIRCULATION + 3);
        assertEquals(CarMoves.Result.DONE,
                run(defrosting, automation(CarMoves.Target.CIRCULATION, CarMoves.CIRCULATION_OUTER)));
        assertEquals(CIRCULATION + 2, (int) defrosting.get(CIRCULATION, ALL));
    }

    @Test
    public void eachClimateWriteReportsItsOwnResult() {
        FakeCar car = climateJustOn();
        car.applies = false;
        assertEquals(CarMoves.Result.NO_CHANGE,
                run(car, automation(CarMoves.Target.CIRCULATION, CarMoves.CIRCULATION_INNER)));

        FakeCar refusing = climateJustOn();
        refusing.acceptZoned = false;
        refusing.acceptPlain = false;
        assertEquals(CarMoves.Result.UNAVAILABLE, run(refusing, automation(CarMoves.Target.REAR_CLIMATE, 1)));

        FakeCar half = climateJustOn();
        half.set(CIRCULATION, ALL, CIRCULATION + 1);
        half.applies = false;
        assertEquals(CarMoves.Result.DONE, run(half, automation(CarMoves.Target.CIRCULATION, CarMoves.CIRCULATION_INNER)));
        assertEquals(CarMoves.Result.NO_CHANGE, run(half, automation(CarMoves.Target.REAR_CLIMATE, 1)));
        assertEquals("只写了二排空调", 1, half.writes.size());

        FakeCar rowRefused = new FakeCar() {
            @Override
            public boolean write(int id, int zone, int value) {
                return zone != ROW_2 && super.write(id, zone, value);
            }
        };
        rowRefused.set(CIRCULATION, ALL, CIRCULATION + 3);
        rowRefused.set(CLIMATE_POWER, ROW_2, 0);
        rowRefused.set(DEFROST_FRONT, ALL, 0);
        assertEquals(CarMoves.Result.DONE,
                run(rowRefused, automation(CarMoves.Target.CIRCULATION, CarMoves.CIRCULATION_INNER)));
        assertEquals(CarMoves.Result.UNAVAILABLE, run(rowRefused, automation(CarMoves.Target.REAR_CLIMATE, 1)));
    }

    @Test
    public void exitingDuringTheCirculationReadbackStopsTheRearWrite() {
        boolean[] exited = {false};
        FakeCar fake = climateJustOn();
        fake.applies = false;
        CarMoves.Car car = new CarMoves.Car(fake, NAMES, ms -> exited[0] = true, null, null);
        car.blocked = () -> exited[0];
        automation(CarMoves.Target.CIRCULATION, CarMoves.CIRCULATION_INNER).run(car);
        assertEquals(CarMoves.Result.UNAVAILABLE, automation(CarMoves.Target.REAR_CLIMATE, 1).run(car));
        assertEquals("只有循环模式那一笔", 1, fake.writes.size());
        assertEquals(CIRCULATION + "@" + ALL + "=" + (CIRCULATION + 1), fake.writes.get(0));
        assertEquals(0, (int) fake.get(CLIMATE_POWER, ROW_2));

        FakeCar none = climateJustOn();
        none.values.put(String.valueOf(HILL_DESCENT), 0);
        CarMoves.Car blocked = new CarMoves.Car(none, NAMES, ms -> { }, null, null);
        blocked.blocked = () -> true;
        assertEquals(CarMoves.Result.UNAVAILABLE,
                automation(CarMoves.Target.CIRCULATION, CarMoves.CIRCULATION_OUTER).run(blocked));
        assertEquals(CarMoves.Result.UNAVAILABLE, automation(CarMoves.Target.REAR_CLIMATE, 1).run(blocked));
        assertEquals(CarMoves.Result.UNAVAILABLE, automation(CarMoves.Target.HILL_DESCENT, 1).run(blocked));
        assertEquals(CarMoves.Result.UNAVAILABLE,
                automation(CarMoves.Target.DRIVE_MODE, Signal.DRIVE_MODE_SPORT).run(blocked));
        assertTrue(none.writes.isEmpty());
    }

    @Test
    public void exitingDuringARefusedZonedWriteStopsTheUnzonedFallback() {
        boolean[] exited = {false};
        FakeCar fake = new FakeCar() {
            @Override
            public boolean write(int id, int zone, int value) {
                writes.add(id + "@" + zone + "=" + value);
                exited[0] = true;
                return false;
            }
        };
        fake.set(CIRCULATION, ALL, CIRCULATION + 3);
        fake.set(DEFROST_FRONT, ALL, 0);
        CarMoves.Car car = new CarMoves.Car(fake, NAMES, ms -> { }, null, null);
        car.blocked = () -> exited[0];
        assertEquals(CarMoves.Result.UNAVAILABLE,
                automation(CarMoves.Target.CIRCULATION, CarMoves.CIRCULATION_INNER).run(car));
        assertEquals("只有带区域的那一笔", 1, fake.writes.size());
        assertEquals(CIRCULATION + "@" + ALL + "=" + (CIRCULATION + 1), fake.writes.get(0));

        exited[0] = false;
        car.blocked = () -> false;
        fake.writes.clear();
        automation(CarMoves.Target.CIRCULATION, CarMoves.CIRCULATION_INNER).run(car);
        assertEquals(Arrays.asList(CIRCULATION + "@" + ALL + "=" + (CIRCULATION + 1), CIRCULATION + "=" + (CIRCULATION + 1)),
                fake.writes);
    }

    @Test
    public void climateReadsTheFrontRowAndTheCirculationMode() {
        FakeCar car = new FakeCar();
        assertNull(CarMoves.value(car(car), CarMoves.Target.FRONT_CLIMATE));
        car.set(CLIMATE_POWER, ROW_1, 1);
        car.set(CLIMATE_POWER, DRIVER, 0);
        assertEquals(1, (int) CarMoves.value(car(car), CarMoves.Target.FRONT_CLIMATE));
        car.set(CLIMATE_POWER, ROW_1, 0);
        assertEquals(0, (int) CarMoves.value(car(car), CarMoves.Target.FRONT_CLIMATE));
        assertEquals(CarMoves.Result.UNAVAILABLE, run(car, automation(CarMoves.Target.FRONT_CLIMATE, 1)));
        assertTrue("前排空调只读", car.writes.isEmpty());

        car.set(CIRCULATION, ALL, CIRCULATION + 3);
        assertEquals(CarMoves.CIRCULATION_AUTO, (int) CarMoves.value(car(car), CarMoves.Target.CIRCULATION));
        car.set(CIRCULATION, ALL, CIRCULATION + 1);
        assertEquals(CarMoves.CIRCULATION_INNER, (int) CarMoves.value(car(car), CarMoves.Target.CIRCULATION));
        car.set(CIRCULATION, ALL, CIRCULATION + 7);
        assertNull(CarMoves.value(car(car), CarMoves.Target.CIRCULATION));
    }

    @Test
    public void hillDescentAvailabilityFollowsTheHeadUnit() {
        FakeCar car = new FakeCar();
        String key = HILL_DESCENT + "@" + ALL;
        assertEquals(1, (int) CarMoves.hillDescentAvailable(car(car)));
        car.statuses.put(key, "FunctionStatus.active");
        assertEquals(1, (int) CarMoves.hillDescentAvailable(car(car)));
        car.statuses.put(key, "notactive");
        assertEquals(0, (int) CarMoves.hillDescentAvailable(car(car)));
        car.statuses.put(key, "FunctionStatus.notactive");
        assertEquals(0, (int) CarMoves.hillDescentAvailable(car(car)));
        car.statuses.put(key, "notavailable");
        assertNull(CarMoves.hillDescentAvailable(car(car)));
        car.statuses.put(key, "error");
        assertNull(CarMoves.hillDescentAvailable(car(car)));
        car.statuses.put(key, null);
        assertNull(CarMoves.hillDescentAvailable(car(car)));
        assertEquals("别的那几样总是能写", 1, (int) CarMoves.available(car(car), CarMoves.Target.DRIVE_MODE));
    }

    @Test
    public void hillDescentIsSwitchedOnOnlyWhenTheHeadUnitSaysItCan() {
        FakeCar car = new FakeCar();
        car.values.put(String.valueOf(HILL_DESCENT), 0);
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.HILL_DESCENT, 1)));
        assertEquals(HILL_DESCENT + "=1", car.writes.get(0));
        assertEquals(1, (int) car.read(HILL_DESCENT));

        car.writes.clear();
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.HILL_DESCENT, 1)));
        assertTrue(car.writes.isEmpty());

        FakeCar notYet = new FakeCar();
        notYet.values.put(String.valueOf(HILL_DESCENT), 0);
        notYet.statuses.put(HILL_DESCENT + "@" + ALL, "notactive");
        assertEquals(CarMoves.Result.UNAVAILABLE, run(notYet, automation(CarMoves.Target.HILL_DESCENT, 1)));
        assertTrue(notYet.writes.isEmpty());

        FakeCar ignoring = new FakeCar();
        ignoring.values.put(String.valueOf(HILL_DESCENT), 0);
        ignoring.applies = false;
        assertEquals(CarMoves.Result.NO_CHANGE, run(ignoring, automation(CarMoves.Target.HILL_DESCENT, 1)));
    }

    @Test
    public void hillDescentIsNotWrittenWhenTheSwitchCannotBeRead() {
        FakeCar unread = new FakeCar();
        assertEquals(CarMoves.Result.UNAVAILABLE, run(unread, automation(CarMoves.Target.HILL_DESCENT, 1)));
        assertTrue(unread.writes.isEmpty());

        FakeCar odd = new FakeCar();
        odd.values.put(String.valueOf(HILL_DESCENT), 255);
        assertEquals(CarMoves.Result.UNAVAILABLE, run(odd, automation(CarMoves.Target.HILL_DESCENT, 1)));
        assertTrue(odd.writes.isEmpty());
    }

    @Test
    public void sentryCountsArmedAsOn() {
        FakeCar car = new FakeCar();
        car.set(SENTRY, ALL, 2);
        assertEquals(1, (int) CarMoves.value(car(car), CarMoves.Target.SENTRY));
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.SENTRY, 1)));
        assertTrue(car.writes.isEmpty());

        car.set(SENTRY, ALL, 0);
        assertEquals(0, (int) CarMoves.value(car(car), CarMoves.Target.SENTRY));
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.SENTRY, 1)));
        assertEquals(SENTRY + "@" + ALL + "=1", car.writes.get(0));
    }

    private static FakeCar tailgateCar(int limit, Integer trunk) {
        FakeCar car = new FakeCar() {
            @Override
            public boolean write(int id, int zone, int value) {
                boolean ok = super.write(id, zone, value);
                if (ok && zone == 0) {
                    values.put(String.valueOf(id), value);
                }
                return ok;
            }
        };
        car.values.put(String.valueOf(TAILGATE), limit);
        if (trunk != null) {
            car.values.put(Signal.DOOR_TRUNK.id + "@" + Signal.DOOR_TRUNK.zone, trunk);
        }
        return car;
    }

    @Test
    public void tailgateLimitIsWrittenInZoneZeroOnlyWithTheTailgateClosed() {
        FakeCar car = tailgateCar(95, 0);
        assertEquals(95, (int) CarMoves.value(car(car), CarMoves.Target.TAILGATE_LIMIT));
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.TAILGATE_LIMIT, 70)));
        assertEquals(Collections.singletonList(TAILGATE + "@0=70"), car.writes);
        assertEquals(70, (int) CarMoves.value(car(car), CarMoves.Target.TAILGATE_LIMIT));

        assertEquals("一样就不写（每写一次车尾响两声）", CarMoves.Result.DONE,
                run(car, automation(CarMoves.Target.TAILGATE_LIMIT, 70)));
        assertEquals(1, car.writes.size());

        assertEquals(CarMoves.Result.UNAVAILABLE, run(car, automation(CarMoves.Target.TAILGATE_LIMIT, 96)));
        assertEquals(CarMoves.Result.UNAVAILABLE, run(car, automation(CarMoves.Target.TAILGATE_LIMIT, 49)));
        assertEquals("范围外的不写", 1, car.writes.size());

        FakeCar open = tailgateCar(95, 1);
        assertEquals("尾门开着：不写，等它关上", CarMoves.Result.MOVING,
                run(open, automation(CarMoves.Target.TAILGATE_LIMIT, 70)));
        assertTrue(open.writes.isEmpty());
        FakeCar unknown = tailgateCar(95, null);
        assertEquals("读不到尾门：不写", CarMoves.Result.MOVING,
                run(unknown, automation(CarMoves.Target.TAILGATE_LIMIT, 70)));
        assertTrue(unknown.writes.isEmpty());
    }

    @Test
    public void parkComfortIsAlwaysOnOrOff() {
        FakeCar car = new FakeCar();
        String key = PARK_COMFORT + "@" + ALL;
        car.floats.put(key, 0f);
        assertEquals(0, (int) CarMoves.value(car(car), CarMoves.Target.PARK_COMFORT));
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.PARK_COMFORT, 1)));
        assertEquals(Collections.singletonList(key + "=8.5"), car.writes);
        assertEquals(1, (int) CarMoves.value(car(car), CarMoves.Target.PARK_COMFORT));

        car.floats.put(key, 2.5f);
        assertEquals("开着别的时长也算开着", 1, (int) CarMoves.value(car(car), CarMoves.Target.PARK_COMFORT));
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.PARK_COMFORT, 1)));
        assertEquals(1, car.writes.size());

        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.parkComfortToggle()));
        assertEquals(key + "=0.0", car.writes.get(1));
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.parkComfortToggle()));
        assertEquals(key + "=8.5", car.writes.get(2));

        car.floats.put(key, Float.MAX_VALUE);
        assertNull(CarMoves.value(car(car), CarMoves.Target.PARK_COMFORT));

        FakeCar stuck = new FakeCar();
        stuck.applies = false;
        stuck.floats.put(key, 0f);
        assertEquals("写了读回来没变", CarMoves.Result.NO_CHANGE, run(stuck, CarMoves.parkComfortToggle()));
        FakeCar refused = new FakeCar();
        refused.acceptZoned = false;
        assertEquals(CarMoves.Result.UNAVAILABLE, run(refused, CarMoves.parkComfortToggle()));
    }

    @Test
    public void lowSpeedBrakingUsesTheHeadUnitValue() {
        FakeCar car = new FakeCar();
        car.values.put(String.valueOf(PEB), PEB_ON);
        assertEquals(1, (int) CarMoves.value(car(car), CarMoves.Target.LOW_SPEED_BRAKING));
        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.LOW_SPEED_BRAKING, 0)));
        assertEquals(PEB + "=0", car.writes.get(0));
        assertEquals(0, (int) CarMoves.value(car(car), CarMoves.Target.LOW_SPEED_BRAKING));

        assertEquals(CarMoves.Result.DONE, run(car, automation(CarMoves.Target.LOW_SPEED_BRAKING, 1)));
        assertEquals(PEB + "=" + PEB_ON, car.writes.get(1));

        car.values.put(String.valueOf(PEB), 0x77);
        assertNull(CarMoves.value(car(car), CarMoves.Target.LOW_SPEED_BRAKING));
    }

    @Test
    public void rearFogFlashesThreeTimes() {
        FakeCar car = new FakeCar();
        car.set(Signal.REAR_FOG.id, ALL, 0);
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.rearFogFlash()));
        assertEquals(6, car.writes.size());
        assertEquals(Signal.REAR_FOG.id + "=1", car.writes.get(0));
        assertEquals(Signal.REAR_FOG.id + "=0", car.writes.get(1));
        assertEquals(Signal.REAR_FOG.id + "=0", car.writes.get(5));
    }

    @Test
    public void rearFogRefusedIsUnavailable() {
        FakeCar car = new FakeCar();
        car.acceptPlain = false;
        assertEquals(CarMoves.Result.UNAVAILABLE, run(car, CarMoves.rearFogFlash()));
    }

    @Test
    public void rearFogNeverLitIsNoChange() {
        FakeCar car = new FakeCar();
        car.applies = false;
        assertEquals(CarMoves.Result.NO_CHANGE, run(car, CarMoves.rearFogFlash()));
    }

    private static final int DOOR = Signal.DOOR_DRIVER.id;

    private static CarMoves.Job allDoors() {
        return CarMoves.closeDoors(Signal.DOOR_DRIVER, Signal.DOOR_PASSENGER, Signal.DOOR_REAR_LEFT, Signal.DOOR_REAR_RIGHT);
    }

    @Test
    public void closeDoorsClosesOnlyTheOpenOnes() {
        FakeCar car = new FakeCar();
        car.set(DOOR, Signal.DOOR_DRIVER.zone, 1);
        car.set(DOOR, Signal.DOOR_PASSENGER.zone, 0);
        car.set(DOOR, Signal.DOOR_REAR_LEFT.zone, DOOR + 1);
        car.set(DOOR, Signal.DOOR_REAR_RIGHT.zone, 0);
        assertEquals(CarMoves.Result.DONE, run(car, allDoors()));
        assertEquals(2, car.writes.size());
        assertEquals(DOOR + "@" + Signal.DOOR_DRIVER.zone + "=0", car.writes.get(0));
        assertEquals(DOOR + "@" + Signal.DOOR_REAR_LEFT.zone + "=0", car.writes.get(1));
    }

    @Test
    public void doorsAreWrittenOneAtATime() {
        FakeCar car = new FakeCar();
        car.set(DOOR, Signal.DOOR_DRIVER.zone, 1);
        car.set(DOOR, Signal.DOOR_PASSENGER.zone, 0);
        car.set(DOOR, Signal.DOOR_REAR_LEFT.zone, 1);
        car.set(DOOR, Signal.DOOR_REAR_RIGHT.zone, 1);
        assertEquals(CarMoves.Result.DONE, run(car, allDoors(), ms -> car.writes.add("sleep " + ms)));
        assertEquals(DOOR + "@" + Signal.DOOR_DRIVER.zone + "=0", car.writes.get(0));
        assertEquals("sleep " + CarMoves.DOOR_GAP_MS, car.writes.get(1));
        assertEquals(DOOR + "@" + Signal.DOOR_REAR_LEFT.zone + "=0", car.writes.get(2));
        assertEquals("sleep " + CarMoves.DOOR_GAP_MS, car.writes.get(3));
        assertEquals(DOOR + "@" + Signal.DOOR_REAR_RIGHT.zone + "=0", car.writes.get(4));
    }

    @Test
    public void closedDoorsNeedNothing() {
        FakeCar car = new FakeCar();
        car.set(DOOR, Signal.DOOR_TRUNK.zone, 0);
        assertEquals(CarMoves.Result.DONE, run(car, CarMoves.closeDoors(Signal.DOOR_TRUNK)));
        assertTrue(car.writes.isEmpty());
    }

    @Test
    public void doorsTheCarCannotMoveAreLeftAlone() {
        FakeCar car = new FakeCar();
        String passenger = DOOR + "@" + Signal.DOOR_PASSENGER.zone;
        car.set(DOOR, Signal.DOOR_PASSENGER.zone, 1);
        for (String status : new String[] {"notavailable", "notactive", "error", null}) {
            car.statuses.put(passenger, status);
            assertEquals(String.valueOf(status), CarMoves.Result.UNAVAILABLE,
                    run(car, CarMoves.closeDoors(Signal.DOOR_PASSENGER)));
            assertTrue(car.writes.isEmpty());
        }
    }

    @Test
    public void allDoorsClosesWhatItCan() {
        FakeCar car = new FakeCar();
        car.set(DOOR, Signal.DOOR_DRIVER.zone, 1);
        car.set(DOOR, Signal.DOOR_PASSENGER.zone, 1);
        car.statuses.put(DOOR + "@" + Signal.DOOR_PASSENGER.zone, "notavailable");
        assertEquals(CarMoves.Result.DONE, run(car, allDoors()));
        assertEquals(1, car.writes.size());
        assertEquals(DOOR + "@" + Signal.DOOR_DRIVER.zone + "=0", car.writes.get(0));
        assertEquals(Integer.valueOf(1), car.get(DOOR, Signal.DOOR_PASSENGER.zone));
    }

    @Test
    public void unreadableDoorsAreSkipped() {
        FakeCar car = new FakeCar();
        assertEquals(CarMoves.Result.UNAVAILABLE, run(car, allDoors()));
        car.set(DOOR, Signal.DOOR_REAR_RIGHT.zone, 255);
        assertEquals(CarMoves.Result.UNAVAILABLE, run(car, CarMoves.closeDoors(Signal.DOOR_REAR_RIGHT)));
        car.set(DOOR, Signal.DOOR_DRIVER.zone, 0);
        assertEquals("读得到的都关着", CarMoves.Result.DONE, run(car, allDoors()));
        assertTrue(car.writes.isEmpty());
    }

    @Test
    public void closingWaitsForTheDoorToGetThere() {
        int[] reads = {0};
        FakeCar slow = new FakeCar() {
            @Override
            public boolean write(int id, int zone, int value) {
                writes.add(id + "@" + zone + "=" + value);
                return true;
            }

            @Override
            public Integer read(int id, int zone) {
                if (!writes.isEmpty() && ++reads[0] >= 20) {
                    set(id, zone, 0);
                }
                return super.read(id, zone);
            }
        };
        slow.set(DOOR, Signal.DOOR_TRUNK.zone, 1);
        assertEquals(CarMoves.Result.DONE, run(slow, CarMoves.closeDoors(Signal.DOOR_TRUNK)));
        assertTrue(20L * CarMoves.DOOR_STEP_MS > CarMoves.BACK_MS);

        FakeCar stuck = new FakeCar();
        stuck.applies = false;
        stuck.set(DOOR, Signal.DOOR_TRUNK.zone, 1);
        assertEquals(CarMoves.Result.NO_CHANGE, run(stuck, CarMoves.closeDoors(Signal.DOOR_TRUNK)));
        assertEquals(1, stuck.writes.size());
    }

    @Test
    public void aDoorThatStopsHalfwayIsUnavailable() {
        FakeCar car = new FakeCar() {
            @Override
            public boolean write(int id, int zone, int value) {
                writes.add(id + "@" + zone + "=" + value);
                set(id, zone, id + 1);
                return true;
            }
        };
        car.set(DOOR, Signal.DOOR_TRUNK.zone, 1);
        assertEquals(CarMoves.Result.UNAVAILABLE, run(car, CarMoves.closeDoors(Signal.DOOR_TRUNK)));
        assertEquals(1, car.writes.size());
        car.writes.clear();
        assertEquals("停在半路的再按一下再写一次关", CarMoves.Result.UNAVAILABLE,
                run(car, CarMoves.closeDoors(Signal.DOOR_TRUNK)));
        assertEquals(DOOR + "@" + Signal.DOOR_TRUNK.zone + "=0", car.writes.get(0));
    }

    @Test
    public void aRefusedCloseIsUnavailable() {
        FakeCar car = new FakeCar();
        car.acceptZoned = false;
        car.set(DOOR, Signal.DOOR_DRIVER.zone, 1);
        assertEquals(CarMoves.Result.UNAVAILABLE, run(car, CarMoves.closeDoors(Signal.DOOR_DRIVER)));
    }

    @Test
    public void onlyActiveCounts() {
        assertTrue(CarMoves.active("active"));
        assertTrue(CarMoves.active("FunctionStatus.active"));
        assertFalse(CarMoves.active("notactive"));
        assertFalse(CarMoves.active("FunctionStatus.notactive"));
        assertFalse(CarMoves.active("notavailable"));
        assertFalse(CarMoves.active("error"));
        assertFalse(CarMoves.active(null));
    }

    @Test
    public void powerSavingBlocks() {
        FakeCar car = new FakeCar();
        car.set(HEAT, DRIVER, 0);
        CarMoves.Job heat = CarMoves.saving(CarMoves.levels("IHvac", "HVAC_FUNC_SEAT_HEATING", CarNames.DRIVER));
        car.set(POWER_SAVING, ALL, 1);
        assertEquals(CarMoves.Result.POWER_SAVING, run(car, heat));
        assertTrue(car.writes.isEmpty());
        car.values.remove(POWER_SAVING + "@" + ALL);
        assertEquals(CarMoves.Result.DONE, run(car, heat));
    }

    @Test
    public void standstillNeedsAKnownLowSpeed() {
        FakeCar car = new FakeCar();
        car.set(LOCK, ALL, 0);
        CarMoves.Job job = CarMoves.standstill(CarMoves.toggleAny("SETTING_FUNC_CENTRAL_LOCK", CarNames.ALL, "ISafety"));
        car.speed = null;
        assertEquals(CarMoves.Result.MOVING, run(car, job));
        car.speed = 0.3f;
        assertEquals(CarMoves.Result.MOVING, run(car, job));
        assertTrue(car.writes.isEmpty());
        car.speed = 0.2f;
        assertEquals(CarMoves.Result.DONE, run(car, job));
    }

    @Test
    public void flipOnlyKnowsZeroAndOne() {
        assertEquals(Integer.valueOf(1), CarMoves.flipped(0));
        assertEquals(Integer.valueOf(0), CarMoves.flipped(1));
        assertNull(CarMoves.flipped(2));
        assertNull(CarMoves.flipped(null));
    }

    @Test
    public void nextWrapsAndFallsBack() {
        assertEquals(2, CarMoves.next(1, 9, 1, 2, 3));
        assertEquals(1, CarMoves.next(3, 9, 1, 2, 3));
        assertEquals(9, CarMoves.next(5, 9, 1, 2, 3));
        assertEquals(9, CarMoves.next(null, 9, 1, 2, 3));
    }

    @Test
    public void fragranceTypesThatCount() {
        assertTrue(CarMoves.fitted(3));
        assertEquals(false, CarMoves.fitted(0));
        assertEquals(false, CarMoves.fitted(255));
        assertEquals(false, CarMoves.fitted(-65535));
        assertEquals(false, CarMoves.fitted(null));
    }
}
