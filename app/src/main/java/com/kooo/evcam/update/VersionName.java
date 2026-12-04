/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.update;

public final class VersionName {

    private VersionName() {
    }

    public static int compare(String a, String b) {
        String[] coreA = splitCore(a);
        String[] coreB = splitCore(b);

        int[] numsA = numbers(coreA[0]);
        int[] numsB = numbers(coreB[0]);
        int len = Math.max(numsA.length, numsB.length);
        for (int i = 0; i < len; i++) {
            int x = i < numsA.length ? numsA[i] : 0;
            int y = i < numsB.length ? numsB[i] : 0;
            if (x != y) {
                return x < y ? -1 : 1;
            }
        }

        boolean preA = !coreA[1].isEmpty();
        boolean preB = !coreB[1].isEmpty();
        if (preA != preB) {
            return preA ? -1 : 1;
        }
        return coreA[1].compareTo(coreB[1]);
    }

    public static boolean isNewer(String remote, String local) {
        if (remote == null || local == null) {
            return false;
        }
        if (numbers(splitCore(remote)[0]).length == 0
                || numbers(splitCore(local)[0]).length == 0) {
            return false;
        }
        return compare(remote, local) > 0;
    }

    public static boolean isBetaOrRelease(String version) {
        String[] parts = splitCore(version);
        if (numbers(parts[0]).length == 0) {
            return false;
        }
        if (parts[1].isEmpty()) {
            return true;
        }
        return parts[1].toLowerCase(java.util.Locale.US).startsWith("beta");
    }

    public static boolean isAlphaBetaOrRelease(String version) {
        if (isBetaOrRelease(version)) {
            return true;
        }
        String[] parts = splitCore(version);
        return numbers(parts[0]).length > 0
                && parts[1].toLowerCase(java.util.Locale.US).startsWith("alpha");
    }

    public static boolean isRelease(String version) {
        String[] parts = splitCore(version);
        return numbers(parts[0]).length > 0 && parts[1].isEmpty();
    }

    public static int major(String version) {
        int[] nums = numbers(splitCore(version)[0]);
        return nums.length == 0 ? -1 : nums[0];
    }

    private static String[] splitCore(String version) {
        String s = version == null ? "" : version.trim();
        if (s.startsWith("v") || s.startsWith("V")) {
            s = s.substring(1);
        }
        int plus = s.indexOf('+');
        if (plus >= 0) {
            s = s.substring(0, plus);
        }
        int dash = s.indexOf('-');
        if (dash < 0) {
            return new String[]{s, ""};
        }
        return new String[]{s.substring(0, dash), s.substring(dash + 1)};
    }

    private static int[] numbers(String core) {
        if (core.isEmpty()) {
            return new int[0];
        }
        String[] parts = core.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                out[i] = Integer.parseInt(parts[i].trim());
            } catch (NumberFormatException e) {
                return new int[0];
            }
        }
        return out;
    }
}
