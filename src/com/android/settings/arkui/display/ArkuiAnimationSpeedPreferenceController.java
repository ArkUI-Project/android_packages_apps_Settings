/*
 * Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.arkui.display;

import android.content.Context;
import android.os.RemoteException;
import android.os.ServiceManager;
import android.util.Log;
import android.view.IWindowManager;

import androidx.annotation.NonNull;
import androidx.preference.ListPreference;
import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;

/** One speed for the animations of windows, transitions and apps. */
public final class ArkuiAnimationSpeedPreferenceController extends BasePreferenceController
        implements Preference.OnPreferenceChangeListener {
    private static final String TAG = "ArkuiAnimationSpeed";
    /** Window, transition and animator scale, see WindowManagerService. */
    private static final int SCALE_COUNT = 3;
    private static final int ANIMATOR_SCALE = 2;
    private static final float TOLERANCE = 0.01f;

    private final IWindowManager mWindowManager =
            IWindowManager.Stub.asInterface(ServiceManager.getService(Context.WINDOW_SERVICE));

    public ArkuiAnimationSpeedPreferenceController(@NonNull Context context,
            @NonNull String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public void updateState(Preference preference) {
        if (!(preference instanceof ListPreference list)) {
            return;
        }
        float scale = 1f;
        try {
            scale = mWindowManager.getAnimationScale(ANIMATOR_SCALE);
        } catch (RemoteException e) {
            Log.w(TAG, "The animation scale is unknown", e);
        }
        list.setValue(null);
        for (CharSequence value : list.getEntryValues()) {
            if (Math.abs(Float.parseFloat(value.toString()) - scale) < TOLERANCE) {
                list.setValue(value.toString());
            }
        }
        if (scale == 0f) {
            // Turned off by "Remove animations" in the accessibility settings.
            list.setSummary(R.string.arkui_animation_speed_off);
        } else if (list.getEntry() != null) {
            list.setSummary(list.getEntry());
        } else {
            list.setSummary(mContext.getString(R.string.arkui_animation_speed_custom, scale));
        }
    }

    @Override
    public boolean onPreferenceChange(@NonNull Preference preference, Object newValue) {
        final float scale = Float.parseFloat((String) newValue);
        try {
            for (int which = 0; which < SCALE_COUNT; which++) {
                mWindowManager.setAnimationScale(which, scale);
            }
        } catch (RemoteException e) {
            Log.w(TAG, "The animation scale was not changed", e);
            return false;
        }
        updateState(preference);
        return true;
    }
}
