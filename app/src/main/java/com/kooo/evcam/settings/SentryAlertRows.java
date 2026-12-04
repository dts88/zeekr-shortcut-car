/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 Fab (Fabbbrrr) - https://github.com/Fabbbrrr
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.graphics.Bitmap;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.kooo.evcam.R;
import com.kooo.evcam.alarm.AlertStore;
import com.kooo.evcam.alarm.SentryAlerts;
import com.kooo.evcam.alarm.ntfy.NtfyRequest;
import com.kooo.evcam.blackbox.BlackBox;
import com.kooo.evcam.share.QrCode;
import com.kooo.evcam.ui.CamDialogs;

final class SentryAlertRows {

    static final String CATEGORY_KEY = "cat_sentry_alerts";
    static final String MODE_KEY = "pref_sentry_alerts";
    static final String PICTURE_KEY = "pref_sentry_alerts_picture";
    static final String TOPIC_KEY = "pref_ntfy_topic";
    static final String SERVER_KEY = "pref_ntfy_server";

    private static final String OFF = "off";
    private static final int QR_SIZE_PX = 420;

    private final PreferenceFragmentCompat fragment;
    private final Runnable sync;

    SentryAlertRows(PreferenceFragmentCompat fragment, Runnable sync) {
        this.fragment = fragment;
        this.sync = sync;
    }

    void bind() {
        Context context = fragment.getContext();
        SegmentedPreference mode = fragment.findPreference(MODE_KEY);
        if (context == null || mode == null) {
            return;
        }
        mode.setOptions(new CharSequence[] {context.getString(R.string.opt_off),
                        context.getString(R.string.opt_sentry_alerts_ntfy),
                        context.getString(R.string.opt_sentry_alerts_telegram)},
                new String[] {OFF, AlertStore.SERVICE_NTFY, AlertStore.SERVICE_TELEGRAM});
        mode.setOffValue(OFF);
        mode.setUnusable(AlertStore.SERVICE_TELEGRAM);
        mode.setOnPreferenceChangeListener((preference, newValue) -> pick(String.valueOf(newValue)));

        SwitchPreferenceCompat picture = fragment.findPreference(PICTURE_KEY);
        if (picture != null) {
            picture.setPersistent(false);
            picture.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean on = Boolean.TRUE.equals(newValue);
                store(context).setPicture(on);
                BlackBox.noteImportant("设置变更: " + PICTURE_KEY + " → " + on);
                return true;
            });
        }
        click(TOPIC_KEY, this::showSubscribe);
        click(SERVER_KEY, this::editServer);
        refresh();
    }

    void refresh() {
        Context context = fragment.getContext();
        if (context == null) {
            return;
        }
        AlertStore store = store(context);
        SegmentedPreference mode = fragment.findPreference(MODE_KEY);
        if (mode != null) {
            mode.setValue(store.isOn() ? store.service() : OFF);
            mode.setNote(store.isOn() ? status(context, store) : null);
        }
        SwitchPreferenceCompat picture = fragment.findPreference(PICTURE_KEY);
        if (picture != null) {
            picture.setChecked(store.picture());
        }
        ValueActionPreference topic = fragment.findPreference(TOPIC_KEY);
        if (topic != null) {
            topic.setValue(context.getString(R.string.set_ntfy_topic_value, store.topicTail()));
        }
        ValueActionPreference server = fragment.findPreference(SERVER_KEY);
        if (server != null) {
            server.setValue(NtfyRequest.host(store.server()));
        }
    }

    void syncRows() {
        Context context = fragment.getContext();
        if (context == null) {
            return;
        }
        AlertStore store = store(context);
        boolean on = store.isOn();
        boolean ntfy = on && AlertStore.SERVICE_NTFY.equals(store.service());
        show(PICTURE_KEY, on);
        show(TOPIC_KEY, ntfy);
        show(SERVER_KEY, ntfy);
    }

    private static CharSequence status(Context context, AlertStore store) {
        long at = store.lastAt();
        if (at <= 0) {
            return null;
        }
        return store.lastOk()
                ? context.getString(R.string.set_sentry_alerts_last, SentryAlerts.moment(at))
                : context.getString(R.string.set_sentry_alerts_last_failed,
                        SentryAlerts.reason(context, store.lastKind(), store.lastCode()));
    }

    private boolean pick(String value) {
        Context context = fragment.getContext();
        if (context == null) {
            return false;
        }
        AlertStore store = store(context);
        if (OFF.equals(value)) {
            store.turnOff();
            changed(context, value);
            return true;
        }
        if (!AlertStore.SERVICE_NTFY.equals(value)) {
            return false;
        }
        if (store.ntfyAccepted()) {
            store.turnOnNtfy();
            changed(context, value);
            return true;
        }
        askRisk(context);
        return false;
    }

    private void changed(Context context, String value) {
        BlackBox.noteImportant("设置变更: " + MODE_KEY + " → " + value);
        SentryAlerts.settingsChanged(context);
        refresh();
        sync.run();
    }

    private void askRisk(Context context) {
        CamDialogs.show(new MaterialAlertDialogBuilder(context, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.dlg_sentry_alerts_risk_title)
                .setMessage(R.string.dlg_sentry_alerts_risk_body)
                .setPositiveButton(R.string.sentry_alerts_action_turn_on, (dialog, which) -> {
                    AlertStore store = store(context);
                    newTopic(context, store);
                    store.turnOnNtfy();
                    changed(context, AlertStore.SERVICE_NTFY);
                    showSubscribe();
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private static void newTopic(Context context, AlertStore store) {
        long installedAt = 0L;
        try {
            installedAt = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).firstInstallTime;
        } catch (Exception ignored) {
        }
        store.newTopic(System.currentTimeMillis(), installedAt, android.os.Build.FINGERPRINT);
        BlackBox.noteImportant("哨兵提醒：换了一个新话题（同意了风险提示）");
    }

    private void showSubscribe() {
        Context context = fragment.getContext();
        if (context == null) {
            return;
        }
        float density = context.getResources().getDisplayMetrics().density;
        int pad = Math.round(20 * density);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, Math.round(8 * density));
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        ImageView qr = new ImageView(context);
        LinearLayout.LayoutParams qrParams = new LinearLayout.LayoutParams(QR_SIZE_PX, QR_SIZE_PX);
        qrParams.gravity = Gravity.CENTER_HORIZONTAL;
        qr.setLayoutParams(qrParams);
        root.addView(qr);

        TextView failed = line(context, context.getString(R.string.sentry_alerts_qr_failed), R.dimen.text_caption, true);
        failed.setVisibility(View.GONE);
        root.addView(failed);
        root.addView(line(context, context.getString(R.string.dlg_ntfy_subscribe_steps), R.dimen.text_body, false));
        TextView tail = line(context, "", R.dimen.text_caption, true);
        root.addView(tail);

        Runnable render = () -> {
            AlertStore store = store(context);
            Bitmap code = QrCode.encode(NtfyRequest.deepLink(store.server(), store.topic(),
                    context.getString(R.string.app_name)), QR_SIZE_PX);
            qr.setImageBitmap(code);
            failed.setVisibility(code == null ? View.VISIBLE : View.GONE);
            tail.setText(context.getString(R.string.dlg_ntfy_subscribe_tail, store.topicTail()));
        };
        render.run();

        AlertDialog dialog = new MaterialAlertDialogBuilder(context, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.dlg_ntfy_subscribe_title)
                .setView(root)
                .setNeutralButton(R.string.sentry_alerts_action_rotate, null)
                .setNegativeButton(R.string.sentry_alerts_action_done, null)
                .setPositiveButton(R.string.sentry_alerts_action_test, null)
                .create();
        CamDialogs.style(dialog);
        dialog.setOnShowListener(shown -> {
            CamDialogs.paintNow(dialog);
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> confirmRotate(context, render));
            Button test = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            test.setOnClickListener(v -> sendTest(context, test));
        });
        dialog.show();
    }

    private void confirmRotate(Context context, Runnable render) {
        CamDialogs.show(new MaterialAlertDialogBuilder(context, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.dlg_ntfy_rotate_title)
                .setMessage(R.string.dlg_ntfy_rotate_body)
                .setPositiveButton(R.string.sentry_alerts_action_rotate_confirm, (dialog, which) -> {
                    newTopic(context, store(context));
                    SentryAlerts.settingsChanged(context);
                    render.run();
                    refresh();
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private static void sendTest(Context context, Button button) {
        button.setEnabled(false);
        SentryAlerts.sendTest(context, result -> {
            button.setEnabled(true);
            Toast.makeText(context, result.ok
                    ? context.getString(R.string.msg_sentry_alerts_test_sent)
                    : context.getString(R.string.msg_sentry_alerts_test_failed,
                            SentryAlerts.reason(context, result.kind, result.httpCode)),
                    Toast.LENGTH_SHORT).show();
        });
    }

    private void editServer() {
        Context context = fragment.getContext();
        if (context == null) {
            return;
        }
        float density = context.getResources().getDisplayMetrics().density;
        int pad = Math.round(24 * density);
        EditText input = CamDialogs.input(context);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setSingleLine(true);
        input.setText(NtfyRequest.server(store(context).server()));
        input.setSelection(input.getText().length());

        TextView error = CamDialogs.note(context, context.getString(R.string.msg_ntfy_server_https_only));
        error.setTextColor(ContextCompat.getColor(context, R.color.energy_text));
        error.setPadding(0, pad / 3, 0, 0);
        error.setVisibility(View.GONE);
        TextView note = CamDialogs.note(context, context.getString(R.string.set_ntfy_server_summary));
        note.setPadding(0, pad / 3, 0, 0);

        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);
        box.addView(error);
        box.addView(note);
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                error.setVisibility(View.GONE);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        AlertDialog dialog = new MaterialAlertDialogBuilder(context, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.set_ntfy_server_title)
                .setView(box)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, null)
                .create();
        CamDialogs.style(dialog);
        dialog.setOnShowListener(shown -> {
            CamDialogs.paintNow(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String typed = input.getText().toString();
                String normalized = NtfyRequest.normalizeServer(typed);
                if (normalized.isEmpty()) {
                    error.setText(NtfyRequest.wrongScheme(typed)
                            ? R.string.msg_ntfy_server_https_only : R.string.msg_ntfy_server_address_only);
                    error.setVisibility(View.VISIBLE);
                    return;
                }
                dialog.dismiss();
                if (store(context).setServer(normalized)) {
                    BlackBox.noteImportant("设置变更: " + SERVER_KEY + "（换了服务器）");
                    SentryAlerts.settingsChanged(context);
                    refresh();
                    showSubscribe();
                }
            });
        });
        dialog.show();
    }

    private static AlertStore store(Context context) {
        return AlertStore.of(context);
    }

    private void click(String key, Runnable action) {
        Preference pref = fragment.findPreference(key);
        if (pref != null) {
            pref.setOnPreferenceClickListener(preference -> {
                action.run();
                return true;
            });
        }
    }

    private void show(String key, boolean visible) {
        Preference pref = fragment.findPreference(key);
        if (pref != null && pref.isVisible() != visible) {
            pref.setVisible(visible);
        }
    }

    private static TextView line(Context context, String content, int sizeDimen, boolean secondary) {
        TextView view = new TextView(context);
        view.setText(content);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, context.getResources().getDimension(sizeDimen));
        view.setGravity(Gravity.CENTER_HORIZONTAL);
        view.setPadding(0, Math.round(10 * context.getResources().getDisplayMetrics().density), 0, 0);
        view.setTextColor(ContextCompat.getColor(context, secondary ? R.color.text_secondary : R.color.text_primary));
        return view;
    }
}
