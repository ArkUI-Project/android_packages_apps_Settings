/* Copyright (C) 2026 The ArkUI Project; SPDX-License-Identifier: Apache-2.0 */
package com.android.settings.arkui.adsdk;

import android.app.settings.SettingsEnums;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.UserManager;
import android.provider.Settings;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;

import com.android.internal.arkui.AdSdkGuard;
import com.android.internal.arkui.CompatibilitySettings;
import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settings.widget.SettingsMainSwitchPreference;
import com.android.settingslib.search.SearchIndexable;
import com.android.settingslib.utils.ThreadUtils;
import com.android.settingslib.widget.AppPreference;

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Keeps the advertising libraries inside apps from starting, and shows where it did. */
@SearchIndexable
public final class AdSdkGuardFragment extends SettingsPreferenceFragment {
    private record App(String name, CharSequence label, Drawable icon, int libraries) { }

    private boolean mUpdating;
    private int mGeneration;
    private final ContentObserver mObserver =
            new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override public void onChange(boolean selfChange) { if (isAdded()) refresh(); }
    };

    @Override public int getMetricsCategory() { return SettingsEnums.SETTINGS_SYSTEM_CATEGORY; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        addPreferencesFromResource(R.xml.arkui_ad_sdk_settings);
        SettingsMainSwitchPreference toggle = findPreference("ad_sdk_enabled");
        toggle.addOnSwitchChangeListener((button, checked) -> {
            if (!mUpdating) {
                Settings.Secure.putInt(resolver(), CompatibilitySettings.AD_SDK_GUARD,
                        checked ? 1 : 0);
            }
        });
    }

    @Override public void onResume() {
        super.onResume();
        if (!available(requireContext())) { finish(); return; }
        for (String key : new String[] {CompatibilitySettings.AD_SDK_GUARD,
                CompatibilitySettings.AD_SDK_GUARD_EXCLUDED,
                CompatibilitySettings.AD_SDK_GUARD_BLOCKED}) {
            resolver().registerContentObserver(Settings.Secure.getUriFor(key), false, mObserver);
        }
        refresh();
    }

    @Override public void onPause() {
        ++mGeneration;
        resolver().unregisterContentObserver(mObserver);
        super.onPause();
    }

    private ContentResolver resolver() { return requireContext().getContentResolver(); }

    private void refresh() {
        Context context = requireContext();
        mUpdating = true;
        SettingsMainSwitchPreference toggle = findPreference("ad_sdk_enabled");
        toggle.setChecked(Settings.Secure.getInt(resolver(), CompatibilitySettings.AD_SDK_GUARD, 0)
                == 1);
        mUpdating = false;
        findPreference("ad_sdk_excluded").setSummary(getString(
                R.string.arkui_ad_skip_excluded_count,
                AdSdkExcludedAppsFragment.packages(context).size()));
        int generation = ++mGeneration;
        ThreadUtils.postOnBackgroundThread(() -> {
            List<App> apps = blocked(context);
            ThreadUtils.postOnMainThread(() -> {
                if (isAdded() && mGeneration == generation) show(apps);
            });
        });
    }

    private static List<App> blocked(Context context) {
        PackageManager pm = context.getPackageManager();
        List<App> apps = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : CompatibilitySettings.parseBlockedAdSdks(
                Settings.Secure.getString(context.getContentResolver(),
                        CompatibilitySettings.AD_SDK_GUARD_BLOCKED)).entrySet()) {
            try {
                ApplicationInfo info = pm.getApplicationInfo(entry.getKey(), 0);
                apps.add(new App(info.packageName, info.loadLabel(pm), info.loadIcon(pm),
                        entry.getValue()));
            } catch (PackageManager.NameNotFoundException e) {
                // Uninstalled since.
            }
        }
        Collator collator = Collator.getInstance();
        apps.sort((a, b) -> collator.compare(a.label().toString(), b.label().toString()));
        return apps;
    }

    private void show(List<App> apps) {
        PreferenceCategory category = findPreference("ad_sdk_blocked");
        category.removeAll();
        if (apps.isEmpty()) {
            Preference empty = new Preference(requireContext());
            empty.setTitle(R.string.arkui_ad_sdk_blocked_none);
            empty.setSelectable(false);
            category.addPreference(empty);
        }
        for (App app : apps) {
            AppPreference row = new AppPreference(requireContext());
            row.setKey(app.name());
            row.setTitle(app.label());
            row.setIcon(app.icon());
            row.setSummary(libraries(app.libraries()));
            row.setSelectable(false);
            category.addPreference(row);
        }
    }

    private String libraries(int libraries) {
        List<String> names = new ArrayList<>();
        if ((libraries & AdSdkGuard.PANGLE) != 0) names.add(getString(R.string.arkui_ad_sdk_pangle));
        if ((libraries & AdSdkGuard.TENCENT) != 0) {
            names.add(getString(R.string.arkui_ad_sdk_tencent));
        }
        if ((libraries & AdSdkGuard.ADMOB) != 0) names.add(getString(R.string.arkui_ad_sdk_admob));
        if ((libraries & AdSdkGuard.UNITY) != 0) names.add(getString(R.string.arkui_ad_sdk_unity));
        return android.icu.text.ListFormatter.getInstance().format(names);
    }

    private static boolean available(Context context) {
        return !context.getSystemService(UserManager.class).isManagedProfile();
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.arkui_ad_sdk_settings) {
                @Override protected boolean isPageSearchEnabled(Context context) {
                    return available(context);
                }
            };
}
