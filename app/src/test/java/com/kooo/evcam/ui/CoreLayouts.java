/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class CoreLayouts {

    private static final Set<String> TROUBLESHOOTING = new HashSet<>();

    private CoreLayouts() {
    }

    static File resRoot() {
        for (String candidate : new String[]{".", "app"}) {
            File res = new File(candidate, "src/main/res");
            if (new File(res, "values/type.xml").isFile()) {
                return res;
            }
        }
        return null;
    }

    static List<Path> all(File res) throws IOException {
        try (Stream<Path> stream = Files.walk(res.toPath())) {
            return stream.filter(p -> p.toString().endsWith(".xml"))
                    .filter(p -> p.getParent().getFileName().toString().startsWith("layout"))
                    .collect(Collectors.toList());
        }
    }

    static boolean isCore(Path path) {
        return !TROUBLESHOOTING.contains(path.getFileName().toString());
    }

    static String name(File res, Path path) {
        return res.toPath().relativize(path).toString().replace(File.separatorChar, '/');
    }

    static String read(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }
}
