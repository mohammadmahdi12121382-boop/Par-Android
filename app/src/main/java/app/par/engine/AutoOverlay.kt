package app.par.engine

import android.accessibilityservice.AccessibilityService
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * صفحه‌ی تمام‌صفحه‌ای که وقتی میرزا داره توی تنظیمات کار می‌کنه روی همه‌چیز میاد:
 * آیکون و اسم برنامه، نوار پیشرفت و دکمه‌ی توقف. (از نوع TYPE_ACCESSIBILITY_OVERLAY؛ مجوز اضافه نمی‌خواد.)
 */
class AutoOverlay(
    private val svc: AccessibilityService,
    private val fa: Boolean,
    private val onCancel: () -> Unit
) {
    private val wm = svc.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var root: FrameLayout? = null
    private var icon: ImageView? = null
    private var title: TextView? = null
    private var sub: TextView? = null
    private var count: TextView? = null
    private var bar: BarView? = null
    private var pulse: ObjectAnimator? = null

    private fun dp(v: Int) = (v * svc.resources.displayMetrics.density).toInt()

    fun show() {
        if (root != null) return
        val r = FrameLayout(svc)
        r.layoutDirection = if (fa) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        r.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xFF17181C.toInt(), 0xFF3A1D0A.toInt(), 0xFFE85600.toInt())
        )
        r.isClickable = true // لمس‌ها رو می‌گیره تا کسی وسط کار چیزی رو بهم نریزه

        val col = LinearLayout(svc).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        // حباب شیشه‌ای دور آیکون
        val bubble = FrameLayout(svc).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x33FFFFFF)
                setStroke(dp(2), 0x99FFFFFF.toInt())
            }
        }
        val ic = ImageView(svc).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        bubble.addView(ic, FrameLayout.LayoutParams(dp(76), dp(76), Gravity.CENTER))
        col.addView(bubble, LinearLayout.LayoutParams(dp(132), dp(132)))
        pulse = ObjectAnimator.ofPropertyValuesHolder(
            bubble,
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.08f),
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.08f)
        ).apply {
            duration = 900
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }

        val t = TextView(svc).apply {
            setTextColor(Color.WHITE); textSize = 22f; gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val s = TextView(svc).apply {
            setTextColor(0xCCFFFFFF.toInt()); textSize = 14f; gravity = Gravity.CENTER
        }
        val b = BarView(svc)
        val c = TextView(svc).apply {
            setTextColor(Color.WHITE); textSize = 16f; gravity = Gravity.CENTER
        }
        val hint = TextView(svc).apply {
            text = if (fa) "میرزا داره کار می‌کنه؛ به صفحه دست نزن" else "Mirza is working; please don't touch the screen"
            setTextColor(0x99FFFFFF.toInt()); textSize = 12f; gravity = Gravity.CENTER
        }
        val cancel = TextView(svc).apply {
            text = if (fa) "توقف" else "Stop"
            setTextColor(Color.WHITE); textSize = 16f; gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = GradientDrawable().apply {
                cornerRadius = dp(30).toFloat()
                setColor(0x33FFFFFF)
                setStroke(dp(1), 0x99FFFFFF.toInt())
            }
            setPadding(dp(36), dp(12), dp(36), dp(12))
            setOnClickListener { onCancel() }
        }

        col.addView(t, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(22) })
        col.addView(s, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        col.addView(b, LinearLayout.LayoutParams(dp(260), dp(14)).apply { topMargin = dp(26) })
        col.addView(c, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        col.addView(hint, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(26) })
        col.addView(cancel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(22); gravity = Gravity.CENTER_HORIZONTAL
        })

        r.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            android.graphics.PixelFormat.TRANSLUCENT
        )
        try {
            r.alpha = 0f
            wm.addView(r, lp)
            r.animate().alpha(1f).setDuration(250).start()
        } catch (e: Exception) {
            return
        }
        root = r; icon = ic; title = t; sub = s; count = c; bar = b
    }

    fun update(drawable: Drawable?, name: String, subtitle: String, done: Int, total: Int, fraction: Float) {
        root ?: return
        if (drawable != null) icon?.setImageDrawable(drawable)
        title?.text = name
        sub?.text = subtitle
        count?.text = if (fa) "${toFa(done)} از ${toFa(total)}" else "$done of $total"
        bar?.setTarget(fraction)
    }

    fun hide() {
        pulse?.cancel()
        val r = root ?: return
        root = null
        try {
            r.animate().alpha(0f).setDuration(200).withEndAction {
                try { wm.removeView(r) } catch (_: Exception) {}
            }.start()
        } catch (e: Exception) {
            try { wm.removeView(r) } catch (_: Exception) {}
        }
    }

    private fun toFa(n: Int) = n.toString().map { '۰' + (it - '0') }.joinToString("")

    /** نوار پیشرفت با گرادیان و حرکت نرم */
    private class BarView(ctx: Context) : View(ctx) {
        private var shown = 0f
        private var target = 0f
        private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private var anim: ValueAnimator? = null

        fun setTarget(f: Float) {
            target = f.coerceIn(0f, 1f)
            anim?.cancel()
            anim = ValueAnimator.ofFloat(shown, target).apply {
                duration = 600
                interpolator = DecelerateInterpolator()
                addUpdateListener { shown = it.animatedValue as Float; invalidate() }
                start()
            }
        }

        override fun onDraw(c: Canvas) {
            val h = height.toFloat()
            rect.set(0f, 0f, width.toFloat(), h)
            c.drawRoundRect(rect, h / 2, h / 2, track)
            val w = (width * shown).coerceAtLeast(h)
            fill.shader = LinearGradient(0f, 0f, width.toFloat(), 0f, 0xFFFF7300.toInt(), 0xFFFFB36B.toInt(), Shader.TileMode.CLAMP)
            rect.set(0f, 0f, w, h)
            c.drawRoundRect(rect, h / 2, h / 2, fill)
        }
    }
}
