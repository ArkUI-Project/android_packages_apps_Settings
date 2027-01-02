/* Copyright (C) 2026 The ArkUI Project; SPDX-License-Identifier: Apache-2.0 */
package com.android.settings.arkui.personalization;

import static android.view.CrossWindowBlurListeners.CROSS_WINDOW_BLUR_SUPPORTED;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.os.UserManager;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.TogglePreferenceController;
import com.android.settingslib.core.lifecycle.LifecycleObserver;
import com.android.settingslib.core.lifecycle.events.OnStart;
import com.android.settingslib.core.lifecycle.events.OnStop;

/** Toggles miuix-inspired advanced glass material across all system blur surfaces. */
public final class ArkuiAdvancedMaterialPreferenceController extends TogglePreferenceController
        implements LifecycleObserver, OnStart, OnStop {
    private Preference mPreference;
    private final ContentObserver mObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange) {
            if (mPreference != null) {
                updateState(mPreference);
            }
        }
    };

    public ArkuiAdvancedMaterialPreferenceController(@NonNull Context context, @NonNull String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        if (!CROSS_WINDOW_BLUR_SUPPORTED) {
            return UNSUPPORTED_ON_DEVICE;
        }
        final UserManager userManager = mContext.getSystemService(UserManager.class);
        if (userManager == null || !userManager.isAdminUser()) {
            return DISABLED_FOR_USER;
        }
        return isWindowBlurDisabled() ? DISABLED_DEPENDENT_SETTING : AVAILABLE;
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);
        mPreference = screen.findPreference(getPreferenceKey());
    }

    @Override
    public void updateState(Preference preference) {
        super.updateState(preference);
        if (preference != null) {
            preference.setEnabled(getAvailabilityStatus() == AVAILABLE);
        }
    }

    @Override
    public boolean isChecked() {
        return !isWindowBlurDisabled() && Settings.Global.getInt(
                mContext.getContentResolver(), Settings.Global.ARKUI_ADVANCED_MATERIAL, 1) != 0;
    }

    @Override
    public boolean setChecked(boolean isChecked) {
        if (getAvailabilityStatus() != AVAILABLE) {
            return false;
        }
        return Settings.Global.putInt(mContext.getContentResolver(),
                Settings.Global.ARKUI_ADVANCED_MATERIAL, isChecked ? 1 : 0);
    }

    @Override
    public void onStart() {
        final ContentResolver resolver = mContext.getContentResolver();
        resolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ARKUI_ADVANCED_MATERIAL), false, mObserver);
        resolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.DISABLE_WINDOW_BLURS), false, mObserver);
        if (mPreference != null) {
            updateState(mPreference);
        }
    }

    @Override
    public void onStop() {
        mContext.getContentResolver().unregisterContentObserver(mObserver);
    }

    @Override
    public int getSliceHighlightMenuRes() {
        return R.string.menu_key_display;
    }

    private boolean isWindowBlurDisabled() {
        return Settings.Global.getInt(
                mContext.getContentResolver(), Settings.Global.DISABLE_WINDOW_BLURS, 0) == 1;
    }
}
