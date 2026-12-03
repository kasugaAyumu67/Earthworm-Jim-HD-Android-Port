package com.ewj.hd

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.hypot

fun Context.dp(v: Float): Float = v * resources.displayMetrics.density

enum class Kind { STICK, BUTTON }

/** One on-screen control. Positions are fractions of the screen (0..1). */
class PadControl(
    val id: String,
    val label: String,
    val kind: Kind,
    /** XINPUT_GAMEPAD button bit sent to the game (0 for the stick). */
    val mask: Int,
    private val defX: Float,
    private val defY: Float,
) {
    var cx = defX
    var cy = defY
    var scale = 1f    // 0.5 .. 2.0
    var alpha = 0.6f  // 0.1 .. 1.0

    fun reset() {
        cx = defX; cy = defY; scale = 1f; alpha = 0.6f
    }
}

/** Saves the layout in SharedPreferences as JSON. */
object LayoutStore {
    private const val KEY = "layout_v1"

    // Defaults for the landscape 16:9 game. Only what the game needs:
    // the left stick, plus the buttons below. Check B and Start in play; remove them if unused.
    fun defaults(): MutableList<PadControl> = mutableListOf(
        PadControl("stick", "", Kind.STICK, 0, 0.14f, 0.70f),
        PadControl("a", "A", Kind.BUTTON, 0x1000, 0.88f, 0.70f),
        PadControl("x", "X", Kind.BUTTON, 0x4000, 0.75f, 0.84f),
        PadControl("b", "B", Kind.BUTTON, 0x2000, 0.75f, 0.56f),
        PadControl("start", "START", Kind.BUTTON, 0x0010, 0.50f, 0.10f),
    )

    fun load(prefs: SharedPreferences): MutableList<PadControl> {
        val list = defaults()
        val raw = prefs.getString(KEY, null) ?: return list
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val c = list.find { it.id == o.getString("id") } ?: continue
                c.cx = o.getDouble("cx").toFloat().coerceIn(0f, 1f)
                c.cy = o.getDouble("cy").toFloat().coerceIn(0f, 1f)
                c.scale = o.getDouble("scale").toFloat().coerceIn(0.5f, 2f)
                c.alpha = o.getDouble("alpha").toFloat().coerceIn(0.1f, 1f)
            }
        } catch (e: Exception) {
            return defaults()
        }
        return list
    }

    fun save(prefs: SharedPreferences, list: List<PadControl>) {
        val arr = JSONArray()
        for (c in list) {
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("cx", c.cx.toDouble())
                    .put("cy", c.cy.toDouble())
                    .put("scale", c.scale.toDouble())
                    .put("alpha", c.alpha.toDouble())
            )
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }
}

/**
 * Full-screen touch layer: an analog left stick, buttons, and an edit mode where each
 * control can be dragged, resized and faded. Pad state goes to the game through [sink]
 * as XInput-style values.
 */
class TouchControls(
    context: Context,
    private val sink: (buttons: Int, lx: Int, ly: Int) -> Unit,
) : View(context) {

    private val prefs = context.getSharedPreferences("pad_layout", Context.MODE_PRIVATE)
    val controls: MutableList<PadControl> = LayoutStore.load(prefs)
    private val dp = context.dp(1f)

    var onEditingChanged: ((Boolean) -> Unit)? = null
    var onSelectionChanged: (() -> Unit)? = null

    var selected: PadControl? = controls.firstOrNull { it.kind == Kind.BUTTON }
        set(value) {
            field = value
            onSelectionChanged?.invoke()
            invalidate()
        }

    var editing = false
        set(value) {
            if (field == value) return
            field = value
            releaseAll()
            if (!value) LayoutStore.save(prefs, controls)
            onEditingChanged?.invoke(value)
            invalidate()
        }

    fun resetLayout() {
        controls.forEach { it.reset() }
        LayoutStore.save(prefs, controls)
        invalidate()
    }

    // Play-mode input state
    private val buttonPointers = HashMap<Int, PadControl>()
    private var stickPointer = -1
    private var stickDx = 0f  // -1..1, right is positive
    private var stickDy = 0f  // -1..1, down is positive (screen space)
    private var lastButtons = -1
    private var lastLx = Int.MIN_VALUE
    private var lastLy = Int.MIN_VALUE

    // Edit-mode input state
    private var dragPointer = -1

    // Drawing
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * dp
    }
    private val dash = Paint(stroke).apply {
        pathEffect = DashPathEffect(floatArrayOf(10 * dp, 8 * dp), 0f)
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val gear = RectF()

    private fun stickRadius(c: PadControl) = 64 * dp * c.scale
    private fun buttonRadius(c: PadControl) = 32 * dp * c.scale
    private fun radius(c: PadControl) = if (c.kind == Kind.STICK) stickRadius(c) else buttonRadius(c)
    private fun cxPx(c: PadControl) = c.cx * width
    private fun cyPx(c: PadControl) = c.cy * height

    private fun hit(c: PadControl, x: Float, y: Float, slop: Float = 1f) =
        hypot(x - cxPx(c), y - cyPx(c)) <= radius(c) * slop

    override fun onDraw(canvas: Canvas) {
        gear.set(width - 104 * dp, 8 * dp, width - 8 * dp, 44 * dp)
        fill.style = Paint.Style.FILL
        fill.color = Color.argb(120, 0, 0, 0)
        canvas.drawRoundRect(gear, 18 * dp, 18 * dp, fill)
        label.color = Color.WHITE
        label.textSize = 14 * dp
        canvas.drawText(if (editing) "Listo" else "Editar", gear.centerX(), gear.centerY() + 5 * dp, label)

        for (c in controls) drawControl(canvas, c)
    }

    private fun drawControl(canvas: Canvas, c: PadControl) {
        val x = cxPx(c)
        val y = cyPx(c)
        val r = radius(c)
        val a = (c.alpha * 255).toInt()
        fill.style = Paint.Style.FILL
        stroke.style = Paint.Style.STROKE

        if (c.kind == Kind.STICK) {
            val active = stickPointer != -1
            fill.color = Color.argb(a / 4, 255, 255, 255)
            canvas.drawCircle(x, y, r, fill)
            stroke.color = Color.argb(a, 255, 255, 255)
            canvas.drawCircle(x, y, r, stroke)
            val kx = x + if (active) stickDx * r * 0.6f else 0f
            val ky = y + if (active) stickDy * r * 0.6f else 0f
            fill.color = Color.argb(a, 255, 255, 255)
            canvas.drawCircle(kx, ky, r * 0.42f, fill)
        } else {
            val pressed = buttonPointers.containsValue(c)
            fill.color = Color.argb(if (pressed) a else a / 4, 255, 255, 255)
            canvas.drawCircle(x, y, r, fill)
            stroke.color = Color.argb(a, 255, 255, 255)
            canvas.drawCircle(x, y, r, stroke)
            label.color = if (pressed) Color.BLACK else Color.WHITE
            label.textSize = r * if (c.label.length > 2) 0.34f else 0.5f
            canvas.drawText(c.label, x, y + label.textSize * 0.36f, label)
        }

        if (editing) {
            dash.color = if (c === selected) Color.YELLOW else Color.WHITE
            canvas.drawCircle(x, y, r + 6 * dp, dash)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean =
        if (editing) handleEdit(e) else handlePlay(e)

    private fun handlePlay(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val id = e.getPointerId(i)
                val x = e.getX(i)
                val y = e.getY(i)
                if (gear.contains(x, y)) {
                    if (e.actionMasked == MotionEvent.ACTION_DOWN) editing = true
                    return true
                }
                val target = controls.firstOrNull { hit(it, x, y) } ?: return true
                if (target.kind == Kind.STICK) {
                    if (stickPointer == -1) {
                        stickPointer = id
                        updateStick(e, i)
                    }
                } else {
                    buttonPointers[id] = target
                    flush()
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (stickPointer != -1) {
                    val i = e.findPointerIndex(stickPointer)
                    if (i >= 0) updateStick(e, i)
                }
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP ->
                release(e.getPointerId(e.actionIndex))
            MotionEvent.ACTION_CANCEL -> releaseAll()
        }
        return true
    }

    private fun handleEdit(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val x = e.getX(i)
                val y = e.getY(i)
                if (gear.contains(x, y)) {
                    editing = false
                    return true
                }
                val target = controls.lastOrNull { hit(it, x, y, slop = 1.3f) }
                if (target != null) {
                    selected = target
                    dragPointer = e.getPointerId(i)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val c = selected ?: return true
                val i = e.findPointerIndex(dragPointer)
                if (i >= 0) {
                    c.cx = (e.getX(i) / width).coerceIn(0.02f, 0.98f)
                    c.cy = (e.getY(i) / height).coerceIn(0.02f, 0.98f)
                    invalidate()
                }
            }
            MotionEvent.ACTION_POINTER_UP ->
                if (e.getPointerId(e.actionIndex) == dragPointer) dragPointer = -1
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragPointer = -1
        }
        return true
    }

    private fun updateStick(e: MotionEvent, i: Int) {
        val c = controls.first { it.kind == Kind.STICK }
        val r = stickRadius(c)
        var dx = (e.getX(i) - cxPx(c)) / r
        var dy = (e.getY(i) - cyPx(c)) / r
        val mag = hypot(dx, dy)
        if (mag > 1f) {
            dx /= mag
            dy /= mag
        }
        stickDx = dx
        stickDy = dy
        flush()
    }

    private fun release(id: Int) {
        buttonPointers.remove(id)
        if (id == stickPointer) {
            stickPointer = -1
            stickDx = 0f
            stickDy = 0f
        }
        flush()
    }

    private fun releaseAll() {
        buttonPointers.clear()
        stickPointer = -1
        stickDx = 0f
        stickDy = 0f
        dragPointer = -1
        flush()
    }

    /** Sends the state to the game when it changes, then redraws. */
    private fun flush() {
        var buttons = 0
        for (c in buttonPointers.values) buttons = buttons or c.mask
        val lx = (stickDx * 32767).toInt()
        val ly = (-stickDy * 32767).toInt()  // XInput: up is positive
        if (buttons != lastButtons || lx != lastLx || ly != lastLy) {
            lastButtons = buttons
            lastLx = lx
            lastLy = ly
            sink(buttons, lx, ly)
        }
        invalidate()
    }
}
