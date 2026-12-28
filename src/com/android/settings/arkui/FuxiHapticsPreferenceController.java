/* Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.arkui;

import android.content.Context;
import android.os.UserManager;
import android.os.Vibrator;

import com.android.internal.arkui.FuxiHaptics;
import com.android.settings.core.BasePreferenceController;

public final class FuxiHapticsPreferenceController extends BasePreferenceController {
    public FuxiHapticsPreferenceController(Context context, String key) {
        super(context, key);
    }

    static boolean available(Context context) {
        if (!FuxiHaptics.SUPPORTED || context.getSystemService(UserManager.class).isManagedProfile()) {
            return false;
        }
        Vibrator vibrator = context.getSystemService(Vibrator.class);
        return vibrator != null && FuxiHaptics.hasWaveforms(vibrator.getInfo());
    }

    @Override
    public int getAvailabilityStatus() {
        return available(mContext) ? AVAILABLE : UNSUPPORTED_ON_DEVICE;
    }
}
