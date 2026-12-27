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

package com.android.launcher3.taskbar

import android.content.Context
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import android.widget.TextView
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.R
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.popup.SystemShortcut
import com.android.launcher3.util.Executors.UI_HELPER_EXECUTOR
import com.android.launcher3.views.ActivityContext
import com.android.quickstep.SystemUiProxy
import com.android.wm.shell.shared.desktopmode.DesktopModeTransitionSource

/**
 * PC: a menu item of the taskbar that moves the window [taskId] to the desk [deskId], shown as
 * "Move to Desktop [number]" (the number the Overview gives the desk). [index] is the item's
 * position among the desk items, which keeps its accessibility action apart from the others.
 */
class MoveToDeskTaskbarShortcut<T>(
    target: T,
    itemInfo: ItemInfo?,
    originalView: View?,
    private val taskId: Int,
    private val deskId: Int,
    private val number: Int,
    index: Int,
) :
    SystemShortcut<T>(
        R.drawable.ic_desktop_add,
        R.string.move_to_desk_taskbar,
        target,
        itemInfo,
        originalView,
    ) where T : Context?, T : ActivityContext? {

    init {
        mAccessibilityActionId = ACCESSIBILITY_IDS[index]
    }

    private fun labelOf(context: Context) = context.getString(R.string.move_to_desk_taskbar, number)

    override fun getFormattedLabel(context: Context) = labelOf(context)

    override fun setIconAndLabelFor(iconView: View, labelView: TextView) {
        iconView.setBackgroundResource(iconResId)
        labelView.text = labelOf(labelView.context)
    }

    override fun setIconAndContentDescriptionFor(view: ImageView) {
        view.setImageResource(iconResId)
        view.contentDescription = labelOf(view.context)
    }

    override fun createAccessibilityAction(context: Context) =
        AccessibilityNodeInfo.AccessibilityAction(mAccessibilityActionId, labelOf(context))

    override fun onClick(v: View?) {
        val context = mTarget as Context
        AbstractFloatingView.closeAllOpenViews(mTarget)
        UI_HELPER_EXECUTOR.execute {
            SystemUiProxy.INSTANCE.get(context)
                .moveTaskToDesk(taskId, deskId, DesktopModeTransitionSource.TASKBAR) {}
        }
    }

    companion object {
        /** The most desks the menu lists an item for. */
        const val MAX_DESKS = 8

        /** One accessibility action id per menu position. */
        private val ACCESSIBILITY_IDS = IntArray(MAX_DESKS) { View.generateViewId() }
    }
}
