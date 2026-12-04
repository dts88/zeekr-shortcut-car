/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.sound;

import java.util.ArrayList;
import java.util.List;

final class SoundProfile {

    final float idleRpm;
    final float maxRpm;
    final float speedShare;
    final float pedalKick;
    final float speedKneeKmh;

    final float rpmRiseSec;
    final float rpmFallSec;
    final float rpmRisePerSec;
    final float rpmFallPerSec;
    final float loadAttackSec;
    final float loadReleaseSec;
    final float brakeReleaseSec;

    final float[] orders;
    final float[] orderDb;
    final float[] orderLoadDb;

    final float intakeCenterOrder;
    final float intakeQ;
    final float intakeDb;
    final float exhaustDb;

    final float[] resonanceHz;
    final float[] resonanceDb;
    final float[] resonanceQ;

    final float shiftUpBaseRpm;
    final float shiftUpLoadRpm;
    final float shiftDownRatio;
    final float shiftSec;
    final float shiftDipDb;
    final float levelPow;
    final float norm;

    private SoundProfile(Builder b) {
        idleRpm = b.idleRpm;
        maxRpm = b.maxRpm;
        speedShare = b.speedShare;
        pedalKick = b.pedalKick;
        speedKneeKmh = b.speedKneeKmh;
        rpmRiseSec = b.rpmRiseSec;
        rpmFallSec = b.rpmFallSec;
        rpmRisePerSec = b.rpmRisePerSec;
        rpmFallPerSec = b.rpmFallPerSec;
        loadAttackSec = b.loadAttackSec;
        loadReleaseSec = b.loadReleaseSec;
        brakeReleaseSec = b.brakeReleaseSec;
        orders = toArray(b.orders);
        orderDb = toArray(b.orderDb);
        orderLoadDb = toArray(b.orderLoadDb);
        intakeCenterOrder = b.intakeCenterOrder;
        intakeQ = b.intakeQ;
        intakeDb = b.intakeDb;
        exhaustDb = b.exhaustDb;
        resonanceHz = toArray(b.resonanceHz);
        resonanceDb = toArray(b.resonanceDb);
        resonanceQ = toArray(b.resonanceQ);
        shiftUpBaseRpm = b.shiftUpBaseRpm;
        shiftUpLoadRpm = b.shiftUpLoadRpm;
        shiftDownRatio = b.shiftDownRatio;
        shiftSec = b.shiftSec;
        shiftDipDb = b.shiftDipDb;
        levelPow = b.levelPow;
        norm = b.norm;
    }

    static final SoundProfile V8 = new Builder()
            .rpm(900f, 7000f)
            .continuous(0.30f, 0.30f, 70f)
            .rise(0.10f, 6000f)
            .fall(0.40f, 4000f)
            .load(0.06f, 0.25f, 0.12f)
            .order(4f, 0f, 0f)
            .order(2f, -4f, 0f)
            .order(8f, -8f, 4f)
            .order(6f, -12f, 3f)
            .order(3f, -14f, 0f)
            .order(1f, -16f, 0f)
            .order(0.5f, -22f, 6f)
            .order(1.5f, -20f, 6f)
            .order(2.5f, -20f, 6f)
            .order(3.5f, -22f, 6f)
            .order(12f, -18f, 6f)
            .order(16f, -24f, 6f)
            .intake(32f, 1.5f, -18f)
            .exhaust(-14f)
            .resonance(150f, 4f, 1.0f)
            .resonance(1200f, 3f, 1.2f)
            .shifts(2000f, 4000f, 0.55f, 0.06f, -4.5f)
            .loudness(0.17f, 0.8f)
            .build();

    private static float[] toArray(List<Float> list) {
        float[] out = new float[list.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = list.get(i);
        }
        return out;
    }

    static final class Builder {
        private float idleRpm = 900f;
        private float maxRpm = 6500f;
        private float speedShare = 0.3f;
        private float pedalKick = 0.3f;
        private float speedKneeKmh = 70f;
        private float rpmRiseSec = 0.18f;
        private float rpmFallSec = 0.5f;
        private float rpmRisePerSec = 5000f;
        private float rpmFallPerSec = 3500f;
        private float loadAttackSec = 0.08f;
        private float loadReleaseSec = 0.3f;
        private float brakeReleaseSec = 0.12f;
        private final List<Float> orders = new ArrayList<>();
        private final List<Float> orderDb = new ArrayList<>();
        private final List<Float> orderLoadDb = new ArrayList<>();
        private float intakeCenterOrder = 32f;
        private float intakeQ = 1.5f;
        private float intakeDb = -18f;
        private float exhaustDb = -14f;
        private final List<Float> resonanceHz = new ArrayList<>();
        private final List<Float> resonanceDb = new ArrayList<>();
        private final List<Float> resonanceQ = new ArrayList<>();
        private float shiftUpBaseRpm = 2500f;
        private float shiftUpLoadRpm = 3500f;
        private float shiftDownRatio = 0.55f;
        private float shiftSec = 0.06f;
        private float shiftDipDb = -3f;
        private float levelPow = 1f;
        private float norm = 1f;

        Builder rpm(float idle, float max) {
            idleRpm = idle;
            maxRpm = max;
            return this;
        }

        Builder continuous(float speedShare, float pedalKick, float speedKneeKmh) {
            this.speedShare = speedShare;
            this.pedalKick = pedalKick;
            this.speedKneeKmh = speedKneeKmh;
            return this;
        }

        Builder rise(float sec, float perSec) {
            rpmRiseSec = sec;
            rpmRisePerSec = perSec;
            return this;
        }

        Builder fall(float sec, float perSec) {
            rpmFallSec = sec;
            rpmFallPerSec = perSec;
            return this;
        }

        Builder load(float attackSec, float releaseSec, float brakeReleaseSec) {
            loadAttackSec = attackSec;
            loadReleaseSec = releaseSec;
            this.brakeReleaseSec = brakeReleaseSec;
            return this;
        }

        Builder order(float order, float db, float loadDb) {
            orders.add(order);
            orderDb.add(db);
            orderLoadDb.add(loadDb);
            return this;
        }

        Builder intake(float centerOrder, float q, float db) {
            intakeCenterOrder = centerOrder;
            intakeQ = q;
            intakeDb = db;
            return this;
        }

        Builder exhaust(float db) {
            exhaustDb = db;
            return this;
        }

        Builder resonance(float hz, float db, float q) {
            resonanceHz.add(hz);
            resonanceDb.add(db);
            resonanceQ.add(q);
            return this;
        }

        Builder shifts(float upBase, float upLoad, float downRatio, float sec, float dipDb) {
            shiftUpBaseRpm = upBase;
            shiftUpLoadRpm = upLoad;
            shiftDownRatio = downRatio;
            shiftSec = sec;
            shiftDipDb = dipDb;
            return this;
        }

        Builder loudness(float levelPow, float norm) {
            this.levelPow = levelPow;
            this.norm = norm;
            return this;
        }

        SoundProfile build() {
            if (orders.isEmpty() || !(maxRpm > idleRpm)) {
                throw new IllegalStateException("sound profile incomplete");
            }
            return new SoundProfile(this);
        }
    }
}
