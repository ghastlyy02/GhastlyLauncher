package com.kyy.launcher

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

// ───────────────────────── снимок обоев (для размытия под доком) ─────────────────────────

/**
 * Картинка, которую преломляет стекло (док, папки, поиск). Она не зависит от обоев: размытые обои не делают стекло
 * мутным. Источники: 1) фото, которое выбрал пользователь в «Картинка для стекла»; 2) резкий узор из цветов обоев
 * (полосы и круги с чёткими краями, чтобы преломление было видно). Второй вариант есть всегда.
 */
object WallSnap {
    private var cached: Bitmap? = null
    private var stamp = -1L
    private var rev = 0
    val revision get() = rev

    private fun file(ctx: android.content.Context) = java.io.File(ctx.filesDir, "glass_user.jpg")

    fun hasSaved(ctx: android.content.Context) = file(ctx).exists()

    /** Старые версии сохраняли сюда копию (размытых) обоев; она больше не нужна. */
    private fun dropLegacy(ctx: android.content.Context) { try { java.io.File(ctx.filesDir, "glass_wall.jpg").delete() } catch (_: Throwable) {} }

    fun save(ctx: android.content.Context, src: Bitmap) {
        try {
            val k = minOf(1f, 1000f / maxOf(src.width, src.height))
            val b = if (k < 1f) Bitmap.createScaledBitmap(src, (src.width * k).toInt().coerceAtLeast(1), (src.height * k).toInt().coerceAtLeast(1), true) else src
            file(ctx).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        } catch (_: Throwable) {}
        rev++
    }

    fun clearSaved(ctx: android.content.Context) { file(ctx).delete(); rev++ }

    private fun scaled(b: Bitmap): Bitmap {
        val k = minOf(1f, 1000f / maxOf(b.width, b.height))
        return if (k < 1f) Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true) else b
    }

    private fun saved(ctx: android.content.Context): Bitmap? = try {
        val f = file(ctx)
        if (f.exists()) android.graphics.BitmapFactory.decodeFile(f.path) else null
    } catch (_: Throwable) { null }

    /** Резкий узор из главных цветов обоев: чёткие края хорошо видны при преломлении. */
    private fun synthetic(ctx: android.content.Context): Bitmap {
        val w = 540
        val h = 960
        var c1 = 0xFF2A2A33.toInt()
        var c2 = 0xFF5B4B63.toInt()
        var c3 = 0xFF3D5A6B.toInt()
        try {
            if (Build.VERSION.SDK_INT >= 27) {
                val wc = WallpaperManager.getInstance(ctx).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                if (wc != null) {
                    c1 = wc.primaryColor.toArgb()
                    c2 = (wc.secondaryColor ?: wc.primaryColor).toArgb()
                    c3 = (wc.tertiaryColor ?: wc.secondaryColor ?: wc.primaryColor).toArgb()
                }
            }
        } catch (_: Throwable) {}
        fun mix(c: Int, to: Int, f: Float) = androidx.core.graphics.ColorUtils.blendARGB(c, to, f)
        val dark = mix(c1, android.graphics.Color.BLACK, .45f)
        val light = mix(c2, android.graphics.Color.WHITE, .55f)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = android.graphics.Canvas(b)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        p.shader = android.graphics.LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), dark, mix(c3, android.graphics.Color.BLACK, .25f), android.graphics.Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        val rnd = java.util.Random(11)
        val palette = intArrayOf(c1, c2, c3, light, dark, mix(c3, android.graphics.Color.WHITE, .4f))
        // крупные формы с чёткими краями
        for (i in 0 until 16) {
            p.color = palette[rnd.nextInt(palette.size)]
            cv.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h, 40f + rnd.nextFloat() * 170f, p)
        }
        // диагональные полосы: на них лучше всего видно изгиб и радужную кромку
        p.style = android.graphics.Paint.Style.STROKE
        p.strokeCap = android.graphics.Paint.Cap.ROUND
        for (i in 0 until 12) {
            p.color = mix(palette[rnd.nextInt(palette.size)], android.graphics.Color.WHITE, .35f)
            p.strokeWidth = 10f + rnd.nextFloat() * 34f
            val x = rnd.nextFloat() * w
            val y = rnd.nextFloat() * h
            val len = 120f + rnd.nextFloat() * 380f
            cv.drawLine(x, y, x + len * .6f, y - len * .8f, p)
        }
        return b
    }

    fun get(ctx: android.content.Context, version: Int): Bitmap? {
        val key = version.toLong() * 1000L + (rev % 1000)
        if (stamp == key) return cached
        stamp = key
        dropLegacy(ctx)
        cached = saved(ctx) ?: synthetic(ctx)
        return cached
    }
}

@Composable
fun DockBlurBackdrop(modifier: Modifier, boundsLeft: Float, boundsTop: Float, radiusPct: Int, version: Int) {
    if (radiusPct <= 0 || Build.VERSION.SDK_INT < 31) return
    val ctx = LocalContext.current
    val dm = ctx.resources.displayMetrics
    val bmp = remember(version) { WallSnap.get(ctx, version) } ?: return
    val d = LocalDensity.current
    val r = 40f * d.density * radiusPct / 100f
    Image(
        bmp.asImageBitmap(), null,
        modifier = modifier
            .wrapContentSize(unbounded = true, align = Alignment.TopStart)
            .requiredSize(with(d) { dm.widthPixels.toDp() }, with(d) { dm.heightPixels.toDp() })
            .offset { IntOffset(-boundsLeft.roundToInt(), -boundsTop.roundToInt()) }
            .graphicsLayer { renderEffect = BlurEffect(r, r, TileMode.Clamp) },
        contentScale = ContentScale.Crop
    )
}
