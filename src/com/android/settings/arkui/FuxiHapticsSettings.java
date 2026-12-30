/* Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.arkui;

import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.app.settings.SettingsEnums;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.UserHandle;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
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

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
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
        findPreference("fuxi_import").setOnPreferenceClickListener(p -> {
            mImport.launch(new String[]{"application/json", "text/plain"});
            return true;
        });
        findPreference("fuxi_store").setOnPreferenceClickListener(p -> slots(true));
        findPreference("fuxi_switch_profile").setOnPreferenceClickListener(p -> slots(false));
        findPreference("fuxi_mapping").setOnPreferenceClickListener(p -> chooseApp());
        findPreference("export_patterns").setOnPreferenceClickListener(p -> {
            mExport.launch("ArkUI-fuxi-haptics.json");
            return true;
        });
        findPreference("reset_haptics").setOnPreferenceClickListener(p -> {
            mEditor = new MaterialAlertDialogBuilder(editorContext())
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

    private final ActivityResultLauncher<String> mExport = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/json"), this::writeProfile);

    private void writeProfile(Uri destination) {
        if (destination == null || !isAdded()) return;
        Context context = requireContext().getApplicationContext();
        String json = profile().exportProfile();
        com.android.settingslib.utils.ThreadUtils.postOnBackgroundThread(() -> {
            boolean success = false;
            try (OutputStream out = context.getContentResolver().openOutputStream(destination, "wt")) {
                if (out == null) throw new IOException("No output stream");
                out.write(json.getBytes(StandardCharsets.UTF_8));
                success = true;
            } catch (IOException | RuntimeException e) {
                success = false;
            }
            int message = success ? R.string.fuxi_exported : R.string.fuxi_export_error;
            com.android.settingslib.utils.ThreadUtils.postOnMainThread(() ->
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show());
        });
    }

    private void invalid() {
        Toast.makeText(requireContext(), R.string.fuxi_invalid, Toast.LENGTH_SHORT).show();
    }

    private final ActivityResultLauncher<String[]> mImport = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null || !isAdded()) return;
                android.content.ContentResolver resolver = requireContext().getContentResolver();
                com.android.settingslib.utils.ThreadUtils.postOnBackgroundThread(() -> {
                    try (java.io.InputStream in = resolver.openInputStream(uri)) {
                        if (in == null) throw new IOException();
                        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                        byte[] buffer = new byte[4096];
                        for (int n; (n = in.read(buffer)) != -1;) {
                            if (bytes.size() + n > 65536) throw new IOException();
                            bytes.write(buffer, 0, n);
                        }
                        FuxiHaptics loaded = FuxiHaptics.importProfile(
                                new String(bytes.toByteArray(), StandardCharsets.UTF_8));
                        com.android.settingslib.utils.ThreadUtils.postOnMainThread(() -> {
                            if (isResumed()) confirm(loaded);
                        });
                    } catch (Exception e) {
                        com.android.settingslib.utils.ThreadUtils.postOnMainThread(() -> {
                            if (isResumed()) invalid();
                        });
                    }
                });
            });

    private boolean applyProfile(FuxiHaptics data) {
        return savePatterns(data.settingsData()) && save(FuxiHaptics.STYLE, data.style)
                && save(FuxiHaptics.TOUCH, data.touch) && save(FuxiHaptics.KEYBOARD, data.keyboard)
                && save(FuxiHaptics.APPS, data.apps ? 1 : 0)
                && save(FuxiHaptics.ENABLED, data.enabled ? 1 : 0);
    }

    private void confirm(FuxiHaptics loaded) {
        mEditor = new MaterialAlertDialogBuilder(editorContext())
                .setTitle(R.string.fuxi_replace)
                .setMessage(getString(R.string.fuxi_haptics_touch) + " " + loaded.touch
                        + "% · " + getString(R.string.fuxi_haptics_keyboard) + " "
                        + loaded.keyboard + "%")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, which) -> {
                    FuxiHaptics old = profile();
                    if (!applyProfile(loaded)) {
                        applyProfile(old);
                        invalid();
                    }
                    refresh();
                }).show();
    }

    private boolean slots(boolean store) {
        android.content.SharedPreferences prefs = requireContext()
                .getSharedPreferences("fuxi_profiles", Context.MODE_PRIVATE);
        String[] names = new String[5];
        for (int i = 0; i < names.length; i++) {
            names[i] = (i + 1) + " · " + prefs.getString("date" + i, getString(R.string.fuxi_empty));
        }
        mEditor = new MaterialAlertDialogBuilder(editorContext())
                .setTitle(store ? R.string.fuxi_store : R.string.fuxi_switch_profile)
                .setItems(names, (d, index) -> {
                    String key = "profile" + index;
                    if (store) {
                        mEditor = new MaterialAlertDialogBuilder(editorContext())
                                .setTitle(R.string.fuxi_store).setMessage(names[index])
                                .setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton(R.string.save, (dialog, button) ->
                                        prefs.edit().putString(key, profile().exportProfile())
                                                .putString("date" + index, java.text.DateFormat
                                                        .getDateTimeInstance().format(new java.util.Date()))
                                                .apply()).show();
                    } else if (!prefs.contains(key)) {
                        Toast.makeText(requireContext(), R.string.fuxi_empty, Toast.LENGTH_SHORT).show();
                    } else {
                        try {
                            confirm(FuxiHaptics.importProfile(prefs.getString(key, "")));
                        } catch (org.json.JSONException | RuntimeException e) {
                            invalid();
                        }
                    }
                }).show();
        return true;
    }

    private boolean chooseApp() {
        android.content.pm.PackageManager pm = requireContext().getPackageManager();
        java.util.Map<String, Action> mapped = profile().mappings();
        com.android.settingslib.utils.ThreadUtils.postOnBackgroundThread(() -> {
            java.util.TreeMap<String, String> choices = new java.util.TreeMap<>();
            for (String pkg : mapped.keySet()) choices.put(pkg, pkg);
            android.content.Intent launcher = new android.content.Intent(android.content.Intent.ACTION_MAIN)
                    .addCategory(android.content.Intent.CATEGORY_LAUNCHER);
            for (android.content.pm.ResolveInfo info : pm.queryIntentActivities(launcher, 0)) {
                String pkg = info.activityInfo.packageName;
                choices.put(pkg, info.loadLabel(pm) + " · " + pkg);
            }
            com.android.settingslib.utils.ThreadUtils.postOnMainThread(() -> {
                if (!isResumed()) return;
                String[] packages = choices.keySet().toArray(new String[0]);
                String[] labels = choices.values().toArray(new String[0]);
                String[] actions = getResources().getStringArray(R.array.fuxi_actions);
                for (int i = 0; i < labels.length; i++) {
                    Action a = mapped.get(packages[i]);
                    if (a != null) labels[i] += " → " + actions[a.ordinal()];
                }
                mEditor = new MaterialAlertDialogBuilder(editorContext())
                        .setTitle(R.string.fuxi_mapping)
                        .setItems(labels, (d, i) -> chooseTarget(packages[i])).show();
            });
        });
        return true;
    }

    private void chooseTarget(String pkg) {
        java.util.ArrayList<Action> options = new java.util.ArrayList<>();
        options.add(null);
        for (Action a : Action.values()) if (!a.keyboard()) options.add(a);
        String[] labels = new String[options.size()];
        labels[0] = getString(R.string.fuxi_automatic);
        String[] titles = getResources().getStringArray(R.array.fuxi_actions);
        for (int i = 1; i < labels.length; i++) labels[i] = titles[options.get(i).ordinal()];
        mEditor = new MaterialAlertDialogBuilder(editorContext()).setTitle(pkg)
                .setSingleChoiceItems(labels, options.indexOf(profile().mappings().get(pkg)),
                        (dialog, i) -> {
                            try {
                                if (savePatterns(profile().mapApp(pkg, options.get(i)))) {
                                    dialog.dismiss();
                                    refresh();
                                }
                            } catch (org.json.JSONException e) {
                                invalid();
                            }
                        }).show();
    }

    private Context editorContext() {
        return new android.view.ContextThemeWrapper(requireContext(), R.style.FuxiHapticEditorTheme);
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
                mEditor = new FuxiPatternEditor(editorContext()).show(p.getTitle(), profile(),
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
            String mode = p.durationMs == 0 ? waves[p.wave - 1] : getString(R.string.fuxi_timed);
            if (p.wave >= 9) {
                row.setSummary(p.count == 1 ? mode : mode + " · "
                        + getString(R.string.fuxi_native_repeat, p.count, p.gap));
                return;
            }
            if (p.custom()) {
                row.setSummary(getString(R.string.fuxi_curve_summary, p.count, p.totalMs()));
                return;
            }
            row.setSummary(getString(R.string.fuxi_pattern_summary, mode, p.strength, p.count)
                    + " · " + getString(R.string.fuxi_time_summary, p.pulseMs(), p.totalMs()));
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
