/* Copyright (C) 2026 The ArkUI Project; SPDX-License-Identifier: Apache-2.0 */
package com.android.settings.arkui;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.UserManager;
import com.android.settings.core.BasePreferenceController;

public final class AssistantPreferenceController extends BasePreferenceController {
    public static final String PACKAGE = "org.arkui.assistant";

    // ArkAI confirms removal for the current user and stops its active sessions first.
    public static Intent removalIntent() {
        return new Intent("org.arkui.assistant.REMOVE").setPackage(PACKAGE);
    }

    public AssistantPreferenceController(Context context, String key) { super(context, key); }
    @Override public int getAvailabilityStatus() {
        return isSupported(mContext) ? AVAILABLE : UNSUPPORTED_ON_DEVICE;
    }

    static boolean isSupported(Context context) {
        return !context.getSystemService(UserManager.class).isManagedProfile()
                && context.getPackageManager().resolveActivity(new Intent().setComponent(new ComponentName(
                        PACKAGE, PACKAGE + ".AssistantSettingsActivity")), 0) != null;
    }
}
