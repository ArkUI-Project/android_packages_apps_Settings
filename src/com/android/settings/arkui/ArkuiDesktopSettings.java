/*
 * Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 * Modified for Android 17 to share swipe settings with the small-window page.
 */
package com.android.settings.arkui;

import static android.provider.Settings.System.ARKUI_SMALL_WINDOW_SWIPE_UP;

import android.app.settings.SettingsEnums;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.ProviderInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.UserManager;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.SwitchPreferenceCompat;

import com.android.internal.arkui.SmallWindowSettings;
import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;
import com.android.settingslib.utils.ThreadUtils;
import com.android.settingslib.widget.SliderPreference;
import com.google.common.util.concurrent.MoreExecutors;

import java.util.concurrent.Executor;

/** Recents preferences live with the launcher, including their bounds and defaults. */
@SearchIndexable
public final class ArkuiDesktopSettings extends DashboardFragment {
    private static final String TAG = "ArkuiDesktopSettings";
    private static final String STANDARD = "pref_standard_desktop";
    private static final String ASK_AI = "pref_show_ask_ai";
    private static final String STACKED = "pref_stacked_recents";
    private static final String RESET = "reset_recents_preferences";
    private static final String LAUNCHER = "com.android.launcher3";
    private static final Uri URI = Uri.parse("content://" + LAUNCHER + ".desktop_settings");
    // Serialize writes across fragment recreation so a quick reset cannot race a slider release.
    private static final Executor WORKER =
            MoreExecutors.newSequentialExecutor(ThreadUtils.getBackgroundExecutor());
    private int mGeneration;

    static boolean isAvailable(Context context) {
        final ProviderInfo provider = context.getPackageManager()
                .resolveContentProvider(URI.getAuthority(), 0);
        return provider != null && LAUNCHER.equals(provider.packageName)
                && provider.applicationInfo.isSystemApp()
                && !context.getSystemService(UserManager.class).isManagedProfile();
    }

    @Override public int getMetricsCategory() { return SettingsEnums.SETTINGS_SYSTEM_CATEGORY; }
    @Override protected String getLogTag() { return TAG; }
    @Override protected int getPreferenceScreenResId() { return R.xml.arkui_desktop_settings; }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getPreferenceScreen().setEnabled(false);
        findPreference(RESET).setOnPreferenceClickListener(pref -> {
            request(RESET, null, null);
            return true;
        });
        ListPreference mode = findPreference(STANDARD);
        mode.setEntries(new CharSequence[] {getString(R.string.arkui_desktop_standard),
                getString(R.string.arkui_desktop_drawer_mode)});
        mode.setEntryValues(new CharSequence[] {"standard", "drawer"});
        mode.setOnPreferenceChangeListener((row, value) ->
                onLauncherChange(row, "standard".equals(value)));
        findPreference(ASK_AI).setOnPreferenceChangeListener(this::onLauncherChange);
        findPreference(STACKED).setOnPreferenceChangeListener(this::onLauncherChange);
        findPreference(ARKUI_SMALL_WINDOW_SWIPE_UP).setOnPreferenceChangeListener(
                (pref, enabled) -> Settings.System.putInt(requireContext().getContentResolver(),
                        ARKUI_SMALL_WINDOW_SWIPE_UP, (Boolean) enabled ? 1 : 0));
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!isAvailable(requireContext())) {
            finish();
            return;
        }
        request("get_preferences", null, null);
    }

    private boolean onLauncherChange(Preference pref, Object value) {
        Bundle args = new Bundle();
        if (value instanceof Boolean enabled) {
            args.putBoolean("value", enabled);
        } else {
            args.putInt("value", (Integer) value);
        }
        request("set_preference", pref.getKey(), args);
        return true;
    }

    private void request(String method, String key, Bundle args) {
        final Context context = requireContext().getApplicationContext();
        final ContentResolver resolver = context.getContentResolver();
        final int generation = ++mGeneration;
        WORKER.execute(() -> {
            try {
                final Bundle prefs = resolver.call(URI, method, key, args);
                if (prefs == null) throw new IllegalStateException("No launcher preferences");
                if (RESET.equals(method)) {
                    Settings.System.putInt(resolver, ARKUI_SMALL_WINDOW_SWIPE_UP, 1);
                }
                if (prefs.containsKey(ASK_AI) && !AssistantPreferenceController.isSupported(context)) {
                    prefs.remove(ASK_AI);
                }
                ThreadUtils.postOnMainThread(() -> {
                    if (isAdded() && getView() != null && generation == mGeneration) bind(prefs);
                });
            } catch (IllegalArgumentException | IllegalStateException | SecurityException error) {
                Log.w(TAG, "Launcher preferences unavailable", error);
                ThreadUtils.postOnMainThread(() -> {
                    if (!isAdded() || generation != mGeneration) return;
                    Toast.makeText(requireContext(), R.string.arkui_desktop_unavailable,
                            Toast.LENGTH_SHORT).show();
                    finish();
                });
            }
        });
    }

    private void bind(Bundle prefs) {
        getPreferenceScreen().setEnabled(true);
        ListPreference mode = findPreference(STANDARD);
        mode.setVisible(prefs.containsKey(STANDARD));
        boolean standard = prefs.getBoolean(STANDARD, false);
        mode.setValue(standard ? "standard" : "drawer");
        mode.setSummary(standard ? R.string.arkui_desktop_standard_summary
                : R.string.arkui_desktop_drawer_mode_summary);
        SwitchPreferenceCompat askAi = findPreference(ASK_AI);
        askAi.setVisible(prefs.containsKey(ASK_AI));
        askAi.setChecked(prefs.getBoolean(ASK_AI, true));
        SwitchPreferenceCompat stacked = findPreference(STACKED);
        stacked.setChecked(prefs.getBoolean(STACKED, true));
        SwitchPreferenceCompat swipe = findPreference(ARKUI_SMALL_WINDOW_SWIPE_UP);
        boolean supported = ArkuiSmallWindowSettings.isAvailable(requireContext());
        swipe.setVisible(supported);
        findPreference("swipe_options").setVisible(supported);
        boolean enabled = SmallWindowSettings.isEnabled(requireContext());
        swipe.setEnabled(enabled);
        swipe.setSummary(enabled ? R.string.arkui_small_window_swipe_up_summary
                : R.string.arkui_desktop_swipe_unavailable);
        swipe.setChecked(Settings.System.getInt(requireContext().getContentResolver(),
                ARKUI_SMALL_WINDOW_SWIPE_UP, 1) != 0);
        for (String key : prefs.keySet()) {
            if (STACKED.equals(key) || ASK_AI.equals(key) || STANDARD.equals(key)) continue;
            SliderPreference row = findPreference(key);
            if (row == null) continue;
            Bundle spec = prefs.getBundle(key);
            row.setMax(spec.getInt("max"));
            row.setMin(spec.getInt("min"));
            row.setSliderIncrement(spec.getInt("step"));
            row.setUpdatesContinuously(false);
            row.setTickVisible(false);
            row.setShowSliderValue(true);
            row.setValue(spec.getInt("value"));
            if (row.getSummaryProvider() == null) {
                final String unit = spec.getString("unit", "");
                final CharSequence description = row.getSummary();
                row.setLabelFormater(value -> (int) value + unit);
                row.setSummaryProvider((Preference.SummaryProvider<SliderPreference>) bar ->
                        bar.getValue() + unit + " · " + description);
            }
            row.setOnPreferenceChangeListener(this::onLauncherChange);
        }
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.arkui_desktop_settings) {
                @Override
                protected boolean isPageSearchEnabled(Context context) {
                    return isAvailable(context);
                }
            };
}
