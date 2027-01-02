/*
 * Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.arkui.display;

import static android.provider.Settings.System.MIN_REFRESH_RATE;
import static android.provider.Settings.System.PEAK_REFRESH_RATE;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Display;

import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * One choice for the screen's refresh rate: adaptive, always the highest rate, or a lower limit.
 *
 * <p>The system keeps a lower and an upper limit. Offering both would allow contradicting values,
 * so every choice here writes the pair.
 */
public final class ArkuiRefreshRatePreferenceController extends BasePreferenceController
        implements Preference.OnPreferenceChangeListener, DefaultLifecycleObserver {
    private static final String VALUE_ADAPTIVE = "adaptive";
    private static final String VALUE_ALWAYS_HIGHEST = "highest";
    private static final int LOWEST_OFFERED_RATE = 60;

    /** Rates the screen supports at its current size, from high to low. */
    private final List<Integer> mRates = new ArrayList<>();
    private ListPreference mPreference;

    private final ContentObserver mObserver =
            new ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    if (mPreference != null) {
                        updateState(mPreference);
                    }
                }
            };

    public ArkuiRefreshRatePreferenceController(@NonNull Context context, @NonNull String key) {
        super(context, key);
        final Display display = context.getSystemService(DisplayManager.class)
                .getDisplay(Display.DEFAULT_DISPLAY);
        if (display == null) {
            return;
        }
        final Display.Mode current = display.getMode();
        final TreeSet<Integer> rates = new TreeSet<>();
        for (Display.Mode mode : display.getSupportedModes()) {
            final int rate = Math.round(mode.getRefreshRate());
            if (rate >= LOWEST_OFFERED_RATE
                    && mode.getPhysicalWidth() == current.getPhysicalWidth()
                    && mode.getPhysicalHeight() == current.getPhysicalHeight()) {
                rates.add(rate);
            }
        }
        mRates.addAll(rates.descendingSet());
    }

    @Override
    public int getAvailabilityStatus() {
        return mRates.size() > 1 ? AVAILABLE : UNSUPPORTED_ON_DEVICE;
    }

    @Override
    public void displayPreference(@NonNull PreferenceScreen screen) {
        super.displayPreference(screen);
        mPreference = screen.findPreference(getPreferenceKey());
        if (mPreference == null || mRates.size() < 2) {
            return;
        }
        final List<String> entries = new ArrayList<>();
        final List<String> values = new ArrayList<>();
        entries.add(mContext.getString(R.string.arkui_refresh_rate_adaptive, mRates.get(0)));
        values.add(VALUE_ADAPTIVE);
        entries.add(mContext.getString(R.string.arkui_refresh_rate_always, mRates.get(0)));
        values.add(VALUE_ALWAYS_HIGHEST);
        for (int rate : mRates.subList(1, mRates.size())) {
            entries.add(mContext.getString(rate == mRates.get(mRates.size() - 1)
                    ? R.string.arkui_refresh_rate_limit_saving
                    : R.string.arkui_refresh_rate_limit, rate));
            values.add(Integer.toString(rate));
        }
        mPreference.setEntries(entries.toArray(new String[0]));
        mPreference.setEntryValues(values.toArray(new String[0]));
    }

    @Override
    public void updateState(Preference preference) {
        if (!(preference instanceof ListPreference list) || list.getEntries() == null) {
            return;
        }
        list.setValue(getCurrentValue());
        final CharSequence entry = list.getEntry();
        final boolean saving = mContext.getSystemService(PowerManager.class).isPowerSaveMode();
        list.setSummary(saving
                ? mContext.getString(R.string.arkui_refresh_rate_battery_saver, entry) : entry);
    }

    private String getCurrentValue() {
        final ContentResolver resolver = mContext.getContentResolver();
        final int highest = mRates.get(0);
        if (Settings.System.getFloat(resolver, MIN_REFRESH_RATE, 0f) > highest - 1) {
            return VALUE_ALWAYS_HIGHEST;
        }
        final float limit = Settings.System.getFloat(resolver, PEAK_REFRESH_RATE,
                Float.POSITIVE_INFINITY);
        if (limit > highest - 1) {
            return VALUE_ADAPTIVE;
        }
        for (int rate : mRates) {
            if (limit > rate - 1) {
                return Integer.toString(rate);
            }
        }
        return Integer.toString(mRates.get(mRates.size() - 1));
    }

    @Override
    public boolean onPreferenceChange(@NonNull Preference preference, Object newValue) {
        final ContentResolver resolver = mContext.getContentResolver();
        final String value = (String) newValue;
        // Null returns the setting to the default of the device.
        String min = null;
        String peak = null;
        if (VALUE_ALWAYS_HIGHEST.equals(value)) {
            min = Float.toString(Float.POSITIVE_INFINITY);
            peak = min;
        } else if (!VALUE_ADAPTIVE.equals(value)) {
            peak = Float.toString(Integer.parseInt(value));
        }
        // The lower limit goes first, so that it never lies above the upper one.
        Settings.System.putString(resolver, MIN_REFRESH_RATE, min);
        Settings.System.putString(resolver, PEAK_REFRESH_RATE, peak);
        updateState(preference);
        return true;
    }

    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        final ContentResolver resolver = mContext.getContentResolver();
        resolver.registerContentObserver(
                Settings.System.getUriFor(MIN_REFRESH_RATE), false, mObserver);
        resolver.registerContentObserver(
                Settings.System.getUriFor(PEAK_REFRESH_RATE), false, mObserver);
        resolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.LOW_POWER_MODE), false, mObserver);
    }

    @Override
    public void onStop(@NonNull LifecycleOwner owner) {
        mContext.getContentResolver().unregisterContentObserver(mObserver);
    }
}
