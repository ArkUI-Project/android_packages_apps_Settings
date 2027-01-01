/*
 * Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.arkui;

import android.content.Context;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;

/** Entry controller for ArkUI Special features on the Settings homepage. */
public class ArkuiFeaturesPreferenceController extends BasePreferenceController {
    public ArkuiFeaturesPreferenceController(Context context, String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public CharSequence getSummary() {
        return mContext.getText(R.string.arkui_features_summary);
    }
}
