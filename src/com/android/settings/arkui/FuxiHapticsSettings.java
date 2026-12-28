/* Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.arkui;

import android.app.settings.SettingsEnums;
import android.os.Bundle;
import android.os.UserHandle;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;

import androidx.preference.ListPreference;
import androidx.preference.TwoStatePreference;

import com.android.internal.arkui.FuxiHaptics;
import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settingslib.widget.SliderPreference;

public final class FuxiHapticsSettings extends DashboardFragment {
    @Override public int getMetricsCategory() { return SettingsEnums.SETTINGS_SYSTEM_CATEGORY; }
    @Override protected String getLogTag() { return "FuxiHaptics"; }
    @Override protected int getPreferenceScreenResId() { return R.xml.fuxi_haptics; }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        if (!FuxiHapticsPreferenceController.available(requireContext())) {
            finish();
            return;
        }
        bindSwitch(FuxiHaptics.ENABLED);
        bindSwitch(FuxiHaptics.APPS);
        bindSlider(FuxiHaptics.TOUCH, R.string.fuxi_haptics_touch);
        bindSlider(FuxiHaptics.KEYBOARD, R.string.fuxi_haptics_keyboard);
        ListPreference style = findPreference(FuxiHaptics.STYLE);
        style.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());
        style.setOnPreferenceChangeListener((p, value) ->
                save(p.getKey(), Integer.parseInt((String) value)));
        findPreference("preview_touch").setOnPreferenceClickListener(p -> preview(false));
        findPreference("preview_keyboard").setOnPreferenceClickListener(p -> preview(true));
        findPreference("reset_haptics").setOnPreferenceClickListener(p -> {
            save(FuxiHaptics.TOUCH, FuxiHaptics.DEFAULT_TOUCH);
            save(FuxiHaptics.KEYBOARD, FuxiHaptics.DEFAULT_KEYBOARD);
            save(FuxiHaptics.STYLE, 0);
            save(FuxiHaptics.APPS, 1);
            save(FuxiHaptics.ENABLED, 1);
            refresh();
            return true;
        });
    }

    private boolean save(String key, int value) {
        return Settings.Secure.putInt(requireContext().getContentResolver(), key, value);
    }

    private void bindSwitch(String key) {
        findPreference(key).setOnPreferenceChangeListener((p, value) ->
                save(key, (Boolean) value ? 1 : 0));
    }

    private void bindSlider(String key, int title) {
        SliderPreference slider = findPreference(key);
        slider.setMin(10);
        slider.setMax(100);
        slider.setSliderIncrement(5);
        slider.setUpdatesContinuously(false);
        slider.setShowSliderValue(true);
        slider.setSliderContentDescription(getString(title));
        slider.setLabelFormater(value -> Math.round(value) + "%");
        slider.setOnPreferenceChangeListener((p, value) -> save(key, (Integer) value));
    }

    @Override
    public void onResume() {
        super.onResume();
        if (FuxiHapticsPreferenceController.available(requireContext())) refresh();
    }

    private FuxiHaptics profile() {
        return new FuxiHaptics(requireContext().getContentResolver(), UserHandle.myUserId());
    }

    private void refresh() {
        FuxiHaptics profile = profile();
        ((TwoStatePreference) findPreference(FuxiHaptics.ENABLED)).setChecked(profile.enabled);
        ((TwoStatePreference) findPreference(FuxiHaptics.APPS)).setChecked(profile.apps);
        ((ListPreference) findPreference(FuxiHaptics.STYLE)).setValue(String.valueOf(profile.style));
        ((SliderPreference) findPreference(FuxiHaptics.TOUCH)).setValue(profile.touch);
        ((SliderPreference) findPreference(FuxiHaptics.KEYBOARD)).setValue(profile.keyboard);
    }

    private boolean preview(boolean keyboard) {
        FuxiHaptics profile = profile();
        if (!profile.enabled) return true;
        int constant = keyboard ? HapticFeedbackConstants.KEYBOARD_TAP
                : HapticFeedbackConstants.TOGGLE_ON;
        int usage = keyboard ? VibrationAttributes.USAGE_IME_FEEDBACK
                : VibrationAttributes.USAGE_TOUCH;
        VibrationEffect effect = profile.feedback(constant,
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK));
        requireContext().getSystemService(Vibrator.class).vibrate(effect,
                VibrationAttributes.createForUsage(usage));
        return true;
    }
}
