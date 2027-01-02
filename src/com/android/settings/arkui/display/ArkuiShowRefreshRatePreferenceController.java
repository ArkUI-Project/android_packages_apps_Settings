/*
 * Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.arkui.display;

import android.content.Context;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.ServiceManager;
import android.util.Log;

import androidx.annotation.NonNull;

import com.android.settings.R;
import com.android.settings.core.TogglePreferenceController;

/** Shows the rate the screen is running at in a corner, until the switch or the phone is turned off. */
public final class ArkuiShowRefreshRatePreferenceController extends TogglePreferenceController {
    private static final String TAG = "ArkuiShowRefreshRate";
    private static final String COMPOSER_INTERFACE = "android.ui.ISurfaceComposer";
    private static final int CODE_SHOW_REFRESH_RATE = 1034;
    private static final int VALUE_OFF = 0;
    private static final int VALUE_ON = 1;
    private static final int VALUE_QUERY = 2;

    public ArkuiShowRefreshRatePreferenceController(@NonNull Context context,
            @NonNull String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public boolean isChecked() {
        return callComposer(VALUE_QUERY);
    }

    @Override
    public boolean setChecked(boolean isChecked) {
        callComposer(isChecked ? VALUE_ON : VALUE_OFF);
        return true;
    }

    private static boolean callComposer(int value) {
        final IBinder composer = ServiceManager.getService("SurfaceFlinger");
        if (composer == null) {
            return false;
        }
        final Parcel data = Parcel.obtain();
        final Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(COMPOSER_INTERFACE);
            data.writeInt(value);
            composer.transact(CODE_SHOW_REFRESH_RATE, data, reply, 0 /* flags */);
            return value == VALUE_QUERY && reply.readBoolean();
        } catch (RemoteException e) {
            Log.w(TAG, "The compositor did not answer", e);
            return false;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    @Override
    public int getSliceHighlightMenuRes() {
        return R.string.menu_key_display;
    }
}
