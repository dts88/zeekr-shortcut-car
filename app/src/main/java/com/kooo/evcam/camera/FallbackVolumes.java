/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 jlunnn - https://github.com/jlunnn
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import com.kooo.evcam.StorageHelper;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class FallbackVolumes {

    interface FreeBytes {
        long of(File root);
    }

    private FallbackVolumes() {
    }

    static String path(File f) {
        return f.getPath().replace('\\', '/');
    }

    static List<File> rank(List<File> mounted, String chosen, Set<String> dead, FreeBytes free, File internal) {
        List<File> out = new ArrayList<>();
        for (File root : mounted) {
            if (!dead.contains(StorageHelper.volumeOf(path(root)))) {
                out.add(root);
            }
        }
        out.sort((a, b) -> Long.compare(free.of(b), free.of(a)));
        if (chosen != null) {
            for (int i = 0; i < out.size(); i++) {
                if (path(out.get(i)).equals(chosen)) {
                    out.add(0, out.remove(i));
                    break;
                }
            }
        }
        if (internal != null && !dead.contains(StorageHelper.volumeOf(path(internal)))) {
            out.add(internal);
        }
        return out;
    }

    static File home(List<File> mounted, String pinned, String lastDetected) {
        if (pinned != null && !pinned.isEmpty()) {
            for (File root : mounted) {
                if (path(root).equals(pinned)) {
                    return root;
                }
            }
            return null;
        }
        for (File root : mounted) {
            if (path(root).equals(lastDetected)) {
                return root;
            }
        }
        return mounted.isEmpty() ? null : mounted.get(0);
    }
}
