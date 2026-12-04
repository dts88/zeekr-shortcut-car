/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.profile;

import java.util.ArrayList;
import java.util.List;

public final class ProfileValidation {

    public static final class Issue {
        public enum Kind { NONE_ENABLED, UNDECLARED_SIZE }

        public enum Stream { PREVIEW, RECORD }

        public final Kind kind;
        public final String role;
        public final Stream stream;
        public final int width;
        public final int height;

        Issue(Kind kind, String role, Stream stream, int width, int height) {
            this.kind = kind;
            this.role = role;
            this.stream = stream;
            this.width = width;
            this.height = height;
        }

        @Override
        public String toString() {
            return kind
                    + (role == null ? "" : " " + role)
                    + (stream == null ? "" : " " + stream + " " + width + "x" + height);
        }
    }

    public interface Capabilities {
        int[][] declaredSizes(String role);
    }

    private ProfileValidation() {
    }

    public static List<Issue> check(Profile profile, Capabilities capabilities) {
        List<Issue> issues = new ArrayList<>();
        int enabled = 0;
        for (CameraProfile camera : profile.cameras) {
            if (camera.enabled) {
                enabled++;
            }
        }
        if (enabled == 0) {
            issues.add(new Issue(Issue.Kind.NONE_ENABLED, null, null, 0, 0));
        }

        for (CameraProfile camera : profile.cameras) {
            if (!camera.enabled) {
                continue;
            }
            checkStream(issues, capabilities, camera.role, Issue.Stream.PREVIEW, camera.preview);
            checkStream(issues, capabilities, camera.role, Issue.Stream.RECORD, camera.record);
        }
        return issues;
    }

    private static void checkStream(List<Issue> issues, Capabilities capabilities,
                                    String role, Issue.Stream stream, StreamSpec spec) {
        int[] size = ProfileResolution.parse(spec.resolution);
        if (size == null) {
            return;
        }
        int[][] declared = capabilities.declaredSizes(role);
        if (declared == null) {
            return;
        }
        for (int[] candidate : declared) {
            if (candidate[0] == size[0] && candidate[1] == size[1]) {
                return;
            }
        }
        issues.add(new Issue(Issue.Kind.UNDECLARED_SIZE, role, stream, size[0], size[1]));
    }
}
