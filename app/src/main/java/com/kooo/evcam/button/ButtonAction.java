/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.button;

import android.content.Context;

import com.kooo.evcam.R;
import com.kooo.evcam.overlay.FloatingAction;
import com.kooo.evcam.telemetry.CarNames;
import com.kooo.evcam.telemetry.Signal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ButtonAction {

    public enum Group {
        APP(R.string.smart_button_group_app),
        DRIVE(R.string.smart_button_group_drive),
        MEDIA(R.string.smart_button_group_media),
        SEATS(R.string.smart_button_group_seats),
        CLIMATE(R.string.smart_button_group_climate),
        BODY(R.string.smart_button_group_body),
        LIGHTS(R.string.smart_button_group_lights),
        SCENES(R.string.smart_button_group_scenes);

        public final int labelRes;

        Group(int labelRes) {
            this.labelRes = labelRes;
        }
    }

    public static final ButtonAction NONE = new ButtonAction("none", null, R.string.smart_button_action_none);

    private static final int[] DRIVE_MODES = {Signal.DRIVE_MODE_COMFORT, Signal.DRIVE_MODE_STANDARD, Signal.DRIVE_MODE_SPORT};

    private static final List<ButtonAction> ALL = build();

    public final String key;
    public final Group group;
    private final int labelRes;
    public final FloatingAction floating;
    public final int driveMode;
    public final int driveModeStep;
    public final int gearStep;
    final CarMoves.Job car;
    final java.util.function.IntFunction<CarMoves.Job> stepCar;
    final MediaMove media;

    private ButtonAction(String key, Group group, int labelRes, FloatingAction floating, int driveMode,
                              int driveModeStep, int gearStep, CarMoves.Job car,
                              java.util.function.IntFunction<CarMoves.Job> stepCar, MediaMove media) {
        this.key = key;
        this.group = group;
        this.labelRes = labelRes;
        this.floating = floating;
        this.driveMode = driveMode;
        this.driveModeStep = driveModeStep;
        this.gearStep = gearStep;
        this.car = car;
        this.stepCar = stepCar;
        this.media = media;
    }

    private ButtonAction(String key, Group group, int labelRes) {
        this(key, group, labelRes, null, 0, 0, 0, null, null, null);
    }

    private static ButtonAction car(String key, Group group, int labelRes, CarMoves.Job job) {
        return new ButtonAction(key, group, labelRes, null, 0, 0, 0, job, null, null);
    }

    private static ButtonAction stepCar(String key, Group group, int labelRes,
                                        java.util.function.IntFunction<CarMoves.Job> job) {
        return new ButtonAction(key, group, labelRes, null, 0, 0, 0, null, job, null);
    }

    private static ButtonAction media(String key, int labelRes, MediaMove move) {
        return new ButtonAction(key, Group.MEDIA, labelRes, null, 0, 0, 0, null, null, move);
    }

    private static ButtonAction drive(String key, int labelRes, int driveMode, int driveModeStep, int gearStep) {
        return new ButtonAction(key, Group.DRIVE, labelRes, null, driveMode, driveModeStep, gearStep, null, null, null);
    }

    private static List<ButtonAction> build() {
        List<ButtonAction> all = new ArrayList<>();
        all.add(NONE);
        for (FloatingAction action : FloatingAction.values()) {
            all.add(new ButtonAction(action.key, Group.APP, 0, action, 0, 0, 0, null, null, null));
        }

        all.add(drive("drive_mode_comfort", 0, Signal.DRIVE_MODE_COMFORT, 0, 0));
        all.add(drive("drive_mode_standard", 0, Signal.DRIVE_MODE_STANDARD, 0, 0));
        all.add(drive("drive_mode_sport", 0, Signal.DRIVE_MODE_SPORT, 0, 0));
        all.add(drive("drive_mode_snow", 0, Signal.DRIVE_MODE_SNOW, 0, 0));
        all.add(drive("drive_mode_up", R.string.smart_button_action_drive_up, 0, 1, 0));
        all.add(drive("drive_mode_down", R.string.smart_button_action_drive_down, 0, -1, 0));
        all.add(car("sport_one_touch", Group.DRIVE, R.string.smart_button_action_sport, CarMoves.saving(CarMoves.sport())));
        all.add(drive("gear_up", R.string.smart_button_action_gear_up, 0, 0, 1));
        all.add(drive("gear_down", R.string.smart_button_action_gear_down, 0, 0, -1));

        all.add(media("voice_assistant", R.string.smart_button_action_voice, MediaMove.VOICE));
        all.add(media("media_play_pause", R.string.smart_button_action_play_pause, MediaMove.PLAY_PAUSE));
        all.add(media("media_previous", R.string.smart_button_action_previous, MediaMove.PREVIOUS));
        all.add(media("media_next", R.string.smart_button_action_next, MediaMove.NEXT));
        all.add(media("media_mute", R.string.smart_button_action_mute, MediaMove.MUTE));
        all.add(stepCar("volume_up", Group.MEDIA, R.string.smart_button_action_volume_up,
                steps -> CarMoves.saving(CarMoves.volume(steps))));
        all.add(stepCar("volume_down", Group.MEDIA, R.string.smart_button_action_volume_down,
                steps -> CarMoves.saving(CarMoves.volume(-steps))));

        all.add(car("steering_wheel_heat", Group.SEATS, R.string.smart_button_action_steering_heat,
                CarMoves.saving(CarMoves.levels("IHvac", "HVAC_FUNC_STEERING_WHEEL_HEAT", CarNames.ALL))));
        all.add(car("seat_vent_driver", Group.SEATS, R.string.smart_button_action_seat_vent_driver,
                CarMoves.saving(CarMoves.levels("IHvac", "HVAC_FUNC_SEAT_VENTILATION", CarNames.DRIVER))));
        all.add(car("seat_vent_passenger", Group.SEATS, R.string.smart_button_action_seat_vent_passenger,
                CarMoves.saving(CarMoves.levels("IHvac", "HVAC_FUNC_SEAT_VENTILATION", CarNames.PASSENGER))));
        all.add(car("seat_heat_driver", Group.SEATS, R.string.smart_button_action_seat_heat_driver,
                CarMoves.saving(CarMoves.levels("IHvac", "HVAC_FUNC_SEAT_HEATING", CarNames.DRIVER))));
        all.add(car("seat_heat_passenger", Group.SEATS, R.string.smart_button_action_seat_heat_passenger,
                CarMoves.saving(CarMoves.levels("IHvac", "HVAC_FUNC_SEAT_HEATING", CarNames.PASSENGER))));
        all.add(car("seat_heat_rear_left", Group.SEATS, R.string.smart_button_action_seat_heat_rear_left,
                CarMoves.saving(CarMoves.levels("IHvac", "HVAC_FUNC_SEAT_HEATING", CarNames.ROW_2_LEFT))));
        all.add(car("seat_heat_rear_right", Group.SEATS, R.string.smart_button_action_seat_heat_rear_right,
                CarMoves.saving(CarMoves.levels("IHvac", "HVAC_FUNC_SEAT_HEATING", CarNames.ROW_2_RIGHT))));
        all.add(car("seat_heat_rear", Group.SEATS, R.string.smart_button_action_seat_heat_rear,
                CarMoves.saving(CarMoves.rearSeatsHeat())));
        all.add(car("seat_massage_driver", Group.SEATS, R.string.smart_button_action_massage_driver,
                CarMoves.saving(CarMoves.massage(CarNames.DRIVER))));
        all.add(car("seat_massage_passenger", Group.SEATS, R.string.smart_button_action_massage_passenger,
                CarMoves.saving(CarMoves.massage(CarNames.PASSENGER))));
        all.add(car("seat_restore", Group.SEATS, R.string.smart_button_action_seat_restore,
                CarMoves.standstill(CarMoves.saving(CarMoves.write("ISeat", "SETTING_FUNC_SEAT_RESTORE_DFTAG", CarNames.ALL, 1)))));

        all.add(car("climate_power", Group.CLIMATE, R.string.smart_button_action_ac,
                CarMoves.toggle("IHvac", "HVAC_FUNC_POWER", CarNames.ROW_1)));
        all.add(stepCar("climate_temp_up", Group.CLIMATE, R.string.smart_button_action_temp_up, CarMoves::temperature));
        all.add(stepCar("climate_temp_down", Group.CLIMATE, R.string.smart_button_action_temp_down,
                steps -> CarMoves.temperature(-steps)));
        all.add(car("climate_circulation", Group.CLIMATE, R.string.smart_button_action_circulation, CarMoves.circulation()));
        all.add(car("defrost_front", Group.CLIMATE, R.string.smart_button_action_defrost_front,
                CarMoves.toggle("IHvac", "HVAC_FUNC_DEFROST_FRONT_MAX", CarNames.ALL)));
        all.add(car("defrost_rear", Group.CLIMATE, R.string.smart_button_action_defrost_rear,
                CarMoves.toggle("IHvac", "HVAC_FUNC_DEFROST_REAR", CarNames.ROW_1_CENTER)));

        all.add(car("central_lock", Group.BODY, R.string.smart_button_action_central_lock,
                CarMoves.toggleAny("SETTING_FUNC_CENTRAL_LOCK", CarNames.ALL, "IVehicle", "ISafety")));
        all.add(car("close_all_doors", Group.BODY, R.string.smart_button_action_close_all_doors,
                CarMoves.standstill(CarMoves.closeDoors(Signal.DOOR_DRIVER, Signal.DOOR_PASSENGER,
                        Signal.DOOR_REAR_LEFT, Signal.DOOR_REAR_RIGHT))));
        all.add(car("close_driver_door", Group.BODY, R.string.smart_button_action_close_driver_door,
                CarMoves.standstill(CarMoves.closeDoors(Signal.DOOR_DRIVER))));
        all.add(car("close_passenger_door", Group.BODY, R.string.smart_button_action_close_passenger_door,
                CarMoves.standstill(CarMoves.closeDoors(Signal.DOOR_PASSENGER))));
        all.add(car("close_rear_left_door", Group.BODY, R.string.smart_button_action_close_rear_left_door,
                CarMoves.standstill(CarMoves.closeDoors(Signal.DOOR_REAR_LEFT))));
        all.add(car("close_rear_right_door", Group.BODY, R.string.smart_button_action_close_rear_right_door,
                CarMoves.standstill(CarMoves.closeDoors(Signal.DOOR_REAR_RIGHT))));
        all.add(car("close_tailgate", Group.BODY, R.string.smart_button_action_close_tailgate,
                CarMoves.standstill(CarMoves.closeDoors(Signal.DOOR_TRUNK))));
        all.add(car("mirror_fold", Group.BODY, R.string.smart_button_action_mirrors,
                CarMoves.standstill(CarMoves.mirrors())));
        all.add(car("charging_cap", Group.BODY, R.string.smart_button_action_charging_cap,
                CarMoves.standstill(CarMoves.toggle("IBcm", "BCM_FUNC_CHARGING_CAP", CarNames.ROW_2))));
        all.add(car("view_360", Group.BODY, R.string.smart_button_action_view_360,
                CarMoves.onUnlessOn("IPAS", "PAS_FUNC_PAC_ACTIVATION", CarNames.ALL)));

        all.add(car("welcome_light", Group.LIGHTS, R.string.smart_button_action_welcome_light,
                CarMoves.toggle("ILamp", "SETTING_FUNC_WELCOME_GOODBY_LIGHT_ONOFF", CarNames.ALL)));
        all.add(car("charging_light", Group.LIGHTS, R.string.smart_button_action_charging_light,
                CarMoves.onUnlessOn("ICharging", "CHARGE_FUNC_CHARGING_LIGHT_SWITCH", CarNames.ALL)));
        all.add(car("driving_light", Group.LIGHTS, R.string.smart_button_action_driving_light, CarMoves.drivingLights()));
        all.add(car("rear_fog_flash", Group.LIGHTS, R.string.smart_button_action_rear_fog_flash, CarMoves.rearFogFlash()));
        all.add(car("fragrance", Group.LIGHTS, R.string.smart_button_action_fragrance, CarMoves.fragrance()));

        all.add(car("theater_driver", Group.SCENES, R.string.smart_button_action_theater_driver,
                CarMoves.toggle("ISceneMode", "SCENE_FUNC_THEATER_MODE", CarNames.ALL)));
        all.add(car("theater_passenger", Group.SCENES, R.string.smart_button_action_theater_passenger,
                CarMoves.toggle("ISceneMode", "SCENE_FUNC_THEATER_MODE_PASS", CarNames.ALL)));
        all.add(car("camping", Group.SCENES, R.string.smart_button_action_camping,
                CarMoves.toggle("IVehicle", "SETTING_FUNC_CAMPING_MOD_SWITCH", CarNames.ALL)));
        all.add(car("park_comfort", Group.SCENES, R.string.smart_button_action_park_comfort,
                CarMoves.parkComfortToggle()));
        all.add(car("sentry", Group.SCENES, R.string.smart_button_action_sentry, CarMoves.sentryToggle()));
        return Collections.unmodifiableList(all);
    }

    public static List<ButtonAction> all() {
        return ALL;
    }

    public static List<ButtonAction> of(Group group) {
        List<ButtonAction> out = new ArrayList<>();
        for (ButtonAction action : ALL) {
            if (action.group == group) {
                out.add(action);
            }
        }
        return out;
    }

    public static ButtonAction forFloating(String key) {
        ButtonAction action = fromKey(key);
        return action != NONE || NONE.key.equals(key) ? action : fromKey(FloatingAction.OPEN_APP.key);
    }

    public boolean stepwise() {
        return driveModeStep != 0 || gearStep != 0 || stepCar != null
                || media == MediaMove.PREVIOUS || media == MediaMove.NEXT;
    }

    public static ButtonAction fromKey(String key) {
        if (key != null) {
            for (ButtonAction action : ALL) {
                if (action.key.equals(key)) {
                    return action;
                }
            }
        }
        return NONE;
    }

    public static int nextDriveMode(Integer current, int step) {
        if (current != null) {
            for (int i = 0; i < DRIVE_MODES.length; i++) {
                if (DRIVE_MODES[i] == current) {
                    return DRIVE_MODES[Math.max(0, Math.min(DRIVE_MODES.length - 1, i + step))];
                }
            }
        }
        return 0;
    }

    public int driveModeLabelRes() {
        if (driveMode == Signal.DRIVE_MODE_COMFORT) {
            return R.string.vi_v_drive_comfort;
        }
        if (driveMode == Signal.DRIVE_MODE_STANDARD) {
            return R.string.vi_v_drive_standard;
        }
        if (driveMode == Signal.DRIVE_MODE_SPORT) {
            return R.string.vi_v_drive_sport;
        }
        if (driveMode == Signal.DRIVE_MODE_SNOW) {
            return R.string.vi_v_drive_snow;
        }
        return 0;
    }

    public String label(Context context) {
        if (floating != null) {
            return context.getString(floating.labelRes());
        }
        if (driveMode != 0) {
            return context.getString(R.string.smart_button_action_drive, context.getString(driveModeLabelRes()));
        }
        return context.getString(labelRes);
    }
}
