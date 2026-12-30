/* Copyright (C) 2026 The ArkUI Project
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.settings.arkui;

import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.radiobutton.MaterialRadioButton;
import android.content.Context;
import android.os.VibrationAttributes;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import com.android.internal.arkui.FuxiHaptics;
import com.android.internal.arkui.FuxiHaptics.Action;
import com.android.internal.arkui.FuxiHaptics.Pattern;
import com.android.settings.R;

import java.util.function.Predicate;

final class FuxiPatternEditor {
    private final Context mContext;
    private final LinearLayout mBody;
    private final MaterialButton mWave;
    private int wave;
    private AlertDialog waveDialog;
    private final Slider[] points = new Slider[8];
    private final MaterialSwitch custom;
    private final MaterialSwitch mTimed;
    private final LinearLayout mEnvelope;
    private final Slider mDuration;
    private final Slider mDelay;
    private final Slider mAttack;
    private final Slider mRelease;
    private final boolean mAmplitudeControl;
    private final Slider mStrength;
    private final RadioGroup mCount;
    private final TextView countLabel;
    private final LinearLayout mRepeat;
    private final Slider mGap;
    private final Slider mDecay;
    private final TextView mSummary;
    private int mMaster;
    private final EnvelopeView graph;

    // Plot the actual steps passed to Android, not a simulated motor response.
    private static final class EnvelopeView extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint();
        private android.os.VibrationEffect.Composed effect;

        EnvelopeView(Context context) {
            super(context);
            paint.setColor(com.google.android.material.color.MaterialColors.getColor(
                    this, android.R.attr.colorAccent, 0xff4285f4));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void bind(android.os.VibrationEffect value) {
            effect = value instanceof android.os.VibrationEffect.Composed c ? c : null;
            setVisibility(effect == null ? GONE : VISIBLE);
            invalidate();
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            if (effect == null || effect.getDuration() <= 0) return;
            float scale = getWidth() / (float) effect.getDuration();
            float x = 0;
            for (android.os.vibrator.VibrationEffectSegment segment : effect.getSegments()) {
                float end = x + scale * segment.getDuration();
                if (segment instanceof android.os.vibrator.StepSegment step) {
                    canvas.drawRect(x, getHeight() * (1 - step.getAmplitude()), end,
                            getHeight(), paint);
                }
                x = end;
            }
        }
    }

    private FuxiHaptics activeProfile;
    private Action activeAction;

    FuxiPatternEditor(Context context) {
        mContext = context;
        mBody = column();
        mBody.setPadding(dp(20), dp(8), dp(20), dp(8));
        mAmplitudeControl = context.getSystemService(Vibrator.class).hasAmplitudeControl();
        mTimed = new MaterialSwitch(context);
        mTimed.setText(R.string.fuxi_timed);
        mTimed.setMinHeight(dp(48));
        mBody.addView(mTimed);
        mWave = new MaterialButton(context);
        mWave.setOnClickListener(v -> waveDialog = new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.fuxi_wave)
                .setSingleChoiceItems(R.array.fuxi_waves, wave - 1, (dialog, index) -> {
                    selectWave(index + 1);
                    dialog.dismiss();
                    updateSummary();
                }).show());
        mBody.addView(mWave);
        mStrength = slider(mBody, R.string.fuxi_strength, 5, 100);
        mEnvelope = column();
        mBody.addView(mEnvelope);
        label(mEnvelope, mAmplitudeControl ? R.string.fuxi_timed_note
                : R.string.fuxi_no_amplitude);
        mDuration = slider(mEnvelope, R.string.fuxi_duration, 1, 80);
        mAttack = slider(mEnvelope, R.string.fuxi_attack, 0, 45);
        mRelease = slider(mEnvelope, R.string.fuxi_release, 0, 45);
        mDelay = slider(mBody, R.string.fuxi_delay, 0, 50);
        countLabel = label(mBody, R.string.fuxi_count);
        mCount = new RadioGroup(context);
        mCount.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 1; i <= 4; i++) {
            MaterialRadioButton option = new MaterialRadioButton(context);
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
        custom = new MaterialSwitch(context);
        custom.setText(R.string.fuxi_custom);
        mBody.addView(custom);
        for (int i = 0; i < 8; i++) {
            points[i] = slider(mBody, i % 2 == 0 ? R.string.fuxi_segment_time
                    : R.string.fuxi_segment_level, 1, i % 2 == 0 ? 80 : 100, i / 2 + 1);
        }
        graph = new EnvelopeView(context);
        mBody.addView(graph, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(72)));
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

    private void selectWave(int id) {
        wave = id;
        mWave.setText(mContext.getString(R.string.fuxi_wave) + " · "
                + mContext.getResources().getStringArray(R.array.fuxi_waves)[id - 1]);
    }

    private Slider slider(LinearLayout parent, int title, int min, int max, int... segment) {
        LinearLayout control = column();
        parent.addView(control);
        TextView text = label(control, title);
        Slider bar = new Slider(mContext);
        bar.setTag(control);
        bar.setId(View.generateViewId());
        text.setLabelFor(bar.getId());
        bar.setValueTo(max);
        bar.setValueFrom(min);
        bar.setStepSize(1f);
        bar.setValue(min);
        bar.setLabelFormatter(value -> Integer.toString(Math.round(value)));
        control.addView(bar);
        java.util.function.IntConsumer refresh = value -> text.setText(segment.length == 0
                ? mContext.getString(title, value) : mContext.getString(title, segment[0], value));
        refresh.accept(min);
        bar.addOnChangeListener((view, value, user) -> {
            refresh.accept(Math.round(value));
            updateSummary();
        });
        return bar;
    }

    private static int value(Slider bar) {
        return Math.round(bar.getValue());
    }

    private int count() {
        return mCount.indexOfChild(mCount.findViewById(mCount.getCheckedRadioButtonId())) + 1;
    }

    private void updateSummary() {
        if (mCount == null || count() == 0) return;
        mRepeat.setVisibility(count() > 1 ? View.VISIBLE : View.GONE);
        boolean timed = mTimed.isChecked();
        mEnvelope.setVisibility(timed ? View.VISIBLE : View.GONE);
        mWave.setVisibility(timed ? View.GONE : View.VISIBLE);
        boolean variable = !timed || mAmplitudeControl;
        for (Slider bar : new Slider[] {mStrength, mAttack, mRelease, mDecay}) {
            ((View) bar.getTag()).setVisibility(variable ? View.VISIBLE : View.GONE);
        }
        boolean fixed = !timed && wave >= 9;
        countLabel.setVisibility(fixed ? View.GONE : View.VISIBLE);
        mCount.setVisibility(fixed ? View.GONE : View.VISIBLE);
        ((View) mDelay.getTag()).setVisibility(fixed ? View.GONE : View.VISIBLE);
        if (fixed) {
            ((View) mStrength.getTag()).setVisibility(View.GONE);
            mRepeat.setVisibility(View.GONE);
        }
        boolean multi = timed && custom.isChecked();
        custom.setVisibility(timed ? View.VISIBLE : View.GONE);
        ((View) mDuration.getTag()).setVisibility(multi ? View.GONE : View.VISIBLE);
        ((View) mDecay.getTag()).setVisibility(variable && !multi ? View.VISIBLE : View.GONE);
        for (int i = 0; i < points.length; i++) {
            ((View) points[i].getTag()).setVisibility(multi && i / 2 < count()
                    && (variable || i % 2 == 0) ? View.VISIBLE : View.GONE);
        }
        Pattern p = current();
        graph.bind(timed && variable ? activeProfile.compose(activeAction, p, 1f) : null);
        if (fixed) {
            mSummary.setText(R.string.fuxi_native_note);
            return;
        }
        StringBuilder levels = new StringBuilder();
        float level = mMaster * p.strength / 100f;
        for (int i = 0; i < p.count; i++) {
            if (i > 0) levels.append(" → ");
            if (multi) level = mMaster * p.strength * p.level(i) / 10000f;
            levels.append(level < 1f ? "<1" : Integer.toString(Math.round(level))).append('%');
            level *= (100 - p.decay) / 100f;
        }
        String timing = mContext.getString(R.string.fuxi_time_summary, p.pulseMs(), p.totalMs());
        if (multi) timing = mContext.getString(R.string.fuxi_curve_summary, p.count, p.totalMs());
        if (timed && variable && !multi) {
            timing += "\n" + mContext.getString(R.string.fuxi_ramp_summary,
                    p.durationMs * p.attackPercent / 100, p.durationMs * p.releasePercent / 100);
        }
        mSummary.setText(variable ? timing + "\n"
                + mContext.getString(R.string.fuxi_result, mMaster, levels.toString()) : timing);
    }

    private void load(Pattern p) {
        mTimed.setChecked(p.durationMs > 0);
        mDuration.setValue(p.durationMs > 0 ? p.durationMs : 8);
        mDelay.setValue(p.delayMs);
        mAttack.setValue(p.attackPercent);
        mRelease.setValue(p.releasePercent);
        selectWave(p.wave);
        custom.setChecked(p.custom());
        for (int i = 0; i < 4; i++) {
            points[2 * i].setValue(p.durationMs > 0 ? p.time(i) : 8);
            points[2 * i + 1].setValue(p.level(i));
        }
        mStrength.setValue(p.strength);
        mCount.check(mCount.getChildAt(p.count - 1).getId());
        mGap.setValue(p.gap);
        mDecay.setValue(p.decay);
        updateSummary();
    }

    private Pattern current() {
        boolean timed = mTimed.isChecked();
        boolean variable = !timed || mAmplitudeControl;
        if (!timed && wave >= 9) return new Pattern(wave, 100, 1, 36, 0);
        int[] curve = null;
        if (timed && custom.isChecked()) {
            curve = new int[8];
            for (int i = 0; i < 8; i++) {
                curve[i] = variable || i % 2 == 0 ? value(points[i]) : 100;
            }
        }
        return new Pattern(wave,
                variable ? value(mStrength) : 100, count(), value(mGap),
                variable ? value(mDecay) : 0, value(mDelay),
                curve != null ? curve[0] : timed ? value(mDuration) : 0,
                timed && variable ? value(mAttack) : 0,
                timed && variable ? value(mRelease) : 0, curve);
    }

    AlertDialog show(CharSequence title, FuxiHaptics profile, Action action,
            Predicate<Pattern> save) {
        activeProfile = profile;
        activeAction = action;
        mMaster = action.keyboard() ? profile.keyboard : profile.touch;
        Pattern defaults = profile.defaultPattern(action);
        load(profile.get(action));
        mTimed.setOnCheckedChangeListener((button, checked) -> updateSummary());
        custom.setOnCheckedChangeListener((button, checked) -> updateSummary());
        mCount.setOnCheckedChangeListener((group, id) -> {
            updateSummary();
        });
        MaterialButton restore = new MaterialButton(mContext);
        restore.setText(R.string.fuxi_restore);
        restore.setOnClickListener(v -> {
            load(defaults);
        });
        mBody.addView(restore);
        if (action.constant >= 0) {
            MaterialButton probe = new MaterialButton(mContext);
            probe.setText(R.string.fuxi_system_test);
            probe.setOnClickListener(view -> {
                if (!save.test(current())) return;
                view.setEnabled(false);
                // Let the system_server settings observer pick up the saved pattern.
                view.postDelayed(() -> {
                    view.setEnabled(true);
                    if (view.isAttachedToWindow()) view.performHapticFeedback(action.constant);
                }, 300);
            });
            mBody.addView(probe);
        }
        ScrollView scroll = new ScrollView(mContext);
        scroll.addView(mBody);
        AlertDialog dialog = new MaterialAlertDialogBuilder(mContext).setTitle(title).setView(scroll)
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
            boolean followsStyle = p.durationMs == 0 && p.delayMs == 0
                    && p.wave == defaults.wave && p.strength == defaults.strength
                    && p.count == defaults.count && (p.count == 1
                    || (p.gap == defaults.gap && p.decay == defaults.decay));
            if (save.test(followsStyle ? null : p)) dialog.dismiss();
        });
        dialog.setOnDismissListener(d -> {
            if (waveDialog != null) waveDialog.dismiss();
        });
        return dialog;
    }
}
