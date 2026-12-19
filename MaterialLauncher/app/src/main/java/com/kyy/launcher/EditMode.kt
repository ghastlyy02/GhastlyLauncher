package com.kyy.launcher

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp

/** Режим правки рабочего стола как на iOS: значки покачиваются, у них появляются «минусы», сверху две кнопки. */
object EditMode {
    var on by mutableStateOf(false)
}

/** Убрать значок с экрана (второй параметр — значок лежит в доке). Задаётся в Home. */
val LocalEditRemove = staticCompositionLocalOf<(AppInfo, Boolean) -> Unit> { { _, _ -> } }

/** Тёмные или светлые значки: «Авто» — по теме системы. */
fun iconDark(s: ColorScheme): Boolean = when (prefs.iconAppearance) {
    "light" -> false
    "dark" -> true
    else -> s.background.luminance() < 0.5f
}

/** Покачивание значка в режиме правки: у каждого свой угол старта и своя скорость, чтобы не качались хором. */
@Composable
fun Modifier.jiggle(seed: Int, enabled: Boolean = true): Modifier {
    if (!enabled || !EditMode.on) return this
    val t = rememberInfiniteTransition(label = "jiggle")
    val from = if ((seed and 4) != 0) -1.7f else 1.7f
    val deg = t.animateFloat(
        initialValue = from, targetValue = -from,
        animationSpec = infiniteRepeatable(tween(115 + (seed and 3) * 17, easing = LinearEasing), RepeatMode.Reverse),
        label = "jiggleDeg"
    )
    // угол читается только при отрисовке слоя: никакой перекомпозиции в каждом кадре
    return this.graphicsLayer { rotationZ = deg.value }
}

/** Серый кружок с минусом в углу значка. */
@Composable
fun EditBadge(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.size(32.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(22.dp).clip(CircleShape).background(Color(0xFFE9E9EE))
                .border(1.dp, Color.White.copy(alpha = .7f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.width(10.dp).height(2.5.dp).clip(CircleShape).background(Color(0xFF3A3A3C)))
        }
    }
}

@Composable
private fun EditBarPill(modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val s = MaterialTheme.colorScheme
    Box(
        modifier.height(38.dp).widthIn(min = 62.dp).clip(CircleShape)
            .background(s.surfaceContainerHigh.copy(alpha = .92f))
            .border(1.dp, s.outlineVariant.copy(alpha = .5f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = s.onSurface)
    }
}

/** Две кнопки над рабочим столом: слева — кисточка (меню), справа — «Готово». */
@Composable
fun EditTopBar(onMenu: (Rect) -> Unit, onDone: () -> Unit) {
    var anchor by remember { mutableStateOf<Rect?>(null) }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        EditBarPill(Modifier.onGloballyPositioned { anchor = it.boundsInWindow() }, Icons.Rounded.Create) {
            anchor?.let(onMenu)
        }
        EditBarPill(Modifier, Icons.Rounded.Check, onDone)
    }
}
