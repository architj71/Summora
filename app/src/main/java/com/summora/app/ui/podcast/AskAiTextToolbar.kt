package com.summora.app.ui.podcast

import android.graphics.Rect as AndroidRect
import android.os.Build
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus

class AskAiTextToolbar(
    private val view: View,
    private val clipboardManager: ClipboardManager,
    private val onAskAiClicked: (String) -> Unit
) : TextToolbar {

    private var actionMode: ActionMode? = null
    private var currentRect: Rect = Rect.Zero
    private var copyCallback: (() -> Unit)? = null
    private var selectAllCallback: (() -> Unit)? = null

    override val status: TextToolbarStatus
        get() = if (actionMode == null) TextToolbarStatus.Hidden else TextToolbarStatus.Shown

    override fun hide() {
        actionMode?.finish()
        actionMode = null
    }

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
        currentRect = rect
        copyCallback = onCopyRequested
        selectAllCallback = onSelectAllRequested

        if (actionMode == null) {
            val callback = object : ActionMode.Callback2() {
                override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                    return true
                }

                override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
                    menu.clear()

                    // 1. "Ask AI" action item with highest priority
                    val askAiItem = menu.add(Menu.NONE, MENU_ITEM_ASK_AI, 0, "Ask AI")
                    askAiItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                    try {
                        askAiItem.setIcon(android.R.drawable.ic_menu_help)
                    } catch (_: Exception) { }

                    // 2. Standard Android selection actions
                    if (copyCallback != null) {
                        val copyItem = menu.add(Menu.NONE, android.R.id.copy, 1, android.R.string.copy)
                        copyItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                    }

                    if (selectAllCallback != null) {
                        val selectAllItem = menu.add(Menu.NONE, android.R.id.selectAll, 2, android.R.string.selectAll)
                        selectAllItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                    }

                    return true
                }

                override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                    when (item.itemId) {
                        MENU_ITEM_ASK_AI -> {
                            val previousClip = clipboardManager.getText()
                            copyCallback?.invoke()
                            val selectedText = clipboardManager.getText()?.text ?: ""
                            if (previousClip != null) {
                                clipboardManager.setText(previousClip)
                            }
                            mode.finish()
                            if (selectedText.isNotBlank()) {
                                onAskAiClicked(selectedText.trim())
                            }
                            return true
                        }
                        android.R.id.copy -> {
                            copyCallback?.invoke()
                            mode.finish()
                            return true
                        }
                        android.R.id.selectAll -> {
                            selectAllCallback?.invoke()
                            return true
                        }
                    }
                    return false
                }

                override fun onDestroyActionMode(mode: ActionMode) {
                    actionMode = null
                }

                override fun onGetContentRect(mode: ActionMode, view: View, outRect: AndroidRect) {
                    outRect.set(
                        currentRect.left.toInt(),
                        currentRect.top.toInt(),
                        currentRect.right.toInt(),
                        currentRect.bottom.toInt()
                    )
                }
            }

            actionMode = view.startActionMode(callback, ActionMode.TYPE_FLOATING)
        } else {
            actionMode?.invalidate()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    actionMode?.invalidateContentRect()
                } catch (_: Throwable) { }
            }
        }
    }

    companion object {
        private const val MENU_ITEM_ASK_AI = 20001
    }
}
