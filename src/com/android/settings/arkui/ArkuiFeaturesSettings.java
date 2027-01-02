/*
 * Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.arkui;

import static android.provider.Settings.System.ARKUI_STATUS_BAR_FOLLOW;

import android.app.settings.SettingsEnums;
import android.os.UserManager;
import android.provider.Settings;

import androidx.preference.SwitchPreferenceCompat;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;

/** Settings hub for ArkUI special features. */
@SearchIndexable
public class ArkuiFeaturesSettings extends DashboardFragment {
    @Override
    public int getMetricsCategory() {
        return SettingsEnums.SETTINGS_SYSTEM_CATEGORY;
    }

    @Override
    protected String getLogTag() {
        return "ArkuiFeaturesSettings";
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.arkui_features_settings;
    }

    @Override
    public void onResume() {
        super.onResume();
        SwitchPreferenceCompat follow = findPreference(ARKUI_STATUS_BAR_FOLLOW);
        follow.setVisible(!requireContext().getSystemService(UserManager.class).isManagedProfile());
        follow.setChecked(Settings.System.getInt(getContentResolver(), ARKUI_STATUS_BAR_FOLLOW, 0) == 1);
        follow.setOnPreferenceChangeListener((preference, value) -> Settings.System.putInt(
                getContentResolver(), ARKUI_STATUS_BAR_FOLLOW, (Boolean) value ? 1 : 0));
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.arkui_features_settings);
}
