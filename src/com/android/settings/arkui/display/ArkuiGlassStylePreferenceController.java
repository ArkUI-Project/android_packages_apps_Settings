/*
 * Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.arkui.display;

import static android.view.CrossWindowBlurListeners.CROSS_WINDOW_BLUR_SUPPORTED;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.os.UserManager;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;

/** How clear or frosted the system's glass looks. BlurController hands the choice to the compositor. */
public final class ArkuiGlassStylePreferenceController extends BasePreferenceController
        implements Preference.OnPreferenceChangeListener, DefaultLifecycleObserver {
    private static final String SETTING_MATERIAL = "arkui_advanced_material";
    private static final String SETTING_STYLE = "arkui_advanced_material_style";
    private static final int STYLE_STANDARD = 1;

    private Preference mPreference;

    private final ContentObserver mObserver =
            new ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    if (mPreference != null) {
                        updateState(mPreference);
                    }
                }
            };

    public ArkuiGlassStylePreferenceController(@NonNull Context context, @NonNull String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        if (!CROSS_WINDOW_BLUR_SUPPORTED) {
            return UNSUPPORTED_ON_DEVICE;
        }
        final UserManager userManager = mContext.getSystemService(UserManager.class);
        return userManager != null && userManager.isAdminUser() ? AVAILABLE : DISABLED_FOR_USER;
    }

    @Override
    public void displayPreference(@NonNull PreferenceScreen screen) {
        super.displayPreference(screen);
        mPreference = screen.findPreference(getPreferenceKey());
    }

    @Override
    public void updateState(Preference preference) {
        if (!(preference instanceof ListPreference list)) {
            return;
        }
        final ContentResolver resolver = mContext.getContentResolver();
        list.setValue(Integer.toString(
                Settings.Global.getInt(resolver, SETTING_STYLE, STYLE_STANDARD)));
        if (list.getEntry() == null) {
            list.setValue(Integer.toString(STYLE_STANDARD));
        }
        final boolean blurOff =
                Settings.Global.getInt(resolver, Settings.Global.DISABLE_WINDOW_BLURS, 0) != 0;
        final boolean on = !blurOff && Settings.Global.getInt(resolver, SETTING_MATERIAL, 1) != 0;
        list.setEnabled(on);
        list.setSummary(on ? list.getEntry()
                : mContext.getText(R.string.arkui_glass_style_unavailable));
    }

    @Override
    public boolean onPreferenceChange(@NonNull Preference preference, Object newValue) {
        Settings.Global.putInt(mContext.getContentResolver(), SETTING_STYLE,
                Integer.parseInt((String) newValue));
        updateState(preference);
        return true;
    }

    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        final ContentResolver resolver = mContext.getContentResolver();
        for (String key : new String[] {
                SETTING_MATERIAL, SETTING_STYLE, Settings.Global.DISABLE_WINDOW_BLURS}) {
            resolver.registerContentObserver(Settings.Global.getUriFor(key), false, mObserver);
        }
    }

    @Override
    public void onStop(@NonNull LifecycleOwner owner) {
        mContext.getContentResolver().unregisterContentObserver(mObserver);
    }
}
