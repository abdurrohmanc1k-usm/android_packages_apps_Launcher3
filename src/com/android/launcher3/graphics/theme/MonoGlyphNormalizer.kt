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
package com.android.launcher3.graphics.theme

import android.graphics.Bitmap
import android.graphics.Bitmap.Config.ALPHA_8
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable.getExtraInsetFraction
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Scales a themed icon glyph so that every app's glyph covers the same share of the icon (#606).
 *
 * Apps draw their monochrome layer with their own padding, so some glyphs (Google Drive, Play
 * Games) came out much smaller than the rest. Colored adaptive icons all fill the same shape, so
 * only the glyph needs this. Like the old IconNormalizer, the glyph is measured by the area between
 * the first and the last visible pixel of each row, which ignores the holes inside it.
 *
 * The mono bitmap shows the middle 81dp of the 108dp monochrome layer (the layer is drawn with
 * -getExtraInsetFraction()), and the shares below are relative to that bitmap.
 */
object MonoGlyphNormalizer {

    /** Area of a 44dp round glyph, or of a 48x32dp one, in the 81dp bitmap. */
    private const val TARGET_AREA_SHARE = 0.23f

    /** Farthest a glyph may reach from the center: the radius of the 66dp safe zone. */
    private const val MAX_REACH_SHARE = 0.40f

    private const val MIN_SCALE = 0.85f
    private const val MAX_SCALE = 1.6f

    /** Glyphs this close to the target keep their pixels, without a resampling blur. */
    private const val KEEP_SCALE_MARGIN = 0.05f

    private const val MIN_VISIBLE_ALPHA = 40

    /** Size of the bitmap used to measure a monochrome drawable. */
    private const val MEASURE_SIZE = 96

    /** Returns [mono] itself when its glyph already has the target size. */
    @JvmStatic
    fun normalize(mono: Bitmap): Bitmap {
        val scale = getScale(mono)
        if (scale == 1f) {
            return mono
        }
        val result = Bitmap.createBitmap(mono.width, mono.height, ALPHA_8)
        val canvas = Canvas(result)
        canvas.scale(scale, scale, mono.width / 2f, mono.height / 2f)
        canvas.drawBitmap(mono, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        return result
    }

    /** Scale for the monochrome layer [mono] of an adaptive icon. */
    @JvmStatic
    fun getScale(mono: Drawable): Float {
        val bitmap = Bitmap.createBitmap(MEASURE_SIZE, MEASURE_SIZE, ALPHA_8)
        val layer = InsetDrawable(mono, -getExtraInsetFraction())
        layer.setBounds(0, 0, MEASURE_SIZE, MEASURE_SIZE)
        layer.draw(Canvas(bitmap))
        return getScale(bitmap).also { bitmap.recycle() }
    }

    /** Scale for a software ALPHA_8 mono bitmap; 1 when it should stay as it is. */
    @JvmStatic
    fun getScale(mono: Bitmap): Float {
        if (mono.config != ALPHA_8) {
            return 1f
        }
        val glyph = measure(mono) ?: return 1f
        val reachLimit = MAX_REACH_SHARE * minOf(mono.width, mono.height) / glyph.reach
        // A glyph already past the safe zone, like one generated from an icon with a full
        // background, stays as it is.
        if (reachLimit < 1f) {
            return 1f
        }
        val areaScale = sqrt(TARGET_AREA_SHARE * mono.width * mono.height / glyph.area)
        val scale = minOf(areaScale.coerceIn(MIN_SCALE, MAX_SCALE), reachLimit)
        return if (abs(scale - 1f) < KEEP_SCALE_MARGIN) 1f else scale
    }

    private class GlyphExtent(val area: Float, val reach: Float)

    private fun measure(mono: Bitmap): GlyphExtent? {
        val width = mono.width
        val height = mono.height
        val stride = mono.rowBytes
        val pixels = ByteArray(mono.byteCount)
        mono.copyPixelsToBuffer(ByteBuffer.wrap(pixels))
        val centerX = width / 2f
        val centerY = height / 2f
        var area = 0
        var reach = 0f
        for (y in 0 until height) {
            val row = y * stride
            val left = (0 until width).firstOrNull { isVisible(pixels[row + it]) } ?: continue
            val right = (width - 1 downTo left).first { isVisible(pixels[row + it]) }
            area += right - left + 1
            reach =
                maxOf(
                    reach,
                    centerX - left,
                    right + 1 - centerX,
                    abs(y - centerY),
                    abs(y + 1 - centerY),
                )
        }
        return if (area == 0) null else GlyphExtent(area.toFloat(), reach)
    }

    private fun isVisible(alpha: Byte) = (alpha.toInt() and 0xFF) > MIN_VISIBLE_ALPHA
}
