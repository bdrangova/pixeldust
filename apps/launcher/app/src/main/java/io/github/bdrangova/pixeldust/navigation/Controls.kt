package io.github.bdrangova.pixeldust.navigation

import android.view.KeyEvent
import android.view.KeyEvent.*

class Controls(private val session: Session) {
    fun handle(event: KeyEvent): Boolean {
        val key = event.keyCode
        val down = event.action == ACTION_DOWN && !session.launching
        val first = down && event.repeatCount == 0
        when (key) {
            KEYCODE_DPAD_LEFT -> if (down) session.move(-1, 0)
            KEYCODE_DPAD_RIGHT -> if (down) session.move(1, 0)
            KEYCODE_DPAD_UP -> if (down) session.move(0, -1)
            KEYCODE_DPAD_DOWN -> if (down) session.move(0, 1)
            KEYCODE_BUTTON_L1 -> if (first) session.switchSection(-1)
            KEYCODE_BUTTON_R1 -> if (first) session.switchSection(1)
            KEYCODE_TAB -> if (first) session.switchSection(if (event.isShiftPressed) -1 else 1)
            KEYCODE_DPAD_CENTER, KEYCODE_ENTER -> if (first) session.act(Action.Open)
            KEYCODE_BUTTON_A -> if (first) session.act(session.mapping.action(Button.A))
            KEYCODE_BUTTON_B -> if (first) session.act(session.mapping.action(Button.B))
            KEYCODE_BUTTON_X, KEYCODE_X -> if (first) session.act(session.mapping.action(Button.X))
            KEYCODE_BUTTON_Y, KEYCODE_Y -> if (first) session.act(session.mapping.action(Button.Y))
            KEYCODE_ESCAPE -> if (first) session.back()
            KEYCODE_BUTTON_START, KEYCODE_MENU, KEYCODE_S -> if (first && session.personal?.editing != true &&
                session.backups?.blockingSettings != true) {
                session.show(if (session.nav.sheet == Sheet.Settings) null else Sheet.Settings)
            }
            KEYCODE_BUTTON_SELECT, KEYCODE_F -> if (first) session.transfer()
            else -> return false
        }
        return true
    }
}
