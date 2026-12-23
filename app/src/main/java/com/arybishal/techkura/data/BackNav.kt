package com.arybishal.techkura.data

/** Pure back-button decision logic (unit-testable).
 *  Detail/overlay screens pop one step, tab screens go Home,
 *  Home root needs a double-back within the window to exit. */
object BackNav {
    enum class Action { POP_OVERLAY, GO_HOME, CONFIRM_EXIT, EXIT }

    const val DOUBLE_BACK_WINDOW_MS = 2_000L

    fun decide(
        overlayDepth: Int,
        tabIsHome: Boolean,
        lastExitPressMs: Long,
        nowMs: Long,
    ): Action = when {
        overlayDepth > 0 -> Action.POP_OVERLAY
        !tabIsHome -> Action.GO_HOME
        lastExitPressMs > 0 && nowMs - lastExitPressMs in 0..DOUBLE_BACK_WINDOW_MS ->
            Action.EXIT
        else -> Action.CONFIRM_EXIT
    }
}
