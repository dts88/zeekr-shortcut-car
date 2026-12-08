/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.sound;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ExteriorMixTest {

    private static final int RATE = 48_000;

    private static float[] sine(double hz, float left, float right, int frames) {
        float[] x = new float[2 * frames];
        for (int i = 0; i < frames; i++) {
            float s = (float) Math.sin(2.0 * Math.PI * hz * i / RATE);
            x[2 * i] = left * s;
            x[2 * i + 1] = right * s;
        }
        return x;
    }

    private static double rmsAfter(float[] in) {
        return rmsAfter(in, 1f);
    }

    private static double rmsAfter(float[] in, float gain) {
        int frames = in.length / 2;
        float[] out = new float[in.length];
        new ExteriorMix(RATE).process(in, out, frames, gain);
        double e = 0;
        for (int i = frames / 2; i < frames; i++) {
            assertEquals("左右一样（一个单声道的喇叭）", out[2 * i], out[2 * i + 1], 0f);
            e += (double) out[2 * i] * out[2 * i];
        }
        return Math.sqrt(e / (frames - frames / 2));
    }

    @Test
    public void bothSidesGoToTheOneSpeaker() {
        double left = rmsAfter(sine(1000, 0.3f, 0f, RATE));
        double right = rmsAfter(sine(1000, 0f, 0.3f, RATE));
        assertEquals(left, right, left * 1e-3);
        double both = rmsAfter(sine(1000, 0.3f, 0.3f, RATE));
        assertEquals("一半", 0.5, left / both, 0.01);
    }

    @Test
    public void theExteriorVolumeIsASoftwareGainCappedByTheLimiter() {
        double base = rmsAfter(sine(1000, 0.05f, 0.05f, RATE));
        double plus12 = rmsAfter(sine(1000, 0.05f, 0.05f, RATE), EngineVoice.dbToLin(12f));
        assertEquals("小声时加 12 dB", 12.0, 20 * Math.log10(plus12 / base), 0.3);
        int frames = RATE;
        float[] loud = sine(1000, 0.9f, 0.9f, frames);
        float[] out = new float[loud.length];
        new ExteriorMix(RATE).process(loud, out, frames, EngineVoice.dbToLin(18f));
        float peak = 0f;
        for (float v : out) {
            peak = Math.max(peak, Math.abs(v));
        }
        assertTrue("峰值 " + peak, peak <= EngineVoice.CEILING + 1e-4f);
    }

    @Test
    public void theBassStaysOutOfTheSmallSpeaker() {
        double mid = rmsAfter(sine(1000, 0.3f, 0.3f, RATE));
        double bass = rmsAfter(sine(40, 0.3f, 0.3f, RATE));
        double db = 20 * Math.log10(bass / mid);
        assertTrue("40 Hz 比 1 kHz 低 " + db + " dB", db < -18);
    }
}
