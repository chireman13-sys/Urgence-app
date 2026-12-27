package com.example.urgence

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestPerms()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(48,48,48,48)
        }
        layout.addView(TextView(this).apply {
            text = "🚨 Urgence Discrète\n\n2× Vol+ puis 1× Vol− = VIDÉO (2 caméras)\n2× Vol− puis 1× Vol+ = AUDIO\n1× Vol+ puis 1× Vol− = PHOTO (2 caméras)\n3× Vol+ = STOP"
            textSize = 15f
        })
        layout.addView(Button(this).apply {
            text = "Activer le service d'accessibilité"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        setContentView(layout)
    }

    private fun requestPerms() {
        val perms = arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.POST_NOTIFICATIONS
        )
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty())
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 1)
    }
}
