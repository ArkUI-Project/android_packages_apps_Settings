/* Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.arkui;

import android.app.AlertDialog;
import android.content.Context;
import android.os.VibrationAttributes;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import com.android.internal.arkui.FuxiHaptics;
import com.android.internal.arkui.FuxiHaptics.Action;
import com.android.internal.arkui.FuxiHaptics.Pattern;
import com.android.settings.R;

import java.util.function.Predicate;

final class FuxiPatternEditor {
    private final Context mContext;
    private final LinearLayout mBody;
    private final Spinner mWave;
    private final SeekBar mStrength;
    private final RadioGroup mCount;
    private final LinearLayout mRepeat;
    private final SeekBar mGap;
    private final SeekBar mDecay;
    private final TextView mSummary;
    private int mMaster;

    FuxiPatternEditor(Context context) {
        mContext = context;
        mBody = column();
        mBody.setPadding(dp(20), dp(8), dp(20), dp(8));
        label(mBody, R.string.fuxi_wave);
        mWave = new Spinner(context);
        mWave.setContentDescription(context.getString(R.string.fuxi_wave));
        mWave.setMinimumHeight(dp(48));
        ArrayAdapter<CharSequence> choices = ArrayAdapter.createFromResource(context,
                R.array.fuxi_waves, android.R.layout.simple_spinner_item);
        choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        mWave.setAdapter(choices);
        mBody.addView(mWave);
        mStrength = slider(mBody, R.string.fuxi_strength, 5, 100);
        label(mBody, R.string.fuxi_count);
        mCount = new RadioGroup(context);
        mCount.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 1; i <= 4; i++) {
            RadioButton option = new RadioButton(context);
            option.setId(View.generateViewId());
            option.setText(String.valueOf(i));
            option.setContentDescription(context.getString(R.string.fuxi_pulses, i));
            option.setMinWidth(dp(48));
            option.setMinHeight(dp(48));
            mCount.addView(option, new RadioGroup.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        mBody.addView(mCount);
        mRepeat = column();
        mBody.addView(mRepeat);
        mGap = slider(mRepeat, R.string.fuxi_gap, 10, 100);
        mDecay = slider(mRepeat, R.string.fuxi_decay, 0, 75);
        mSummary = label(mBody, R.string.fuxi_preview);
        mSummary.setPadding(0, dp(8), 0, dp(8));
    }

    private int dp(int value) {
        return Math.round(value * mContext.getResources().getDisplayMetrics().density);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(mContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView label(LinearLayout parent, int title) {
        TextView text = new TextView(mContext);
        text.setText(title);
        parent.addView(text);
        return text;
    }

    private SeekBar slider(LinearLayout parent, int title, int min, int max) {
        TextView text = label(parent, title);
        LinearLayout row = new LinearLayout(mContext);
        row.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(row);
        SeekBar bar = new SeekBar(mContext);
        bar.setId(View.generateViewId());
        text.setLabelFor(bar.getId());
        bar.setMin(min);
        bar.setMax(max);
        bar.setKeyProgressIncrement(1);
        bar.setMinimumHeight(dp(48));
        text.setText(mContext.getString(title, bar.getProgress()));
        Button minus = step(bar, -1);
        Button plus = step(bar, 1);
        row.addView(minus);
        row.addView(bar, new LinearLayout.LayoutParams(0, dp(48), 1f));
        row.addView(plus);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar view, int value, boolean fromUser) {
                text.setText(mContext.getString(title, value));
                minus.setEnabled(value > min);
                plus.setEnabled(value < max);
                updateSummary();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        return bar;
    }

    private Button step(SeekBar bar, int delta) {
        Button button = new Button(mContext, null, android.R.attr.borderlessButtonStyle);
        button.setText(delta < 0 ? "−" : "+");
        button.setContentDescription(mContext.getString(delta < 0
                ? R.string.fuxi_less : R.string.fuxi_more));
        button.setPadding(0, 0, 0, 0);
        button.setWidth(dp(48));
        button.setMinHeight(dp(48));
        button.setEnabled(delta > 0);
        button.setOnClickListener(v -> {
            bar.incrementProgressBy(delta);
        });
        return button;
    }

    private int count() {
        return mCount.indexOfChild(mCount.findViewById(mCount.getCheckedRadioButtonId())) + 1;
    }

    private void updateSummary() {
        if (count() == 0) return;
        mRepeat.setVisibility(count() > 1 ? View.VISIBLE : View.GONE);
        Pattern p = current();
        StringBuilder levels = new StringBuilder();
        float level = mMaster * p.strength / 100f;
        for (int i = 0; i < p.count; i++) {
            if (i > 0) levels.append(" → ");
            levels.append(level < 1f ? "<1" : Integer.toString(Math.round(level))).append('%');
            level *= (100 - p.decay) / 100f;
        }
        mSummary.setText(mContext.getString(R.string.fuxi_result, mMaster, levels.toString()));
    }

    private void load(Pattern p) {
        mWave.setSelection(p.wave - 1);
        mStrength.setProgress(p.strength);
        mCount.check(mCount.getChildAt(p.count - 1).getId());
        mGap.setProgress(p.gap);
        mDecay.setProgress(p.decay);
        updateSummary();
    }

    private Pattern current() {
        return new Pattern(mWave.getSelectedItemPosition() + 1, mStrength.getProgress(),
                count(), mGap.getProgress(), mDecay.getProgress());
    }

    AlertDialog show(CharSequence title, FuxiHaptics profile, Action action,
            Predicate<Pattern> save) {
        mMaster = action.keyboard() ? profile.keyboard : profile.touch;
        Pattern defaults = profile.defaultPattern(action);
        load(profile.get(action));
        mCount.setOnCheckedChangeListener((group, id) -> {
            updateSummary();
        });
        Button restore = new Button(mContext);
        restore.setText(R.string.fuxi_restore);
        restore.setOnClickListener(v -> {
            load(defaults);
        });
        mBody.addView(restore);
        ScrollView scroll = new ScrollView(mContext);
        scroll.addView(mBody);
        AlertDialog dialog = new AlertDialog.Builder(mContext).setTitle(title).setView(scroll)
                .setNeutralButton(R.string.fuxi_preview, null)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(android.R.string.cancel, null).show();
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            int usage = action.keyboard() ? VibrationAttributes.USAGE_IME_FEEDBACK
                    : VibrationAttributes.USAGE_TOUCH;
            mContext.getSystemService(Vibrator.class).vibrate(profile.compose(action, current(), 1f),
                    VibrationAttributes.createForUsage(usage));
        });
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Pattern p = current();
            boolean followsStyle = p.wave == defaults.wave && p.strength == defaults.strength
                    && p.count == defaults.count && (p.count == 1
                    || (p.gap == defaults.gap && p.decay == defaults.decay));
            if (save.test(followsStyle ? null : p)) dialog.dismiss();
        });
        return dialog;
    }
}
