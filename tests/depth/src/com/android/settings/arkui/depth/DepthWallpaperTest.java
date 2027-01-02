/* Copyright (C) 2026 The ArkUI Project; SPDX-License-Identifier: Apache-2.0 */
package com.android.settings.arkui.depth;

import static com.android.settingslib.arkui.DepthWallpaperContract.feather;
import static org.junit.Assert.*;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.Log;

import androidx.test.platform.app.InstrumentationRegistry;

import com.android.settingslib.arkui.DepthWallpaperContract.Coverage;

import org.junit.Test;

import java.util.Arrays;
import java.util.Random;

/** Exercises the packaged model and the same mask math used by Settings and SystemUI. */
public class DepthWallpaperTest {
    private final Context mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();

    private static Bitmap sample(int width, int height) {
        Bitmap image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Random random = new Random(42);
        int[] line = new int[width];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) line[x] = random.nextInt() | 0x00ffffff;
            image.setPixels(line, 0, width, 0, y, width, 1);
        }
        return image;
    }

    @Test public void featherMatchesOriginalIncludingTransparentBorders() {
        for (int radius : new int[]{1, 3, 12, 32, 90}) {
            for (int width : new int[]{1, 19, 83}) {
                Bitmap input = sample(width, 57);
                Bitmap original = input.copy(Bitmap.Config.ARGB_8888, false);
                assertTrue(reference(input, radius).sameAs(feather(input, radius)));
                assertTrue(original.sameAs(input));
            }
        }
    }

    @Test public void undoPreservesPartialOpacityAndDoesNotMutateInput() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Bitmap original = sample(43, 81);
            Bitmap copy = original.copy(Bitmap.Config.ARGB_8888, false);
            DepthWallpaperPreviewView editor = new DepthWallpaperPreviewView(mContext);
            editor.setImages(original, original, true);
            editor.setMode(1);
            editor.invertMask();
            assertEquals(255 - Color.alpha(copy.getPixel(4, 7)),
                    Color.alpha(editor.getMask().getPixel(4, 7)));
            editor.clearMask();
            assertEquals(0, Color.alpha(editor.getMask().getPixel(4, 7)));
            editor.undo();
            assertTrue(editor.canUndo());
            editor.undo();
            assertFalse(editor.canUndo());
            assertTrue(copy.sameAs(editor.getMask()));
            assertTrue(copy.sameAs(original));
        });
    }

    @Test public void zeroFeatherNeedsNoAllocation() {
        Bitmap input = sample(72, 160);
        assertSame(input, feather(input, 0));
        assertSame(input, feather(input, -1));
    }

    @Test public void coverageAccountsForClippedClockAndEmptyMasks() {
        Bitmap mask = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888);
        assertEquals(0f, new Coverage(mask).fraction(new RectF(0, 0, 10, 10)), 0f);
        mask.eraseColor(Color.WHITE);
        Coverage coverage = new Coverage(mask);
        assertEquals(1f, coverage.fraction(new RectF(0, 0, 10, 10)), 0f);
        assertEquals(0.5f, coverage.fraction(new RectF(-5, 0, 5, 10)), 0f);
        assertEquals(0.25f, coverage.fraction(new RectF(5, 5, 15, 15)), 0f);
        assertEquals(0f, coverage.fraction(new RectF(-12, -15, -3, -1)), 0f);
        assertEquals(0f, coverage.fraction(new RectF()), 0f);
    }

    @Test public void coverageKeepsThinFeaturesOnOddSizedMask() {
        Bitmap mask = Bitmap.createBitmap(721, 1603, Bitmap.Config.ARGB_8888);
        mask.setPixel(720, 1602, Color.WHITE);
        Coverage coverage = new Coverage(mask);
        assertTrue(coverage.fraction(new RectF(718, 1600, 721, 1603)) > 0);
        assertEquals(0f, coverage.fraction(new RectF(0, 0, 720, 1000)), 0f);
        assertEquals(1f / (721 * 1603), coverage.fraction(new RectF(0, 0, 721, 1603)), 1e-10f);
    }

    @Test public void ignoresTinyNoiseAndKeepsVisibleSubjects() {
        Bitmap input = Bitmap.createBitmap(50, 20, Bitmap.Config.ARGB_8888);
        input.setPixel(0, 0, Color.WHITE);
        assertFalse(DepthWallpaperProcessor.hasSubject(input));
        input.setPixel(49, 19, 0x80ffffff);
        assertTrue(DepthWallpaperProcessor.hasSubject(input));
    }

    @Test public void modelRunsOfflineOnPortraitAndLandscape() throws Exception {
        for (int width : new int[]{144, 320}) {
            Bitmap image = sample(width, 464 - width);
            Bitmap mask = DepthWallpaperProcessor.segment(mContext, image, width == 144 ? 0 : 1, 55);
            assertEquals(image.getWidth(), mask.getWidth());
            assertEquals(image.getHeight(), mask.getHeight());
        }
    }

    @Test public void measureFullMaskAndMovingClock() {
        Bitmap input = sample(864, 1920);
        long[] oldTimes = new long[5], newTimes = new long[5];
        for (int i = 0; i < 5; i++) {
            long start = SystemClock.elapsedRealtimeNanos();
            Bitmap old = reference(input, 6);
            long middle = SystemClock.elapsedRealtimeNanos();
            Bitmap updated = feather(input, 6);
            long end = SystemClock.elapsedRealtimeNanos();
            assertTrue(old.sameAs(updated));
            oldTimes[i] = middle - start;
            newTimes[i] = end - middle;
            old.recycle();
            updated.recycle();
        }
        Arrays.sort(oldTimes);
        Arrays.sort(newTimes);
        long start = SystemClock.elapsedRealtimeNanos();
        Coverage coverage = new Coverage(input);
        long prepared = SystemClock.elapsedRealtimeNanos();
        float sum = 0;
        for (int i = 0; i < 1000; i++) {
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    sum += (input.getPixel(100 + 32 * x, i + 32 * y) >>> 24) / 255f;
                }
            }
        }
        long sampled = SystemClock.elapsedRealtimeNanos();
        RectF area = new RectF(100, 0, 612, 512);
        for (int i = 0; i < 1000; i++) {
            area.offsetTo(100, i);
            sum += coverage.fraction(area);
        }
        long queried = SystemClock.elapsedRealtimeNanos();
        assertTrue(sum > 0);
        Log.i("ArkDepthPerf", "median feather (ns) original=" + oldTimes[2]
                + " streaming=" + newTimes[2] + " table=" + (prepared - start)
                + " 1000 clock bounds original=" + (sampled - prepared)
                + " indexed=" + (queried - sampled));
    }

    // A16 reference implementation for bit-for-bit verification and timing.
    private static Bitmap reference(Bitmap bitmap, int radius) {
        if (radius <= 0) return bitmap;
        radius = Math.min(radius, 32);
        final int w = bitmap.getWidth(), h = bitmap.getHeight();
        final int[] pixels = new int[w * h];
        final int[] horizontal = new int[w * h];
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
        final int diameter = radius * 2 + 1;
        for (int y = 0; y < h; y++) {
            int sum = 0;
            for (int x = 0; x <= radius && x < w; x++) sum += Color.alpha(pixels[y * w + x]);
            for (int x = 0; x < w; x++) {
                horizontal[y * w + x] = sum / diameter;
                if (x - radius >= 0) sum -= Color.alpha(pixels[y * w + x - radius]);
                if (x + radius + 1 < w) sum += Color.alpha(pixels[y * w + x + radius + 1]);
            }
        }
        for (int x = 0; x < w; x++) {
            int sum = 0;
            for (int y = 0; y <= radius && y < h; y++) sum += horizontal[y * w + x];
            for (int y = 0; y < h; y++) {
                pixels[y * w + x] = ((sum / diameter) << 24) | 0x00ffffff;
                if (y - radius >= 0) sum -= horizontal[(y - radius) * w + x];
                if (y + radius + 1 < h) sum += horizontal[(y + radius + 1) * w + x];
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
    }
}
