package com.game.jojo

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.ShaderConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class GameActivity : AppCompatActivity() {

    private data class HudControlSpec(
        val id: String,
        val displayName: String,
        val view: View,
        val widthDp: Int,
        val heightDp: Int
    )

    private lateinit var retroView: GLRetroView
    private lateinit var hudContainer: FrameLayout
    private var editOverlay: FrameLayout? = null

    private lateinit var dpadView: GlassDpadView
    private val allHudButtons = mutableListOf<GlassHudButton>()
    private val controlSpecs = mutableListOf<HudControlSpec>()

    private var isMacroRunning = false
    private var isEditHudMode = false
    private var isTurboSpeed = false
    private var hapticEnabled = true

    private val BTN_LIGHT = KeyEvent.KEYCODE_BUTTON_Y
    private val BTN_MEDIUM = KeyEvent.KEYCODE_BUTTON_X
    private val BTN_HEAVY = KeyEvent.KEYCODE_BUTTON_B
    private val BTN_STAND = KeyEvent.KEYCODE_BUTTON_A
    private val BTN_COIN = KeyEvent.KEYCODE_BUTTON_SELECT
    private val BTN_START = KeyEvent.KEYCODE_BUTTON_START

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableFullScreen()

        val romPath = intent.getStringExtra("ROM_PATH")
        if (romPath.isNullOrEmpty() || !File(romPath).exists()) {
            Toast.makeText(this, "File game tidak ditemukan!", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        isEditHudMode = intent.getBooleanExtra("EDIT_HUD_MODE", false)

        val coreFile = File(applicationInfo.nativeLibraryDir, "libfbneo_libretro_android.so")
        val saveDir = File(filesDir, "saves").apply { mkdirs() }
        val systemDir = File(filesDir, "system").apply { mkdirs() }

        val data = GLRetroViewData(this).apply {
            coreFilePath = coreFile.absolutePath
            gameFilePath = romPath
            savesDirectory = saveDir.absolutePath
            systemDirectory = systemDir.absolutePath
            shader = resolveShaderConfig()
        }

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        retroView = GLRetroView(this, data)
        lifecycle.addObserver(retroView)
        root.addView(retroView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
            Gravity.CENTER
        ))

        hudContainer = buildIndividualTransparentHud()
        root.addView(hudContainer, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        setContentView(root)

        root.post {
            applyGraphicsAndAudioSettings()
            applySavedHudPositions()
            if (isEditHudMode) {
                enterHudEditMode(root)
            }
        }

        root.postDelayed({ applyActiveCheats() }, 900)
    }

    override fun onResume() {
        super.onResume()
        if (::retroView.isInitialized && ::hudContainer.isInitialized) {
            applyGraphicsAndAudioSettings()
            applySavedHudPositions()
            applyActiveCheats()
        }
    }

    private fun applyActiveCheats() {
        try {
            for (i in 0 until 16) {
                retroView.setCheat(i, false, "")
            }
            val cheats = CheatManager.getAllCheats(this)
            cheats.forEachIndexed { index, item ->
                retroView.setCheat(index, item.enabled, item.code)
            }
        } catch (_: Exception) {
        }
    }

    private fun resolveShaderConfig(): ShaderConfig {
        val hasModernVulkan = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL, 1)

        return when (SettingsManager.getGpuMode(this)) {
            "MALI_FAST" -> ShaderConfig.Default
            "SHARP" -> ShaderConfig.Sharp
            "CRT" -> ShaderConfig.CRT
            else -> if (hasModernVulkan) ShaderConfig.Sharp else ShaderConfig.Default
        }
    }

    private fun applyGraphicsAndAudioSettings() {
        retroView.audioEnabled = SettingsManager.isAudioEnabled(this)
        hapticEnabled = SettingsManager.isHapticEnabled(this)
        dpadView.hapticEnabled = hapticEnabled
        allHudButtons.forEach { it.hapticEnabled = hapticEnabled }

        val parentW = (retroView.parent as? View)?.width ?: resources.displayMetrics.widthPixels
        val parentH = (retroView.parent as? View)?.height ?: resources.displayMetrics.heightPixels
        if (parentW <= 0 || parentH <= 0) return

        val ratioMode = SettingsManager.getAspectRatio(this)
        val targetW: Int
        val targetH: Int

        when (ratioMode) {
            "4:3" -> {
                targetH = parentH
                targetW = ((parentH * 4f) / 3f).toInt().coerceAtMost(parentW)
            }
            "16:10" -> {
                targetH = parentH
                targetW = ((parentH * 16f) / 10f).toInt().coerceAtMost(parentW)
            }
            else -> {
                targetW = parentW
                targetH = parentH
            }
        }

        retroView.layoutParams = FrameLayout.LayoutParams(targetW, targetH, Gravity.CENTER)

        val resScale = SettingsManager.getResolutionScale(this)
        val surfaceW = (targetW * resScale).toInt().coerceAtLeast(384)
        val surfaceH = (targetH * resScale).toInt().coerceAtLeast(224)
        try {
            retroView.holder.setFixedSize(surfaceW, surfaceH)
        } catch (_: Exception) {
        }

        // Apply individual scale & opacity per icon/button
        hudContainer.alpha = 1.0f
        controlSpecs.forEach { spec ->
            val s = SettingsManager.getControlScale(this, spec.id)
            val a = SettingsManager.getControlAlpha(this, spec.id)
            spec.view.scaleX = s
            spec.view.scaleY = s
            spec.view.alpha = a
        }
    }

    private fun getDefaultPositionsMap(): Map<String, Pair<Float, Float>> {
        val density = resources.displayMetrics.density
        fun dp(v: Int): Float = v * density
        val parentW = hudContainer.width.toFloat()
        val parentH = hudContainer.height.toFloat()

        // Top pill row: COIN (68), START (68), 1X (58), MENU (68) with 8dp gap
        val totalTopW = dp(68 + 8 + 68 + 8 + 58 + 8 + 68)
        val topStartX = ((parentW - totalTopW) / 2f).coerceAtLeast(dp(8))
        val topY = dp(10)

        // Core attack row (bottom-right): L (60), M (60), H (60), S (64) with 11dp gap
        val coreBottomY = parentH - dp(60) - dp(20)
        val btnSX = parentW - dp(24) - dp(64)
        val btnHX = btnSX - dp(11) - dp(60)
        val btnMX = btnHX - dp(11) - dp(60)
        val btnLX = btnMX - dp(11) - dp(60)

        // Skill macro row (above core row): ROLL (54), TANDEM (54), RUSH (54), SUPER (56) with 10dp gap
        val skillBottomY = parentH - dp(54) - dp(96)
        val superX = parentW - dp(24) - dp(56)
        val rushX = superX - dp(10) - dp(54)
        val tandemX = rushX - dp(10) - dp(54)
        val rollX = tandemX - dp(10) - dp(54)

        return mapOf(
            "DPAD" to (dp(24) to (parentH - dp(154) - dp(22))),
            "BTN_L" to (btnLX to coreBottomY),
            "BTN_M" to (btnMX to coreBottomY),
            "BTN_H" to (btnHX to coreBottomY),
            "BTN_S" to (btnSX to (parentH - dp(64) - dp(18))),
            "BTN_ROLL" to (rollX to skillBottomY),
            "BTN_TANDEM" to (tandemX to skillBottomY),
            "BTN_RUSH" to (rushX to skillBottomY),
            "BTN_SUPER" to (superX to (parentH - dp(56) - dp(95))),
            "BTN_COIN" to (topStartX to topY),
            "BTN_START" to ((topStartX + dp(76)) to topY),
            "BTN_TURBO" to ((topStartX + dp(152)) to topY),
            "BTN_MENU" to ((topStartX + dp(218)) to topY)
        )
    }

    private fun applySavedHudPositions() {
        val parentW = hudContainer.width.toFloat()
        val parentH = hudContainer.height.toFloat()
        if (parentW <= 0f || parentH <= 0f) return

        val defaults = getDefaultPositionsMap()
        controlSpecs.forEach { spec ->
            val (savedX, savedY) = SettingsManager.getControlPos(this, spec.id)
            val (defX, defY) = defaults[spec.id] ?: (0f to 0f)
            val targetX = if (savedX >= 0f) savedX else defX
            val targetY = if (savedY >= 0f) savedY else defY

            val w = if (spec.view.width > 0) spec.view.width.toFloat() else (spec.widthDp * resources.displayMetrics.density)
            val h = if (spec.view.height > 0) spec.view.height.toFloat() else (spec.heightDp * resources.displayMetrics.density)

            spec.view.x = targetX.coerceIn(0f, (parentW - w).coerceAtLeast(0f))
            spec.view.y = targetY.coerceIn(0f, (parentH - h).coerceAtLeast(0f))
        }
    }

    private fun resetAllControlsToDefaults() {
        val defaults = getDefaultPositionsMap()
        controlSpecs.forEach { spec ->
            val (defX, defY) = defaults[spec.id] ?: (0f to 0f)
            spec.view.x = defX
            spec.view.y = defY
            spec.view.scaleX = 1.0f
            spec.view.scaleY = 1.0f
            spec.view.alpha = 0.65f
        }
    }

    private fun buildIndividualTransparentHud(): FrameLayout {
        val hud = FrameLayout(this)
        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()
        allHudButtons.clear()
        controlSpecs.clear()

        val sendKey = { action: Int, code: Int -> retroView.sendKeyEvent(action, code) }

        fun registerControl(id: String, name: String, view: View, wDp: Int, hDp: Int) {
            controlSpecs.add(HudControlSpec(id, name, view, wDp, hDp))
            hud.addView(view, FrameLayout.LayoutParams(dp(wDp), dp(hDp)))
        }

        // 1. Top utility pills (each individually movable/resizable/opacity)
        val coinPill = HudPillFactory.createGlassPill(this, "COIN", BTN_COIN, { isEditHudMode }, { hapticEnabled }, sendKey)
        val startPill = HudPillFactory.createGlassPill(this, "START", BTN_START, { isEditHudMode }, { hapticEnabled }, sendKey)
        val turboPill = HudPillFactory.createGlassPill(this, "1X", -1, { isEditHudMode }, { hapticEnabled }, sendKey).apply {
            setOnClickListener {
                if (isEditHudMode) return@setOnClickListener
                isTurboSpeed = !isTurboSpeed
                retroView.frameSpeed = if (isTurboSpeed) 2 else 1
                text = if (isTurboSpeed) "2X >>" else "1X"
                if (hapticEnabled) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
        }
        val menuPill = HudPillFactory.createGlassPill(this, "MENU", -1, { isEditHudMode }, { hapticEnabled }, sendKey).apply {
            setOnClickListener {
                if (!isEditHudMode) showInGameQuickMenu()
            }
        }

        registerControl("BTN_COIN", "COIN", coinPill, 68, 28)
        registerControl("BTN_START", "START", startPill, 68, 28)
        registerControl("BTN_TURBO", "SPEED 1X/2X", turboPill, 58, 28)
        registerControl("BTN_MENU", "MENU", menuPill, 68, 28)

        // 2. D-Pad
        dpadView = GlassDpadView(this).apply {
            onDirectionKey = sendKey
        }
        registerControl("DPAD", "D-PAD", dpadView, 154, 154)

        // 3. Skill shortcut icons (each individual)
        val rollBtn = GlassHudButton(this, "ROLL", HudIconType.ROLL, "btn_roll", isSkill = true) { _ ->
            triggerChordMacro(listOf(BTN_LIGHT, BTN_MEDIUM, BTN_HEAVY))
        }
        val tandemBtn = GlassHudButton(this, "TANDEM", HudIconType.TANDEM, "btn_tandem", isSkill = true) { facingRight ->
            triggerQuarterCircle(forward = !facingRight, attackButtons = listOf(BTN_STAND))
        }
        val rushBtn = GlassHudButton(this, "RUSH", HudIconType.RUSH, "btn_rush", isSkill = true) { facingRight ->
            triggerQuarterCircle(forward = facingRight, attackButtons = listOf(BTN_HEAVY))
        }
        val superBtn = GlassHudButton(this, "SUPER", HudIconType.SUPER, "btn_super", isSkill = true) { facingRight ->
            triggerQuarterCircle(forward = facingRight, attackButtons = listOf(BTN_LIGHT, BTN_MEDIUM))
        }
        allHudButtons.addAll(listOf(rollBtn, tandemBtn, rushBtn, superBtn))

        registerControl("BTN_ROLL", "ICON ROLL", rollBtn, 54, 54)
        registerControl("BTN_TANDEM", "ICON TANDEM", tandemBtn, 54, 54)
        registerControl("BTN_RUSH", "ICON RUSH", rushBtn, 54, 54)
        registerControl("BTN_SUPER", "ICON SUPER", superBtn, 56, 56)

        // 4. Core CPS-3 buttons L, M, H, S (each individual)
        val btnL = createCoreButton("L", HudIconType.LIGHT, "btn_l", BTN_LIGHT)
        val btnM = createCoreButton("M", HudIconType.MEDIUM, "btn_m", BTN_MEDIUM)
        val btnH = createCoreButton("H", HudIconType.HEAVY, "btn_h", BTN_HEAVY)
        val btnS = createCoreButton("S", HudIconType.STAND, "btn_s", BTN_STAND)
        allHudButtons.addAll(listOf(btnL, btnM, btnH, btnS))

        registerControl("BTN_L", "TOMBOL L", btnL, 60, 60)
        registerControl("BTN_M", "TOMBOL M", btnM, 60, 60)
        registerControl("BTN_H", "TOMBOL H", btnH, 60, 60)
        registerControl("BTN_S", "TOMBOL S", btnS, 64, 64)

        return hud
    }

    private fun createCoreButton(label: String, type: HudIconType, resName: String, keyCode: Int): GlassHudButton {
        return GlassHudButton(this, label, type, resName, isSkill = false).apply {
            onPressStateChanged = { pressed ->
                retroView.sendKeyEvent(if (pressed) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, keyCode)
            }
        }
    }

    private fun setHudEditFlag(editing: Boolean) {
        isEditHudMode = editing
        dpadView.isEditMode = editing
        allHudButtons.forEach { it.isEditMode = editing }
    }

    private fun showInGameQuickMenu() {
        val options = arrayOf(
            "Cheat & Unlock All Characters",
            "Quick Save State (Simpan Posisi)",
            "Quick Load State (Muat Posisi)",
            "Atur Tata Letak Per Tombol (Posisi, Ukuran & Opacity)",
            "Pengaturan Resolusi & Grafis",
            "Reset Permainan",
            "Keluar ke Launcher"
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Menu Jojo Bizzare")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showCheatMenuDialog()
                    1 -> performQuickSave()
                    2 -> performQuickLoad()
                    3 -> (hudContainer.parent as? FrameLayout)?.let { enterHudEditMode(it) }
                    4 -> startActivity(Intent(this, SettingsActivity::class.java))
                    5 -> {
                        retroView.reset()
                        Toast.makeText(this, "Game di-reset.", Toast.LENGTH_SHORT).show()
                    }
                    6 -> finish()
                }
            }
            .show()
    }

    private fun showCheatMenuDialog() {
        val cheats = CheatManager.getAllCheats(this)
        val titles = cheats.map { it.title }.toTypedArray()
        val checkedItems = cheats.map { it.enabled }.toBooleanArray()

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Cheat & Unlock Karakter")
            .setMultiChoiceItems(titles, checkedItems) { _, which, isChecked ->
                CheatManager.setCheatEnabled(this, cheats[which].id, isChecked)
            }
            .setPositiveButton("TERAPKAN") { _, _ ->
                applyActiveCheats()
                Toast.makeText(this, "Cheat aktif diterapkan!", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("KODE RAHASIA") { _, _ ->
                triggerSecretServiceCode()
            }
            .setNegativeButton("TUTUP", null)
            .show()
    }

    private fun triggerSecretServiceCode() {
        if (isMacroRunning) return
        isMacroRunning = true
        val seq = listOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            BTN_LIGHT,
            BTN_MEDIUM,
            BTN_HEAVY,
            BTN_STAND
        )
        Toast.makeText(this, "Mengirim kode rahasia ↑↑↓↓←→←→LMHS...", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            try {
                for (code in seq) {
                    retroView.sendKeyEvent(KeyEvent.ACTION_DOWN, code)
                    delay(55)
                    retroView.sendKeyEvent(KeyEvent.ACTION_UP, code)
                    delay(55)
                }
            } finally {
                isMacroRunning = false
            }
        }
    }

    private fun performQuickSave() {
        try {
            val stateBytes = retroView.serializeState()
            if (stateBytes.isNotEmpty()) {
                val stateFile = File(File(filesDir, "saves").apply { mkdirs() }, "jojo_quicksave.state")
                FileOutputStream(stateFile).use { it.write(stateBytes) }
                backupSavesToUserFolder()
                Toast.makeText(this, "Quick Save tersimpan!", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal Quick Save: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun performQuickLoad() {
        try {
            val stateFile = File(File(filesDir, "saves"), "jojo_quicksave.state")
            if (!stateFile.exists()) {
                Toast.makeText(this, "Belum ada data Quick Save.", Toast.LENGTH_SHORT).show()
                return
            }
            val bytes = stateFile.readBytes()
            if (retroView.unserializeState(bytes)) {
                Toast.makeText(this, "Quick Load berhasil!", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal Quick Load: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun enterHudEditMode(root: FrameLayout) {
        if (editOverlay != null) return
        setHudEditFlag(true)
        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val overlay = FrameLayout(this)
        var selectedSpec: HudControlSpec = controlSpecs.firstOrNull { it.id == "BTN_L" } ?: controlSpecs.first()
        var applyToAllMode = false
        var isSyncingSliders = false

        val handleMap = mutableMapOf<String, View>()

        val selectedLabel = TextView(this).apply {
            text = "DIPILIH: ${selectedSpec.displayName}"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FFD700"))
        }

        val sizeLabel = TextView(this).apply {
            textSize = 10.5f
            setTextColor(Color.WHITE)
        }

        val opacityLabel = TextView(this).apply {
            textSize = 10.5f
            setTextColor(Color.WHITE)
        }

        val sizeSeek = SeekBar(this).apply { max = 80 }      // 70%..150%
        val opacitySeek = SeekBar(this).apply { max = 85 }   // 15%..100%

        fun refreshHandleBorders() {
            handleMap.forEach { (id, handleView) ->
                val isSelected = applyToAllMode || id == selectedSpec.id
                handleView.background = GradientDrawable().apply {
                    setColor(if (isSelected) Color.parseColor("#33D4AF37") else Color.parseColor("#14FFFFFF"))
                    cornerRadius = dp(14).toFloat()
                    setStroke(
                        if (isSelected) dp(2) else dp(1),
                        if (isSelected) Color.parseColor("#FFD700") else Color.parseColor("#88D4AF37")
                    )
                }
            }
        }

        fun syncPanelWithSelection() {
            isSyncingSliders = true
            val curScale = selectedSpec.view.scaleX
            val curAlpha = selectedSpec.view.alpha
            val scalePct = (curScale * 100).toInt().coerceIn(70, 150)
            val alphaPct = (curAlpha * 100).toInt().coerceIn(15, 100)

            selectedLabel.text = if (applyToAllMode) "MODE: SEMUA TOMBOL" else "DIPILIH: ${selectedSpec.displayName}"
            sizeLabel.text = "Ukuran: $scalePct%"
            opacityLabel.text = "Opacity: $alphaPct%"
            sizeSeek.progress = scalePct - 70
            opacitySeek.progress = alphaPct - 15
            refreshHandleBorders()
            isSyncingSliders = false
        }

        // Create individual drag handle for EVERY single icon/button
        controlSpecs.forEach { spec ->
            val targetView = spec.view
            val w = if (targetView.width > 0) targetView.width else dp(spec.widthDp)
            val h = if (targetView.height > 0) targetView.height else dp(spec.heightDp)

            val handle = View(this).apply {
                x = targetView.x
                y = targetView.y
                scaleX = targetView.scaleX
                scaleY = targetView.scaleY
            }
            handleMap[spec.id] = handle

            var dX = 0f
            var dY = 0f
            handle.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        selectedSpec = spec
                        syncPanelWithSelection()
                        dX = targetView.x - event.rawX
                        dY = targetView.y - event.rawY
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val maxX = (hudContainer.width - w).toFloat().coerceAtLeast(0f)
                        val maxY = (hudContainer.height - h).toFloat().coerceAtLeast(0f)
                        val newX = (event.rawX + dX).coerceIn(0f, maxX)
                        val newY = (event.rawY + dY).coerceIn(0f, maxY)
                        targetView.x = newX
                        targetView.y = newY
                        handle.x = newX
                        handle.y = newY
                    }
                    MotionEvent.ACTION_UP -> {
                        SettingsManager.saveControlPos(this, spec.id, targetView.x, targetView.y)
                    }
                }
                true
            }
            overlay.addView(handle, FrameLayout.LayoutParams(w, h))
        }

        // Floating sleek glass control card (also draggable so it never blocks top buttons!)
        val panelCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F014141E"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#D4AF37"))
            }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }

        val scopeToggleBtn = Button(this).apply {
            text = "PER TOMBOL"
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#D4AF37"))
            setPadding(dp(10), dp(2), dp(10), dp(2))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#222232"))
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), Color.parseColor("#77D4AF37"))
            }
            setOnClickListener {
                applyToAllMode = !applyToAllMode
                text = if (applyToAllMode) "SEMUA" else "PER TOMBOL"
                syncPanelWithSelection()
            }
        }

        val resetBtn = Button(this).apply {
            text = "RESET"
            textSize = 10.5f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(dp(10), dp(2), dp(10), dp(2))
            setOnClickListener {
                SettingsManager.resetHudLayout(this@GameActivity)
                resetAllControlsToDefaults()
                controlSpecs.forEach { spec ->
                    handleMap[spec.id]?.apply {
                        x = spec.view.x
                        y = spec.view.y
                        scaleX = spec.view.scaleX
                        scaleY = spec.view.scaleY
                    }
                }
                syncPanelWithSelection()
                Toast.makeText(this@GameActivity, "Semua tombol di-reset ke awal.", Toast.LENGTH_SHORT).show()
            }
        }

        val doneBtn = Button(this).apply {
            text = "SIMPAN"
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0E0E14"))
            setPadding(dp(14), dp(4), dp(14), dp(4))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#D4AF37"))
                cornerRadius = dp(10).toFloat()
            }
            setOnClickListener { exitHudEditMode(root) }
        }

        topRow.addView(selectedLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        topRow.addView(scopeToggleBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)).apply {
            marginEnd = dp(6)
        })
        topRow.addView(resetBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)))
        topRow.addView(doneBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)))

        // Sliders row: Ukuran (Scale) & Opacity
        val slidersRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val sizeCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(sizeLabel)
            addView(sizeSeek)
        }

        val opacityCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(opacityLabel)
            addView(opacitySeek)
        }

        sizeSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (isSyncingSliders) return
                val pct = 70 + p
                val scale = pct / 100f
                sizeLabel.text = "Ukuran: $pct%"
                if (applyToAllMode) {
                    controlSpecs.forEach { spec ->
                        spec.view.scaleX = scale
                        spec.view.scaleY = scale
                        handleMap[spec.id]?.apply {
                            scaleX = scale
                            scaleY = scale
                        }
                        SettingsManager.saveControlScale(this@GameActivity, spec.id, scale)
                    }
                } else {
                    selectedSpec.view.scaleX = scale
                    selectedSpec.view.scaleY = scale
                    handleMap[selectedSpec.id]?.apply {
                        scaleX = scale
                        scaleY = scale
                    }
                    SettingsManager.saveControlScale(this@GameActivity, selectedSpec.id, scale)
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        opacitySeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (isSyncingSliders) return
                val pct = 15 + p
                val alphaVal = pct / 100f
                opacityLabel.text = "Opacity: $pct%"
                if (applyToAllMode) {
                    controlSpecs.forEach { spec ->
                        spec.view.alpha = alphaVal
                        SettingsManager.saveControlAlpha(this@GameActivity, spec.id, alphaVal)
                    }
                } else {
                    selectedSpec.view.alpha = alphaVal
                    SettingsManager.saveControlAlpha(this@GameActivity, selectedSpec.id, alphaVal)
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        slidersRow.addView(sizeCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(10)
        })
        slidersRow.addView(opacityCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        panelCard.addView(topRow)
        panelCard.addView(slidersRow)

        // Allow dragging the floating editor panel itself if it overlaps top buttons
        var panelDx = 0f
        var panelDy = 0f
        panelCard.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    panelDx = v.x - event.rawX
                    panelDy = v.y - event.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    val maxX = (overlay.width - v.width).toFloat().coerceAtLeast(0f)
                    val maxY = (overlay.height - v.height).toFloat().coerceAtLeast(0f)
                    v.x = (event.rawX + panelDx).coerceIn(0f, maxX)
                    v.y = (event.rawY + panelDy).coerceIn(0f, maxY)
                }
            }
            true
        }

        overlay.addView(panelCard, FrameLayout.LayoutParams(
            dp(360),
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ).apply { topMargin = dp(46) })

        syncPanelWithSelection()

        editOverlay = overlay
        root.addView(overlay, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
    }

    private fun exitHudEditMode(root: FrameLayout) {
        setHudEditFlag(false)
        editOverlay?.let { root.removeView(it) }
        editOverlay = null
        Toast.makeText(this, "Tata letak & opacity tombol tersimpan!", Toast.LENGTH_SHORT).show()
        if (intent.getBooleanExtra("EDIT_HUD_MODE", false)) {
            finish()
        }
    }

    private fun triggerQuarterCircle(forward: Boolean, attackButtons: List<Int>) {
        if (isMacroRunning) return
        isMacroRunning = true
        val dirHorizontal = if (forward) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        val dirDown = KeyEvent.KEYCODE_DPAD_DOWN

        lifecycleScope.launch {
            try {
                retroView.sendKeyEvent(KeyEvent.ACTION_DOWN, dirDown)
                delay(24)
                retroView.sendKeyEvent(KeyEvent.ACTION_DOWN, dirHorizontal)
                delay(24)
                retroView.sendKeyEvent(KeyEvent.ACTION_UP, dirDown)
                attackButtons.forEach { retroView.sendKeyEvent(KeyEvent.ACTION_DOWN, it) }
                delay(48)
                attackButtons.forEach { retroView.sendKeyEvent(KeyEvent.ACTION_UP, it) }
                retroView.sendKeyEvent(KeyEvent.ACTION_UP, dirHorizontal)
            } finally {
                isMacroRunning = false
            }
        }
    }

    private fun triggerChordMacro(buttons: List<Int>) {
        if (isMacroRunning) return
        isMacroRunning = true
        lifecycleScope.launch {
            try {
                buttons.forEach { retroView.sendKeyEvent(KeyEvent.ACTION_DOWN, it) }
                delay(48)
                buttons.forEach { retroView.sendKeyEvent(KeyEvent.ACTION_UP, it) }
            } finally {
                isMacroRunning = false
            }
        }
    }

    override fun onPause() {
        super.onPause()
        backupSavesToUserFolder()
    }

    private fun backupSavesToUserFolder() {
        val prefs = getSharedPreferences("jojo_launcher_prefs", Context.MODE_PRIVATE)
        val uriStr = prefs.getString("save_tree_uri", null) ?: return
        val tree = DocumentFile.fromTreeUri(this, Uri.parse(uriStr)) ?: return
        val saveDir = File(filesDir, "saves")
        saveDir.listFiles()?.forEach { file ->
            if (file.isFile && file.length() > 0) {
                val existing = tree.findFile(file.name)
                val targetDoc = existing ?: tree.createFile("application/octet-stream", file.name)
                targetDoc?.uri?.let { outUri ->
                    contentResolver.openOutputStream(outUri, "wt")?.use { output ->
                        FileInputStream(file).use { input -> input.copyTo(output) }
                    }
                }
            }
        }
    }

    private fun enableFullScreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}
