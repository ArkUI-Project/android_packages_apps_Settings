/* Copyright (C) 2026 The ArkUI Project; SPDX-License-Identifier: Apache-2.0 */
package com.android.settings.arkui;

import android.app.settings.SettingsEnums;
import android.os.Bundle;
import android.os.UserManager;
import android.provider.Settings;

import androidx.preference.TwoStatePreference;

import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;

@SearchIndexable
public final class ArkuiCompatibilitySettings extends SettingsPreferenceFragment {
    private static final String CAPTURE = "arkui_block_screenshot_detection";
    private static final String DOWNGRADE = "arkui_allow_app_downgrade";

    @Override public int getMetricsCategory() { return SettingsEnums.SETTINGS_SYSTEM_CATEGORY; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        addPreferencesFromResource(R.xml.arkui_compatibility_settings);
        findPreference(CAPTURE).setOnPreferenceChangeListener((p, value) ->
                Settings.Secure.putInt(getContentResolver(), CAPTURE, (Boolean) value ? 1 : 0));
        findPreference(DOWNGRADE).setOnPreferenceChangeListener((p, value) ->
                owner() && Settings.Global.putInt(getContentResolver(), DOWNGRADE,
                        (Boolean) value ? 1 : 0));
    }

    private boolean owner() {
        return requireContext().getUserId() == 0
                && requireContext().getSystemService(UserManager.class).isAdminUser();
    }

    @Override public void onResume() {
        super.onResume();
        TwoStatePreference capture = findPreference(CAPTURE);
        capture.setChecked(Settings.Secure.getInt(getContentResolver(), CAPTURE, 0) == 1);
        TwoStatePreference downgrade = findPreference(DOWNGRADE);
        downgrade.setChecked(Settings.Global.getInt(getContentResolver(), DOWNGRADE, 0) == 1);
        downgrade.setEnabled(owner());
        findPreference("arkui_compatibility_owner_note").setVisible(!owner());
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.arkui_compatibility_settings);
}
