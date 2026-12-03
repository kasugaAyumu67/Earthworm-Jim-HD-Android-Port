package com.ewj.hd

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import kotlin.math.roundToInt

/**
 * Centers its children in the largest box with the given aspect ratio.
 * Ultrawide and other screens get black bars on the sides; the image is never stretched.
 */
class AspectFrame(context: Context, private val ratio: Float) : FrameLayout(context) {
    private var boxW = 0
    private var boxH = 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = View.MeasureSpec.getSize(widthMeasureSpec)
        val h = View.MeasureSpec.getSize(heightMeasureSpec)
        if (w.toFloat() / h > ratio) {
            boxH = h
            boxW = (h * ratio).roundToInt()
        } else {
            boxW = w
            boxH = (w / ratio).roundToInt()
        }
        val wSpec = View.MeasureSpec.makeMeasureSpec(boxW, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(boxH, View.MeasureSpec.EXACTLY)
        for (i in 0 until childCount) getChildAt(i).measure(wSpec, hSpec)
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val left = (r - l - boxW) / 2
        val top = (b - t - boxH) / 2
        for (i in 0 until childCount) getChildAt(i).layout(left, top, left + boxW, top + boxH)
    }
}
