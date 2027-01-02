package com.formeofficial.ciunas

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import com.formeofficial.ciunas.widget.StampWidget

/** Shows the real widget at the size a Home screen gives it. Only in test builds. */
class WidgetPreviewActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        val frame = FrameLayout(this).apply { setBackgroundColor(0xFF5A7A8C.toInt()) }
        val widget = StampWidget.draw(this).apply(this, frame)
        frame.addView(
            widget,
            FrameLayout.LayoutParams((340 * density).toInt(), (160 * density).toInt(), Gravity.CENTER),
        )
        setContentView(frame)
    }
}
