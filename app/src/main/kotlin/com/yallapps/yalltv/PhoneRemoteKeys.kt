package com.yallapps.yalltv

import android.app.Activity
import android.os.SystemClock
import android.view.KeyEvent
import com.yallapps.yalltv.domain.repository.RemoteKey

/** Replays a phone remote button as a key press in this activity (focus, back, player keys all apply). */
internal fun Activity.pressRemoteKey(key: RemoteKey) {
    val code = when (key) {
        RemoteKey.UP -> KeyEvent.KEYCODE_DPAD_UP
        RemoteKey.DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
        RemoteKey.LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
        RemoteKey.RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT
        RemoteKey.OK -> KeyEvent.KEYCODE_DPAD_CENTER
        RemoteKey.BACK -> KeyEvent.KEYCODE_BACK
        RemoteKey.PLAY_PAUSE -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        RemoteKey.CHANNEL_UP -> KeyEvent.KEYCODE_CHANNEL_UP
        RemoteKey.CHANNEL_DOWN -> KeyEvent.KEYCODE_CHANNEL_DOWN
    }
    val now = SystemClock.uptimeMillis()
    dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
    dispatchKeyEvent(KeyEvent(now, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, code, 0))
}
