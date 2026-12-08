/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;


import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;

public final class SettingsDialogs {

    private SettingsDialogs() {
    }

    private static String[] listCameraIds(Context context) {
        try {
            android.hardware.camera2.CameraManager manager =
                    (android.hardware.camera2.CameraManager)
                            context.getSystemService(Context.CAMERA_SERVICE);
            if (manager != null) {
                return manager.getCameraIdList();
            }
        } catch (Exception e) {
            AppLog.w("SettingsDialogs", "读取相机列表失败: " + e.getMessage());
        }
        return new String[0];
    }

    
    static void showCameraMappingDialog(Context context, AppConfig config,
                                       Runnable onChanged) {
        if (context == null) {
            return;
        }
        final String[] cameraIds = listCameraIds(context);
        if (cameraIds.length == 0) {
            Toast.makeText(context, R.string.msg_camera_list_failed,
                    Toast.LENGTH_SHORT).show();
            return;
        }

        final String[] options = new String[cameraIds.length + 1];
        options[0] = context.getString(R.string.opt_camera_auto);
        for (int i = 0; i < cameraIds.length; i++) {
            options[i + 1] = context.getString(R.string.opt_camera_id, cameraIds[i]);
        }

        final String[] slots = {"front", "back", "left"};
        final String[] slotLabels = {
                context.getString(R.string.slot_surround),
                context.getString(R.string.slot_cabin_front),
                context.getString(R.string.slot_cabin_rear)};
        final Spinner[] spinners = new Spinner[slots.length];

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * context.getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        for (int i = 0; i < slots.length; i++) {
            TextView label = new TextView(context);
            label.setText(slotLabels[i]);
            label.setTextSize(16f);
            root.addView(label);

            Spinner spinner = new Spinner(context);
            ArrayAdapter<String> adapter = new ArrayAdapter<>(
                    context, android.R.layout.simple_spinner_item, options);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spinner.setAdapter(adapter);

            String current = config.getCameraOverride(slots[i]);
            int selected = 0;
            if (current != null) {
                for (int k = 0; k < cameraIds.length; k++) {
                    if (cameraIds[k].equals(current)) {
                        selected = k + 1;
                        break;
                    }
                }
            }
            spinner.setSelection(selected);
            root.addView(spinner);
            spinners[i] = spinner;
        }

        com.kooo.evcam.ui.CamDialogs.show(new com.google.android.material.dialog.MaterialAlertDialogBuilder(
                context, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.set_camera_mapping_title)
                .setView(root)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    for (int i = 0; i < slots.length; i++) {
                        int pos = spinners[i].getSelectedItemPosition();
                        config.setCameraOverride(slots[i],
                                pos <= 0 ? null : cameraIds[pos - 1]);
                    }
                    if (onChanged != null) {
                        onChanged.run();
                    }
                    Toast.makeText(context, R.string.msg_mapping_saved,
                            Toast.LENGTH_LONG).show();
                })
                .setNeutralButton(R.string.action_all_auto, (d, w) -> {
                    config.clearCameraOverrides();
                    if (onChanged != null) {
                        onChanged.run();
                    }
                    Toast.makeText(context, R.string.msg_mapping_cleared,
                            Toast.LENGTH_LONG).show();
                })
                .setNegativeButton(R.string.action_cancel, null));
    }
}
