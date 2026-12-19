package com.kyy.launcher

import android.graphics.PathMeasure
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.rounded.Settings as SettingsIcon
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Маршрут по контуру: используем PathMeasure, чтобы мягко перетекать между любыми формами. */
private fun outlinePath(outline: Outline, size: Size): Path = when (outline) {
    is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
    is Outline.Generic -> outline.path
    else -> Path().apply { addRect(Rect(0f, 0f, size.width, size.height)) }
}

private fun blendOutlines(from: Outline, to: Outline, t: Float, size: Size): Outline {
    val a = outlinePath(from, size)
    val b = outlinePath(to, size)
    val pmA = PathMeasure(a.asAndroidPath(), true)
    val pmB = PathMeasure(b.asAndroidPath(), true)
    val lenA = pmA.length
    val lenB = pmB.length
    if (lenA <= 0.01f || lenB <= 0.01f) return if (t < 0.5f) from else to
    val points = 96
    val pos = FloatArray(2)
    val out = Path()
    for (i in 0..points) {
        val f = i.toFloat() / points
        pmA.getPosTan(lenA * f, pos, null)
        val x1 = pos[0]
        val y1 = pos[1]
        pmB.getPosTan(lenB * f, pos, null)
        val x2 = pos[0]
        val y2 = pos[1]
        val x = x1 + (x2 - x1) * t
        val y = y1 + (y2 - y1) * t
        if (i == 0) out.moveTo(x, y) else out.lineTo(x, y)
    }
    out.close()
    return Outline.Generic(out)
}

/** Плавный морфинг между двумя Shape по одному и тому же контуру. */
class MorphShape(
    private val base: Shape,
    private val target: Shape,
    private val morph: Float
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val m = morph.coerceIn(0f, 1f)
        if (m <= 0.001f) return base.createOutline(size, layoutDirection, density)
        val targetOutline = target.createOutline(size, layoutDirection, density)
        if (m >= 0.999f) return targetOutline
        return blendOutlines(base.createOutline(size, layoutDirection, density), targetOutline, m, size)
    }
}

/** Мягкий квадрат Material 3 Expressive для пружинного отклика иконок. */
class SoftSquareMorphShape(
    private val base: Shape,
    private val morph: Float,
    private val softness: Float = 0.30f
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val m = morph.coerceIn(0f, 1f)
        if (m <= 0.001f) return base.createOutline(size, layoutDirection, density)
        val r = min(size.width, size.height) * softness
        val target = Outline.Rounded(
            RoundRect(Rect(0f, 0f, size.width, size.height), CornerRadius(r, r))
        )
        if (m >= 0.999f) return target
        return blendOutlines(base.createOutline(size, layoutDirection, density), target, m, size)
    }
}

/** Мягкая волнистая линия Google Pixel Material 3 Expressive над док-баром. */
@Composable
fun ExpressiveWavyDivider(modifier: Modifier = Modifier) {
    val s = MaterialTheme.colorScheme
    Canvas(
        modifier
            .fillMaxWidth()
            .height(11.dp)
            .padding(horizontal = 34.dp)
    ) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val amp = size.height * 0.24f
        val cy = size.height / 2f
        val waves = 4.5f
        val steps = 72
        val p = Path()
        for (i in 0..steps) {
            val f = i.toFloat() / steps
            val x = size.width * f
            val y = cy + sin(f * waves * 2f * PI.toFloat()) * amp
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(
            path = p,
            color = s.primary.copy(alpha = 0.62f),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/** Круглая кнопка «Назад» с пружинным морфингом circle → soft square при нажатии. */
@Composable
fun ExpressiveBackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val s = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val m by animateFloatAsState(
        if (pressed) 1f else 0f,
        spring(dampingRatio = 0.62f, stiffness = 320f),
        label = "backMorph"
    )
    Box(
        modifier
            .size(44.dp)
            .graphicsLayer {
                shape = SoftSquareMorphShape(CircleShape, m)
                clip = true
                val sc = 1f - 0.06f * m
                scaleX = sc
                scaleY = sc
            }
            .background(s.secondaryContainer)
            .clickable(interactionSource = src, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Назад",
            tint = s.onSecondaryContainer,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** Пружинный переключатель с галочкой в стиле GhastlyStore / M3 Expressive. */
@Composable
fun PixelExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val s = MaterialTheme.colorScheme
    val thumbOffset by animateDpAsState(
        if (checked) 20.dp else 0.dp,
        spring(dampingRatio = 0.62f, stiffness = 320f),
        label = "switchThumb"
    )
    val track by animateColorAsState(
        if (checked) s.primary else s.surfaceContainerHighest,
        label = "switchTrack"
    )
    val thumb by animateColorAsState(
        if (checked) s.onPrimary else s.outline,
        label = "switchThumbColor"
    )
    val thumbScale by animateFloatAsState(
        if (checked) 1f else 0.92f,
        spring(dampingRatio = 0.62f, stiffness = 320f),
        label = "switchScale"
    )
    val src = remember { MutableInteractionSource() }
    val clickMod = if (onCheckedChange != null) {
        Modifier.clickable(
            interactionSource = src,
            indication = null
        ) { onCheckedChange(!checked) }
    } else Modifier
    Box(
        modifier
            .size(52.dp, 32.dp)
            .then(clickMod),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(track, RoundedCornerShape(50))
        )
        Box(
            Modifier
                .padding(start = 4.dp)
                .offset(x = thumbOffset)
                .size(24.dp)
                .graphicsLayer {
                    scaleX = thumbScale
                    scaleY = thumbScale
                }
                .background(thumb, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                contentDescription = null,
                tint = if (checked) s.primary else s.surfaceVariant,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

private fun toggleIconFor(title: String): ImageVector {
    val t = title.lowercase(Locale.getDefault())
    return when {
        t.contains("поиск") || t.contains("search") -> Icons.Rounded.Search
        t.contains("обои") || t.contains("стек") || t.contains("glass") -> Icons.Rounded.Create
        t.contains("анимац") || t.contains("плавн") || t.contains("скорост") -> Icons.Rounded.PlayArrow
        t.contains("икон") || t.contains("формы") || t.contains("форму") -> Icons.Rounded.Star
        t.contains("док") || t.contains("экран") || t.contains("сетк") || t.contains("меню") -> Icons.Rounded.Home
        t.contains("тем") || t.contains("цвет") || t.contains("палитр") || t.contains("контраст") -> Icons.Rounded.SettingsIcon
        t.contains("блокир") || t.contains("замок") || t.contains("безопас") -> Icons.Rounded.Lock
        t.contains("звон") || t.contains("телефон") -> Icons.Rounded.Phone
        t.contains("почт") || t.contains("email") -> Icons.Rounded.Email
        t.contains("инфо") || t.contains("подсказ") || t.contains("время") || t.contains("дата") -> Icons.Rounded.Info
        else -> Icons.Rounded.Check
    }
}

/** Кружок с иконкой 40.dp: фиксированный размер, плавно превращается в волнистую «Печеньку» (без сжатия и полного оборота). */
@Composable
fun ExpressiveToggleIcon(
    icon: ImageVector,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val s = MaterialTheme.colorScheme
    val progress by animateFloatAsState(
        if (enabled) 1f else 0f,
        spring(dampingRatio = 0.65f, stiffness = 250f),
        label = "toggleCookie"
    )
    val bg = if (enabled) s.secondaryContainer else s.surfaceContainerHighest
    Box(
        modifier.size(40.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            Modifier.fillMaxSize().graphicsLayer { rotationZ = progress * 36f }
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension / 2f - 2.4.dp.toPx()
            val amp = progress * 2.2.dp.toPx()
            val path = Path()
            val steps = 120
            for (i in 0..steps) {
                val theta = 2.0 * PI * i / steps
                val r = baseRadius + amp * cos(10.0 * theta).toFloat()
                val x = center.x + r * cos(theta).toFloat()
                val y = center.y + r * sin(theta).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, bg)
        }
        Icon(
            icon,
            contentDescription = null,
            tint = if (enabled) s.onSecondaryContainer else s.onSurfaceVariant,
            modifier = Modifier.size(21.dp)
        )
    }
}

/** Переключатель GhastlyStore: пружинный тумблер + иконка-кружок/печенька слева. */
@Composable
fun ExpressiveToggleRow(
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val s = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(
                    interactionSource = src,
                    indication = null,
                    onClick = onClick
                ) else Modifier
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ExpressiveToggleIcon(icon ?: toggleIconFor(title), checked)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = s.onSurface
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = s.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        PixelExpressiveSwitch(checked)
    }
}

/** Строка выразительного меню рабочего стола. */
@Composable
private fun DesktopMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    val s = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(
        if (pressed) 0.96f else 1f,
        spring(dampingRatio = 0.62f, stiffness = 320f),
        label = "menuPress"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = sc
                scaleY = sc
            }
            .background(s.surfaceContainerLow, RoundedCornerShape(18.dp))
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(38.dp)
                .background(s.secondaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = s.onSecondaryContainer, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = s.onSurface)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = s.onSurfaceVariant, maxLines = 1)
            }
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = s.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

/** Меню долгого нажатия на рабочий стол в стиле GhastlyStore + быстрые ссылки на GhastlyStore. */
@Composable
fun DesktopExpressiveMenu(
    cx: Int, top: Int, bottom: Int,
    onDismiss: () -> Unit,
    onNativePicker: () -> Unit,
    onNativeWallpapers: () -> Unit,
    onSettings: () -> Unit
) {
    val ctx = LocalContext.current
    val s = MaterialTheme.colorScheme
    FloatingMenu(cx, top, bottom, onDismiss) {
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(26.dp).background(s.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                MiniGhastlyMark(15.dp, s.onPrimaryContainer, s.primaryContainer)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "Скай лаунчер",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = s.primary
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            DesktopMenuRow(Icons.Rounded.Add, "Добавить виджет", "Системные виджеты Android") {
                onDismiss(); onNativePicker()
            }
            DesktopMenuRow(Icons.Rounded.Star, "Виджеты GhastlyStore", "Магазин виджетов") {
                onDismiss(); GhastlyStoreLauncher.open(ctx, GhastlyStoreLauncher.SECTION_WIDGETS)
            }
            DesktopMenuRow(Icons.Rounded.Create, "Обои", "Выбор обоев") {
                onDismiss(); onNativeWallpapers()
            }
            DesktopMenuRow(Icons.Rounded.Place, "Обои GhastlyStore", "Магазин обоев") {
                onDismiss(); GhastlyStoreLauncher.open(ctx, GhastlyStoreLauncher.SECTION_WALLPAPERS)
            }
            DesktopMenuRow(Icons.Rounded.Edit, "Иконки GhastlyStore", "Наборы иконок") {
                onDismiss(); GhastlyStoreLauncher.open(ctx, GhastlyStoreLauncher.SECTION_ICONS)
            }
            Spacer(Modifier.height(2.dp))
            DesktopMenuRow(Icons.Rounded.SettingsIcon, "Настройки", "Тема, сетка, анимации и значки") {
                onDismiss(); onSettings()
            }
        }
    }
}

/** Маленький фирменный призрак Ghastly. */
@Composable
fun MiniGhastlyMark(
    size: androidx.compose.ui.unit.Dp,
    color: Color,
    eyeColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.18f, h * 0.88f)
            lineTo(w * 0.18f, h * 0.43f)
            cubicTo(w * 0.18f, h * 0.08f, w * 0.82f, h * 0.08f, w * 0.82f, h * 0.43f)
            lineTo(w * 0.82f, h * 0.88f)
            lineTo(w * 0.66f, h * 0.74f)
            lineTo(w * 0.50f, h * 0.90f)
            lineTo(w * 0.34f, h * 0.74f)
            close()
        }
        drawPath(p, color)
        drawCircle(eyeColor, radius = w * 0.065f, center = Offset(w * 0.37f, h * 0.44f))
        drawCircle(eyeColor, radius = w * 0.065f, center = Offset(w * 0.63f, h * 0.44f))
    }
}

private fun ghastlyDateText(): String {
    val raw = SimpleDateFormat("EEEE, d MMMM", Locale("ru")).format(Date())
    return raw.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(Locale("ru")) else ch.toString() }
}

/** Ghastly At a Glance: дата + мини-иконка Ghastly в матовой M3 Expressive капсуле. */
@Composable
fun GhastlyAtAGlance(modifier: Modifier = Modifier) {
    val s = MaterialTheme.colorScheme
    val date by produceState(initialValue = ghastlyDateText()) {
        while (true) {
            delay(60_000)
            value = ghastlyDateText()
        }
    }
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 4.dp)
            .background(s.surfaceContainerLow.copy(alpha = 0.92f), RoundedCornerShape(24.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(34.dp)
                .background(s.secondaryContainer, RoundedCornerShape(15.dp)),
            contentAlignment = Alignment.Center
        ) {
            MiniGhastlyMark(19.dp, s.onSecondaryContainer, s.secondaryContainer)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                date,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = s.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "Скай At a Glance",
                style = MaterialTheme.typography.labelSmall,
                color = s.onSurfaceVariant,
                fontSize = 10.sp
            )
        }
    }
}
