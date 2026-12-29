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

import android.annotation.TargetApi
import android.content.Context
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import com.android.launcher3.icons.BaseIconFactory
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.IconThemeController
import com.android.launcher3.icons.SourceHint
import com.android.launcher3.icons.ThemedBitmap
import com.android.launcher3.icons.mono.MonoIconThemeController
import com.android.launcher3.icons.mono.MonoThemedBitmap

/**
 * [MonoIconThemeController] whose glyphs all cover the same share of the icon (#606), scaled by
 * [MonoGlyphNormalizer]. Everything else comes from [base].
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class NormalizedMonoIconThemeController(private val base: MonoIconThemeController) :
    IconThemeController by base {

    override fun createThemedBitmap(
        icon: AdaptiveIconDrawable,
        info: BitmapInfo,
        factory: BaseIconFactory,
        sourceHint: SourceHint?,
    ): ThemedBitmap {
        val themed = base.createThemedBitmap(icon, info, factory, sourceHint)
        if (themed !is MonoThemedBitmap) {
            return themed
        }
        val mono = MonoGlyphNormalizer.normalize(themed.mono)
        if (mono === themed.mono) {
            return themed
        }
        return MonoThemedBitmap(mono, luminanceDelta = themed.luminanceDelta)
    }

    override fun createThemedAdaptiveIcon(
        context: Context,
        originalIcon: AdaptiveIconDrawable,
        info: BitmapInfo?,
    ): AdaptiveIconDrawable? {
        // Without a monochrome layer the base draws the mono bitmap, already normalized above.
        val mono =
            originalIcon.monochrome
                ?: return base.createThemedAdaptiveIcon(context, originalIcon, info)
        val scale = MonoGlyphNormalizer.getScale(mono)
        val themed = base.createThemedAdaptiveIcon(context, originalIcon, info) ?: return null
        if (scale == 1f) {
            return themed
        }
        return AdaptiveIconDrawable(
            themed.background,
            InsetDrawable(themed.foreground, (1f - scale) / 2f),
        )
    }
}
