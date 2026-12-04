/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 jlunnn - https://github.com/jlunnn
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.kooo.evcam.StorageHelper;

import org.junit.Test;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

public class FallbackVolumesTest {

    private static final File SSD = new File("/storage/1D8C-1D23");
    private static final File STICK = new File("/storage/B905-2EDD");
    private static final File SMALL = new File("/storage/AAAA-0001");
    private static final File INTERNAL = new File("/storage/emulated/0");

    private static final String SSD_PATH = "/storage/1D8C-1D23";
    private static final String STICK_PATH = "/storage/B905-2EDD";

    private static long free(File root) {
        if (root.equals(SSD)) {
            return 2L << 30;
        }
        if (root.equals(STICK)) {
            return 100L << 30;
        }
        return 8L << 30;
    }

    @Test
    public void volumeNames() {
        assertEquals("1D8C-1D23", StorageHelper.volumeOf("/storage/1D8C-1D23/DCIM/EVCam_Video"));
        assertEquals("B905-2EDD", StorageHelper.volumeOf("/storage/B905-2EDD"));
        assertEquals("emulated", StorageHelper.volumeOf("/storage/emulated/0/DCIM"));
    }

    @Test
    public void skipsDeadVolumesAndOrdersByFreeSpace() {
        List<File> out = FallbackVolumes.rank(Arrays.asList(SSD, SMALL, STICK), SSD_PATH,
                new HashSet<>(Collections.singletonList("1D8C-1D23")), FallbackVolumesTest::free, null);
        assertEquals(Arrays.asList(STICK, SMALL), out);
    }

    @Test
    public void chosenVolumeComesFirstWhenAlive() {
        List<File> out = FallbackVolumes.rank(Arrays.asList(SMALL, STICK, SSD), SSD_PATH,
                new HashSet<>(Collections.singletonList("B905-2EDD")), FallbackVolumesTest::free, null);
        assertEquals(Arrays.asList(SSD, SMALL), out);
    }

    @Test
    public void internalStorageIsLastResort() {
        List<File> out = FallbackVolumes.rank(Collections.singletonList(STICK), null,
                new HashSet<>(), FallbackVolumesTest::free, INTERNAL);
        assertEquals(Arrays.asList(STICK, INTERNAL), out);
        List<File> none = FallbackVolumes.rank(Collections.emptyList(), null,
                new HashSet<>(Collections.singletonList("emulated")), FallbackVolumesTest::free, INTERNAL);
        assertTrue(none.isEmpty());
    }

    @Test
    public void homeIsThePinnedOrLastDetectedDrive() {
        List<File> both = Arrays.asList(SSD, STICK);
        assertEquals(STICK, FallbackVolumes.home(both, STICK_PATH, null));
        assertNull(FallbackVolumes.home(Collections.singletonList(SSD), STICK_PATH, null));
        assertEquals(STICK, FallbackVolumes.home(both, null, STICK_PATH));
        assertEquals(SSD, FallbackVolumes.home(both, "", null));
        assertNull(FallbackVolumes.home(Collections.emptyList(), null, STICK_PATH));
    }
}
