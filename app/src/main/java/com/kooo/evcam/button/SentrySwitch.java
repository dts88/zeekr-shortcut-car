/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.button;

import android.content.Context;
import android.widget.Toast;

import com.kooo.evcam.R;
import com.kooo.evcam.blackbox.BlackBox;

public final class SentrySwitch {

    public interface Done {
        void onResult(boolean done);
    }

    private SentrySwitch() {
    }

    public static void turn(Context context, boolean on, Done done) {
        Context app = context.getApplicationContext();
        BlackBox.noteImportant(on ? "主界面：点了「开启哨兵模式」" : "主界面：哨兵模式那个键收起之前又点了一下，关掉");
        CarMoves.run(app, on ? "sentry_on" : "sentry_off", on ? CarMoves.sentryOn() : CarMoves.sentryOff(), result -> {
            String text = CarMoves.failureText(app, app.getString(R.string.smart_button_action_sentry), result);
            if (text != null) {
                Toast.makeText(app, text, Toast.LENGTH_SHORT).show();
            }
            done.onResult(result == CarMoves.Result.DONE);
        });
    }
}
