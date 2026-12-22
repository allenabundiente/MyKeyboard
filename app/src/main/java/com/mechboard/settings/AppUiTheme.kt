package com.mechboard.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity

/** Color and glass theme for the main MechBoard app screen. */
data class AppUiTheme(
    val id: String,
    val name: String,
    val bgTop: Int,
    val bgBottom: Int,
    val glowA: Int,
    val glowB: Int,
    val glassFill: Int,
    val glassStroke: Int,
    val inputFill: Int,
    val text: Int,
    val muted: Int,
    val accent: Int,
    val accent2: Int
)

object AppUiThemes {
    const val DEFAULT_ID = "midnight"

    val midnight = AppUiTheme(
        "midnight", "Midnight Glass",
        0xFF070C1A.toInt(), 0xFF101A30.toInt(),
        0xFF1CA8A3.toInt(), 0xFF6C4BD8.toInt(),
        0x33FFFFFF, 0x4DFFFFFF, 0x1FFFFFFF,
        0xFFF2F5FF.toInt(), 0xFF9AA8C7.toInt(), 0xFF6FE7E0.toInt(), 0xFFFF9A6B.toInt()
    )

    val ocean = AppUiTheme(
        "ocean", "Ocean Glass",
        0xFF031C2B.toInt(), 0xFF074B68.toInt(),
        0xFF3FE0D0.toInt(), 0xFF2F7BF0.toInt(),
        0x33FFFFFF, 0x55B8ECFF, 0x22FFFFFF,
        0xFFF0FBFF.toInt(), 0xFF9FC4D8.toInt(), 0xFF7FF3E4.toInt(), 0xFFFFB36B.toInt()
    )

    val sunset = AppUiTheme(
        "sunset", "Sunset Glass",
        0xFF2A0F22.toInt(), 0xFF63222E.toInt(),
        0xFFFF8A4C.toInt(), 0xFFE0569B.toInt(),
        0x3DFFFFFF, 0x55FFD9C2, 0x22FFFFFF,
        0xFFFFF4EC.toInt(), 0xFFD8A9A2.toInt(), 0xFFFFC27A.toInt(), 0xFFFF8F6B.toInt()
    )

    val forest = AppUiTheme(
        "forest", "Forest Glass",
        0xFF071B12.toInt(), 0xFF133A27.toInt(),
        0xFF5CF2A8.toInt(), 0xFF2FB7A0.toInt(),
        0x33FFFFFF, 0x55D4FFE6, 0x22FFFFFF,
        0xFFF0FFF6.toInt(), 0xFF9EC2AE.toInt(), 0xFF8FF3C4.toInt(), 0xFFF2C46B.toInt()
    )

    val amethyst = AppUiTheme(
        "amethyst", "Amethyst Glass",
        0xFF160B2B.toInt(), 0xFF35175F.toInt(),
        0xFFB18BFF.toInt(), 0xFFFF6FC8.toInt(),
        0x3DFFFFFF, 0x55E6D9FF, 0x22FFFFFF,
        0xFFF7F2FF.toInt(), 0xFFB5A7D6.toInt(), 0xFFC8B2FF.toInt(), 0xFFFF9AD5.toInt()
    )

    val frost = AppUiTheme(
        "frost", "Frost Light",
        0xFFEAF3FC.toInt(), 0xFFC7DBEC.toInt(),
        0xFFFFFFFF.toInt(), 0xFF7FC8F0.toInt(),
        0x80FFFFFF.toInt(), 0xBFFFFFFF.toInt(), 0x66FFFFFF,
        0xFF10202E.toInt(), 0xFF4E6478.toInt(), 0xFF0B7A86.toInt(), 0xFFC94A1A.toInt()
    )

    val all: List<AppUiTheme> = listOf(midnight, ocean, sunset, forest, amethyst, frost)
    private val byIdMap = all.associateBy { it.id }

    fun byId(id: String?): AppUiTheme = byIdMap[id] ?: midnight
    fun choices(): List<Pair<String, String>> = all.map { it.id to it.name }
}

/** Glass-like drawables for the app screen. All shapes use translucent fills. */
object AppGlass {
    fun panel(context: Context, theme: AppUiTheme, radiusDp: Float = 18f): Drawable {
        val d = context.resources.displayMetrics.density
        val accentAlpha = Color.alpha(theme.glassFill)
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(theme.glassFill, withAlpha(theme.glassFill, accentAlpha / 2))
        ).apply {
            cornerRadius = radiusDp * d
            setStroke((1.1f * d).toInt().coerceAtLeast(1), theme.glassStroke)
        }
    }

    fun button(context: Context, theme: AppUiTheme): Drawable {
        val d = context.resources.displayMetrics.density
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(withAlpha(theme.accent, 56), withAlpha(theme.accent2, 34))
        ).apply {
            cornerRadius = 13f * d
            setStroke((1.2f * d).toInt().coerceAtLeast(1), withAlpha(theme.accent, 190))
        }
    }

    fun input(context: Context, theme: AppUiTheme, radiusDp: Float = 11f): Drawable {
        val d = context.resources.displayMetrics.density
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(theme.inputFill, withAlpha(theme.inputFill, Color.alpha(theme.inputFill) / 2))
        ).apply {
            cornerRadius = radiusDp * d
            setStroke((1f * d).toInt().coerceAtLeast(1), theme.glassStroke)
        }
    }

    fun spinner(context: Context, theme: AppUiTheme): Drawable {
        val d = context.resources.displayMetrics.density
        val layers = LayerDrawable(arrayOf(input(context, theme), ArrowDrawable(theme.accent, d)))
        layers.setLayerSize(1, (13 * d).toInt(), (13 * d).toInt())
        layers.setLayerGravity(1, Gravity.END or Gravity.CENTER_VERTICAL)
        layers.setLayerInsetRight(1, (14 * d).toInt())
        layers.setPadding((12 * d).toInt(), (10 * d).toInt(), (36 * d).toInt(), (10 * d).toInt())
        return layers
    }

    fun popup(context: Context, theme: AppUiTheme): Drawable {
        val d = context.resources.displayMetrics.density
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(withAlpha(theme.bgBottom, 0xF5))
            cornerRadius = 12f * d
            setStroke((1f * d).toInt().coerceAtLeast(1), withAlpha(theme.accent, 170))
        }
    }

    fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)
}

/** Small down arrow for themed spinners. */
private class ArrowDrawable(color: Int, density: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val path = Path()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val cx = b.exactCenterX()
        val top = b.top + b.height() * 0.3f
        val bottom = b.bottom - b.height() * 0.3f
        path.reset()
        path.moveTo(b.left.toFloat(), top)
        path.lineTo(b.right.toFloat(), top)
        path.lineTo(cx, bottom)
        path.close()
        canvas.drawPath(path, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Drawable")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
