/*
 * Copyright (C) 2026 The Android Open Source Project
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
package com.android.quickstep.views

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Resources
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.SystemProperties
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher3.R
import com.android.launcher3.statehandlers.DesktopVisibilityController.Companion.INACTIVE_DESK_ID
import kotlin.math.roundToInt

/**
 * The desks of Overview, as glass chips along the top of the screen (#705): each chip shows the
 * icons of the desk's windows, or Empty, and the desk's number, and the desk on screen is
 * highlighted. A click goes to a desk, the X shown on hover closes one, and the button at the end
 * adds one. While a window is dragged, a window dropped on another desk's chip moves to that desk.
 */
class DeskDropStrip(context: Context) : LinearLayout(context) {

    /** One desk of the strip: its id, its number among the desks, and its windows' icons. */
    class Desk(
        val deskId: Int,
        val number: Int,
        val windowIcons: List<Drawable>,
        val hasWindows: Boolean,
    )

    /** What the chips do, given by the desk that holds the strip. */
    interface Callbacks {
        /** A click on the chip of [deskId]. */
        fun onDeskClicked(deskId: Int)

        /** A click on the X of [deskId]'s chip, at [anchor]. */
        fun onDeskCloseClicked(deskId: Int, anchor: View)

        /** A long press or a right click on the chip of [deskId], at [anchor]. */
        fun onDeskMenu(deskId: Int, anchor: View)
    }

    var callbacks: Callbacks? = null

    private val chips = mutableMapOf<Int, View>()
    private val chipBounds = Rect()
    private val chipRow =
        LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
    private var addDeskButton: ImageView? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(chipRow, createWrapParams())
    }

    /** Puts [button], the Add desktop button, at the end of the strip. */
    fun setAddDeskButton(button: ImageView) {
        addDeskButton?.let { removeView(it) }
        addDeskButton = button
        addView(button)
    }

    /**
     * Shows a chip for each of [desks], [currentDeskId]'s one highlighted. Each chip has an X when
     * [canClose], that is while more than one desk is left.
     */
    fun setDesks(desks: List<Desk>, currentDeskId: Int, canClose: Boolean) {
        chipRow.removeAllViews()
        chips.clear()
        val gap = resources.getDimensionPixelSize(R.dimen.overview_desk_margin) / 2
        desks.forEach { desk ->
            val chip = createChip(desk, desk.deskId == currentDeskId, canClose)
            chips[desk.deskId] = chip
            chipRow.addView(chip, createWrapParams().apply { marginEnd = gap })
        }
    }

    /**
     * Dims Add desktop, with the reason in its tooltip, when Shell's desk limit is reached, rather
     * than taking it away.
     */
    fun setAddDeskState(canCreate: Boolean) {
        val button = addDeskButton ?: return
        button.isEnabled = canCreate
        button.imageAlpha = if (canCreate) OPAQUE_ALPHA else DISABLED_ALPHA
        button.tooltipText = if (canCreate) button.contentDescription else getDeskLimitText()
    }

    /** The id of the desk whose chip is under the screen point, or [INACTIVE_DESK_ID]. */
    fun findDeskAt(rawX: Float, rawY: Float): Int =
        chips.entries.firstOrNull { (_, chip) -> isOver(chip, rawX, rawY) }?.key ?: INACTIVE_DESK_ID

    /**
     * Whether the screen point is in the strip's row, around its chips: a window let go there
     * missed a chip, and goes back instead of closing.
     */
    fun isInRow(rawY: Float): Boolean {
        if (!isShown) return false
        val location = IntArray(2)
        getLocationOnScreen(location)
        return rawY <= location[1] + height * 2f
    }

    /** Outlines the chip of [deskId], which the dragged window is over. */
    fun highlight(deskId: Int) = chips.forEach { (id, chip) -> chip.isActivated = id == deskId }

    private fun createChip(desk: Desk, isCurrent: Boolean, canClose: Boolean): View {
        val label = context.getString(R.string.overview_desk_drop_label, desk.number)
        val horizontal =
            resources.getDimensionPixelSize(R.dimen.overview_actions_button_horizontal_padding)
        val chip =
            LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.overview_desk_chip_background)
                setPaddingRelative(horizontal, 0, if (canClose) horizontal / 2 else horizontal, 0)
                minimumHeight = resources.getDimensionPixelSize(R.dimen.add_desktop_button_size)
                isSelected = isCurrent
                isFocusable = true
                contentDescription = label
                setOnClickListener { callbacks?.onDeskClicked(desk.deskId) }
            }
        addPreview(chip, desk)
        chip.addView(
            createLabel(label),
            createWrapParams().apply { marginStart = toPx(LABEL_GAP_DP) },
        )
        if (canClose) {
            addCloseButton(chip, desk.deskId)
            chip.setOnLongClickListener { view ->
                callbacks?.onDeskMenu(desk.deskId, view)
                true
            }
            chip.setOnContextClickListener { view ->
                callbacks?.onDeskMenu(desk.deskId, view)
                true
            }
        }
        return chip
    }

    /** The icons of the desk's windows, a few at most, or Empty when it has none. */
    private fun addPreview(chip: LinearLayout, desk: Desk) {
        if (!desk.hasWindows) {
            chip.addView(createEmptyLabel(), createWrapParams())
            return
        }
        val size = toPx(ICON_SIZE_DP)
        desk.windowIcons.take(MAX_ICONS).forEachIndexed { index, icon ->
            val iconView =
                ImageView(context).apply {
                    // A copy: the window's own badge on the desk draws the same icon at its size.
                    setImageDrawable(icon.constantState?.newDrawable()?.mutate() ?: icon)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
            val params = LayoutParams(size, size)
            if (index > 0) params.marginStart = toPx(ICON_GAP_DP)
            chip.addView(iconView, params)
        }
    }

    private fun createLabel(text: String) =
        TextView(context).apply {
            this.text = text
            setTextColor(context.getColor(R.color.materialColorOnSurface))
            textSize = LABEL_TEXT_SP
            maxLines = 1
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

    private fun createEmptyLabel() =
        createLabel(context.getString(R.string.overview_desk_empty)).apply {
            alpha = EMPTY_LABEL_ALPHA
        }

    /** The X closing the desk, shown while the chip is hovered or has the keyboard focus. */
    private fun addCloseButton(chip: LinearLayout, deskId: Int) {
        val close =
            ImageView(context).apply {
                setImageResource(R.drawable.task_header_close_button)
                imageTintList =
                    ColorStateList.valueOf(context.getColor(R.color.materialColorOnSurface))
                setBackgroundResource(R.drawable.taskbar_hover_preview_close_background)
                val padding = toPx(CLOSE_PADDING_DP)
                setPadding(padding, padding, padding, padding)
                contentDescription = context.getString(R.string.overview_desk_close)
                tooltipText = contentDescription
                alpha = 0f
            }
        // A tap with a finger, where the X does not show, goes to the desk instead.
        close.setOnClickListener { view ->
            if (view.alpha > 0f) {
                callbacks?.onDeskCloseClicked(deskId, view)
            } else {
                callbacks?.onDeskClicked(deskId)
            }
        }
        val updateCloseAlpha = Runnable {
            val isCloseShown =
                chip.isHovered || close.isHovered || chip.isFocused || close.isFocused
            close.alpha = if (isCloseShown) 1f else 0f
        }
        // Posted: the hover and focus states change after the listeners run.
        val hoverListener =
            View.OnHoverListener { _, _ ->
                chip.post(updateCloseAlpha)
                false
            }
        val focusListener = View.OnFocusChangeListener { _, _ -> chip.post(updateCloseAlpha) }
        chip.setOnHoverListener(hoverListener)
        close.setOnHoverListener(hoverListener)
        chip.onFocusChangeListener = focusListener
        close.onFocusChangeListener = focusListener
        val size = toPx(CLOSE_SIZE_DP)
        chip.addView(close, LayoutParams(size, size).apply { marginStart = toPx(CLOSE_GAP_DP) })
    }

    /** Why no desk can be added: Shell's limit, as WMShell's DesktopConfig reads it. */
    private fun getDeskLimitText(): String {
        val limit = getDeskLimit()
        if (limit <= 0) return context.getString(R.string.overview_desk_limit_reached)
        return context.getString(R.string.overview_desk_limit, limit)
    }

    private fun getDeskLimit(): Int {
        val system = Resources.getSystem()
        val configId = system.getIdentifier(DESK_LIMIT_CONFIG, "integer", "android")
        val configLimit = if (configId != 0) system.getInteger(configId) else 0
        return SystemProperties.getInt(DESK_LIMIT_PROPERTY, configLimit)
    }

    private fun isOver(chip: View, rawX: Float, rawY: Float): Boolean {
        val location = IntArray(2)
        chip.getLocationOnScreen(location)
        chipBounds.set(location[0], location[1], location[0] + chip.width, location[1] + chip.height)
        return chipBounds.contains(rawX.toInt(), rawY.toInt())
    }

    private fun toPx(dp: Int) = (dp * resources.displayMetrics.density).roundToInt()

    private fun createWrapParams() =
        LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    private companion object {
        const val MAX_ICONS = 3
        const val ICON_SIZE_DP = 20
        const val ICON_GAP_DP = 4
        const val LABEL_GAP_DP = 8
        const val LABEL_TEXT_SP = 14f
        const val EMPTY_LABEL_ALPHA = 0.7f
        const val CLOSE_SIZE_DP = 28
        const val CLOSE_PADDING_DP = 5
        const val CLOSE_GAP_DP = 4
        const val OPAQUE_ALPHA = 255
        const val DISABLED_ALPHA = 97
        /** Shell's desk limit (DesktopConfigImpl.maxDeskLimit): the property wins over the config. */
        const val DESK_LIMIT_PROPERTY = "persist.wm.debug.desktop_max_desk_limit"
        const val DESK_LIMIT_CONFIG = "config_maxDesktopWindowingDesks"
    }
}
