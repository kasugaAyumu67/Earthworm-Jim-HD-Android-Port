package com.ewj.hd

import android.content.Context
import android.graphics.Color
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

/** Shown in edit mode: pick a control, change its size and opacity, reset, or finish. */
class EditorPanel(context: Context, private val pad: TouchControls) : LinearLayout(context) {
    private val sizeBar = SeekBar(context)
    private val alphaBar = SeekBar(context)

    init {
        orientation = VERTICAL
        setBackgroundColor(Color.argb(190, 0, 0, 0))
        val p = context.dp(8f).toInt()
        setPadding(p, p, p, p)

        addView(text(context, "Editar controles: arrastra un control para moverlo"))

        addView(LinearLayout(context).apply {
            orientation = HORIZONTAL
            for (c in pad.controls) {
                addView(Button(context).apply {
                    text = if (c.kind == Kind.STICK) "Stick" else c.label
                    isAllCaps = false
                    setOnClickListener { pad.selected = c }
                })
            }
        })

        sizeBar.max = 150  // 50% .. 200%
        alphaBar.max = 90  // 10% .. 100%
        sizeBar.onUserChange { p -> pad.selected?.let { it.scale = (50 + p) / 100f; pad.invalidate() } }
        alphaBar.onUserChange { p -> pad.selected?.let { it.alpha = (10 + p) / 100f; pad.invalidate() } }
        addView(text(context, "Tamaño"))
        addView(sizeBar)
        addView(text(context, "Opacidad"))
        addView(alphaBar)

        addView(LinearLayout(context).apply {
            orientation = HORIZONTAL
            addView(Button(context).apply {
                text = "Restablecer"
                isAllCaps = false
                setOnClickListener { pad.resetLayout(); refresh() }
            })
            addView(Button(context).apply {
                text = "Listo"
                isAllCaps = false
                setOnClickListener { pad.editing = false }
            })
        })

        pad.onSelectionChanged = { refresh() }
        refresh()
    }

    /** Shows the selected control's current size and opacity. */
    fun refresh() {
        val s = pad.selected
        sizeBar.progress = ((s?.scale ?: 1f) * 100 - 50).toInt()
        alphaBar.progress = ((s?.alpha ?: 0.6f) * 100 - 10).toInt()
    }

    private fun text(context: Context, s: String) = TextView(context).apply {
        text = s
        setTextColor(Color.WHITE)
        textSize = 13f
    }

    private fun SeekBar.onUserChange(block: (Int) -> Unit) {
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) block(progress)
            }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })
    }
}
