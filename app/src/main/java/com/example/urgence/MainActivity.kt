package com.example.urgence

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.MotionEvent
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var layout: LinearLayout
    private lateinit var listContainer: LinearLayout
    private var currentFolder: String = ""
    private var currentMime: String = ""
    private val PIN_CODE = "1234"

    private fun boutonVert(texte: String, action: () -> Unit, stretch: Boolean = true): Button {
        return Button(this).apply {
            text = texte
            setTextColor(Color.WHITE)
            textSize = 15f
            isAllCaps = false

            val normal = GradientDrawable().apply {
                setColor(Color.parseColor("#2E7D32"))
                cornerRadius = 30f
                setStroke(3, Color.parseColor("#1B5E20"))
            }
            val pressed = GradientDrawable().apply {
                setColor(Color.parseColor("#1B5E20"))
                cornerRadius = 30f
                setStroke(3, Color.parseColor("#0D3D12"))
            }

            background = normal
            setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> v.background = pressed
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.background = normal
                }
                false
            }

            val params = if (stretch) {
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            } else {
                LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            }
            params.setMargins(6, 6, 6, 6)
            layoutParams = params

            elevation = 8f
            setOnClickListener { action() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestPerms()

        layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }

        layout.addView(TextView(this).apply {
            text = "🚨 Urgence Discrète"
            textSize = 20f
            setPadding(0, 0, 0, 8)
        })

        layout.addView(TextView(this).apply {
            text = "2× Vol+ puis 1× Vol− = VIDÉO\n2× Vol− puis 1× Vol+ = AUDIO\n1× Vol+ puis 1× Vol− = PHOTO\n3× Vol+ = STOP"
            textSize = 13f
            setPadding(0, 0, 0, 16)
        })

        layout.addView(boutonVert("Activer le service d'accessibilité") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        layout.addView(boutonVert("🎥 Voir les vidéos") {
            afficherFichiers("videos", "video/mp4")
        })

        layout.addView(boutonVert("🎙️ Voir les audios") {
            afficherFichiers("audios", "audio/mp4")
        })

        layout.addView(boutonVert("📷 Voir les photos") {
            afficherFichiers("photos", "image/jpeg")
        })

        listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        layout.addView(listContainer)

        setContentView(ScrollView(this).apply { addView(layout) })

        demanderPin()
    }

    private fun demanderPin() {
        val input = EditText(this).apply {
            hint = "Entrez le code PIN"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        AlertDialog.Builder(this)
            .setTitle("Code PIN")
            .setMessage("Entrez le code pour accéder à l'application")
            .setView(input)
            .setCancelable(false)
            .setPositiveButton("Valider") { dialog, _ ->
                if (input.text.toString() == PIN_CODE) {
                    dialog.dismiss()
                } else {
                    Toast.makeText(this, "Code incorrect", Toast.LENGTH_SHORT).show()
                    demanderPin()
                }
            }
            .show()
    }

    private fun afficherFichiers(dossier: String, mime: String) {
        currentFolder = dossier
        currentMime = mime
        listContainer.removeAllViews()
        val dir = File(getExternalFilesDir(null), dossier)

        if (!dir.exists() || dir.listFiles().isNullOrEmpty()) {
            listContainer.addView(TextView(this).apply {
                text = "Aucun fichier dans $dossier."
                setPadding(0, 16, 0, 0)
            })
            return
        }

        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return

        for (file in files) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 8, 0, 8)
            }

            row.addView(TextView(this).apply {
                text = file.name
                textSize = 13f
                setPadding(8, 4, 8, 4)
            })

            val buttonsRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            buttonsRow.addView(boutonVert("▶️ Ouvrir", stretch = false) {
                val uri = FileProvider.getUriForFile(
                    this@MainActivity,
                    "com.example.urgence.provider",
                    file
                )
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                try { startActivity(intent) }
                catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "Impossible d'ouvrir : ${e.message}", Toast.LENGTH_LONG).show()
                }
            })

            buttonsRow.addView(boutonVert("🗑️ Supprimer", stretch = false) {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Supprimer")
                    .setMessage("Supprimer ${file.name} ?")
                    .setPositiveButton("Oui") { _, _ ->
                        if (file.delete()) {
                            Toast.makeText(this@MainActivity, "Fichier supprimé", Toast.LENGTH_SHORT).show()
                            afficherFichiers(currentFolder, currentMime)
                        } else {
                            Toast.makeText(this@MainActivity, "Erreur de suppression", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .setNegativeButton("Non", null)
                    .show()
            })

            row.addView(buttonsRow)
            listContainer.addView(row)
        }
    }

    private fun requestPerms() {
        val perms = arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 1)
        }
    }
}
