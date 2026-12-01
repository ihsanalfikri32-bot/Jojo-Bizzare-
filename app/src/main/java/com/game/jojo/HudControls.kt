package com.game.jojo

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import kotlin.math.atan2
import kotlin.math.hypot

enum class HudIconType { LIGHT, MEDIUM, HEAVY, STAND, RUSH, TANDEM, SUPER, ROLL }

object HudPillFactory {
    @SuppressLint("ClickableViewAccessibility")
    fun createGlassPill(
        context: Context,
        label: String,
        keyCode: Int,
        isEditMode: () -> Boolean,
        isHapticEnabled: () -> Boolean,
        onKeyEvent: (action: Int, keyCode: Int) -> Unit
    ): TextView {
        val density = context.resources.displayMetrics.density
        val normalBg = GradientDrawable().apply {
            cornerRadius = 50f * density
            setColor(Color.parseColor("#38101218"))
            setStroke((1f * density).toInt(), Color.parseColor("#55FFFFFF"))
        }
        val pressedBg = GradientDrawable().apply {
            cornerRadius = 50f * density
            setColor(Color.parseColor("#66FFFFFF"))
            setStroke((1.5f * density).toInt(), Color.parseColor("#DDFFFFFF"))
        }

        return TextView(context).apply {
            text = label
            textSize = 10f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.08f
            setTextColor(Color.parseColor("#E6FFFFFF"))
            gravity = Gravity.CENTER
            background = normalBg

            if (keyCode != -1) {
                setOnTouchListener { v, event ->
                    if (isEditMode()) return@setOnTouchListener false
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            v.background = pressedBg
                            if (isHapticEnabled()) {
                                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                            onKeyEvent(KeyEvent.ACTION_DOWN, keyCode)
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            v.background = normalBg
                            onKeyEvent(KeyEvent.ACTION_UP, keyCode)
                        }
                    }
                    true
                }
            }
        }
    }
}

@SuppressLint("ViewConstructor")
class GlassHudButton(
    context: Context,
    private val label: String,
    private val iconType: HudIconType,
    drawableName: String,
    private val isSkill: Boolean,
    private val onSkillCast: ((facingRight: Boolean) -> Unit)? = null
) : View(context) {

    var onPressStateChanged: ((Boolean) -> Unit)? = null
    var isEditMode: Boolean = false
    var hapticEnabled: Boolean = true

    private var isPressedState = false
    private var touchStartX = 0f

    private val density = resources.displayMetrics.density
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.25f * density
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.65f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = (if (isSkill) 8.2f else 10.2f) * density
        letterSpacing = 0.06f
    }

    private val customBitmap = run {
        val resId = resources.getIdentifier(drawableName, "drawable", context.packageName)
        if (resId != 0) BitmapFactory.decodeResource(resources, resId) else null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = (minOf(width, height) / 2f) - (2f * density)

        fillPaint.color = if (isPressedState) Color.parseColor("#55FFFFFF") else Color.parseColor("#380E1016")
        canvas.drawCircle(cx, cy, radius, fillPaint)

        borderPaint.color = if (isPressedState) Color.parseColor("#EEFFFFFF") else Color.parseColor("#59FFFFFF")
        canvas.drawCircle(cx, cy, radius, borderPaint)

        if (customBitmap != null) {
            val inset = radius * 0.22f
            val dst = RectF(cx - radius + inset, cy - radius + inset, cx + radius - inset, cy + radius - inset)
            canvas.drawBitmap(customBitmap, null, dst, null)
            return
        }

        val activeAlpha = if (isPressedState) 255 else 225
        iconPaint.color = Color.argb(activeAlpha, 255, 255, 255)
        iconPaint.strokeWidth = 1.65f * density
        textPaint.color = Color.argb(activeAlpha, 235, 240, 250)

        val iconY = cy - (6.0f * density)
        val s = radius * 0.33f

        when (iconType) {
            HudIconType.LIGHT -> drawMinimalFist(canvas, cx, iconY, s)
            HudIconType.MEDIUM -> {
                drawMinimalFist(canvas, cx + s * 0.22f, iconY, s * 0.92f)
                canvas.drawLine(cx - s * 1.15f, iconY - s * 0.28f, cx - s * 0.68f, iconY - s * 0.28f, iconPaint)
                canvas.drawLine(cx - s * 1.00f, iconY + s * 0.14f, cx - s * 0.68f, iconY + s * 0.14f, iconPaint)
            }
            HudIconType.HEAVY -> {
                iconPaint.strokeWidth = 1.95f * density
                drawMinimalFist(canvas, cx, iconY - s * 0.12f, s * 0.95f)
                val wave = RectF(cx - s * 0.90f, iconY + s * 0.32f, cx + s * 0.90f, iconY + s * 0.85f)
                canvas.drawArc(wave, 20f, 140f, false, iconPaint)
            }
            HudIconType.STAND -> {
                canvas.drawCircle(cx, iconY - s * 0.45f, s * 0.30f, iconPaint)
                val shoulders = RectF(cx - s * 0.68f, iconY - s * 0.05f, cx + s * 0.68f, iconY + s * 0.95f)
                canvas.drawArc(shoulders, 185f, 170f, false, iconPaint)
                canvas.drawLine(cx - s * 0.95f, iconY - s * 0.45f, cx - s * 0.95f, iconY + s * 0.35f, iconPaint)
                canvas.drawLine(cx + s * 0.95f, iconY - s * 0.45f, cx + s * 0.95f, iconY + s * 0.35f, iconPaint)
            }
            HudIconType.RUSH -> {
                drawMinimalFist(canvas, cx - s * 0.25f, iconY - s * 0.28f, s * 0.68f)
                drawMinimalFist(canvas, cx + s * 0.32f, iconY + s * 0.24f, s * 0.68f)
                canvas.drawLine(cx - s * 1.05f, iconY - s * 0.28f, cx - s * 0.80f, iconY - s * 0.28f, iconPaint)
                canvas.drawLine(cx - s * 0.65f, iconY + s * 0.24f, cx - s * 0.28f, iconY + s * 0.24f, iconPaint)
            }
            HudIconType.TANDEM -> {
                val off = s * 0.36f
                canvas.drawCircle(cx - off, iconY - s * 0.42f, s * 0.24f, iconPaint)
                canvas.drawArc(
                    RectF(cx - off - s * 0.50f, iconY - s * 0.08f, cx - off + s * 0.50f, iconY + s * 0.78f),
                    185f, 170f, false, iconPaint
                )
                canvas.drawCircle(cx + off, iconY - s * 0.42f, s * 0.24f, iconPaint)
                canvas.drawArc(
                    RectF(cx + off - s * 0.50f, iconY - s * 0.08f, cx + off + s * 0.50f, iconY + s * 0.78f),
                    185f, 170f, false, iconPaint
                )
            }
            HudIconType.SUPER -> {
                val inner = s * 0.26f
                val outer = s * 0.95f
                val star = Path().apply {
                    moveTo(cx, iconY - outer)
                    lineTo(cx + inner, iconY - inner)
                    lineTo(cx + outer, iconY)
                    lineTo(cx + inner, iconY + inner)
                    lineTo(cx, iconY + outer)
                    lineTo(cx - inner, iconY + inner)
                    lineTo(cx - outer, iconY)
                    lineTo(cx - inner, iconY - inner)
                    close()
                }
                canvas.drawPath(star, iconPaint)
            }
            HudIconType.ROLL -> {
                val oval = RectF(cx - s * 0.78f, iconY - s * 0.68f, cx + s * 0.78f, iconY + s * 0.72f)
                canvas.drawArc(oval, 150f, 240f, false, iconPaint)
                val tipX = cx + s * 0.74f
                val tipY = iconY + s * 0.22f
                canvas.drawLine(tipX, tipY, tipX - s * 0.34f, tipY - s * 0.14f, iconPaint)
                canvas.drawLine(tipX, tipY, tipX + s * 0.08f, tipY - s * 0.36f, iconPaint)
            }
        }

        canvas.drawText(label, cx, cy + radius * 0.58f, textPaint)
    }

    private fun drawMinimalFist(canvas: Canvas, cx: Float, cy: Float, scale: Float) {
        val w = scale * 0.76f
        val h = scale * 0.56f
        val body = RectF(cx - w, cy - h, cx + w, cy + h * 0.85f)
        canvas.drawRoundRect(body, scale * 0.26f, scale * 0.26f, iconPaint)

        val knuckleBottom = cy - h * 0.05f
        canvas.drawLine(cx - w * 0.34f, cy - h, cx - w * 0.34f, knuckleBottom, iconPaint)
        canvas.drawLine(cx + w * 0.02f, cy - h, cx + w * 0.02f, knuckleBottom, iconPaint)
        canvas.drawLine(cx + w * 0.38f, cy - h, cx + w * 0.38f, knuckleBottom, iconPaint)
        canvas.drawLine(cx - w * 0.45f, cy + h * 0.12f, cx + w * 0.72f, cy + h * 0.12f, iconPaint)
        canvas.drawLine(cx - w * 0.46f, cy + h * 1.18f, cx + w * 0.46f, cy + h * 1.18f, iconPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isEditMode) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isPressedState = true
                touchStartX = event.x
                animate().scaleX(0.92f).scaleY(0.92f).setDuration(60).start()
                if (hapticEnabled) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }
                onPressStateChanged?.invoke(true)
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                isPressedState = false
                animate().scaleX(1.0f).scaleY(1.0f).setDuration(80).start()
                onPressStateChanged?.invoke(false)
                if (isSkill) {
                    val facingRight = (event.x - touchStartX) >= -18f * density
                    onSkillCast?.invoke(facingRight)
                }
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                isPressedState = false
                animate().scaleX(1.0f).scaleY(1.0f).setDuration(80).start()
                onPressStateChanged?.invoke(false)
                invalidate()
            }
        }
        return true
    }
}

@SuppressLint("ClickableViewAccessibility")
class GlassDpadView(context: Context) : View(context) {
    var onDirectionKey: ((action: Int, keyCode: Int) -> Unit)? = null
    var isEditMode: Boolean = false
    var hapticEnabled: Boolean = true

    private val density = resources.displayMetrics.density
    private var activeDirs = emptySet<Int>()

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#330E1016")
    }
    private val outerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.25f * density
        color = Color.parseColor("#55FFFFFF")
    }
    private val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = Color.parseColor("#22FFFFFF")
    }
    private val chevronPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.1f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val customDpadBitmap = run {
        val resId = resources.getIdentifier("dpad_bg", "drawable", context.packageName)
        if (resId != 0) BitmapFactory.decodeResource(resources, resId) else null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = (minOf(width, height) / 2f) - (2f * density)

        canvas.drawCircle(cx, cy, r, basePaint)
        canvas.drawCircle(cx, cy, r, outerRingPaint)

        if (customDpadBitmap != null) {
            val inset = r * 0.14f
            val dst = RectF(cx - r + inset, cy - r + inset, cx + r - inset, cy + r - inset)
            canvas.drawBitmap(customDpadBitmap, null, dst, null)
            return
        }

        canvas.drawCircle(cx, cy, r * 0.24f, innerRingPaint)

        val dist = r * 0.62f
        val arm = 7f * density

        drawChevron(canvas, cx, cy - dist, 0f, arm, activeDirs.contains(KeyEvent.KEYCODE_DPAD_UP))
        drawChevron(canvas, cx + dist, cy, 90f, arm, activeDirs.contains(KeyEvent.KEYCODE_DPAD_RIGHT))
        drawChevron(canvas, cx, cy + dist, 180f, arm, activeDirs.contains(KeyEvent.KEYCODE_DPAD_DOWN))
        drawChevron(canvas, cx - dist, cy, 270f, arm, activeDirs.contains(KeyEvent.KEYCODE_DPAD_LEFT))
    }

    private fun drawChevron(canvas: Canvas, x: Float, y: Float, degrees: Float, arm: Float, active: Boolean) {
        chevronPaint.color = if (active) Color.parseColor("#FFFFFFFF") else Color.parseColor("#77FFFFFF")
        canvas.save()
        canvas.rotate(degrees, x, y)
        val path = Path().apply {
            moveTo(x - arm, y + arm * 0.55f)
            lineTo(x, y - arm * 0.45f)
            lineTo(x + arm, y + arm * 0.55f)
        }
        canvas.drawPath(path, chevronPaint)
        canvas.restore()
    }

    private fun updateDirections(newDirs: Set<Int>) {
        if (newDirs == activeDirs) return
        (activeDirs - newDirs).forEach { onDirectionKey?.invoke(KeyEvent.ACTION_UP, it) }
        (newDirs - activeDirs).forEach { onDirectionKey?.invoke(KeyEvent.ACTION_DOWN, it) }
        if (newDirs.isNotEmpty() && activeDirs.isEmpty() && hapticEnabled) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        activeDirs = newDirs
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isEditMode) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val cx = width / 2f
                val cy = height / 2f
                val dx = event.x - cx
                val dy = event.y - cy
                val dist = hypot(dx, dy)
                if (dist < width * 0.13f) {
                    updateDirections(emptySet())
                } else {
                    val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
                    val dirs = mutableSetOf<Int>()
                    if (angle in -67.5..67.5) dirs.add(KeyEvent.KEYCODE_DPAD_RIGHT)
                    if (angle > 112.5 || angle < -112.5) dirs.add(KeyEvent.KEYCODE_DPAD_LEFT)
                    if (angle in 22.5..157.5) dirs.add(KeyEvent.KEYCODE_DPAD_DOWN)
                    if (angle in -157.5..-22.5) dirs.add(KeyEvent.KEYCODE_DPAD_UP)
                    updateDirections(dirs)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                updateDirections(emptySet())
            }
        }
        return true
    }
}
