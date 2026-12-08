/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.capture;

import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.kooo.evcam.blackbox.BlackBox;

public class ScreenCaptureConsentActivity extends ComponentActivity {

    private final ActivityResultLauncher<Intent> consent = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    ScreenCaptureService.start(this, result.getResultCode(), result.getData());
                } else {
                    BlackBox.note("截屏：没有同意，不截");
                }
                finish();
                overridePendingTransition(0, 0);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            return;
        }
        MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
        try {
            consent.launch(manager.createScreenCaptureIntent());
        } catch (RuntimeException e) {
            BlackBox.note("截屏：系统的同意框打不开（" + e + "）");
            ScreenCapture.failed(getApplicationContext());
            finish();
        }
    }
}
