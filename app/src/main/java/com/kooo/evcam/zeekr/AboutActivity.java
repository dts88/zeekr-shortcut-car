/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.method.LinkMovementMethod;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;


import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;

import androidx.appcompat.app.AppCompatActivity;

public class AboutActivity extends AppCompatActivity {

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        com.kooo.evcam.screen.ScreenState.touched(event, "ui");
        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        com.kooo.evcam.screen.ScreenState.keyed(event, "ui");
        return super.dispatchKeyEvent(event);
    }

    private static final String TAG = "AboutActivity";

    public static final String EVCAM_URL = "https://github.com/suyunkai/EVCam";
    public static final String GPL_URL = "https://www.gnu.org/licenses/gpl-3.0.html";
    public static final String PROJECT_URL = "https://github.com/dts88/zeekr-shortcut-car";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);

        TextView version = findViewById(R.id.about_version);
        if (version != null) {
            version.setText(buildVersionLine());
        }

        TextView body = findViewById(R.id.about_body);
        if (body != null) {
            body.setMovementMethod(LinkMovementMethod.getInstance());
        }

        bindLink(R.id.about_link_project, PROJECT_URL);
        bindLink(R.id.about_link_evcam, EVCAM_URL);
        bindLink(R.id.about_link_gpl, GPL_URL);

        setUpDeveloperUnlock();

        View close = findViewById(R.id.about_close);
        if (close != null) {
            close.setOnClickListener(v -> finish());
        }
    }

    private String buildVersionLine() {
        try {
            String name = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return getString(R.string.app_name_full) + "  v" + name;
        } catch (Exception e) {
            return getString(R.string.app_name_full);
        }
    }

    private void bindLink(int viewId, final String url) {
        View view = findViewById(viewId);
        if (view == null) {
            return;
        }
        view.setOnClickListener(v -> openUrl(url));
    }

    private void openUrl(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            AppLog.w(TAG, "无法打开链接: " + url, e);
            Toast.makeText(this, url, Toast.LENGTH_LONG).show();
        }
    }


    private void setUpDeveloperUnlock() {
        View heading = findViewById(R.id.about_safety_heading);
        if (heading == null) {
            return;
        }
        heading.setOnClickListener(v -> {
            if (com.kooo.evcam.settings.DeveloperMode.isUnlocked()) {
                promptToLockDeveloperMode();
            } else {
                promptForDeveloperPassword();
            }
        });
    }

    private void promptForDeveloperPassword() {
        final EditText input = com.kooo.evcam.ui.CamDialogs.input(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint(R.string.dev_unlock_hint);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);
        android.widget.TextView note = com.kooo.evcam.ui.CamDialogs.note(this, getString(R.string.dev_unlock_msg));
        note.setPadding(0, pad / 2, 0, 0);
        box.addView(note);

        com.kooo.evcam.ui.CamDialogs.show(new MaterialAlertDialogBuilder(this, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.dev_unlock_title)
                .setView(box)
                .setPositiveButton(R.string.action_ok, (dialog, which) -> {
                    if (com.kooo.evcam.settings.DeveloperMode.unlock(this, input.getText().toString())) {
                        Toast.makeText(this, R.string.dev_unlocked,
                                Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, R.string.dev_wrong_password, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void promptToLockDeveloperMode() {
        com.kooo.evcam.ui.CamDialogs.show(new MaterialAlertDialogBuilder(this, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.dev_lock_title)
                .setMessage(R.string.dev_lock_msg)
                .setPositiveButton(R.string.dev_lock_confirm, (dialog, which) -> {
                    com.kooo.evcam.settings.DeveloperMode.lock(this);
                    Toast.makeText(this, R.string.dev_locked, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.action_cancel, null));
    }
}
