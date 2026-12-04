/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.playback;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class DateSection<T> {
    
    private final String dateString;
    
    private final Date date;
    
    private final List<T> items;
    
    private boolean expanded;
    
    public DateSection(String dateString, Date date) {
        this.dateString = dateString;
        this.date = date;
        this.items = new ArrayList<>();
        this.expanded = isToday(date);
    }
    
    private boolean isToday(Date date) {
        Calendar today = Calendar.getInstance();
        Calendar targetDate = Calendar.getInstance();
        targetDate.setTime(date);
        
        return today.get(Calendar.YEAR) == targetDate.get(Calendar.YEAR)
                && today.get(Calendar.DAY_OF_YEAR) == targetDate.get(Calendar.DAY_OF_YEAR);
    }
    
    public void addItem(T item) {
        items.add(item);
    }
    
    public List<T> getItems() {
        return items;
    }
    
    public int getItemCount() {
        return items.size();
    }
    
    public boolean isExpanded() {
        return expanded;
    }
    
    public void toggleExpanded() {
        this.expanded = !this.expanded;
    }
    
    public String getFormattedDateDisplay(android.content.Context context) {
        Calendar today = Calendar.getInstance();
        Calendar targetDate = Calendar.getInstance();
        targetDate.setTime(date);
        
        today.set(Calendar.HOUR_OF_DAY, 0);
        today.set(Calendar.MINUTE, 0);
        today.set(Calendar.SECOND, 0);
        today.set(Calendar.MILLISECOND, 0);
        
        targetDate.set(Calendar.HOUR_OF_DAY, 0);
        targetDate.set(Calendar.MINUTE, 0);
        targetDate.set(Calendar.SECOND, 0);
        targetDate.set(Calendar.MILLISECOND, 0);
        
        long diffInDays = (today.getTimeInMillis() - targetDate.getTimeInMillis()) / (24 * 60 * 60 * 1000);
        
        if (diffInDays == 0) {
            return context.getString(com.kooo.evcam.R.string.date_today);
        } else if (diffInDays == 1) {
            return context.getString(com.kooo.evcam.R.string.date_yesterday);
        } else if (diffInDays == 2) {
            return context.getString(com.kooo.evcam.R.string.date_before_yesterday);
        }
        Locale locale = Locale.getDefault();
        String skeleton = today.get(Calendar.YEAR) == targetDate.get(Calendar.YEAR)
                ? "MMMd" : "yMMMd";
        String pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton);
        return new SimpleDateFormat(pattern, locale).format(date);
    }
    
    public String getDayOfWeek() {
        return new SimpleDateFormat("EEEE", Locale.getDefault()).format(date);
    }
    
    public String getFullDateDisplay(android.content.Context context) {
        return getFormattedDateDisplay(context)
                + (isWithinLastThreeDays() ? " · " : " ")
                + getDayOfWeek();
    }

    private boolean isWithinLastThreeDays() {
        Calendar today = Calendar.getInstance();
        Calendar target = Calendar.getInstance();
        target.setTime(date);
        for (Calendar c : new Calendar[]{today, target}) {
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
        }
        long days = (today.getTimeInMillis() - target.getTimeInMillis()) / (24 * 60 * 60 * 1000);
        return days >= 0 && days <= 2;
    }
}
