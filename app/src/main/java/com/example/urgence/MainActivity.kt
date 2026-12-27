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
import androidx.core.content.FileProvider
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var layout: LinearLayout
    private lateinit var listContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestPerms()

        layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }

        layout.addView(TextView(this).apply {
            text = "🚨 Urgence Discrète"
            textSize = 20f
        })

        layout.addView(TextView(this).apply {
            text = "2× Vol+ puis 1× Vol− = VIDÉO\n2× Vol− puis 1× Vol+ = AUDIO\n1× Vol+ puis 1× Vol− = PHOTO\n3× Vol+ = STOP"
            textSize = 14f
            setPadding(0, 16, 0, 16)
        })

        layout.addView(Button(this).apply {
            text = "Activer le service d'accessibilité"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })

        layout.addView(Button(this).apply {
            text = "🎥 Voir les vidéos"
            setOnClickListener { afficherFichiers("videos", "video/mp4") }
        })

        layout.addView(Button(this).apply {
            text = "🎙️ Voir les audios"
            setOnClickListener { afficherFichiers("audios", "audio/mp4") }
        })

        layout.addView(Button(this).apply {
            text = "📷 Voir les photos"
            setOnClickListener { afficherFichiers("photos", "image/jpeg") }
        })

        listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        layout.addView(listContainer)

        setContentView(ScrollView(this).apply { addView(layout) })
    }

    private fun afficherFichiers(dossier: String, mime: String) {
        listContainer.removeAllViews()
        val dir = File(getExternalFilesDir(null), dossier)

        if (!dir.exists() || dir.listFiles().isNullOrEmpty()) {
            listContainer.addView(TextView
