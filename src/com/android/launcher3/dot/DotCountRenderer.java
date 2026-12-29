/*
 * Copyright (C) 2026 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3.dot;

import static android.graphics.Paint.ANTI_ALIAS_FLAG;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;

import androidx.core.graphics.ColorUtils;

import com.android.launcher3.icons.DotRenderer;

/**
 * Draws a notification dot that carries the notification count: a circle (a pill for two or
 * more digits) slightly larger than the plain dot, with the number centered in white.
 * Position and animation scale come from the same {@link DotRenderer.DrawParams} the plain dot
 * uses, so it sits where the plain dot would.
 */
public class DotCountRenderer {

    /** Same ratio as DotRenderer: dot diameter as a fraction of the icon size. */
    private static final float DOT_SIZE_PERCENTAGE = 0.228f;
    /** The count dot is a bit larger than the plain dot so the number stays legible. */
    private static final float COUNT_DOT_GROWTH = 1.5f;
    /** Text size relative to the count dot radius. */
    private static final float TEXT_SIZE_FACTOR = 1.15f;
    /** Horizontal padding around the text of a pill, relative to the radius. */
    private static final float PILL_PADDING_FACTOR = 0.45f;
    private static final int MAX_SHOWN_COUNT = 99;
    private static final double MIN_TEXT_CONTRAST = 3.0;
    private static final double DARK_LAB_LIGHTNESS = 50.0;

    private final Paint mDotPaint = new Paint(ANTI_ALIAS_FLAG);
    private final Paint mTextPaint = new Paint(ANTI_ALIAS_FLAG);
    private final RectF mPillRect = new RectF();
    private final Rect mTextBounds = new Rect();

    public DotCountRenderer(int dotColor) {
        mDotPaint.setColor(getReadableDotColor(dotColor));
        mTextPaint.setColor(Color.WHITE);
        mTextPaint.setTextAlign(Paint.Align.CENTER);
        mTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    }

    /** Returns the text drawn for the given count, capped at "99+". */
    public static String getCountLabel(int count) {
        return count > MAX_SHOWN_COUNT ? MAX_SHOWN_COUNT + "+" : Integer.toString(count);
    }

    /**
     * Draws the count dot on top of the canvas, using the icon bounds, corner position and scale
     * from the given params.
     */
    public void draw(Canvas canvas, DotRenderer.DrawParams params, int count) {
        String label = getCountLabel(count);
        Rect iconBounds = params.iconBounds;
        float radius = Math.max(1f,
                DOT_SIZE_PERCENTAGE * iconBounds.width() * 0.5f * COUNT_DOT_GROWTH);
        mTextPaint.setTextSize(radius * TEXT_SIZE_FACTOR);
        float halfWidth = Math.max(radius,
                mTextPaint.measureText(label) * 0.5f + radius * PILL_PADDING_FACTOR);

        PointF dotPosition = params.getDotPosition();
        float dotCenterX = iconBounds.left + iconBounds.width() * dotPosition.x;
        float dotCenterY = iconBounds.top + iconBounds.height() * dotPosition.y;

        // Keep the whole dot inside the canvas clip bounds, like DotRenderer does.
        Rect canvasBounds = canvas.getClipBounds();
        float centerX = params.leftAlign
                ? (Math.max(dotCenterX - halfWidth, canvasBounds.left) + halfWidth)
                : (Math.min(dotCenterX + halfWidth, canvasBounds.right) - halfWidth);
        float centerY = Math.max(dotCenterY - radius, canvasBounds.top) + radius;

        canvas.save();
        canvas.translate(centerX, centerY);
        canvas.scale(params.scale, params.scale);
        mPillRect.set(-halfWidth, -radius, halfWidth, radius);
        canvas.drawRoundRect(mPillRect, radius, radius, mDotPaint);
        mTextPaint.getTextBounds(label, 0, label.length(), mTextBounds);
        canvas.drawText(label, 0, -mTextBounds.exactCenterY(), mTextPaint);
        canvas.restore();
    }

    /** Darkens the theme dot color when white text on it would be hard to read. */
    private static int getReadableDotColor(int color) {
        int opaque = ColorUtils.setAlphaComponent(color, 255);
        if (ColorUtils.calculateContrast(Color.WHITE, opaque) >= MIN_TEXT_CONTRAST) {
            return opaque;
        }
        double[] lab = new double[3];
        ColorUtils.colorToLAB(opaque, lab);
        return ColorUtils.LABToColor(Math.min(lab[0], DARK_LAB_LIGHTNESS), lab[1], lab[2]);
    }
}
