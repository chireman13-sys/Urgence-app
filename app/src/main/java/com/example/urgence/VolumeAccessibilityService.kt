package com.example.urgence

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

class VolumeAccessibilityService : AccessibilityService() {
    private val seq = mutableListOf<Char>()
    private var lastTime = 0L

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val sign = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP   -> '+'
            KeyEvent.KEYCODE_VOLUME_DOWN -> '-'
            else -> return false
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastTime > 1500) seq.clear()
        lastTime = now
        seq.add(sign)

        when (seq.joinToString("")) {
            "++-" -> { trigger("video"); seq.clear() }
            "--+" -> { trigger("audio"); seq.clear() }
            "+-"  -> { trigger("photo"); seq.clear() }
            "+++" -> { trigger("stop");  seq.clear() }
        }
        return false // ← laisse le système gérer le volume normalement
    }

    private fun trigger(mode: String) {
        startForegroundService(Intent(this, RecorderService::class.java).putExtra("mode", mode))
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
