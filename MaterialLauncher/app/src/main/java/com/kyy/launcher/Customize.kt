package com.kyy.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * «Настроить» из режима правки, как на iOS: плавающая стеклянная панель: вид значков (обычные / тёмные / стекло / оттенок),
 * размер, скругление, подписи. Настройки самого стекла (прозрачность, деформация, картинка) только в настройках → «Материал стекла».
 */
@Composable
fun CustomizeSheet(onSettings: () -> Unit = {}, onClose: () -> Unit) {
    val s = MaterialTheme.colorScheme
    val glassOk = liquidSupported()
    val shape = RoundedCornerShape(34.dp)
    val mode = if (prefs.iconStyle in listOf("default", "dark", "clear", "tint")) prefs.iconStyle else "clear"
    // тап в любом месте вне панели закрывает «Настроить»
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onClose() } },
        contentAlignment = Alignment.BottomCenter
    ) {
        val inner: @Composable () -> Unit = {
            Column(
                Modifier.heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // шапка
                Box(Modifier.fillMaxWidth().height(40.dp)) {
                    Row(Modifier.align(Alignment.CenterStart), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HeadBtn(onSettings) { c -> Icon(Icons.Rounded.Settings, null, Modifier.size(20.dp), tint = c) }
                    }
                    Text(
                        "Настроить", color = s.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                // скругление углов значков: отдельный ползунок (0 — квадрат, 50 — круг)
                SheetSlider("Скругление углов", "${prefs.glassCorner}%", prefs.glassCorner.toFloat(), 0f..50f) { prefs.glassCorner = it.roundToInt() }

                // вид значков: обычные / тёмные / стекло / оттенок
                Label("Значки")
                Seg(
                    if (glassOk) listOf("default" to "Обычные", "dark" to "Тёмные", "clear" to "Стекло", "tint" to "Оттенок")
                    else listOf("default" to "Обычные", "dark" to "Тёмные"),
                    if (!glassOk && mode in listOf("clear", "tint")) "default" else mode
                ) {
                    prefs.iconStyle = it
                    if (it == "clear") { prefs.iconGlassOn = true; prefs.iconGlassColor = "wall" }
                    if (it == "tint") prefs.iconGlassOn = true
                }
                Text(
                    when (mode) {
                        "default" -> "Обычные значки приложений в квадратной плитке, без стекла"
                        "dark" -> "Тёмная плитка, значок в родных цветах"
                        "clear" -> "Liquid Glass-плитка, значки сохраняют родные цвета"
                        else -> "Liquid Glass-плитка и значки одного выбранного оттенка"
                    },
                    color = s.onSurfaceVariant, fontSize = 12.sp
                )
                if (!glassOk) Text(
                    "Стеклянные значки работают на Android 13 и новее.",
                    color = s.onSurfaceVariant, fontSize = 13.sp
                )

                if (glassOk && mode == "tint") {
                    val hue = prefs.tintHue.coerceIn(0, 360)
                    val sat = prefs.tintSat.coerceIn(0, 100)
                    val pure = Color.hsv(hue.toFloat(), 1f, 1f)
                    GradientSlider(
                        hue / 360f, (0..6).map { Color.hsv(it * 60f, 1f, 1f) }, pure
                    ) { prefs.tintHue = (it * 360f).roundToInt() }
                    GradientSlider(
                        sat / 100f, listOf(Color.White, pure), Color.hsv(hue.toFloat(), sat / 100f, 1f)
                    ) { prefs.tintSat = (it * 100f).roundToInt() }
                }

                // размер, скругление, подписи
                SheetSlider("Размер значков", "${prefs.iconSize}", prefs.iconSize.toFloat(), 40f..100f) {
                    val v = it.roundToInt().coerceIn(40, 100)
                    prefs.iconSize = v
                    prefs.dockSize = v.coerceAtMost(64)
                }
                SheetToggle("Подписи под значками", prefs.showLabels) { prefs.showLabels = it }

            }
        }
        val m = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp)
            .pointerInput(Unit) { detectTapGestures { } }   // тапы по самой панели не закрывают её
        // сама панель — стекло (Android 13+), иначе плотная плашка
        if (glassOk) GlassPlate(
            shape, s.surfaceContainerHigh, true, prefs.glassTransp, 0, "mono_black", m,
            Alignment.TopStart, folderLiquid()
        ) { inner() }
        else Surface(shape = shape, color = s.surfaceContainerHigh.copy(alpha = .96f), modifier = m) { inner() }
    }
}

@Composable
private fun SheetSlider(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val s = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label(label, Modifier.width(112.dp))
        M3Slider(value, onChange, range, Modifier.weight(1f))
        Text(valueText, color = s.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.width(40.dp).padding(start = 6.dp))
    }
}

@Composable
private fun SheetToggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label(label, Modifier.weight(1f))
        androidx.compose.material3.Switch(checked = on, onCheckedChange = onChange)
    }
}

@Composable
private fun PillBtn(text: String, onClick: () -> Unit) {
    val s = MaterialTheme.colorScheme
    Box(
        Modifier.clip(CircleShape).background(s.onSurface.copy(alpha = .12f)).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = s.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
}

@Composable
private fun HeadBtn(onClick: () -> Unit, content: @Composable (Color) -> Unit) {
    val s = MaterialTheme.colorScheme
    Box(
        Modifier.size(38.dp).clip(CircleShape).background(s.onSurface.copy(alpha = .10f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content(s.onSurface) }
}

/** Справа в шапке: два квадратика (маленький и большой), активный подсвечен — как переключатель размера на iOS. */
@Composable
private fun SizeToggle(big: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val s = MaterialTheme.colorScheme
    Row(
        modifier.height(36.dp).clip(CircleShape).background(s.onSurface.copy(alpha = .10f))
            .clickable { onChange(!big) }.padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(4.dp))
            .background(if (!big) s.onSurface else s.onSurface.copy(alpha = .3f)))
        Box(Modifier.size(18.dp).clip(RoundedCornerShape(6.dp))
            .background(if (big) s.onSurface else s.onSurface.copy(alpha = .3f)))
    }
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = modifier)
}

@Composable
private fun Seg(items: List<Pair<String, String>>, sel: String, onSel: (String) -> Unit) {
    val s = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(s.onSurface.copy(alpha = .09f)).padding(3.dp)) {
        items.forEach { (id, label) ->
            val on = id == sel
            Box(
                Modifier.weight(1f).clip(CircleShape)
                    .background(if (on) s.onSurface.copy(alpha = .18f) else Color.Transparent)
                    .clickable { onSel(id) }.padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    color = if (on) s.onSurface else s.onSurfaceVariant, maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun StyleTile(label: String, style: String, selected: Boolean, onClick: () -> Unit) {
    val s = MaterialTheme.colorScheme
    Column(
        Modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(78.dp).clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(s.primary.copy(alpha = .55f), s.tertiary.copy(alpha = .55f))))
                .then(if (selected) Modifier.border(2.5.dp, s.primary, RoundedCornerShape(20.dp)) else Modifier),
            contentAlignment = Alignment.Center
        ) { PreviewIcon(style) }
        Text(
            label, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            color = if (selected) s.primary else s.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)
        )
    }
}

/** Маленький образец значка в каждом стиле: настоящие плитки рисует шейдер, здесь только похожий вид. */
@Composable
private fun PreviewIcon(style: String) {
    val s = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    val dark = iconDark(s)
    when (style) {
        "clear" -> Box(
            Modifier.size(54.dp).clip(shape)
                .background(Color.White.copy(alpha = if (dark) .14f else .38f))
                .border(1.dp, Color.White.copy(alpha = .55f), shape),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.Star, null, Modifier.size(30.dp), tint = Color(0xFFFFB300)) }
        "tint" -> {
            val h = prefs.tintHue.coerceIn(0, 360).toFloat()
            val sat = (prefs.tintSat / 100f).coerceIn(0f, 1f)
            Box(
                Modifier.size(54.dp).clip(shape)
                    .background(Color.hsv(h, sat * .5f, if (dark) .32f else .97f).copy(alpha = .55f))
                    .border(1.dp, Color.White.copy(alpha = .5f), shape),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.Star, null, Modifier.size(30.dp), tint = Color.hsv(h, (.3f + .7f * sat).coerceIn(0f, 1f), if (dark) 1f else .6f)) }
        }
        else -> {
            val (fg, bg) = if (prefs.iconMode == "themed") themedColors(s, "preview.style") else s.onSecondaryContainer to s.secondaryContainer
            Box(Modifier.size(54.dp).clip(shape).background(bg), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Star, null, Modifier.size(30.dp), tint = fg)
            }
        }
    }
}

/** Полоса с градиентом и бегунком: оттенок и насыщенность. */
@Composable
private fun GradientSlider(v: Float, colors: List<Color>, thumb: Color, onChange: (Float) -> Unit) {
    var w by remember { mutableFloatStateOf(1f) }
    val thumbDp = 30.dp
    Box(
        Modifier.fillMaxWidth().height(36.dp)
            .onSizeChanged { w = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                val half = thumbDp.toPx() / 2f
                detectTapGestures { onChange(((it.x - half) / (w - 2 * half).coerceAtLeast(1f)).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                val half = thumbDp.toPx() / 2f
                detectHorizontalDragGestures(
                    onDragStart = { o -> onChange(((o.x - half) / (w - 2 * half).coerceAtLeast(1f)).coerceIn(0f, 1f)) }
                ) { c, _ ->
                    c.consume()
                    onChange(((c.position.x - half) / (w - 2 * half).coerceAtLeast(1f)).coerceIn(0f, 1f))
                }
            }
    ) {
        Box(
            Modifier.align(Alignment.Center).fillMaxWidth().height(26.dp).clip(CircleShape)
                .background(Brush.horizontalGradient(colors))
        )
        Box(
            Modifier.align(Alignment.CenterStart)
                .offset { IntOffset(((w - thumbDp.toPx()) * v.coerceIn(0f, 1f)).roundToInt(), 0) }
                .size(thumbDp).clip(CircleShape).background(thumb)
                .border(3.dp, Color.White, CircleShape)
        )
    }
}
