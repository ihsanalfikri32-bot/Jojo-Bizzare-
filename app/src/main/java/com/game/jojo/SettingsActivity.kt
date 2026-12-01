package com.game.jojo

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.io.File

class SettingsActivity : AppCompatActivity() {

    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int): Int = (v * density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val rootScroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0E0E14"))
            isFillViewport = true
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(20))
        }

        val backBtn = Button(this).apply {
            text = "← KEMBALI"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#D4AF37"))
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#181824"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#55D4AF37"))
            }
            setOnClickListener { finish() }
        }

        val pageTitle = TextView(this).apply {
            text = "PENGATURAN & CHEAT"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(16), 0, 0, 0)
        }

        header.addView(backBtn)
        header.addView(pageTitle)
        container.addView(header)

        container.addView(createSectionCard("CHEAT & UNLOCK KARAKTER") { card ->
            CheatManager.getAllCheats(this).forEach { cheat ->
                card.addView(createSwitchRow(
                    cheat.title,
                    cheat.subtitle,
                    cheat.enabled
                ) { checked ->
                    CheatManager.setCheatEnabled(this, cheat.id, checked)
                })
            }

            val customCheatBtn = Button(this).apply {
                text = "+ Tambah / Edit Kode Cheat Custom"
                textSize = 12f
                setTextColor(Color.parseColor("#D4AF37"))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#11111A"))
                    cornerRadius = dp(10).toFloat()
                    setStroke(dp(1), Color.parseColor("#44D4AF37"))
                }
                setOnClickListener { showCustomCheatDialog() }
            }
            card.addView(customCheatBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) })
        })

        container.addView(createSectionCard("GRAFIS & RESOLUSI GAMBAR") { card ->
            card.addView(createLabel("Resolusi Render (Performa vs Ketajaman)"))
            val resOptions = listOf(
                0.75f to "75% Mali Fast",
                1.0f to "100% Native",
                1.5f to "150% HD",
                2.0f to "200% Ultra"
            )
            card.addView(createOptionRow(resOptions, SettingsManager.getResolutionScale(this)) { selected ->
                SettingsManager.setResolutionScale(this, selected)
            })

            card.addView(createLabel("Rasio Aspek Layar"))
            val ratioOptions = listOf(
                "4:3" to "4:3 Arkade",
                "16:10" to "16:10 Lebar",
                "FULL" to "Full Screen"
            )
            card.addView(createOptionRow(ratioOptions, SettingsManager.getAspectRatio(this)) { selected ->
                SettingsManager.setAspectRatio(this, selected)
            })

            card.addView(createLabel("Mode GPU & Filter Tampilan"))
            val gpuOptions = listOf(
                "AUTO" to "Auto",
                "MALI_FAST" to "Mali Native",
                "SHARP" to "Sharp",
                "CRT" to "CRT Arkade"
            )
            card.addView(createOptionRow(gpuOptions, SettingsManager.getGpuMode(this)) { selected ->
                SettingsManager.setGpuMode(this, selected)
            })
        })

        container.addView(createSectionCard("KONTROL & TATA LETAK TOMBOL") { card ->
            val editHudBtn = Button(this).apply {
                text = "ATUR TATA LETAK TOMBOL (DRAG & RESIZE)"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0E0E14"))
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#D4AF37"))
                    cornerRadius = dp(14).toFloat()
                }
                setOnClickListener { openLiveHudEditor() }
            }
            card.addView(editHudBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) })

            val currentScalePct = (SettingsManager.getHudScale(this) * 100).toInt()
            val scaleLabel = createLabel("Ukuran Tombol HUD: $currentScalePct%")
            card.addView(scaleLabel)

            val scaleSeek = SeekBar(this).apply {
                max = 60
                progress = (currentScalePct - 75).coerceIn(0, 60)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        val pct = 75 + p
                        scaleLabel.text = "Ukuran Tombol HUD: $pct%"
                        SettingsManager.setHudScale(this@SettingsActivity, pct / 100f)
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
            card.addView(scaleSeek, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) })

            val currentAlphaPct = (SettingsManager.getHudAlpha(this) * 100).toInt()
            val alphaLabel = createLabel("Transparansi Tombol HUD: $currentAlphaPct%")
            card.addView(alphaLabel)

            val alphaSeek = SeekBar(this).apply {
                max = 75
                progress = (currentAlphaPct - 20).coerceIn(0, 75)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        val pct = 20 + p
                        alphaLabel.text = "Transparansi Tombol HUD: $pct%"
                        SettingsManager.setHudAlpha(this@SettingsActivity, pct / 100f)
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
            card.addView(alphaSeek, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) })

            val resetHudBtn = Button(this).apply {
                text = "Reset Posisi & Ukuran Tombol ke Default"
                textSize = 12f
                setTextColor(Color.parseColor("#B8B8CC"))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#11111A"))
                    cornerRadius = dp(10).toFloat()
                    setStroke(dp(1), Color.parseColor("#33FFFFFF"))
                }
                setOnClickListener {
                    SettingsManager.resetHudLayout(this@SettingsActivity)
                    scaleSeek.progress = 25
                    alphaSeek.progress = 35
                    Toast.makeText(this@SettingsActivity, "Tata letak tombol dikembalikan ke awal.", Toast.LENGTH_SHORT).show()
                }
            }
            card.addView(resetHudBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        })

        container.addView(createSectionCard("AUDIO & SISTEM") { card ->
            card.addView(createSwitchRow(
                "Suara Game (Audio)",
                "Aktifkan efek suara dan musik latar arkade CPS-3",
                SettingsManager.isAudioEnabled(this)
            ) { checked ->
                SettingsManager.setAudioEnabled(this, checked)
            })

            card.addView(createSwitchRow(
                "Getaran Sentuh (Haptic Feedback)",
                "Getaran ringan saat menekan D-Pad dan tombol serangan",
                SettingsManager.isHapticEnabled(this)
            ) { checked ->
                SettingsManager.setHapticEnabled(this, checked)
            })
        })

        rootScroll.addView(container)
        setContentView(rootScroll)
    }

    private fun showCustomCheatDialog() {
        val input = EditText(this).apply {
            hint = "Contoh: 0,0203488C,68"
            setText(CheatManager.getCustomCheatCode(this@SettingsActivity))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Kode Cheat Custom (FBNeo)")
            .setMessage("Masukkan format Tipe,AlamatHex,NilaiHex (pisahkan tanda + untuk multi-baris):")
            .setView(input)
            .setPositiveButton("SIMPAN") { _, _ ->
                CheatManager.setCustomCheatCode(this, input.text.toString())
                recreate()
            }
            .setNegativeButton("BATAL", null)
            .show()
    }

    private fun openLiveHudEditor() {
        val prefs = getSharedPreferences("jojo_launcher_prefs", Context.MODE_PRIVATE)
        val romPath = prefs.getString("installed_rom_path", null)
        if (romPath.isNullOrEmpty() || !File(romPath).exists()) {
            Toast.makeText(this, "Impor file game (.zip) terlebih dahulu di layar utama.", Toast.LENGTH_LONG).show()
            return
        }
        val intent = Intent(this, GameActivity::class.java).apply {
            putExtra("ROM_PATH", romPath)
            putExtra("EDIT_HUD_MODE", true)
        }
        startActivity(intent)
    }

    private fun createSectionCard(title: String, builder: (LinearLayout) -> Unit): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#181824"))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.parseColor("#33D4AF37"))
            }
        }
        val header = TextView(this).apply {
            text = title
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#D4AF37"))
            letterSpacing = 0.08f
            setPadding(0, 0, 0, dp(12))
        }
        card.addView(header)
        builder(card)

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(card)
            setPadding(0, 0, 0, dp(16))
        }
    }

    private fun createLabel(textStr: String): TextView {
        return TextView(this).apply {
            text = textStr
            textSize = 13f
            setTextColor(Color.parseColor("#E0E0EC"))
            setPadding(0, dp(4), 0, dp(8))
        }
    }

    private fun <T> createOptionRow(
        options: List<Pair<T, String>>,
        currentValue: T,
        onSelect: (T) -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(12))
        }
        val buttons = mutableListOf<Button>()

        fun refreshStyles(selectedVal: T) {
            options.forEachIndexed { idx, (value, _) ->
                val isSelected = value == selectedVal
                buttons[idx].apply {
                    setTextColor(if (isSelected) Color.parseColor("#0E0E14") else Color.WHITE)
                    background = GradientDrawable().apply {
                        setColor(if (isSelected) Color.parseColor("#D4AF37") else Color.parseColor("#11111A"))
                        cornerRadius = dp(10).toFloat()
                        setStroke(dp(1), Color.parseColor(if (isSelected) "#D4AF37" else "#33FFFFFF"))
                    }
                }
            }
        }

        options.forEach { (value, label) ->
            val btn = Button(this).apply {
                text = label
                textSize = 11f
                isAllCaps = false
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(6), dp(10), dp(6), dp(10))
                setOnClickListener {
                    onSelect(value)
                    refreshStyles(value)
                }
            }
            buttons.add(btn)
            row.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            })
        }
        refreshStyles(currentValue)
        return row
    }

    private fun createSwitchRow(
        title: String,
        subtitle: String,
        initialState: Boolean,
        onToggle: (Boolean) -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(10))
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val tView = TextView(this).apply {
            text = title
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        val sView = TextView(this).apply {
            text = subtitle
            textSize = 11.5f
            setTextColor(Color.parseColor("#9E9EB4"))
        }
        textCol.addView(tView)
        textCol.addView(sView)

        val sw = Switch(this).apply {
            isChecked = initialState
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        }

        row.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(sw)
        return row
    }
}
