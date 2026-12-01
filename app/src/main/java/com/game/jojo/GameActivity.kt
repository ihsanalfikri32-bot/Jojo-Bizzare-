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

    private lateinit var retroView: GLRetroView
    private lateinit var hudContainer: FrameLayout
    private var editOverlay: FrameLayout? = null

    private lateinit var dpadGroup: GlassDpadView
    private lateinit var coreGroup: LinearLayout
    private lateinit var skillGroup: LinearLayout
    private lateinit var topGroup: LinearLayout
    private val allHudButtons = mutableListOf<GlassHudButton>()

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

        hudContainer = buildModernTransparentHud()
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
        dpadGroup.hapticEnabled = hapticEnabled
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

        hudContainer.alpha = SettingsManager.getHudAlpha(this)
        val hudScale = SettingsManager.getHudScale(this)
        listOf(dpadGroup, coreGroup, skillGroup).forEach { group ->
            group.scaleX = hudScale
            group.scaleY = hudScale
        }
    }

    private fun applySavedHudPositions() {
        val parentW = hudContainer.width.toFloat()
        val parentH = hudContainer.height.toFloat()
        if (parentW <= 0f || parentH <= 0f) return

        fun placeGroup(view: View, groupKey: String) {
            val (savedX, savedY) = SettingsManager.getPos(this, groupKey)
            if (savedX >= 0f && savedY >= 0f) {
                view.x = savedX.coerceIn(0f, (parentW - view.width).coerceAtLeast(0f))
                view.y = savedY.coerceIn(0f, (parentH - view.height).coerceAtLeast(0f))
            }
        }

        placeGroup(dpadGroup, "DPAD")
        placeGroup(coreGroup, "CORE")
        placeGroup(skillGroup, "SKILL")
        placeGroup(topGroup, "TOP")
    }

    private fun resetGroupsToDefaultPositions() {
        val density = resources.displayMetrics.density
        fun dp(v: Int): Float = v * density
        val parentW = hudContainer.width.toFloat()
        val parentH = hudContainer.height.toFloat()
        if (parentW <= 0f || parentH <= 0f) return

        topGroup.x = (parentW - topGroup.width) / 2f
        topGroup.y = dp(8)

        dpadGroup.x = dp(24)
        dpadGroup.y = parentH - dpadGroup.height - dp(22)

        coreGroup.x = parentW - coreGroup.width - dp(24)
        coreGroup.y = parentH - coreGroup.height - dp(20)

        skillGroup.x = parentW - skillGroup.width - dp(24)
        skillGroup.y = parentH - skillGroup.height - dp(98)

        listOf(dpadGroup, coreGroup, skillGroup).forEach {
            it.scaleX = 1.0f
            it.scaleY = 1.0f
        }
    }

    private fun buildModernTransparentHud(): FrameLayout {
        val hud = FrameLayout(this)
        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()
        allHudButtons.clear()

        val sendKey = { action: Int, code: Int -> retroView.sendKeyEvent(action, code) }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        topBar.addView(
            HudPillFactory.createGlassPill(this, "COIN", BTN_COIN, { isEditHudMode }, { hapticEnabled }, sendKey),
            LinearLayout.LayoutParams(dp(68), dp(28)).apply { marginEnd = dp(8) }
        )
        topBar.addView(
            HudPillFactory.createGlassPill(this, "START", BTN_START, { isEditHudMode }, { hapticEnabled }, sendKey),
            LinearLayout.LayoutParams(dp(68), dp(28)).apply { marginEnd = dp(8) }
        )

        val turboPill = HudPillFactory.createGlassPill(this, "1X", -1, { isEditHudMode }, { hapticEnabled }, sendKey).apply {
            setOnClickListener {
                if (isEditHudMode) return@setOnClickListener
                isTurboSpeed = !isTurboSpeed
                retroView.frameSpeed = if (isTurboSpeed) 2 else 1
                text = if (isTurboSpeed) "2X >>" else "1X"
                if (hapticEnabled) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
        }
        topBar.addView(turboPill, LinearLayout.LayoutParams(dp(58), dp(28)).apply { marginEnd = dp(8) })

        val menuPill = HudPillFactory.createGlassPill(this, "MENU", -1, { isEditHudMode }, { hapticEnabled }, sendKey).apply {
            setOnClickListener {
                if (!isEditHudMode) showInGameQuickMenu()
            }
        }
        topBar.addView(menuPill, LinearLayout.LayoutParams(dp(68), dp(28)))

        topGroup = topBar
        hud.addView(topGroup, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ).apply { topMargin = dp(8) })

        dpadGroup = GlassDpadView(this).apply {
            onDirectionKey = sendKey
        }
        hud.addView(dpadGroup, FrameLayout.LayoutParams(dp(154), dp(154), Gravity.BOTTOM or Gravity.START).apply {
            marginStart = dp(24)
            bottomMargin = dp(22)
        })

        val skillRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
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

        skillRow.addView(rollBtn, LinearLayout.LayoutParams(dp(54), dp(54)).apply { marginEnd = dp(10) })
        skillRow.addView(tandemBtn, LinearLayout.LayoutParams(dp(54), dp(54)).apply { marginEnd = dp(10) })
        skillRow.addView(rushBtn, LinearLayout.LayoutParams(dp(54), dp(54)).apply { marginEnd = dp(10) })
        skillRow.addView(superBtn, LinearLayout.LayoutParams(dp(56), dp(56)))

        skillGroup = skillRow
        hud.addView(skillGroup, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.END
        ).apply {
            marginEnd = dp(24)
            bottomMargin = dp(98)
        })

        val coreRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val btnL = createCoreButton("L", HudIconType.LIGHT, "btn_l", BTN_LIGHT)
        val btnM = createCoreButton("M", HudIconType.MEDIUM, "btn_m", BTN_MEDIUM)
        val btnH = createCoreButton("H", HudIconType.HEAVY, "btn_h", BTN_HEAVY)
        val btnS = createCoreButton("S", HudIconType.STAND, "btn_s", BTN_STAND)
        allHudButtons.addAll(listOf(btnL, btnM, btnH, btnS))

        coreRow.addView(btnL, LinearLayout.LayoutParams(dp(60), dp(60)).apply { marginEnd = dp(11) })
        coreRow.addView(btnM, LinearLayout.LayoutParams(dp(60), dp(60)).apply { marginEnd = dp(11) })
        coreRow.addView(btnH, LinearLayout.LayoutParams(dp(60), dp(60)).apply { marginEnd = dp(11) })
        coreRow.addView(btnS, LinearLayout.LayoutParams(dp(64), dp(64)))

        coreGroup = coreRow
        hud.addView(coreGroup, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.END
        ).apply {
            marginEnd = dp(24)
            bottomMargin = dp(20)
        })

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
        dpadGroup.isEditMode = editing
        allHudButtons.forEach { it.isEditMode = editing }
    }

    private fun showInGameQuickMenu() {
        val options = arrayOf(
            "Cheat & Unlock All Characters",
            "Quick Save State (Simpan Posisi)",
            "Quick Load State (Muat Posisi)",
            "Atur Tata Letak Tombol (Edit HUD)",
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
        val editableGroups = listOf<Pair<String, View>>(
            "DPAD" to dpadGroup,
            "CORE" to coreGroup,
            "SKILL" to skillGroup,
            "TOP" to topGroup
        )
        val handles = mutableListOf<Pair<View, View>>()

        editableGroups.forEach { (key, group) ->
            val handle = View(this).apply {
                x = group.x
                y = group.y
                scaleX = group.scaleX
                scaleY = group.scaleY
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#26D4AF37"))
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(2), Color.parseColor("#D4AF37"))
                }
            }
            handles.add(handle to group)

            var dX = 0f
            var dY = 0f
            handle.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        dX = group.x - event.rawX
                        dY = group.y - event.rawY
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val maxX = (hudContainer.width - group.width).toFloat().coerceAtLeast(0f)
                        val maxY = (hudContainer.height - group.height).toFloat().coerceAtLeast(0f)
                        val newX = (event.rawX + dX).coerceIn(0f, maxX)
                        val newY = (event.rawY + dY).coerceIn(0f, maxY)
                        group.x = newX
                        group.y = newY
                        handle.x = newX
                        handle.y = newY
                    }
                    MotionEvent.ACTION_UP -> {
                        SettingsManager.savePos(this, key, group.x, group.y)
                    }
                }
                true
            }
            overlay.addView(handle, FrameLayout.LayoutParams(group.width, group.height))
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE14141E"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#D4AF37"))
            }
        }

        val infoLabel = TextView(this).apply {
            text = "GESER TOMBOL"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#D4AF37"))
            setPadding(0, 0, dp(10), 0)
        }

        val sizeSeek = SeekBar(this).apply {
            max = 60
            progress = ((SettingsManager.getHudScale(this@GameActivity) * 100).toInt() - 75).coerceIn(0, 60)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val scale = (75 + p) / 100f
                    SettingsManager.setHudScale(this@GameActivity, scale)
                    listOf(dpadGroup, coreGroup, skillGroup).forEach {
                        it.scaleX = scale
                        it.scaleY = scale
                    }
                    handles.forEach { (h, g) ->
                        if (g !== topGroup) {
                            h.scaleX = scale
                            h.scaleY = scale
                        }
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        val resetBtn = Button(this).apply {
            text = "RESET"
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener {
                SettingsManager.resetHudLayout(this@GameActivity)
                sizeSeek.progress = 25
                resetGroupsToDefaultPositions()
                handles.forEach { (h, g) ->
                    h.x = g.x
                    h.y = g.y
                    h.scaleX = g.scaleX
                    h.scaleY = g.scaleY
                }
                Toast.makeText(this@GameActivity, "Posisi tombol di-reset ke awal.", Toast.LENGTH_SHORT).show()
            }
        }

        val doneBtn = Button(this).apply {
            text = "SIMPAN"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0E0E14"))
            setPadding(dp(14), dp(4), dp(14), dp(4))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#D4AF37"))
                cornerRadius = dp(10).toFloat()
            }
            setOnClickListener { exitHudEditMode(root) }
        }

        bar.addView(infoLabel)
        bar.addView(sizeSeek, LinearLayout.LayoutParams(dp(110), LinearLayout.LayoutParams.WRAP_CONTENT))
        bar.addView(resetBtn)
        bar.addView(doneBtn)

        overlay.addView(bar, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ).apply { topMargin = dp(48) })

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
        Toast.makeText(this, "Tata letak tombol tersimpan!", Toast.LENGTH_SHORT).show()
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
