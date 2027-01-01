/*
 * Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.arkui.personalization;

import android.text.format.DateFormat;

import androidx.preference.ListPreference;
import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;

import lineageos.providers.LineageSettings;

@SearchIndexable
public final class ArkuiStatusBarSettings extends PersonalizationPreferenceFragment {
    @Override
    protected int resource() {
        return R.xml.arkui_status_bar_settings;
    }

    @Override
    protected void configure() {
        bind("status_bar_clock", Table.LINEAGE_SYSTEM, 2);
        bind("clock_seconds", Table.SECURE, 0);
        bind("status_bar_clock_auto_hide", Table.LINEAGE_SYSTEM, 0);
        bind("status_bar_am_pm", Table.LINEAGE_SYSTEM, 2);
        bind("status_bar_battery_style", Table.LINEAGE_SYSTEM, 0);
        bind("status_bar_show_battery_percent", Table.LINEAGE_SYSTEM, 0);
    }

    @Override
    protected void afterRefresh() {
        final Preference batteryPercent = findPreference("status_bar_show_battery_percent");
        if (batteryPercent != null) {
            batteryPercent.setEnabled(
                    read("status_bar_battery_style", Table.LINEAGE_SYSTEM, 0) != 2);
        }
        final Preference amPm = findPreference("status_bar_am_pm");
        if (amPm != null) {
            amPm.setEnabled(!DateFormat.is24HourFormat(requireContext()));
        }

        boolean cutoutCentered = false;
        final var metrics = requireActivity().getWindowManager().getCurrentWindowMetrics();
        final var cutout = metrics.getWindowInsets().getDisplayCutout();
        if (cutout != null) {
            final var bounds = cutout.getBoundingRectTop();
            final int center = metrics.getBounds().width() / 2;
            cutoutCentered = !bounds.isEmpty() && bounds.left <= center && bounds.right >= center;
        }
        final ListPreference clock = findPreference("status_bar_clock");
        if (clock != null) {
            final int clockPosition = read("status_bar_clock", Table.LINEAGE_SYSTEM, 2);
            if (cutoutCentered && clockPosition == 1) {
                LineageSettings.System.putIntForUser(requireContext().getContentResolver(),
                        "status_bar_clock", 2, requireContext().getUserId());
                clock.setValue("2");
            }
            clock.setEntries(cutoutCentered
                    ? R.array.arkui_clock_side_entries
                    : R.array.arkui_clock_entries);
            clock.setEntryValues(cutoutCentered
                    ? R.array.arkui_clock_side_values
                    : R.array.arkui_clock_values);
        }
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.arkui_status_bar_settings);
}
