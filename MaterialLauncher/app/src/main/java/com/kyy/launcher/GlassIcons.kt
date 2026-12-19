package com.kyy.launcher

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Стеклянные плитки (стекло / оттенок) работают только с шейдером (Android 13+). «Обычные» и «тёмные» значки шейдер не используют. */
fun iconGlassActive() = glassUi() && liquidSupported() && (prefs.iconStyle == "clear" || prefs.iconStyle == "tint")

/** Средний цвет картинки стекла: плитки и значки подстраиваются под неё. Считается по уменьшенной копии. */
private fun averageColor(b: Bitmap): Color {
    val s = Bitmap.createScaledBitmap(b, 16, 16, true)
    var r = 0L; var g = 0L; var bl = 0L
    for (y in 0 until 16) for (x in 0 until 16) {
        val p = s.getPixel(x, y)
        r += (p shr 16) and 255; g += (p shr 8) and 255; bl += p and 255
    }
    if (s !== b) s.recycle()
    return Color((r / 256).toInt(), (g / 256).toInt(), (bl / 256).toInt())
}

/**
 * Иконка как плитка из жидкого стекла: обои преломляются на кромке (слабее, чем у папок), подкраска берётся из
 * картинки стекла, значок приложения рисуется светлым (на светлых обоях тёмным) с оттенком обоев.
 * Тематическая иконка собирается из маски значка; иконки из наборов и свои картинки кладутся в плитку целиком.
 */
@Composable
fun GlassAppIcon(app: AppInfo, size: Dp) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val resumeV = (ctx as? MainActivity)?.resume?.intValue ?: 0
    val wall = remember(resumeV, WallSnap.revision) { WallSnap.get(ctx, resumeV) }
    if (wall == null) { PlainAppIcon(app, size); return }
    val avg = remember(wall) { averageColor(wall) }
    val scheme = MaterialTheme.colorScheme
    val dark = iconDark(scheme)
    val style = prefs.iconStyle
    val appearance = prefs.iconAppearance
    val hue = prefs.tintHue.coerceIn(0, 360).toFloat()
    val sat = (prefs.tintSat / 100f).coerceIn(0f, 1f)
    // цвет плитки: «по обоям» (из картинки стекла), свой или оттенок из режима правки; значок светлый, на светлой плитке тёмный
    val key = prefs.iconGlassColor
    val own: Color? = when (style) {
        "tint" -> Color.hsv(hue, sat * .5f, if (dark) .32f else .97f)
        "clear" -> null
        else -> if (key == "wall") null
            else parseCustomColor(key)?.let { Color(it).copy(alpha = 1f) } ?: plateBase(key, avg)
    }
    val base = own ?: avg
    val glyph = remember(base, style, hue, sat, dark) {
        if (style == "tint") Color.hsv(hue, (.3f + .7f * sat).coerceIn(0f, 1f), if (dark) 1f else .6f)
        else if (base.luminance() < .72f) lerp(Color.White, base, .16f) else lerp(Color.Black, base, .35f)
    }
    val tint = remember(base, own, appearance, dark) {
        if (own != null) own
        else if (appearance != "auto") lerp(avg, if (dark) Color.Black else Color.White, .28f)
        else lerp(avg, if (avg.luminance() < .5f) Color.Black else Color.White, .12f)
    }

    val noOverrides = prefs.iconPack.isEmpty() && AppOverrides.pack(app.pkg).isNullOrEmpty() && AppOverrides.stamp(app.pkg) == 0L
    // «Прозрачный»: плитка из стекла, а сам значок сохраняет родные цвета
    val native = style == "clear" && noOverrides
    val useMask = !native && (prefs.iconMode == "themed" || style == "tint") && noOverrides
    val nkey = "${app.pkg}|glassnative"
    var nativeBmp by remember(nkey) { mutableStateOf(IconCache.bitmaps.get(nkey)?.first) }
    LaunchedEffect(nkey, native) {
        if (native && nativeBmp == null) {
            val bmp = withContext(Dispatchers.Default) { runCatching { renderNativeGlyph(ctx, app) }.getOrNull() }
            if (bmp != null) {
                val ib = bmp.asImageBitmap()
                IconCache.bitmaps.put(nkey, ib to false)
                nativeBmp = ib
            }
        }
    }
    val gkey = "${app.pkg}|glassglyph|${glyph.toArgb()}"
    var glyphBmp by remember(gkey) { mutableStateOf(IconCache.bitmaps.get(gkey)?.first) }
    LaunchedEffect(gkey, useMask) {
        if (useMask && glyphBmp == null) {
            val bmp = withContext(Dispatchers.Default) {
                // фон с нулевой прозрачностью того же цвета: края значка без тёмной каймы
                runCatching { renderIcon(ctx, app, true, glyph.toArgb(), glyph.toArgb() and 0x00FFFFFF) }.getOrNull()
            }
            if (bmp != null) {
                val ib = bmp.asImageBitmap()
                IconCache.bitmaps.put(gkey, ib to false)
                glyphBmp = ib
            }
        }
    }
    val fallback = if (useMask || native) null else rememberAppIconRes(app)
    val shape = shapeOf(AppOverrides.shapeName(app.pkg))
    val fill = 1f - prefs.iconGlassTransp.coerceIn(0, 100) / 100f
    // свой цвет должен быть виден: подкраска плотнее, чем «по обоям»
    val tintA = if (own != null) (fill * .9f).coerceAtMost(.9f) else if (appearance != "auto") fill * .6f else fill * .5f

    // положение плитки на экране читается при отрисовке: при листании страниц ничего не перекомпонуется
    val pos = remember { floatArrayOf(0f, 0f) }
    val shown = remember { floatArrayOf(-1e6f, -1e6f) }
    var tick by remember { mutableIntStateOf(0) }
    Box(
        Modifier.size(size)
            .onGloballyPositioned {
                val sc = IntArray(2); val wc = IntArray(2)
                view.getLocationOnScreen(sc); view.getLocationInWindow(wc)
                val w = it.positionInWindow()
                val nx = w.x + (sc[0] - wc[0]); val ny = w.y + (sc[1] - wc[1])
                pos[0] = nx; pos[1] = ny
                // дрожание в режиме правки и листание страниц не перерисовывают стекло каждый кадр
                if (!GlassMotion.moving && (kotlin.math.abs(nx - shown[0]) > 4f || kotlin.math.abs(ny - shown[1]) > 4f)) { shown[0] = nx; shown[1] = ny; tick++ }
            }
            .clip(shape),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassLayer(
            Modifier.fillMaxSize(), shape, wall, 0f, 0f, iconLiquid(), tint, tintA,
            boundsProvider = { tick; GlassMotion.settle; Offset(pos[0], pos[1]) }
        )
        val gb = glyphBmp
        if (native) {
            nativeBmp?.let { Image(it, app.label, Modifier.fillMaxSize().graphicsLayer { scaleX = .82f; scaleY = .82f }) }
        } else if (useMask) {
            if (gb != null) Image(gb, app.label, Modifier.fillMaxSize())
        } else {
            fallback?.let {
                Image(it.first, app.label, Modifier.fillMaxSize().graphicsLayer { scaleX = .68f; scaleY = .68f })
            }
        }
    }
}

/**
 * «Тёмные» значки Liquid Glass, как на iOS: плотная тёмная плитка без стекла, значок сверху в родных цветах.
 * Значки из наборов и свои картинки показываются как есть.
 */
@Composable
fun DarkAppIcon(app: AppInfo, size: Dp) {
    val ctx = LocalContext.current
    val noOverrides = prefs.iconPack.isEmpty() && AppOverrides.pack(app.pkg).isNullOrEmpty() && AppOverrides.stamp(app.pkg) == 0L
    if (!noOverrides) { PlainAppIcon(app, size); return }
    val shape = shapeOf(AppOverrides.shapeName(app.pkg))
    val nkey = "${app.pkg}|glassnative"
    var bmp by remember(nkey) { mutableStateOf(IconCache.bitmaps.get(nkey)?.first) }
    LaunchedEffect(nkey) {
        if (bmp == null) {
            val b = withContext(Dispatchers.Default) { runCatching { renderNativeGlyph(ctx, app) }.getOrNull() }
            if (b != null) {
                val ib = b.asImageBitmap()
                IconCache.bitmaps.put(nkey, ib to false)
                bmp = ib
            }
        }
    }
    Box(
        Modifier.size(size).clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF3B3B42), Color(0xFF17171B)))),
        contentAlignment = Alignment.Center
    ) {
        bmp?.let { Image(it, app.label, Modifier.fillMaxSize().graphicsLayer { scaleX = .82f; scaleY = .82f }) }
    }
}
