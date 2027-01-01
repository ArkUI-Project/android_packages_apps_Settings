/*
 * Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.deviceinfo.aboutphone;

import android.app.settings.SettingsEnums;
import android.content.Intent;
import android.os.Bundle;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;

import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;

/** ArkUI maintainers and contributors directory, linked from About device. */
@SearchIndexable
public class ArkuiMaintainersFragment extends SettingsPreferenceFragment {
    private static final String KEY_UPSTREAM_CATEGORY = "arkui_contributors_upstream";
    private static final String KEY_LINEAGE_CONTRIBUTORS = "lineage_contributors";
    private static final String ACTION_LINEAGE_CONTRIBUTORS =
            "org.lineageos.lineageparts.CONTRIBUTORS_CLOUD";

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.DEVICEINFO;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        addPreferencesFromResource(R.xml.arkui_maintainers);

        final Preference lineagePref = findPreference(KEY_LINEAGE_CONTRIBUTORS);
        final PreferenceCategory upstreamCategory = findPreference(KEY_UPSTREAM_CATEGORY);
        if (lineagePref != null) {
            final Intent intent = new Intent(ACTION_LINEAGE_CONTRIBUTORS);
            final boolean resolvable = intent.resolveActivity(
                    requireContext().getPackageManager()) != null;
            if (resolvable) {
                lineagePref.setIntent(intent);
            } else if (upstreamCategory != null) {
                getPreferenceScreen().removePreference(upstreamCategory);
            } else {
                lineagePref.setVisible(false);
            }
        }
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.arkui_maintainers);
}
