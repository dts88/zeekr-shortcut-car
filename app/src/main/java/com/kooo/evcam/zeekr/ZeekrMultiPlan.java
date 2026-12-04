/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class ZeekrMultiPlan {

    public final String compositeId;
    public final String cabin1Id;
    public final String cabin2Id;
    public final boolean compositeIsReal;
    public final String explanation;
    public final boolean fromStored;
    public final List<String> missing;

    private ZeekrMultiPlan(String compositeId, String cabin1Id, String cabin2Id,
                           boolean compositeIsReal, String explanation) {
        this(compositeId, cabin1Id, cabin2Id, compositeIsReal, explanation, false, new ArrayList<>());
    }

    private ZeekrMultiPlan(String compositeId, String cabin1Id, String cabin2Id, boolean compositeIsReal,
                           String explanation, boolean fromStored, List<String> missing) {
        this.compositeId = compositeId;
        this.cabin1Id = cabin1Id;
        this.cabin2Id = cabin2Id;
        this.compositeIsReal = compositeIsReal;
        this.explanation = explanation;
        this.fromStored = fromStored;
        this.missing = Collections.unmodifiableList(new ArrayList<>(missing));
    }

    public boolean complete() {
        return !fromStored && compositeId != null && cabin1Id != null && cabin2Id != null;
    }

    public boolean worthStoring(Stored stored, String overrides) {
        if (!complete()) {
            return false;
        }
        if (compositeIsReal) {
            return true;
        }
        return stored == null || !stored.complete() || !stored.overrides.equals(overrides);
    }

    public int assignedCount() {
        int n = 0;
        if (compositeId != null) {
            n++;
        }
        if (cabin1Id != null) {
            n++;
        }
        if (cabin2Id != null) {
            n++;
        }
        return n;
    }

    @Override
    public String toString() {
        return String.format(Locale.US, "环视=%s%s, 座舱1=%s, 座舱2=%s",
                compositeId, compositeIsReal ? "(合成流)" : "(普通相机顶替)",
                cabin1Id, cabin2Id);
    }

    public static ZeekrMultiPlan build(String[] cameraIds, String detectedCompositeId,
                                       String overrideComposite, String overrideCabin1,
                                       String overrideCabin2) {
        StringBuilder why = new StringBuilder();
        List<String> available = new ArrayList<>();
        if (cameraIds != null) {
            for (String id : cameraIds) {
                if (id != null && !available.contains(id)) {
                    available.add(id);
                }
            }
        }
        why.append("可用相机: ").append(available).append('\n');

        String composite = detectedCompositeId;
        boolean compositeIsReal = composite != null && available.contains(composite);
        if (composite != null && !compositeIsReal) {
            why.append("探测到的合成流 ").append(composite)
                    .append(" 不在可用列表里，忽略\n");
            composite = null;
        }
        why.append(compositeIsReal
                ? "合成流: " + composite + "\n"
                : "未探测到合成流\n");

        List<String> others = new ArrayList<>();
        for (String id : available) {
            if (!id.equals(composite)) {
                others.add(id);
            }
        }
        if (composite == null && !others.isEmpty()) {
            composite = others.remove(0);
            why.append("用 ").append(composite).append(" 顶替环视槽位，避免主画面全黑\n");
        }

        String cabin1 = others.size() > 0 ? others.get(0) : null;
        String cabin2 = others.size() > 1 ? others.get(1) : null;

        boolean manual = false;
        if (isUsable(overrideComposite, available)) {
            composite = overrideComposite;
            compositeIsReal = composite.equals(detectedCompositeId);
            manual = true;
        }
        if (isUsable(overrideCabin1, available)) {
            cabin1 = overrideCabin1;
            manual = true;
        }
        if (isUsable(overrideCabin2, available)) {
            cabin2 = overrideCabin2;
            manual = true;
        }
        if (manual) {
            why.append("应用了手动指定的相机映射\n");
        }
        if (cabin1 != null && cabin1.equals(composite)) {
            why.append("座舱 1 指定的 ").append(cabin1).append(" 已经是环视，忽略\n");
            cabin1 = null;
        }
        if (cabin2 != null && (cabin2.equals(composite) || cabin2.equals(cabin1))) {
            why.append("座舱 2 指定的 ").append(cabin2).append(" 已经用在别的槽位，忽略\n");
            cabin2 = null;
        }

        ZeekrMultiPlan plan = new ZeekrMultiPlan(composite, cabin1, cabin2,
                compositeIsReal, why.toString());
        return plan;
    }

    private static boolean isUsable(String override, List<String> available) {
        return override != null && available.contains(override);
    }

    public static ZeekrMultiPlan choose(String[] cameraIds, String detectedCompositeId,
                                        String overrideComposite, String overrideCabin1, String overrideCabin2,
                                        Stored stored) {
        ZeekrMultiPlan listed = build(cameraIds, detectedCompositeId, overrideComposite, overrideCabin1, overrideCabin2);
        if (listed.complete() || stored == null || !stored.complete()
                || !stored.overrides.equals(Stored.overridesKey(overrideComposite, overrideCabin1, overrideCabin2))) {
            return listed;
        }
        List<String> available = new ArrayList<>();
        if (cameraIds != null) {
            for (String id : cameraIds) {
                if (id != null) {
                    available.add(id);
                }
            }
        }
        List<String> missing = new ArrayList<>();
        for (String id : new String[]{stored.compositeId, stored.cabin1Id, stored.cabin2Id}) {
            if (!available.contains(id)) {
                missing.add(id);
            }
        }
        String why = listed.explanation + "相机列表分不齐三个槽位，照存下的映射建: " + stored
                + (missing.isEmpty() ? "" : "；列表里现在没有 " + missing + "，照样建出来，交给通道调度判「不在」") + '\n';
        return new ZeekrMultiPlan(stored.compositeId, stored.cabin1Id, stored.cabin2Id, stored.compositeIsReal,
                why, true, missing);
    }

    public static final class Stored {
        private static final String VERSION = "v1";

        public final String compositeId;
        public final String cabin1Id;
        public final String cabin2Id;
        public final boolean compositeIsReal;
        public final int compositeWidth;
        public final int compositeHeight;
        public final String overrides;

        public Stored(String compositeId, String cabin1Id, String cabin2Id, boolean compositeIsReal,
                      int compositeWidth, int compositeHeight, String overrides) {
            this.compositeId = compositeId;
            this.cabin1Id = cabin1Id;
            this.cabin2Id = cabin2Id;
            this.compositeIsReal = compositeIsReal;
            this.compositeWidth = Math.max(0, compositeWidth);
            this.compositeHeight = Math.max(0, compositeHeight);
            this.overrides = overrides == null ? overridesKey(null, null, null) : overrides;
        }

        public static Stored of(ZeekrMultiPlan plan, int compositeWidth, int compositeHeight, String overrides) {
            return new Stored(plan.compositeId, plan.cabin1Id, plan.cabin2Id, plan.compositeIsReal,
                    compositeWidth, compositeHeight, overrides);
        }

        public boolean complete() {
            return compositeId != null && cabin1Id != null && cabin2Id != null
                    && !compositeId.equals(cabin1Id) && !compositeId.equals(cabin2Id) && !cabin1Id.equals(cabin2Id);
        }

        public static String overridesKey(String overrideComposite, String overrideCabin1, String overrideCabin2) {
            return orEmpty(overrideComposite) + "|" + orEmpty(overrideCabin1) + "|" + orEmpty(overrideCabin2);
        }

        public String encode() {
            return VERSION + ";" + orEmpty(compositeId) + ";" + orEmpty(cabin1Id) + ";" + orEmpty(cabin2Id) + ";"
                    + (compositeIsReal ? "1" : "0") + ";" + compositeWidth + "x" + compositeHeight + ";" + overrides;
        }

        public static Stored decode(String text) {
            if (text == null) {
                return null;
            }
            String[] parts = text.split(";", -1);
            if (parts.length != 7 || !VERSION.equals(parts[0])) {
                return null;
            }
            String[] size = parts[5].split("x", -1);
            if (size.length != 2) {
                return null;
            }
            try {
                return new Stored(orNull(parts[1]), orNull(parts[2]), orNull(parts[3]), "1".equals(parts[4]),
                        Integer.parseInt(size[0]), Integer.parseInt(size[1]), parts[6]);
            } catch (NumberFormatException e) {
                return null;
            }
        }

        @Override
        public String toString() {
            return String.format(Locale.US, "环视=%s%s, 座舱1=%s, 座舱2=%s", compositeId,
                    compositeIsReal ? "(合成流 " + compositeWidth + "x" + compositeHeight + ")" : "(普通相机顶替)",
                    cabin1Id, cabin2Id);
        }

        private static String orEmpty(String value) {
            return value == null ? "" : value;
        }

        private static String orNull(String value) {
            return value.isEmpty() ? null : value;
        }
    }
}
