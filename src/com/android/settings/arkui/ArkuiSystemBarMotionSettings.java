/* Copyright (C) 2026 The ArkUI Project; SPDX-License-Identifier: Apache-2.0 */
package com.android.settings.arkui;

import android.app.settings.SettingsEnums;
import android.content.Context;
import android.database.ContentObserver;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.UserManager;
import android.provider.Settings;

import androidx.preference.TwoStatePreference;

import com.android.internal.arkui.SystemBarFollowSettings;
import com.android.internal.inputmethod.ImeVoiceProtocol;
import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;
import com.android.settingslib.widget.SliderPreference;

@SearchIndexable
public class ArkuiSystemBarMotionSettings extends DashboardFragment {
    private final ContentObserver mObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override public void onChange(boolean selfChange) { if (isAdded()) refresh(); }
    };
    private static final String HEIGHT = Settings.Secure.ARKUI_IME_BAR_HEIGHT;
    private static final String HIDE_IME_BAR = Settings.Secure.ARKUI_HIDE_IME_BAR;
    private static final String NAVIGATION_FOLLOW = Settings.System.ARKUI_NAVIGATION_BAR_FOLLOW;
    private static final String NAVIGATION_FADE = Settings.System.ARKUI_NAVIGATION_BAR_FADE;
    private static final String[] KEYS = {NAVIGATION_FOLLOW, NAVIGATION_FADE};

    @Override public int getMetricsCategory() { return SettingsEnums.SETTINGS_SYSTEM_CATEGORY; }
    @Override protected String getLogTag() { return "ArkuiSystemBarMotion"; }
    @Override protected int getPreferenceScreenResId() { return R.xml.arkui_system_bar_motion; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        SliderPreference height = findPreference(HEIGHT);
        height.setMin(ImeVoiceProtocol.MIN_HEIGHT_DP);
        height.setMax(ImeVoiceProtocol.MAX_HEIGHT_DP);
        height.setSliderIncrement(1);
        height.setUpdatesContinuously(false);
        height.setShowSliderValue(true);
        height.setSliderContentDescription(getString(R.string.arkui_ime_bar_height_title));
        height.setLabelFormater(value -> getString(R.string.arkui_ime_bar_height_value,
                Math.round(value)));
        height.setOnPreferenceChangeListener((preference, value) ->
                Settings.Secure.putInt(requireContext().getContentResolver(), HEIGHT, (Integer) value));
        findPreference(HIDE_IME_BAR).setOnPreferenceChangeListener((preference, value) ->
                Settings.Secure.putInt(requireContext().getContentResolver(), HIDE_IME_BAR,
                        (Boolean) value ? 1 : 0));
        findPreference(NAVIGATION_FOLLOW).setOnPreferenceChangeListener((preference, value) ->
                Settings.System.putInt(requireContext().getContentResolver(), NAVIGATION_FOLLOW,
                        (Boolean) value ? 1 : 0));
        SliderPreference fade = findPreference(NAVIGATION_FADE);
        fade.setMin(200); fade.setMax(1200); fade.setSliderIncrement(20);
        fade.setShowSliderValue(true); fade.setUpdatesContinuously(false);
        fade.setSliderContentDescription(getString(R.string.arkui_navigation_bar_fade_title));
        fade.setLabelFormater(value -> getString(R.string.arkui_navigation_bar_fade_value, Math.round(value)));
        fade.setOnPreferenceChangeListener((preference, value) ->
                Settings.System.putInt(requireContext().getContentResolver(), NAVIGATION_FADE, (Integer) value));
    }

    @Override public void onResume() {
        super.onResume();
        if (!available(requireContext())) { finish(); return; }
        for (String key : KEYS) requireContext().getContentResolver().registerContentObserver(
                Settings.System.getUriFor(key), false, mObserver);
        requireContext().getContentResolver().registerContentObserver(
                Settings.Secure.getUriFor(HIDE_IME_BAR), false, mObserver);
        requireContext().getContentResolver().registerContentObserver(
                Settings.Secure.getUriFor(HEIGHT), false, mObserver);
        refresh();
    }

    @Override public void onPause() {
        requireContext().getContentResolver().unregisterContentObserver(mObserver);
        super.onPause();
    }

    private void refresh() {
        var resolver = requireContext().getContentResolver();
        boolean gestures = SystemBarFollowSettings.isGestureNavigation(requireContext());
        TwoStatePreference hideBar = findPreference(HIDE_IME_BAR);
        hideBar.setEnabled(gestures);
        hideBar.setChecked(gestures && Settings.Secure.getInt(resolver, HIDE_IME_BAR, 0) != 0);
        hideBar.setSummary(gestures ? R.string.arkui_hide_ime_bar_summary
                : R.string.arkui_navigation_bar_follow_requires_gestures);
        SliderPreference height = findPreference(HEIGHT);
        height.setEnabled(gestures && !hideBar.isChecked());
        height.setValue(Settings.Secure.getInt(resolver, HEIGHT, ImeVoiceProtocol.DEFAULT_HEIGHT_DP));
        height.setSummary(getString(R.string.arkui_ime_bar_height_value, height.getValue()));
        boolean enabled = Settings.System.getInt(resolver, NAVIGATION_FOLLOW,
                SystemBarFollowSettings.DEFAULT_NAVIGATION_BAR_FOLLOW) != 0;
        TwoStatePreference toggle = findPreference(NAVIGATION_FOLLOW);
        toggle.setChecked(enabled);
        toggle.setEnabled(gestures);
        toggle.setSummary(gestures ? R.string.arkui_navigation_bar_follow_summary
                : R.string.arkui_navigation_bar_follow_requires_gestures);
        SliderPreference fade = findPreference(NAVIGATION_FADE);
        int duration = SystemBarFollowSettings.fadeDuration(requireContext(),
                android.os.UserHandle.myUserId());
        fade.setValue(duration); fade.setSummary(getString(R.string.arkui_navigation_bar_fade_value, duration));
        fade.setEnabled(gestures && enabled);
    }

    private static boolean available(Context context) {
        return !context.getSystemService(UserManager.class).isManagedProfile();
    }
    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.arkui_system_bar_motion) {
                @Override protected boolean isPageSearchEnabled(Context context) { return available(context); }
            };
}
