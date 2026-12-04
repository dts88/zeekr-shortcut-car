/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.sound;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.kooo.evcam.AppConfig;

import org.junit.Test;

public class SoundStyleTest {

    @Test
    public void storedKeysMapBackAndUnknownOnesFallBackToTheDefault() {
        for (SoundStyle s : SoundStyle.values()) {
            assertEquals(s, SoundStyle.of(s.key));
        }
        assertEquals(SoundStyle.AMERICAN, SoundStyle.of(AppConfig.DRIVE_SOUND_STYLE_AMERICAN));
        assertEquals(SoundStyle.PROTOTYPE, SoundStyle.of(AppConfig.DRIVE_SOUND_STYLE_PROTOTYPE));
        assertEquals(SoundStyle.JET, SoundStyle.of(AppConfig.DRIVE_SOUND_STYLE_JET));
        assertEquals(SoundStyle.JET_OLD, SoundStyle.of(AppConfig.DRIVE_SOUND_STYLE_JET_OLD));
        assertEquals(SoundStyle.TURBO4, SoundStyle.of(AppConfig.DRIVE_SOUND_STYLE_TURBO4));
        assertEquals(SoundStyle.ELECTRIC, SoundStyle.of(AppConfig.DRIVE_SOUND_STYLE_ELECTRIC));
        assertEquals(SoundStyle.AMERICAN, SoundStyle.of(null));
        assertEquals(SoundStyle.AMERICAN, SoundStyle.of("v12"));
    }

    @Test
    public void onlyThePrototypeCranks() {
        assertTrue(SoundStyle.PROTOTYPE.cranks());
        assertFalse(SoundStyle.AMERICAN.cranks());
        assertFalse(SoundStyle.JET.cranks());
        assertFalse(SoundStyle.JET_OLD.cranks());
        assertFalse(SoundStyle.TURBO4.cranks());
        assertFalse(SoundStyle.ELECTRIC.cranks());
    }

    @Test
    public void eachStyleOnlyUsesTheSettingsThatFitIt() {
        for (SoundStyle s : SoundStyle.values()) {
            assertEquals(s.toString(), s == SoundStyle.AMERICAN, s.hasViews());
        }
        for (SoundStyle s : new SoundStyle[] {SoundStyle.AMERICAN, SoundStyle.PROTOTYPE}) {
            assertTrue(s.choosesGearbox());
            assertEquals(Gearbox.MANUAL6, s.gearbox(Gearbox.MANUAL6));
            assertEquals(Gearbox.AUTO8, s.gearbox(Gearbox.AUTO8));
            assertTrue(s.pseudoGears());
        }
        for (SoundStyle s : new SoundStyle[] {SoundStyle.JET, SoundStyle.JET_OLD, SoundStyle.TURBO4, SoundStyle.ELECTRIC}) {
            assertFalse(s.choosesGearbox());
            assertEquals(Gearbox.AUTO8, s.gearbox(Gearbox.MANUAL6));
            assertFalse(s.pseudoGears());
        }
    }

    @Test
    public void everyStyleSoundsInStereo() {
        for (SoundStyle s : SoundStyle.values()) {
            for (boolean cabin : new boolean[] {false, true}) {
                Voice voice = s.voice(48_000f, cabin);
                VoiceParams p = new VoiceParams();
                p.rpm = 2000f;
                p.load = 0.5f;
                p.level = 1f;
                p.gain = 1f;
                float[] lr = new float[512];
                double left = 0;
                double right = 0;
                for (int b = 0; b < 40; b++) {
                    voice.renderStereo(lr, 256, p);
                    for (int i = 0; i < 256; i++) {
                        assertTrue(Math.abs(lr[2 * i]) <= EngineVoice.CEILING + 1e-6f);
                        assertTrue(Math.abs(lr[2 * i + 1]) <= EngineVoice.CEILING + 1e-6f);
                        left += lr[2 * i] * lr[2 * i];
                        right += lr[2 * i + 1] * lr[2 * i + 1];
                    }
                }
                assertTrue(s + " 左 " + cabin, left > 1e-3);
                assertTrue(s + " 右 " + cabin, right > 1e-3);
            }
        }
    }
}
