/* Copyright (C) 2026 The ArkUI Project; SPDX-License-Identifier: Apache-2.0 */
package com.android.settings.arkui.depth;

import static com.android.settingslib.arkui.DepthWallpaperContract.*;

import android.app.LocaleManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

import com.android.settings.R;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayDeque;

/** Actual-photo preview and alpha-mask brush editor. No synthetic foreground is shown. */
public final class DepthWallpaperPreviewView extends View {
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint mClock = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBrush = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mPhone = new RectF();
    private final RectF mClockBounds = new RectF();
    private final Matrix mBackgroundMatrix = new Matrix();
    private final Matrix mMaskMatrix = new Matrix();
    private final Matrix mInverse = new Matrix();
    private final Path mClip = new Path();
    private final ArrayDeque<Bitmap> mUndo = new ArrayDeque<>();
    private Bitmap mBackground, mMask, mSoftMask;
    private Canvas mMaskCanvas;
    private int mMode, mOpacity = 100, mCoverage = 55, mScale = 100, mDx, mDy, mFeather;
    private volatile int mPrepareGeneration;
    private Coverage mAreas;
    private Bitmap mPreparing;
    private int mPreparedRadius = -1;
    private int mScreenWidth, mScreenHeight;
    private long mMinute = -1;
    private boolean mUse24Hour;
    private String mHourText, mMinuteText, mDateText;
    private final RectF mSample = new RectF();
    private final float[] mPoint = new float[2];
    private final PorterDuffXfermode mCutout = new PorterDuffXfermode(PorterDuff.Mode.DST_OUT);
    private final PorterDuffXfermode mErase = new PorterDuffXfermode(PorterDuff.Mode.CLEAR);
    private final PorterDuffColorFilter mHighlight;
    private float mBrushDp = 18, mLastX, mLastY;
    private boolean mMutable, mStroke;
    private Runnable mOnEdit;

    public DepthWallpaperPreviewView(Context context) { this(context, null); }
    public DepthWallpaperPreviewView(Context context, AttributeSet attrs) {
        super(context, attrs);
        mClock.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        mClock.setTextAlign(Paint.Align.CENTER);
        mBrush.setStrokeCap(Paint.Cap.ROUND);
        mBrush.setStrokeJoin(Paint.Join.ROUND);
        mBrush.setStyle(Paint.Style.STROKE);
        setContentDescription(context.getString(R.string.arkui_depth_preview));
        mHighlight = new PorterDuffColorFilter(MaterialColors.getColor(this,
                androidx.appcompat.R.attr.colorPrimary, Color.CYAN), PorterDuff.Mode.SRC_IN);
        readOptions();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        final Rect bounds = getContext().getSystemService(WindowManager.class)
                .getMaximumWindowMetrics().getBounds();
        mScreenWidth = bounds.width();
        mScreenHeight = bounds.height();
        prepare();
    }

    public void setImages(Bitmap background, Bitmap mask, boolean mutable) {
        if (!mutable && !mMutable && background == mBackground && mask == mMask) return;
        ++mPrepareGeneration;
        mPreparing = null;
        mSoftMask = null;
        mAreas = null;
        mBackground = background;
        mMutable = mutable;
        if (background != null && mutable) {
            mMask = mask == null ? Bitmap.createBitmap(background.getWidth(),
                    background.getHeight(), Bitmap.Config.ARGB_8888)
                    : mask.copy(Bitmap.Config.ARGB_8888, true);
            mMaskCanvas = new Canvas(mMask);
        } else {
            mMask = mask;
            mMaskCanvas = null;
        }
        mUndo.clear();
        prepare();
        invalidate();
    }
    public Bitmap getPhoto() { return mBackground; }
    public Bitmap getMask() { return mMask; }
    public void setOnEdit(Runnable listener) { mOnEdit = listener; }
    public boolean canUndo() { return !mUndo.isEmpty(); }
    public void setMode(int mode) {
        if (mode == mMode) return;
        // A worker may still be reading the previous preview when drawing starts.
        if (mode != 0 && mMask != null && mPreparing == mMask) {
            mMask = mMask.copy(Bitmap.Config.ARGB_8888, true);
            mMaskCanvas = new Canvas(mMask);
        }
        mPreparing = null;
        mMode = mode;
        ++mPrepareGeneration;
        if (mode == 0) prepare();
        invalidate();
    }
    public void setBrushSize(float dp) { mBrushDp = dp; }
    public void readOptions() {
        final var resolver = getContext().getContentResolver();
        final int user = getContext().getUserId();
        // Settings can use a different language from SystemUI. Honor the system clock format.
        final String format = Settings.System.getStringForUser(resolver,
                Settings.System.TIME_12_24, user);
        if (format == null) {
            final var locales = getContext().getSystemService(LocaleManager.class).getSystemLocales();
            mUse24Hour = locales.isEmpty() ? DateFormat.is24HourFormat(getContext())
                    : DateFormat.is24HourLocale(locales.get(0));
        } else {
            mUse24Hour = "24".equals(format);
        }
        mMinute = -1;
        mOpacity = OPACITY.read(resolver, user);
        mCoverage = COVERAGE.read(resolver, user);
        mScale = SCALE.read(resolver, user);
        mDx = OFFSET_X.read(resolver, user);
        mDy = OFFSET_Y.read(resolver, user);
        mFeather = FEATHER.read(resolver, user);
        prepare();
    }
    private void prepare() {
        invalidate();
        if (mMode != 0) return;
        final Bitmap mask = mMask;
        if (mask == null || mScreenWidth <= 0 || mScreenHeight <= 0) {
            ++mPrepareGeneration;
            mSoftMask = mask;
            return;
        }
        final float scale = Math.max((float) mScreenWidth / mask.getWidth(),
                (float) mScreenHeight / mask.getHeight());
        final int radius = Math.round(mFeather * getResources().getDisplayMetrics().density / scale);
        if (mAreas != null && mPreparedRadius == radius) return;
        final int generation = ++mPrepareGeneration;
        mPreparing = mask;
        mSoftMask = mask;
        mAreas = null;
        DepthWallpaperProcessor.WORKER.execute(() -> {
            if (generation != mPrepareGeneration) return;
            final Bitmap result = feather(mask, radius);
            final Coverage areas = new Coverage(result);
            post(() -> {
                if (generation != mPrepareGeneration) return;
                mPreparing = null;
                mPreparedRadius = radius;
                mSoftMask = result;
                mAreas = areas;
                invalidate();
            });
        });
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final float ratio = (float) mScreenWidth / Math.max(1, mScreenHeight);
        final float h = Math.min(getHeight() - 8f, (getWidth() - 8f) / ratio), w = h * ratio;
        mPhone.set((getWidth() - w) / 2f, (getHeight() - h) / 2f,
                (getWidth() + w) / 2f, (getHeight() + h) / 2f);
        mClip.reset();
        mClip.addRoundRect(mPhone, w * 0.09f, w * 0.09f, Path.Direction.CW);
        final int clipped = canvas.save();
        canvas.clipPath(mClip);
        mPaint.setColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorSurfaceContainer, Color.DKGRAY));
        mPaint.setAlpha(255);
        mPaint.setColorFilter(null);
        mPaint.setXfermode(null);
        canvas.drawRect(mPhone, mPaint);
        if (mBackground != null) {
            matrix(mBackground, mBackgroundMatrix, 100, 0, 0);
            canvas.drawBitmap(mBackground, mBackgroundMatrix, mPaint);
        }
        if (mMask != null) {
            matrix(mMask, mMaskMatrix, mScale, mDx, mDy);
            mMaskMatrix.invert(mInverse);
        }
        final long now = System.currentTimeMillis();
        if (mMinute != now / 60000) {
            mMinute = now / 60000;
            mHourText = DateFormat.format(mUse24Hour ? "HH" : "hh", now).toString();
            mMinuteText = DateFormat.format("mm", now).toString();
            mDateText = DateFormat.format(DateFormat.getBestDateTimePattern(
                    getResources().getConfiguration().getLocales().get(0), "MMMEd"), now).toString();
        }
        mClock.setColor(Color.WHITE);
        // Approximate the default A17 double-line face centered in the keyguard clock area.
        // SystemUI uses the active clock's actual bounds, including custom faces and burn-in shifts.
        final float size = Math.min(w * 0.44f, h * 0.20f);
        mClock.setTextSize(size);
        final float y1 = mPhone.centerY() - size * 0.10f, y2 = y1 + size * 0.80f;
        mClockBounds.set(mPhone.centerX() - size * 0.62f, y1 - size * 0.76f,
                mPhone.centerX() + size * 0.62f, y2 + size * 0.04f);
        final int clock = canvas.saveLayer(mClockBounds, null);
        canvas.drawText(mHourText, mPhone.centerX(), y1, mClock);
        canvas.drawText(mMinuteText, mPhone.centerX(), y2, mClock);
        final Bitmap mask = mMode == 0 ? mSoftMask : mMask;
        if (mask != null) {
            mInverse.mapRect(mSample, mClockBounds);
            final float coverage = mAreas == null ? 0f : mAreas.fraction(mSample);
            final float alpha = coverage == 0 ? mOpacity / 100f
                    : Math.min(mOpacity / 100f, mCoverage / 100f / coverage);
            mPaint.setAlpha(Math.round(alpha * 255));
            mPaint.setXfermode(mCutout);
            canvas.drawBitmap(mask, mMaskMatrix, mPaint);
            mPaint.setXfermode(null);
            mPaint.setAlpha(255);
        }
        canvas.restoreToCount(clock);
        if (mMode != 0 && mMask != null) {
            mPaint.setColorFilter(mHighlight);
            mPaint.setAlpha(100);
            canvas.drawBitmap(mMask, mMaskMatrix, mPaint);
            mPaint.setAlpha(255);
            mPaint.setColorFilter(null);
        }
        mClock.setTextSize(Math.min(w * 0.043f, h * 0.031f));
        mClock.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(mDateText, mPhone.left + w * 0.08f, mPhone.top + h * 0.074f, mClock);
        mClock.setTextAlign(Paint.Align.CENTER);
        mClock.setStrokeWidth(w * 0.018f);
        canvas.drawLine(mPhone.centerX() - w * 0.15f, mPhone.bottom - h * 0.025f,
                mPhone.centerX() + w * 0.15f, mPhone.bottom - h * 0.025f, mClock);
        canvas.restoreToCount(clipped);
    }
    private void matrix(Bitmap bitmap, Matrix matrix, int zoom, int dx, int dy) {
        final float scale = Math.max(mPhone.width() / bitmap.getWidth(),
                mPhone.height() / bitmap.getHeight()) * zoom / 100f;
        matrix.setScale(scale, scale);
        matrix.postTranslate(mPhone.centerX() - bitmap.getWidth() * scale / 2f
                + mPhone.width() * dx / 100f,
                mPhone.centerY() - bitmap.getHeight() * scale / 2f
                + mPhone.height() * dy / 100f);
    }
    private void remember() {
        if (mMask == null) return;
        if (mUndo.size() == 4) mUndo.removeFirst();
        // History needs one byte of coverage, not four bytes of repeated white RGB.
        mUndo.addLast(mMask.extractAlpha());
        if (mPreparing == mMask) {
            mMask = mMask.copy(Bitmap.Config.ARGB_8888, true);
            mMaskCanvas = new Canvas(mMask);
        }
    }
    private void edited() {
        ++mPrepareGeneration;
        mPreparing = null;
        mAreas = null;
        mSoftMask = mMask;
        if (mOnEdit != null) mOnEdit.run();
        invalidate();
    }
    public void undo() {
        if (mUndo.isEmpty()) return;
        final Bitmap previous = mUndo.removeLast();
        mMask = Bitmap.createBitmap(previous.getWidth(), previous.getHeight(), Bitmap.Config.ARGB_8888);
        mMaskCanvas = new Canvas(mMask);
        final Paint white = new Paint();
        white.setColor(Color.WHITE);
        mMaskCanvas.drawBitmap(previous, new Matrix(), white);
        edited();
        if (mMode == 0) prepare();
    }
    public void clearMask() {
        if (!mMutable || mMask == null) return;
        remember();
        mMaskCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
        edited();
        if (mMode == 0) prepare();
    }
    public void invertMask() {
        if (!mMutable || mMask == null) return;
        remember();
        mMaskCanvas.drawColor(Color.WHITE, PorterDuff.Mode.SRC_OUT);
        edited();
        if (mMode == 0) prepare();
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled() || !mMutable || mMode == 0 || mMask == null) return false;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            if (!mPhone.contains(event.getX(), event.getY())) return false;
            remember();
            mStroke = true;
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        if (!mStroke) return false;
        final float[] point = mPoint;
        point[0] = event.getX();
        point[1] = event.getY();
        mInverse.mapPoints(point);
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN
                || event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            mBrush.setColor(Color.WHITE);
            mBrush.setXfermode(mMode == 2 ? mErase : null);
            mBrush.setStrokeWidth(mBrushDp * getResources().getDisplayMetrics().density
                    * mInverse.mapRadius(1f));
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                mLastX = point[0]; mLastY = point[1];
                mMaskCanvas.drawPoint(mLastX, mLastY, mBrush);
            }
            mMaskCanvas.drawLine(mLastX, mLastY, point[0], point[1], mBrush);
            mLastX = point[0]; mLastY = point[1];
            edited();
        } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            mStroke = false;
            getParent().requestDisallowInterceptTouchEvent(false);
            performClick();
        }
        return true;
    }
    @Override public boolean performClick() { super.performClick(); return true; }
}
