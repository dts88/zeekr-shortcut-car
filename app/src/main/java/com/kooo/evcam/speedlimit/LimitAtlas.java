/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.speedlimit;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LimitAtlas implements Closeable {

    private static final int CACHE_TILES = 16;

    private final List<LimitPackage> packages;
    private final Map<Long, List<LimitRoad>> cache = new LinkedHashMap<Long, List<LimitRoad>>(CACHE_TILES, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, List<LimitRoad>> eldest) {
            return size() > CACHE_TILES;
        }
    };

    public LimitAtlas(List<LimitPackage> packages) {
        this.packages = new ArrayList<>(packages);
    }

    public static LimitAtlas open(List<File> files, List<String> skipped) {
        List<LimitPackage> opened = new ArrayList<>();
        for (File f : files) {
            try {
                opened.add(LimitPackage.open(f));
            } catch (IOException e) {
                if (skipped != null) {
                    skipped.add(f.getName());
                }
            }
        }
        return new LimitAtlas(opened);
    }

    public boolean isEmpty() {
        return packages.isEmpty();
    }

    public List<LimitRoad> roads(int x, int y) throws IOException {
        long key = Tiles.key(x, y);
        List<LimitRoad> cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        List<LimitRoad> roads = null;
        for (LimitPackage p : packages) {
            List<LimitRoad> part = p.tile(x, y);
            if (part == null) {
                continue;
            }
            if (roads == null) {
                roads = part;
            } else {
                List<LimitRoad> merged = new ArrayList<>(roads);
                merged.addAll(part);
                roads = merged;
            }
        }
        if (roads == null) {
            roads = Collections.emptyList();
        }
        cache.put(key, roads);
        return roads;
    }

    @Override
    public void close() {
        cache.clear();
        for (LimitPackage p : packages) {
            try {
                p.close();
            } catch (IOException ignored) {
            }
        }
        packages.clear();
    }
}
