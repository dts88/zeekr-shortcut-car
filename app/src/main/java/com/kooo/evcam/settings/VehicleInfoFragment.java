/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.kooo.evcam.R;
import com.kooo.evcam.telemetry.MirrorLamps;
import com.kooo.evcam.telemetry.Readings;
import com.kooo.evcam.telemetry.Signal;
import com.kooo.evcam.telemetry.Telemetry;
import com.kooo.evcam.telemetry.VehicleState;
import com.kooo.evcam.telemetry.SignalText;
import com.kooo.evcam.telemetry.InfoBar;
import com.kooo.evcam.telemetry.InfoBarLayout;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class VehicleInfoFragment extends Fragment implements Telemetry.Listener, Telemetry.LampListener {

    private static final String USER = "vehicle-info";

    private final Map<Signal, TextView> valueViews = new EnumMap<>(Signal.class);
    private final List<View> iconViews = new ArrayList<>();
    private TextView positionView;
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable positionTick = new Runnable() {
        @Override
        public void run() {
            showPosition();
            main.postDelayed(this, 1000L);
        }
    };
    private TextView statusView;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_vehicle_info, container, false);
        statusView = root.findViewById(R.id.vehicle_info_status);
        build(inflater, root.findViewById(R.id.vehicle_info_container));
        return root;
    }

    private void build(LayoutInflater inflater, LinearLayout list) {
        Context ctx = list.getContext();
        for (Signal.Group group : Signal.Group.values()) {
            View header = inflater.inflate(R.layout.pref_category, list, false);
            ((TextView) header.findViewById(android.R.id.title)).setText(group.labelRes);
            header.findViewById(android.R.id.summary).setVisibility(View.GONE);
            list.addView(header);
            for (Signal s : Signal.values()) {
                if (s.group != group) {
                    continue;
                }
                View row = inflater.inflate(R.layout.item_vehicle_info_row, list, false);
                TextView label = row.findViewById(R.id.vehicle_info_label);
                label.setText(s.labelRes);
                label.setTextColor(ContextCompat.getColor(ctx, tone(s.trust)));
                ((TextView) row.findViewById(R.id.vehicle_info_id)).setText(detail(ctx, s.name(), address(ctx, s)));
                valueViews.put(s, row.findViewById(R.id.vehicle_info_value));
                addIcons(row, s.name());
                bindCheck(row, s.name(), InfoBar.selectable(s));
                list.addView(row);
            }
            if (group == Signal.Group.VEHICLE) {
                View row = inflater.inflate(R.layout.item_vehicle_info_row, list, false);
                ((TextView) row.findViewById(R.id.vehicle_info_label)).setText(R.string.vi_position);
                ((TextView) row.findViewById(R.id.vehicle_info_id)).setText(
                        detail(ctx, InfoBar.POSITION, ctx.getString(R.string.vi_position_source)));
                positionView = row.findViewById(R.id.vehicle_info_value);
                addIcons(row, InfoBar.POSITION);
                bindCheck(row, InfoBar.POSITION, true);
                list.addView(row);
            }
        }
    }

    private void addIcons(View row, String item) {
        List<InfoBarLayout.Cell> cells = InfoBarLayout.cellsFor(item);
        if (cells.isEmpty()) {
            return;
        }
        LinearLayout icons = row.findViewById(R.id.vehicle_info_icons);
        int gap = row.getResources().getDimensionPixelSize(R.dimen.info_cell_icon_gap);
        for (InfoBarLayout.Cell cell : cells) {
            com.kooo.evcam.ui.InfoBarCellView icon = new com.kooo.evcam.ui.InfoBarCellView(row.getContext(), cell);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (icons.getChildCount() > 0) {
                params.setMarginStart(gap);
            }
            icons.addView(icon, params);
            iconViews.add(icon);
        }
        icons.setVisibility(View.VISIBLE);
    }

    private void bindCheck(View row, String item, boolean selectable) {
        CheckBox check = row.findViewById(R.id.vehicle_info_check);
        check.setSaveEnabled(false);
        Context ctx = row.getContext();
        check.setChecked(selectable && InfoBar.selection(ctx).contains(item));
        check.setEnabled(selectable);
        check.setOnCheckedChangeListener((button, checked) ->
                InfoBar.setSelected(button.getContext(), item, checked));
        if (selectable) {
            row.setBackgroundResource(R.drawable.bg_pref_row);
            row.setOnClickListener(v -> check.toggle());
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        Telemetry t = Telemetry.get();
        t.addListener(this);
        t.addLampListener(this);
        t.acquire(requireContext(), USER);
        t.acquireLamps(requireContext(), USER);
        render(t.readings());
        main.removeCallbacks(positionTick);
        main.post(positionTick);
    }

    @Override
    public void onStop() {
        main.removeCallbacks(positionTick);
        Telemetry t = Telemetry.get();
        t.removeListener(this);
        t.removeLampListener(this);
        t.release(USER);
        t.releaseLamps(USER);
        super.onStop();
    }

    @Override
    public void onReadingsChanged(Readings readings) {
        if (isAdded()) {
            render(readings);
        }
    }

    @Override
    public void onLampsChanged(MirrorLamps lamps) {
        if (isAdded()) {
            render(Telemetry.get().readings());
        }
    }

    private void render(Readings r) {
        Context ctx = getContext();
        if (ctx == null) {
            return;
        }
        int known = ContextCompat.getColor(ctx, R.color.text_primary);
        int unknown = ContextCompat.getColor(ctx, R.color.text_tertiary);
        MirrorLamps lamps = Telemetry.get().lamps();
        for (Map.Entry<Signal, TextView> e : valueViews.entrySet()) {
            Signal s = e.getKey();
            Object v = s.viaCarInterface() ? r.get(s) : lamps.get(s);
            TextView tv = e.getValue();
            tv.setText(SignalText.text(ctx, e.getKey(), v));
            tv.setTextColor(v == null ? unknown : known);
        }
        showPosition();
        statusView.setText(status(ctx, r, lamps));
        for (View icon : iconViews) {
            icon.invalidate();
        }
    }

    private static String status(Context ctx, Readings r, MirrorLamps lamps) {
        Telemetry t = Telemetry.get();
        StringBuilder sb = new StringBuilder(ctx.getString(R.string.vi_status_known,
                r.knownCount() + lamps.knownCount(), Signal.values().length));
        Telemetry.CarLink car = t.carLink();
        if (car != null && car != Telemetry.CarLink.CONNECTING) {
            sb.append(" · ").append(ctx.getString(carText(car)));
        }
        Telemetry.LocationLink location = t.locationLink();
        if (location != null) {
            sb.append(" · ").append(ctx.getString(locationText(location)));
        }
        return sb.toString();
    }

    private static int carText(Telemetry.CarLink link) {
        switch (link) {
            case CONNECTED:
                return R.string.vi_status_car_connected;
            case UNAVAILABLE:
                return R.string.vi_status_car_unavailable;
            default:
                return R.string.vi_status_car_failed;
        }
    }

    private static int locationText(Telemetry.LocationLink link) {
        switch (link) {
            case ON:
                return R.string.vi_status_location_on;
            case NO_PERMISSION:
                return R.string.vi_status_location_denied;
            default:
                return R.string.vi_status_location_off;
        }
    }

    private void showPosition() {
        Context ctx = getContext();
        if (ctx == null || positionView == null) {
            return;
        }
        VehicleState state = Telemetry.get().latest();
        boolean located = state.latitude != null && state.longitude != null;
        positionView.setText(SignalText.position(ctx, state.latitude, state.longitude));
        positionView.setTextColor(ContextCompat.getColor(ctx,
                located ? R.color.text_primary : R.color.text_tertiary));
    }

    private static int tone(Signal.Trust trust) {
        switch (trust) {
            case CONFIRMED:
                return R.color.pref_title;
            case PROVISIONAL:
                return R.color.text_secondary;
            default:
                return R.color.text_tertiary;
        }
    }

    private static String detail(Context ctx, String item, String source) {
        return barHint(ctx, item) + " · " + source;
    }

    private static String barHint(Context ctx, String item) {
        List<InfoBarLayout.Cell> cells = InfoBarLayout.cellsFor(item);
        if (cells.isEmpty()) {
            return ctx.getString(R.string.vi_bar_text);
        }
        StringBuilder names = new StringBuilder();
        for (InfoBarLayout.Cell cell : cells) {
            if (names.length() > 0) {
                names.append(ctx.getString(R.string.vi_bar_join));
            }
            names.append(ctx.getString(cell.labelRes));
        }
        return ctx.getString(R.string.vi_bar_icon, names.toString());
    }

    static String address(Context ctx, Signal s) {
        if (s.kind == Signal.Kind.SETTING) {
            return s.property + " · " + (s.zone == 0 ? ctx.getString(R.string.vi_kind_setting)
                    : ctx.getString(R.string.vi_kind_setting_zone, "0x" + Integer.toHexString(s.zone)));
        }
        String id = String.format(Locale.US, "0x%08X", s.id);
        switch (s.kind) {
            case FUNCTION_ZONE:
                return id + " · " + ctx.getString(R.string.vi_kind_function_zone,
                        "0x" + Integer.toHexString(s.zone));
            case SENSOR_EVENT:
                return id + " · " + ctx.getString(R.string.vi_kind_sensor_event);
            case SENSOR_VALUE:
                return id + " · " + ctx.getString(R.string.vi_kind_sensor_value);
            default:
                return id + " · " + ctx.getString(R.string.vi_kind_function);
        }
    }

}
