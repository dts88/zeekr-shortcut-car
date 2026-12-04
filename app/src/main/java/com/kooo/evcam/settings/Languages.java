/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.LocaleList;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.kooo.evcam.AppLog;

import java.text.DecimalFormatSymbols;
import java.util.IllformedLocaleException;
import java.util.Locale;

public final class Languages {

    private static final String TAG = "Languages";

    public static final String AUTO = "auto";
    public static final String CHINESE = "zh";
    public static final String ENGLISH = "en";
    public static final String MALAY = "ms";
    public static final String ARABIC = "ar";

    private Languages() {
    }

    public static String tagsFor(String mode) {
        if (CHINESE.equals(mode)) {
            return "zh-CN";
        }
        if (ENGLISH.equals(mode)) {
            return "en";
        }
        if (MALAY.equals(mode)) {
            return "ms";
        }
        if (ARABIC.equals(mode)) {
            return "ar-u-nu-latn";
        }
        return "";
    }

    public static String tagsFor(String mode, Locale system) {
        String tags = tagsFor(mode);
        if (!tags.isEmpty() || system == null) {
            return tags;
        }
        return translated(system) ? digits0to9(system) : tagsFor(ENGLISH);
    }

    static boolean translated(Locale locale) {
        switch (locale.getLanguage()) {
            case CHINESE:
            case ENGLISH:
            case MALAY:
            case ARABIC:
                return true;
            default:
                return false;
        }
    }

    public static String digits0to9(Locale system) {
        if (writesDigits0to9(system)) {
            return "";
        }
        try {
            return new Locale.Builder().setLocale(system)
                    .setUnicodeLocaleKeyword("nu", "latn").build().toLanguageTag();
        } catch (IllformedLocaleException e) {
            return "";
        }
    }

    static boolean writesDigits0to9(Locale locale) {
        return DecimalFormatSymbols.getInstance(locale).getZeroDigit() == '0';
    }

    public static Context localized(Context context) {
        Context app = context.getApplicationContext();
        LocaleListCompat locales = AppCompatDelegate.getApplicationLocales();
        if (locales.isEmpty()) {
            return app;
        }
        Configuration config = new Configuration(app.getResources().getConfiguration());
        config.setLocales(LocaleList.forLanguageTags(locales.toLanguageTags()));
        return app.createConfigurationContext(config);
    }

    public static void apply(String mode) {
        LocaleList system = Resources.getSystem().getConfiguration().getLocales();
        String tags = tagsFor(mode, system.isEmpty() ? null : system.get(0));
        try {
            AppCompatDelegate.setApplicationLocales(tags.isEmpty()
                    ? LocaleListCompat.getEmptyLocaleList()
                    : LocaleListCompat.forLanguageTags(tags));
            AppLog.d(TAG, "界面语言: " + mode + (tags.isEmpty() ? "（跟随系统）" : " -> " + tags));
        } catch (Throwable t) {
            AppLog.w(TAG, "设置界面语言失败: " + t);
        }
        LocaleList defaults = tags.isEmpty() ? system : LocaleList.forLanguageTags(tags);
        if (!defaults.isEmpty()) {
            LocaleList.setDefault(defaults);
        }
    }
}
