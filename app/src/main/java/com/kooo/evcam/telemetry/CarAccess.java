/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

public interface CarAccess {

    Integer read(int id);

    Integer read(int id, int zone);

    boolean write(int id, int value);

    boolean write(int id, int zone, int value);

    Float readFloat(int id, int zone);

    boolean writeFloat(int id, int zone, float value);

    Integer config(int n);

    String status(int id, int zone);

    Float sensor(int type);

    Integer sensorEvent(int type);
}
