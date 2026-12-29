/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.widget.ListView;

import androidx.appcompat.app.AlertDialog;

import com.kooo.evcam.R;
import com.kooo.evcam.automation.Change;
import com.kooo.evcam.automation.Setting;
import com.kooo.evcam.automation.Trigger;
import com.kooo.evcam.button.ButtonAction;
import com.kooo.evcam.screens.ShotActivity;
import com.kooo.evcam.screens.Shots;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

import java.io.File;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ParkComfortShotsTest {

    @Test
    public void byDay() {
        shoot(Shots.DAY, "day");
    }

    @Test
    public void inEnglish() {
        shoot(Shots.DAY_EN, "day-en");
    }

    private void shoot(String qualifiers, String tag) {
        RuntimeEnvironment.setQualifiers(qualifiers);
        ShotActivity activity = Robolectric.buildActivity(ShotActivity.class).setup().get();
        Shots.stillFrames(activity);

        ButtonAction[] picked = {null};
        ButtonActionPicker.show(activity, "", ButtonAction.NONE, a -> picked[0] = a);
        Shots.settle();
        AlertDialog groups = (AlertDialog) ShadowDialog.getLatestDialog();
        pick(groups, ButtonAction.Group.SCENES.ordinal() + 1);
        AlertDialog scenes = (AlertDialog) ShadowDialog.getLatestDialog();
        save(scenes, "park-comfort-" + tag + "-button-scenes");
        int at = ButtonAction.of(ButtonAction.Group.SCENES).indexOf(ButtonAction.fromKey("park_comfort"));
        pick(scenes, at);
        assertEquals("park_comfort", picked[0].key);

        Change[] chosen = {null};
        AutomationPickers.pickChange(activity, null, Trigger.gear("P"), ch -> chosen[0] = ch, null);
        Shots.settle();
        AlertDialog then = (AlertDialog) ShadowDialog.getLatestDialog();
        pick(then, AutomationPickers.ChangeGroup.SCENES.ordinal());
        AlertDialog sceneChanges = (AlertDialog) ShadowDialog.getLatestDialog();
        assertEquals(4, sceneChanges.getListView().getCount());
        save(sceneChanges, "park-comfort-" + tag + "-then-scenes");
        pick(sceneChanges, 2);
        assertEquals(Change.of(Setting.PARK_COMFORT, "on").value, chosen[0].value);
        assertEquals(Setting.PARK_COMFORT, chosen[0].setting);
        assertEquals(activity.getString(R.string.auto_change, activity.getString(R.string.auto_setting_park_comfort),
                activity.getString(R.string.auto_value_on)), AutomationTexts.change(activity, chosen[0]));
    }

    private static void pick(AlertDialog dialog, int position) {
        ListView list = dialog.getListView();
        list.performItemClick(list.getChildAt(position), position, list.getItemIdAtPosition(position));
        Shots.settle();
    }

    private static void save(AlertDialog dialog, String name) {
        File file = Shots.save(dialog, name);
        assertTrue(file + " 是空的", file.length() > 5_000);
    }
}
