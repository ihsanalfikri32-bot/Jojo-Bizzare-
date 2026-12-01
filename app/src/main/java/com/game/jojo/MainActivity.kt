package com.game.jojo

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private val prefs by lazy { getSharedPreferences("jojo_launcher_prefs", Context.MODE_PRIVATE) }

    private lateinit var stepBadge: TextView
    private lateinit var titleText: TextView
    private lateinit var descText: TextView
    private lateinit var statusBox: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var primaryBtn: Button
    private lateinit var settingsBtn: Button
    private lateinit var secondaryBtn: Button

    private val openSaveDirLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            contentResolver.takePersistableUriPermission(uri, flags)
            prefs.edit().putString("save_tree_uri", uri.toString()).apply()
            updateUI()
            if (getInstalledRom() == null) {
                launchZipPicker()
            }
        } else {
            Toast.makeText(this, "Izin folder save diperlukan untuk melanjutkan.", Toast.LENGTH_SHORT).show()
        }
    }

    private val openRomLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            installRomFromUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildLayout()
        updateUI()

        if (!hasSavePermission()) {
            window.decorView.postDelayed({ openSaveDirLauncher.launch(null) }, 350)
        } else if (getInstalledRom() == null) {
            window.decorView.postDelayed({ launchZipPicker() }, 350)
        }
    }

    override fun onResume() {
        super.onResume()
        updateUI()
    }

    private fun buildLayout() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0E0E14"))
            setPadding(64, 64, 64, 64)
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(56, 60, 56, 56)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#181824"))
                cornerRadius = 42f
                setStroke(3, Color.parseColor("#D4AF37"))
            }
        }

        stepBadge = TextView(this).apply {
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#D4AF37"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 16)
        }

        titleText = TextView(this).apply {
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 18)
        }

        descText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#B8B8CC"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 32)
        }

        statusBox = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#A5D6A7"))
            gravity = Gravity.START
            setPadding(36, 26, 36, 26)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#11111A"))
                cornerRadius = 24f
            }
            visibility = View.GONE
        }

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            visibility = View.GONE
            setPadding(0, 24, 0, 24)
        }

        primaryBtn = Button(this).apply {
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0E0E14"))
            setPadding(48, 32, 48, 32)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#D4AF37"))
                cornerRadius = 28f
            }
        }

        settingsBtn = Button(this).apply {
            text = "PENGATURAN & CHEAT"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(36, 26, 36, 26)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#222232"))
                cornerRadius = 26f
                setStroke(2, Color.parseColor("#66D4AF37"))
            }
            setOnClickListener {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }
        }

        secondaryBtn = Button(this).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#B8B8CC"))
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(24, 24, 24, 8)
            visibility = View.GONE
        }

        card.addView(stepBadge)
        card.addView(titleText)
        card.addView(descText)
        card.addView(statusBox)
        card.addView(progressBar)
        card.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(1, 28) })
        card.addView(primaryBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        card.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(1, 20) })
        card.addView(settingsBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        card.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(1, 20) })
        card.addView(secondaryBtn)

        root.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        setContentView(root)
    }

    private fun updateUI() {
        val romFile = getInstalledRom()
        val resPct = (SettingsManager.getResolutionScale(this) * 100).toInt()
        val ratio = SettingsManager.getAspectRatio(this)
        val activeCheatsCount = CheatManager.getAllCheats(this).count { it.enabled }

        when {
            !hasSavePermission() -> {
                stepBadge.text = "JOJO BIZZARE • LANGKAH 1 DARI 2"
                titleText.text = "Izinkan Folder Save Game"
                descText.text = "Pilih atau buat folder penyimpanan agar progres permainan dan save state tersimpan aman."
                statusBox.visibility = View.GONE
                secondaryBtn.visibility = View.GONE
                primaryBtn.isEnabled = true
                primaryBtn.text = "IZINKAN FOLDER SAVE"
                primaryBtn.setOnClickListener { openSaveDirLauncher.launch(null) }
            }
            romFile == null -> {
                stepBadge.text = "JOJO BIZZARE • LANGKAH 2 DARI 2"
                titleText.text = "Pilih File Game (.zip)"
                descText.text = "Mesin FinalBurn Neo sudah tertanam. Pilih file jojoba.zip atau jojoban.zip untuk diinstal otomatis ke data aplikasi."
                statusBox.visibility = View.VISIBLE
                statusBox.text = "✓ Folder Save: Diizinkan\n• File Game: Belum diimpor"
                secondaryBtn.visibility = View.VISIBLE
                secondaryBtn.text = "Ubah Folder Save"
                secondaryBtn.setOnClickListener { openSaveDirLauncher.launch(null) }
                primaryBtn.isEnabled = true
                primaryBtn.text = "PILIH FILE GAME (.ZIP)"
                primaryBtn.setOnClickListener { launchZipPicker() }
            }
            else -> {
                val sizeMb = String.format("%.1f MB", romFile.length() / (1024.0 * 1024.0))
                stepBadge.text = "JOJO BIZZARE • CPS-3 ENGINE"
                titleText.text = "Siap Dimainkan"
                descText.text = "Data game telah terpasang di penyimpanan aplikasi dan siap dijalankan."
                statusBox.visibility = View.VISIBLE
                statusBox.text = "✓ Mesin: FinalBurn Neo (Tertanam)\n" +
                    "✓ Game: ${romFile.name} ($sizeMb)\n" +
                    "✓ Tampilan: Resolusi $resPct% • Rasio $ratio\n" +
                    "✓ Cheat Aktif: $activeCheatsCount fitur"
                primaryBtn.isEnabled = true
                primaryBtn.text = "MAIN SEKARANG"
                primaryBtn.setOnClickListener {
                    syncSavesToInternal()
                    val intent = Intent(this, GameActivity::class.java).apply {
                        putExtra("ROM_PATH", romFile.absolutePath)
                    }
                    startActivity(intent)
                }
                secondaryBtn.visibility = View.VISIBLE
                secondaryBtn.text = "Ganti File Game (.zip)"
                secondaryBtn.setOnClickListener { launchZipPicker() }
            }
        }
    }

    private fun launchZipPicker() {
        openRomLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
    }

    private fun installRomFromUri(uri: Uri) {
        val fileName = getFileName(uri) ?: "jojoba.zip"
        if (!fileName.lowercase().endsWith(".zip")) {
            Toast.makeText(this, "Harap pilih file arsip berformat .zip!", Toast.LENGTH_LONG).show()
            return
        }

        progressBar.visibility = View.VISIBLE
        primaryBtn.isEnabled = false
        primaryBtn.text = "MENGINSTAL GAME..."
        descText.text = "Menyalin $fileName ke dalam data aplikasi. Mohon tunggu sebentar..."

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val romDir = File(filesDir, "roms").apply { mkdirs() }
                romDir.listFiles()?.forEach { it.delete() }
                val destFile = File(romDir, fileName)

                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output, bufferSize = 65536)
                    }
                }

                prefs.edit().putString("installed_rom_path", destFile.absolutePath).apply()

                withContext(Dispatchers.Main) {
                    progressBar.visibility = View.GONE
                    Toast.makeText(this@MainActivity, "Instalasi game selesai!", Toast.LENGTH_SHORT).show()
                    updateUI()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    progressBar.visibility = View.GONE
                    primaryBtn.isEnabled = true
                    Toast.makeText(this@MainActivity, "Gagal mengimpor: ${e.message}", Toast.LENGTH_LONG).show()
                    updateUI()
                }
            }
        }
    }

    private fun hasSavePermission(): Boolean {
        val uriStr = prefs.getString("save_tree_uri", null) ?: return false
        val uri = Uri.parse(uriStr)
        return contentResolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }
    }

    private fun getInstalledRom(): File? {
        val path = prefs.getString("installed_rom_path", null) ?: return null
        val file = File(path)
        return if (file.exists() && file.length() > 0) file else null
    }

    private fun getFileName(uri: Uri): String? {
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && index >= 0) return cursor.getString(index)
        }
        return uri.lastPathSegment
    }

    private fun syncSavesToInternal() {
        val uriStr = prefs.getString("save_tree_uri", null) ?: return
        val tree = DocumentFile.fromTreeUri(this, Uri.parse(uriStr)) ?: return
        val internalSaveDir = File(filesDir, "saves").apply { mkdirs() }
        tree.listFiles().forEach { doc ->
            val name = doc.name ?: return@forEach
            if (doc.isFile) {
                val target = File(internalSaveDir, name)
                if (!target.exists() || doc.lastModified() > target.lastModified()) {
                    contentResolver.openInputStream(doc.uri)?.use { input ->
                        FileOutputStream(target).use { output -> input.copyTo(output) }
                    }
                }
            }
        }
    }
}
