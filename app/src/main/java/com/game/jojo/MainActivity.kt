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
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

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
                titleText.text = "Pilih File ROM Arcade (.zip)"
                descText.text = "Pilih file ROM FBNeo CPS-3 asli (jojoba.zip atau jojoban.zip). Jangan diekstrak dan bukan ISO PS1/Dreamcast."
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
                    "✓ Romset: ${romFile.name} ($sizeMb)\n" +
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
        val rawName = getFileName(uri) ?: "jojoba.zip"
        if (!rawName.lowercase().endsWith(".zip")) {
            Toast.makeText(this, "Harap pilih file arsip berformat .zip!", Toast.LENGTH_LONG).show()
            return
        }

        progressBar.visibility = View.VISIBLE
        primaryBtn.isEnabled = false
        primaryBtn.text = "MEMERIKSA & MENGINSTAL..."
        descText.text = "Memvalidasi struktur romset FBNeo dari $rawName..."

        lifecycleScope.launch(Dispatchers.IO) {
            val tempInput = File(cacheDir, "import_temp.zip")
            try {
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempInput).use { output ->
                        input.copyTo(output, bufferSize = 65536)
                    }
                }

                // Inspect entries safely using ZipFile (handles duplicate & nested entries)
                val entryNames = mutableListOf<String>()
                var hasNestedFolders = false
                var hasDuplicateNames = false
                val checkSet = HashSet<String>()

                ZipFile(tempInput).use { zipFile ->
                    val entries = zipFile.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        if (!entry.isDirectory) {
                            entryNames.add(entry.name)
                            if (entry.name.contains("/")) hasNestedFolders = true
                            val flat = entry.name.substringAfterLast('/').lowercase()
                            if (!checkSet.add(flat)) hasDuplicateNames = true
                        }
                    }
                }

                if (entryNames.isEmpty()) {
                    tempInput.delete()
                    withContext(Dispatchers.Main) {
                        progressBar.visibility = View.GONE
                        primaryBtn.isEnabled = true
                        showRomErrorDialog("File ZIP Kosong", "Arsip ZIP yang dipilih tidak berisi file game di dalamnya.")
                        updateUI()
                    }
                    return@launch
                }

                val lowerEntries = entryNames.map { it.substringAfterLast('/').lowercase() }
                val isConsoleDisc = lowerEntries.any {
                    it.endsWith(".bin") || it.endsWith(".cue") || it.endsWith(".iso") ||
                        it.endsWith(".img") || it.endsWith(".pbp") || it.endsWith(".chd")
                }

                if (isConsoleDisc) {
                    tempInput.delete()
                    withContext(Dispatchers.Main) {
                        progressBar.visibility = View.GONE
                        primaryBtn.isEnabled = true
                        showRomErrorDialog(
                            "Format ROM Tidak Cocok (Bukan FBNeo)",
                            "File ZIP ini berisi file ISO/BIN/CUE (versi PS1 atau Dreamcast).\n\n" +
                                "Mesin FinalBurn Neo membutuhkan ROM Arcade CPS-3 asli:\n" +
                                "• jojoba.zip (JoJo's Bizarre Adventure: Heritage for the Future)\n" +
                                "• jojoban.zip (Versi Jepang No-CD)\n" +
                                "• jojo.zip (JoJo's Venture)"
                        )
                        updateUI()
                    }
                    return@launch
                }

                val canonicalName = resolveCanonicalFbneoName(rawName, lowerEntries)

                val romDir = File(filesDir, "roms").apply { mkdirs() }
                romDir.listFiles()?.forEach { it.delete() }
                val destFile = File(romDir, canonicalName)

                if (hasNestedFolders || hasDuplicateNames) {
                    // Deduplicate and flatten entries safely so ZipException never occurs
                    ZipFile(tempInput).use { zipFile ->
                        val allEntries = zipFile.entries().toList()
                            .filter { !it.isDirectory }
                            // Prioritize root-level files first before subfolder clone files
                            .sortedBy { if (it.name.contains("/")) 1 else 0 }

                        val writtenNames = HashSet<String>()
                        ZipOutputStream(FileOutputStream(destFile)).use { zos ->
                            val buf = ByteArray(65536)
                            for (entry in allEntries) {
                                val flatName = entry.name.substringAfterLast('/')
                                if (flatName.isEmpty()) continue
                                if (!writtenNames.add(flatName.lowercase())) continue

                                zos.putNextEntry(ZipEntry(flatName))
                                zipFile.getInputStream(entry).use { input ->
                                    var len: Int
                                    while (input.read(buf).also { len = it } > 0) {
                                        zos.write(buf, 0, len)
                                    }
                                }
                                zos.closeEntry()
                            }
                        }
                    }
                } else {
                    tempInput.copyTo(destFile, overwrite = true)
                }
                tempInput.delete()

                prefs.edit().putString("installed_rom_path", destFile.absolutePath).apply()

                withContext(Dispatchers.Main) {
                    progressBar.visibility = View.GONE
                    Toast.makeText(
                        this@MainActivity,
                        "Romset $canonicalName siap dimainkan!",
                        Toast.LENGTH_SHORT
                    ).show()
                    updateUI()
                }
            } catch (e: Exception) {
                tempInput.delete()
                withContext(Dispatchers.Main) {
                    progressBar.visibility = View.GONE
                    primaryBtn.isEnabled = true
                    Toast.makeText(this@MainActivity, "Gagal mengimpor: ${e.message}", Toast.LENGTH_LONG).show()
                    updateUI()
                }
            }
        }
    }

    private fun resolveCanonicalFbneoName(rawFileName: String, internalFiles: List<String>): String {
        val knownSets = listOf(
            "jojobanr1", "jojobaner1", "jojoban", "jojoba",
            "jojonr1", "jojonr2", "jojon", "jojo"
        )
        val cleanBase = rawFileName.substringBeforeLast('.').lowercase()

        for (set in knownSets) {
            if (cleanBase == set || cleanBase.startsWith("$set ") ||
                cleanBase.startsWith("${set}_") || cleanBase.startsWith("$set(")
            ) {
                return "$set.zip"
            }
        }

        if (internalFiles.any { it.contains("990927") || it.contains("jojobanr1") }) return "jojobanr1.zip"
        if (internalFiles.any { it.contains("990913") || it.contains("jojoban") }) return "jojoban.zip"
        if (internalFiles.any { it.contains("981202") || it.contains("jojon") }) return "jojon.zip"

        if (cleanBase.contains("jojo") || internalFiles.any { it.startsWith("jojoba") }) {
            return if (cleanBase.contains("venture")) "jojo.zip" else "jojoba.zip"
        }

        return rawFileName.lowercase()
    }

    private fun showRomErrorDialog(title: String, message: String) {
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("MENGERTI", null)
            .show()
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
