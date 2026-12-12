/*
 * Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.deviceinfo.firmwareversion

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemProperties
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.PreferenceSummaryProvider

/** Shared by the Catalyst and XML versions of the firmware screen. */
class PhhTreblePreference :
    PreferenceMetadata, PreferenceAvailabilityProvider, PreferenceSummaryProvider {
    override val key = "arkui_phh_treble"
    override val title = R.string.arkui_phh_treble_title
    override val indexable = false

    override fun intent(context: Context): Intent? {
        if (!SystemProperties.getBoolean("ro.arkui.gsi.phh", false)) return null
        val intent = Intent(Intent.ACTION_MAIN)
            .setClassName("me.phh.treble.app", "me.phh.treble.app.SettingsActivity")
        val info = context.packageManager.resolveActivity(intent, PackageManager.MATCH_SYSTEM_ONLY)
        return intent.takeIf { info?.activityInfo?.exported == true }
    }

    override fun isAvailable(context: Context) = intent(context) != null

    override fun getSummary(context: Context): CharSequence? =
        when (SystemProperties.get("ro.arkui.gsi.variant")) {
            "gms" -> context.getString(R.string.arkui_phh_treble_gms)
            "vanilla" -> context.getString(R.string.arkui_phh_treble_vanilla)
            else -> null
        }
}

class PhhTreblePreferenceController(context: Context, key: String) :
    BasePreferenceController(context, key) {
    private val tile = PhhTreblePreference()

    override fun getAvailabilityStatus() =
        if (tile.isAvailable(mContext)) AVAILABLE else UNSUPPORTED_ON_DEVICE

    override fun getSummary() = tile.getSummary(mContext)

    override fun updateState(preference: Preference) {
        super.updateState(preference)
        preference.intent = tile.intent(mContext)
        preference.isVisible = preference.intent != null
    }
}
