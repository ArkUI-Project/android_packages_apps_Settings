/* Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.arkui;

import android.app.AlertDialog;
import android.app.settings.SettingsEnums;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.os.UserHandle;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.widget.Toast;

import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.TwoStatePreference;

import com.android.internal.arkui.FuxiHaptics.Action;
import com.android.internal.arkui.FuxiHaptics.Pattern;
import com.android.internal.arkui.FuxiHaptics;
import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settingslib.widget.SliderPreference;

import java.util.EnumMap;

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
        addPatterns();
        findPreference("copy_patterns").setOnPreferenceClickListener(p -> {
            requireContext().getSystemService(ClipboardManager.class).setPrimaryClip(
                    ClipData.newPlainText("ArkUI fuxi", profile().exportProfile()));
            return true;
        });
        findPreference("reset_haptics").setOnPreferenceClickListener(p -> {
            mEditor = new AlertDialog.Builder(requireContext())
                    .setTitle(R.string.fuxi_haptics_reset)
                    .setMessage(R.string.fuxi_reset_warning)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                        if (!savePatterns(null)) return;
                        save(FuxiHaptics.TOUCH, FuxiHaptics.DEFAULT_TOUCH);
                        save(FuxiHaptics.KEYBOARD, FuxiHaptics.DEFAULT_KEYBOARD);
                        save(FuxiHaptics.STYLE, 0);
                        save(FuxiHaptics.APPS, 1);
                        save(FuxiHaptics.ENABLED, 1);
                        refresh();
                    }).show();
            return true;
        });
    }

    private AlertDialog mEditor;
    private final EnumMap<Action, Preference> mRows = new EnumMap<>(Action.class);

    private void addPatterns() {
        String[] labels = getResources().getStringArray(R.array.fuxi_actions);
        PreferenceCategory group = null;
        for (Action action : Action.values()) {
            if (group == null || action == Action.KEYBOARD_TAP || action == Action.WECHAT) {
                group = new PreferenceCategory(getPreferenceScreen().getContext());
                group.setTitle(action.pkg != null ? R.string.fuxi_app_group
                        : action.keyboard() ? R.string.fuxi_key_group : R.string.fuxi_system_group);
                getPreferenceScreen().addPreference(group);
            }
            Preference row = new Preference(group.getContext());
            row.setKey("fuxi_pattern_" + action.name());
            row.setPersistent(false);
            row.setTitle(labels[action.ordinal()]);
            row.setOnPreferenceClickListener(p -> {
                mEditor = new FuxiPatternEditor(requireContext()).show(p.getTitle(), profile(),
                        action, value -> {
                            if (!savePatterns(profile().withChange(action, value))) return false;
                            refresh();
                            return true;
                        });
                return true;
            });
            group.addPreference(row);
            mRows.put(action, row);
        }
    }

    private boolean savePatterns(String json) {
        if (Settings.Secure.putString(requireContext().getContentResolver(),
                FuxiHaptics.OVERRIDES, json)) return true;
        Toast.makeText(requireContext(), R.string.fuxi_write_failed, Toast.LENGTH_SHORT).show();
        return false;
    }

    private void refreshRows(FuxiHaptics profile) {
        String[] waves = getResources().getStringArray(R.array.fuxi_waves);
        mRows.forEach((action, row) -> {
            Pattern p = profile.get(action);
            row.setEnabled(profile.enabled && (action.pkg == null || profile.apps));
            row.setSummary(getString(R.string.fuxi_pattern_summary, waves[p.wave - 1],
                    p.strength, p.count));
        });
    }

    @Override
    public void onDestroyView() {
        if (mEditor != null) {
            mEditor.dismiss();
            mEditor = null;
        }
        super.onDestroyView();
    }

    private boolean save(String key, int value) {
        boolean saved = Settings.Secure.putInt(requireContext().getContentResolver(), key, value);
        if (saved && !mRows.isEmpty() && !FuxiHaptics.TOUCH.equals(key)
                && !FuxiHaptics.KEYBOARD.equals(key)) refreshRows(profile());
        return saved;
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
        refreshRows(profile);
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
