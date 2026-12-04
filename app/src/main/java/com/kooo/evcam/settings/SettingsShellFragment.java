/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.slidingpanelayout.widget.SlidingPaneLayout;

import com.google.android.material.transition.MaterialSharedAxis;
import com.kooo.evcam.R;
import com.kooo.evcam.ui.MotionPolicy;

public class SettingsShellFragment extends Fragment {

    private static final String STATE_SECTION = "section";
    private static final String ARG_SECTION = "section";
    private static final String ARG_ROW = "row";
    private static final String ARG_FALLBACK = "fallback";

    static final String DEFAULT_SECTION = "screen_recording";
    static final String DEVELOPER_SECTION = "screen_developer";

    private SlidingPaneLayout slidingPane;
    private com.google.android.material.button.MaterialButton navButton;
    private android.widget.TextView titleText;
    private String currentSection = DEFAULT_SECTION;
    private int currentOrder = -1;

    public static SettingsShellFragment at(String sectionKey, String prefKey, @Nullable String fallbackKey) {
        SettingsShellFragment fragment = new SettingsShellFragment();
        Bundle args = new Bundle();
        args.putString(ARG_SECTION, sectionKey);
        args.putString(ARG_ROW, prefKey);
        args.putString(ARG_FALLBACK, fallbackKey);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings_two_pane, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        slidingPane = view.findViewById(R.id.settings_sliding_pane);
        navButton = view.findViewById(R.id.settings_nav);
        titleText = view.findViewById(R.id.settings_title);
        if (navButton != null) {
            navButton.setOnClickListener(v -> onNavClick());
        }
        getChildFragmentManager().addOnBackStackChangedListener(this::refreshTitle);
        com.kooo.evcam.ui.StatusLine.fill(view);
        com.kooo.evcam.ui.StatusLine.link(view, this::showRow);

        if (savedInstanceState != null) {
            String saved = savedInstanceState.getString(STATE_SECTION);
            if (saved != null) {
                currentSection = saved;
            }
        }

        Bundle args = getArguments();
        if (savedInstanceState == null && args != null && args.getString(ARG_SECTION) != null) {
            currentSection = args.getString(ARG_SECTION);
        }
        if (savedInstanceState == null) {
            getChildFragmentManager().beginTransaction()
                    .replace(R.id.settings_headers, new SettingsHeadersFragment())
                    .commit();
            showSection(currentSection);
            if (args != null && args.getString(ARG_ROW) != null) {
                String row = args.getString(ARG_ROW);
                String fallback = args.getString(ARG_FALLBACK);
                view.post(() -> showRow(currentSection, row, fallback));
            }
        }
        refreshTitle();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_SECTION, currentSection);
    }

    void showSection(String screenKey) {
        showSection(screenKey, -1);
    }

    void showSection(String screenKey, int order) {
        if (DEVELOPER_SECTION.equals(screenKey) && !DeveloperMode.isUnlocked()) {
            screenKey = DEFAULT_SECTION;
            order = -1;
        }
        boolean down = order < 0 || order >= currentOrder;
        currentSection = screenKey;
        if (order >= 0) {
            currentOrder = order;
        }
        Fragment next = SettingsPreferenceFragment.forSection(screenKey);
        Fragment shown = getChildFragmentManager().findFragmentById(R.id.settings_detail);
        if (shown != null && MotionPolicy.decorative(requireContext())) {
            shown.setExitTransition(axis(MaterialSharedAxis.Y, down));
            next.setEnterTransition(axis(MaterialSharedAxis.Y, down));
        }
        getChildFragmentManager().beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.settings_detail, next)
                .commit();
        Fragment headers = getChildFragmentManager().findFragmentById(R.id.settings_headers);
        if (headers instanceof SettingsHeadersFragment) {
            ((SettingsHeadersFragment) headers).markSelected(screenKey);
        }
        openDetail();
        refreshTitle();
    }

    String currentSection() {
        return currentSection;
    }

    private void onNavClick() {
        if (getChildFragmentManager().getBackStackEntryCount() > 0) {
            getChildFragmentManager().popBackStack();
            return;
        }
        if (getActivity() instanceof com.kooo.evcam.MainActivity) {
            ((com.kooo.evcam.MainActivity) getActivity()).openDrawer();
        }
    }

    void refreshTitle() {
        if (titleText == null || navButton == null) {
            return;
        }
        int depth = getChildFragmentManager().getBackStackEntryCount();
        if (depth > 0) {
            String name = getChildFragmentManager().getBackStackEntryAt(depth - 1).getName();
            titleText.setText(name != null ? name : getString(R.string.nav_settings));
            navButton.setIconResource(R.drawable.ic_back);
            navButton.setContentDescription(getString(R.string.action_back));
            return;
        }
        CharSequence section = null;
        Fragment headers = getChildFragmentManager().findFragmentById(R.id.settings_headers);
        if (headers instanceof SettingsHeadersFragment) {
            section = ((SettingsHeadersFragment) headers).titleOf(currentSection);
        }
        titleText.setText(section != null ? section : getString(R.string.nav_settings));
        navButton.setIconResource(R.drawable.ic_menu);
        navButton.setContentDescription(getString(R.string.cd_menu));
    }

    private static MaterialSharedAxis axis(int axis, boolean forward) {
        MaterialSharedAxis transition = new MaterialSharedAxis(axis, forward);
        transition.setDuration(com.kooo.evcam.ui.Motion.SLOW);
        return transition;
    }

    void openDetail(Fragment fragment, CharSequence title) {
        Fragment shown = getChildFragmentManager().findFragmentById(R.id.settings_detail);
        boolean animate = MotionPolicy.decorative(requireContext());
        if (shown != null) {
            shown.setExitTransition(animate ? axis(MaterialSharedAxis.X, true) : null);
            shown.setReenterTransition(animate ? axis(MaterialSharedAxis.X, false) : null);
        }
        if (animate) {
            fragment.setEnterTransition(axis(MaterialSharedAxis.X, true));
            fragment.setReturnTransition(axis(MaterialSharedAxis.X, false));
        }
        getChildFragmentManager().beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.settings_detail, fragment, fragment.getClass().getName())
                .addToBackStack(title == null ? null : title.toString())
                .commit();
        openDetail();
    }

    private void openDetail() {
        if (slidingPane != null) {
            slidingPane.openPane();
        }
    }

    void refreshHeaders() {
        if (!isAdded()) {
            return;
        }
        Fragment headers = getChildFragmentManager().findFragmentById(R.id.settings_headers);
        if (headers instanceof SettingsHeadersFragment) {
            ((SettingsHeadersFragment) headers).refreshStatus();
        }
    }

    public void showRow(String sectionKey, String prefKey, @Nullable String fallbackKey) {
        View root = getView();
        if (root == null || !isAdded()) {
            return;
        }
        if (getChildFragmentManager().getBackStackEntryCount() > 0) {
            getChildFragmentManager().popBackStackImmediate(null,
                    androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE);
        }
        Fragment shown = getChildFragmentManager().findFragmentById(R.id.settings_detail);
        if (!sectionKey.equals(currentSection) || !(shown instanceof SettingsPreferenceFragment)) {
            Fragment headers = getChildFragmentManager().findFragmentById(R.id.settings_headers);
            int order = headers instanceof SettingsHeadersFragment
                    ? ((SettingsHeadersFragment) headers).orderOf(sectionKey) : -1;
            showSection(sectionKey, order);
        }
        root.postDelayed(() -> {
            if (!isAdded()) {
                return;
            }
            Fragment now = getChildFragmentManager().findFragmentById(R.id.settings_detail);
            if (now instanceof SettingsPreferenceFragment) {
                SettingsPreferenceFragment section = (SettingsPreferenceFragment) now;
                if (!section.flash(prefKey) && fallbackKey != null) {
                    section.flash(fallbackKey);
                }
            }
        }, com.kooo.evcam.ui.Motion.SLOW);
    }
}
