/* Copyright (C) 2026 The ArkUI Project; SPDX-License-Identifier: Apache-2.0 */
package com.android.settings.arkui.adsdk;

import android.content.Context;
import android.provider.Settings;

import com.android.internal.arkui.CompatibilitySettings;
import com.android.settings.R;
import com.android.settings.arkui.adskip.AdSkipExcludedAppsFragment;

import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;

/** Apps whose advertising libraries start as usual. */
public final class AdSdkExcludedAppsFragment extends AdSkipExcludedAppsFragment {
    static Set<String> packages(Context context) {
        String value = Settings.Secure.getString(context.getContentResolver(),
                CompatibilitySettings.AD_SDK_GUARD_EXCLUDED);
        return value == null || value.isEmpty() ? new TreeSet<>()
                : new TreeSet<>(Arrays.asList(value.split(":")));
    }

    @Override protected Set<String> excluded(Context context) { return packages(context); }

    @Override protected void setExcluded(Context context, String packageName, boolean excluded) {
        Set<String> packages = packages(context);
        if (excluded) packages.add(packageName);
        else packages.remove(packageName);
        Settings.Secure.putString(context.getContentResolver(),
                CompatibilitySettings.AD_SDK_GUARD_EXCLUDED, String.join(":", packages));
    }

    @Override protected int intro() { return R.string.arkui_ad_sdk_excluded_intro; }
}
