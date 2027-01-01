/*
 * Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.deviceinfo.aboutphone;

import android.content.Context;
import android.util.AttributeSet;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceGroup;

import com.android.settings.R;
import com.android.settingslib.widget.LayoutPreference;

/** About-page typography and spacing, including rows added asynchronously or for extra SIMs. */
public class ArkuiAboutPreferenceCategory extends PreferenceCategory {
    public ArkuiAboutPreferenceCategory(Context context) {
        this(context, null);
    }

    public ArkuiAboutPreferenceCategory(Context context, AttributeSet attrs) {
        super(context, attrs);
        setLayoutResource(R.layout.arkui_about_category);
    }

    @Override
    protected boolean onPrepareAddPreference(Preference preference) {
        if (!super.onPrepareAddPreference(preference)) {
            return false;
        }
        if (!(preference instanceof PreferenceGroup) && !(preference instanceof LayoutPreference)) {
            preference.setLayoutResource(R.layout.arkui_about_preference);
            preference.setIconSpaceReserved(false);
            preference.setSingleLineTitle(false);
        }
        return true;
    }
}
