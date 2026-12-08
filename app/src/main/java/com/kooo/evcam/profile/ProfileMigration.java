/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.profile;

public final class ProfileMigration {

    public static final class Snapshot {
        public String carModel = "zeekr_7x";
    }

    private ProfileMigration() {
    }

    public static String presetIdFor(String carModel) {
        if ("zeekr_7x_multi".equals(carModel)) {
            return Profile.PRESET_COMPOSITE_MULTI;
        }
        return Profile.PRESET_COMPOSITE;
    }

    public static String carModelFor(String profileId) {
        if (Profile.PRESET_COMPOSITE_MULTI.equals(profileId)) {
            return "zeekr_7x_multi";
        }
        return "zeekr_7x";
    }

    static void addCompositeGrid(CameraProfile camera) {
        for (int lane = 0; lane < 4; lane++) {
            camera.lanes.add(LaneLayout.cell(lane,
                    (lane % 2) * 0.5f, (lane / 2) * 0.5f, 0.5f, 0.5f));
        }
    }

    static void addFullFrame(CameraProfile camera) {
        camera.lanes.add(LaneLayout.cell(-1, 0f, 0f, 1f, 1f));
    }

    public static Profile migrate(Snapshot snapshot) {
        boolean multi = "zeekr_7x_multi".equals(snapshot.carModel);

        Profile profile = new Profile();
        profile.id = multi ? Profile.PRESET_COMPOSITE_MULTI : Profile.PRESET_COMPOSITE;
        profile.name = multi ? "环视 + 后座舱" : "极氪7X（环视合成流）";

        CameraProfile composite = new CameraProfile(CameraProfile.ROLE_COMPOSITE);
        composite.enabled = true;
        String compositeSize = StreamSpec.RESOLUTION_AUTO;
        composite.preview = StreamSpec.preview(compositeSize);
        composite.record = defaultRecord(compositeSize);
        composite.photo = StreamSpec.photo(StreamSpec.RESOLUTION_MAX, 95);
        addCompositeGrid(composite);
        profile.cameras.add(composite);

        String cabinSize = StreamSpec.RESOLUTION_AUTO;
        String rear = ProfileSizes.roleForCameraKey(com.kooo.evcam.camera.CameraSlots.KEY_CABIN_REAR);
        String[] roles = {CameraProfile.ROLE_CABIN_1, CameraProfile.ROLE_CABIN_2};
        for (int i = 0; i < roles.length; i++) {
            CameraProfile cabin = new CameraProfile(roles[i]);
            cabin.enabled = multi && roles[i].equals(rear);
            cabin.preview = StreamSpec.preview(cabinSize);
            cabin.record = defaultRecord(cabinSize);
            cabin.photo = StreamSpec.photo(StreamSpec.RESOLUTION_MAX, 95);
            addFullFrame(cabin);
            cabin.lanes.get(0).mirrored = CameraProfile.CABIN_MIRRORED_BY_DEFAULT;
            profile.cameras.add(cabin);
        }
        return profile;
    }

    private static StreamSpec defaultRecord(String resolution) {
        StreamSpec spec = StreamSpec.record(resolution, QualityPreset.BALANCED.fps,
                QualityPreset.BALANCED.bitrate, "auto", RecordSpecs.DEFAULT_SEGMENT_MINUTES);
        spec.grid = true;
        return spec;
    }
}
