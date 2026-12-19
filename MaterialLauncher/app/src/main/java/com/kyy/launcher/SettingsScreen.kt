package com.kyy.launcher

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class SettingsCube(
    val key: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val keywords: String
)

private val settingsCubes = listOf(
    SettingsCube(
        "desktop", "Рабочий стол", "Сетка, подписи, параллакс", Icons.Rounded.Home,
        "сетка подписи параллакс иконки колонки ряды размер листание эффекты сброс"
    ),
    SettingsCube(
        "decor", "Оформление", "Небесные палитры, светлая и тёмная", Icons.Rounded.Create,
        "тема палитра цвета светлая тёмная шрифты"
    ),
    SettingsCube(
        "icons", "Иконки", "Форма, размер, стиль Material You", Icons.Rounded.Star,
        "иконки форма размер цвет пакет набор material you подписи"
    ),
    SettingsCube(
        "widgets", "Виджеты и док", "Скай At a Glance, волна, поиск", Icons.Rounded.Add,
        "виджеты док поиск glance волна строка виджет"
    ),
    SettingsCube(
        "motion", "Жесты и физика", "Пружины, свайпы, отклик", Icons.Rounded.PlayArrow,
        "жесты физика пружины анимации свайпы отклик меню приложений морфинг"
    ),
    SettingsCube(
        "store", "GhastlyStore", "Виджеты, обои, иконки", Icons.Rounded.Place,
        "ghastlystore магазин виджеты обои иконки"
    ),
    SettingsCube(
        "about", "О лаунчере", "Информация о Скай лаунчере", Icons.Rounded.Info,
        "о лаунчере версия профили копия заставка информация"
    )
)

/** Главный экран настроек: шапка, капсула поиска, карточка Скай лаунчера и сетка небесных кубиков разделов. */
@Composable
fun SettingsHome(a: SettingsActivity, onOpen: (String) -> Unit) {
    val s = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { a.tick.intValue++ }
    val isDef = remember(a.tick.intValue) { isDefaultLauncher(a) }
    val version = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (_: Exception) { null }
    }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) settingsCubes
        else settingsCubes.filter { (it.title + " " + it.subtitle + " " + it.keywords).lowercase().contains(q) }
    }
    val closeSrc = remember { MutableInteractionSource() }
    val clearSrc = remember { MutableInteractionSource() }

    Column(
        Modifier.fillMaxSize()
            .background(s.background)
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(s.surfaceContainerLow)
                    .clickable(interactionSource = closeSrc, indication = null) { a.finish() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = s.onSurface, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(
                "Настройки",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = s.onSurface,
                maxLines = 1
            )
            Spacer(Modifier.width(56.dp))
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            // Капсула быстрого поиска по функциям
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                    .background(s.surfaceContainerLow)
                    .padding(horizontal = 18.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = s.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = s.onSurface),
                    cursorBrush = SolidColor(s.primary),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    "Поиск по настройкам",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = s.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            inner()
                        }
                    }
                )
                if (query.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.size(26.dp).clip(CircleShape).background(s.surfaceContainerHigh)
                            .clickable(interactionSource = clearSrc, indication = null) { query = "" },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Очистить", tint = s.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Фирменный баннер SKY LAUNCHER: ColorOS + Material You, облако, искра и дуга на Canvas
            SkyLauncherBanner(
                version = version,
                isDefault = isDef,
                onClick = { defaultAction(a, isDef, launcher) }
            )

            Spacer(Modifier.height(22.dp))
            Text(
                if (query.isBlank()) "Разделы" else "Найдено",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = s.onSurface,
                modifier = Modifier.padding(start = 4.dp, bottom = 10.dp)
            )

            if (shown.isEmpty()) {
                Text(
                    "Ничего не найдено",
                    style = MaterialTheme.typography.bodyMedium,
                    color = s.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 24.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    shown.chunked(2).forEach { row ->
                        Row(
                            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            row.forEach { cube ->
                                SettingsCubeCard(cube, Modifier.weight(1f).fillMaxHeight()) { onOpen(cube.key) }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun SkyLauncherBanner(
    version: String?,
    isDefault: Boolean? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val s = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(28.dp)
    val clickMod = if (onClick != null) Modifier.clickable { onClick() } else Modifier
    Box(
        modifier.fillMaxWidth().height(150.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(s.primaryContainer, s.surfaceContainerHigh)))
            .clipToBounds()
            .then(clickMod)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // Крупное пушистое облако наполовину выглядывает из нижнего левого края
            val cloud = s.surface.copy(alpha = .62f)
            val shade = s.primary.copy(alpha = .10f)
            drawCircle(cloud, radius = size.height * .36f, center = Offset(size.width * .02f, size.height * .96f))
            drawCircle(cloud, radius = size.height * .27f, center = Offset(size.width * .17f, size.height * .88f))
            drawCircle(cloud, radius = size.height * .21f, center = Offset(size.width * .30f, size.height * .96f))
            drawCircle(shade, radius = size.height * .31f, center = Offset(size.width * .10f, size.height * 1.04f))

            // Мягкая полукруглая дуга / полумесяц в стиле узоров Pixel Material You
            drawArc(
                color = s.primary.copy(alpha = .18f),
                startAngle = 205f, sweepAngle = 148f, useCenter = false,
                topLeft = Offset(size.width * .64f, size.height * .46f),
                size = Size(size.width * .55f, size.width * .55f),
                style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
            )

            // Изящная четырёхлучевая искра ✦
            val cx = size.width * .80f
            val cy = size.height * .40f
            val r = size.height * .12f
            val spark = Path().apply {
                moveTo(cx, cy - r)
                quadraticBezierTo(cx + r * .10f, cy - r * .10f, cx + r, cy)
                quadraticBezierTo(cx + r * .10f, cy + r * .10f, cx, cy + r)
                quadraticBezierTo(cx - r * .10f, cy + r * .10f, cx - r, cy)
                quadraticBezierTo(cx - r * .10f, cy - r * .10f, cx, cy - r)
                close()
            }
            drawPath(spark, s.primary.copy(alpha = .52f))
            drawCircle(s.primary.copy(alpha = .30f), radius = r * .22f, center = Offset(cx + r * 1.5f, cy - r * 1.1f))
        }

        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "SKY LAUNCHER",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.8.sp,
                    color = s.onPrimaryContainer,
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    if (version != null) "v$version" else "build",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = s.onPrimaryContainer,
                    maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .background(s.surface.copy(alpha = .55f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                if (isDefault != null) {
                    Text(
                        if (isDefault) "ОСНОВНОЙ ЛАУНЧЕР" else "СДЕЛАТЬ ОСНОВНЫМ",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = .8.sp,
                        color = s.onPrimaryContainer.copy(alpha = .78f),
                        maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(s.surface.copy(alpha = .40f))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                } else {
                    Text(
                        "MATERIAL YOU",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = s.onPrimaryContainer.copy(alpha = .7f)
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "PIXEL · EXPRESSIVE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = .8.sp,
                    color = s.onPrimaryContainer.copy(alpha = .55f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SettingsCubeCard(cube: SettingsCube, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val s = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(
        if (pressed) 0.95f else 1f,
        spring(dampingRatio = 0.55f, stiffness = 300f),
        label = "cubeScale"
    )
    Column(
        modifier
            .heightIn(min = 150.dp)
            .graphicsLayer { scaleX = sc; scaleY = sc }
            .clip(RoundedCornerShape(24.dp))
            .background(s.surfaceContainerLow)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(16.dp)
    ) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(s.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(cube.icon, contentDescription = null, tint = s.primary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(
            cube.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = s.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            cube.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = s.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ---------- страницы разделов (сегментированные списки и печенька) ----------

@Composable
fun DesktopCubePage() {
    HomeSettingsPage("grid")
    Section("Подписи")
    SettingsGroup {
        toggle(
            "Подписи под иконками", prefs.showLabels,
            "Показывать названия приложений на рабочем столе"
        ) { prefs.showLabels = it }
    }
    HomeSettingsPage("effects")
    HomeSettingsPage("reset")
}

@Composable
fun DecorCubePage() {
    ColorsPage()
    FontsPage()
}

@Composable
fun IconsCubePage() {
    IconsPage("pack")
    IconsPage("shape", preview = false)
    IconsPage("color", preview = false)
    IconsPage("size", preview = false)
}

@Composable
fun WidgetsDockCubePage() {
    Section("Скай At a Glance")
    SettingsGroup {
        toggle(
            "Скай At a Glance", prefs.ghastlyGlance,
            "Дата и фирменное мини-облачко Скай сверху на рабочем столе"
        ) { prefs.ghastlyGlance = it }
        toggle(
            "Волнистая линия над доком", prefs.wavyDockLine,
            "Мягкая волнистая линия Google Pixel Material 3 Expressive над док-баром"
        ) { prefs.wavyDockLine = it }
    }
    HomeSettingsPage("dock")
    HomeSettingsPage("search")
}

@Composable
fun MotionCubePage() {
    AnimPage()
    Section("Отклик")
    SettingsGroup {
        toggle(
            "Пружинный морфинг иконок", prefs.springIconMorph,
            "Мягкий подъём и пружинное сжатие иконки при нажатии"
        ) { prefs.springIconMorph = it }
    }
    HomeSettingsPage("drawer")
}

@Composable
fun StoreCubePage() {
    val ctx = LocalContext.current
    Section("GhastlyStore")
    SettingsGroup {
        action("Виджеты GhastlyStore", "Магазин виджетов .kwgt") {
            GhastlyStoreLauncher.open(ctx, GhastlyStoreLauncher.SECTION_WIDGETS)
        }
        action("Обои GhastlyStore", "Магазин обоев") {
            GhastlyStoreLauncher.open(ctx, GhastlyStoreLauncher.SECTION_WALLPAPERS)
        }
        action("Иконки GhastlyStore", "Наборы иконок") {
            GhastlyStoreLauncher.open(ctx, GhastlyStoreLauncher.SECTION_ICONS)
        }
        action("Открыть GhastlyStore", "Все разделы магазина") {
            GhastlyStoreLauncher.open(ctx)
        }
    }
}

@Composable
fun AboutCubePage() {
    val ctx = LocalContext.current
    val version = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (_: Exception) { null }
    }
    Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        SkyLauncherBanner(version = version)
    }
    AboutPage()
    ProfilesPage()
    Section("Заставка")
    SettingsGroup {
        action("Пройти заставку заново", "Приветствие, выбор приложений на главный экран и обучение") {
            prefs.welcomeDone = false
            try {
                ctx.startActivity(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {}
        }
    }
}
