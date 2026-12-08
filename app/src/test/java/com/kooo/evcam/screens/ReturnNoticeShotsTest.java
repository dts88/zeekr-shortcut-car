/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screens;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.kooo.evcam.R;
import com.kooo.evcam.ui.RecordButtonUi;
import com.kooo.evcam.ui.ReturnNotice;
import com.kooo.evcam.ui.StatusLine;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ReturnNoticeShotsTest {

    @Test
    public void onThePictureInChinese() {
        View banner = onThePicture(Shots.DAY, "day", R.layout.activity_main_zeekr_7x);
        TextView sentence = banner.findViewById(R.id.return_notice_text);
        assertEquals("中文一行写完", 1, sentence.getLineCount());
        onThePicture(Shots.NIGHT, "night", R.layout.activity_main_zeekr_7x);
    }

    @Test
    public void onThePictureWithCabinLanes() {
        onThePicture(Shots.DAY, "multi-day", R.layout.activity_main_zeekr_7x_multi);
    }

    @Test
    public void onThePictureInEnglishAndMalay() {
        onThePicture(Shots.DAY_EN, "day-en", R.layout.activity_main_zeekr_7x);
        onThePicture(Shots.DAY.replace("zh-rCN", "ms"), "day-ms", R.layout.activity_main_zeekr_7x);
    }

    @Test
    public void onThePictureInArabic() {
        View banner = onThePicture(Shots.DAY_AR, "day-ar", R.layout.activity_main_zeekr_7x);
        assertEquals("里面跟着语言的方向", View.LAYOUT_DIRECTION_RTL, banner.getLayoutDirection());
        assertEquals("主界面本身不镜像", View.LAYOUT_DIRECTION_LTR,
                ((View) banner.getParent()).getLayoutDirection());
    }

    @Test
    public void onASettingsPage() {
        RuntimeEnvironment.setQualifiers(Shots.DAY);
        ShotActivity activity = Robolectric.buildActivity(ShotActivity.class).setup().get();
        Shots.stillFrames(activity);
        ViewGroup frame = activity.findViewById(activity.container);
        activity.getLayoutInflater().inflate(R.layout.fragment_settings_two_pane, frame, true);
        new ReturnNotice(() -> true).show(frame, ReturnNotice.SECONDS);
        File file = Shots.save(activity, "return-notice-page-day");
        assertTrue(file + " 是空的", file.length() > 10_000);
        View banner = frame.findViewById(R.id.return_notice);
        assertEquals(0, banner.getTop());
        assertEquals(frame.getWidth(), banner.getWidth());
        assertEquals("和 ① 标题区一样高",
                activity.getResources().getDimensionPixelSize(R.dimen.title_bar_height), banner.getHeight());
        assertWrittenOut(banner);
    }

    private static View onThePicture(String qualifiers, String tag, int layout) {
        RuntimeEnvironment.setQualifiers(qualifiers);
        ShotActivity activity = Robolectric.buildActivity(ShotActivity.class).setup().get();
        Shots.stillFrames(activity);
        ViewGroup frame = activity.findViewById(activity.container);
        activity.getLayoutInflater().inflate(layout, frame, true);
        Shots.settle();
        new RecordButtonUi(frame.findViewById(R.id.btn_start_record)).setState(RecordButtonUi.State.IDLE);
        StatusLine.overlay(frame);
        StatusLine.fill(frame);

        ViewGroup stage = frame.findViewById(R.id.preview_stage);
        assertNotNull("主界面里没有画面区", stage);
        ReturnNotice notice = new ReturnNotice(() -> true);
        notice.show(stage, ReturnNotice.SECONDS);
        File file = Shots.save(activity, "return-notice-" + tag);
        assertTrue(file + " 是空的", file.length() > 10_000);

        View banner = stage.findViewById(R.id.return_notice);
        assertNotNull("横幅不在画面区里", banner);
        assertEquals("压在画面区的顶边", 0, banner.getTop());
        assertEquals("和画面区一样宽", stage.getWidth(), banner.getWidth());
        assertEquals("高 64 dp（和 ① 标题区同高）",
                activity.getResources().getDimensionPixelSize(R.dimen.title_bar_height), banner.getHeight());
        assertEquals("排在最上面", stage.getChildCount() - 1, stage.indexOfChild(banner));

        Rect covered = new Rect();
        banner.getGlobalVisibleRect(covered);
        for (int id : new int[] {R.id.btn_menu, R.id.label_front, R.id.label_back}) {
            View under = frame.findViewById(id);
            if (under == null || under.getVisibility() != View.VISIBLE) {
                continue;
            }
            Rect at = new Rect();
            under.getGlobalVisibleRect(at);
            if (Rect.intersects(covered, at)) {
                assertTrue("只盖住了一截：" + at + "，横幅 " + covered, covered.contains(at));
            }
        }
        Rect menu = new Rect();
        frame.findViewById(R.id.btn_menu).getGlobalVisibleRect(menu);
        assertTrue("菜单键要在横幅底下", covered.contains(menu));
        Rect status = new Rect();
        frame.findViewById(R.id.status_bar).getGlobalVisibleRect(status);
        assertTrue("横幅压到状态条了", covered.bottom <= status.top);

        TextView sentence = banner.findViewById(R.id.return_notice_text);
        assertEquals("照 " + ReturnNotice.SECONDS + " 秒写", activity.getResources().getQuantityString(
                        R.plurals.return_notice_text, ReturnNotice.SECONDS, ReturnNotice.SECONDS),
                sentence.getText().toString());
        assertWrittenOut(banner);
        return banner;
    }

    private static void assertWrittenOut(View banner) {
        TextView sentence = banner.findViewById(R.id.return_notice_text);
        TextView stay = banner.findViewById(R.id.return_notice_stay);
        assertNotNull("那一句还没排", sentence.getLayout());
        assertTrue("那一句超过两行：" + sentence.getText(), sentence.getLineCount() <= 2);
        assertEquals("那一句被省略了：" + sentence.getText(), 0,
                sentence.getLayout().getEllipsisCount(sentence.getLineCount() - 1));
        assertTrue("那一句比横幅高：" + sentence.getHeight() + " / " + banner.getHeight(),
                sentence.getHeight() <= banner.getHeight());
        assertEquals("行尾那一枚折行了", 1, stay.getLineCount());
        assertEquals("行尾那一枚被省略了", 0, stay.getLayout().getEllipsisCount(0));
        assertTrue("行尾那一枚伸到横幅外面了", stay.getLeft() >= 0 && stay.getRight() <= banner.getWidth());
        if (banner.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
            assertTrue("行尾那一枚在那一句的左边", stay.getRight() <= sentence.getLeft());
        } else {
            assertTrue("行尾那一枚在那一句后面", stay.getLeft() >= sentence.getRight());
        }
    }
}
