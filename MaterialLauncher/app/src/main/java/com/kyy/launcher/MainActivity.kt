package com.kyy.launcher

import android.app.Activity
import android.app.ActivityOptions
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.view.RoundedCorner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp as lerpColor
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import kotlin.math.sin
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.app.ActivityOptionsCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings as SettingsIcon
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Density
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

const val GOOGLE_APP = "com.google.android.googlequicksearchbox"

class MainActivity : ComponentActivity() {
    lateinit var host: AppWidgetHost
    lateinit var wm: AppWidgetManager
    val resume = mutableIntStateOf(0)
    val goHome = mutableIntStateOf(0)
    val stops = mutableIntStateOf(0)
    /** true, пока приложение запущено с рабочего стола: сохраняется до возврата и запускает приземление на ON_RESUME. */
    var hasLaunchedApp by mutableStateOf(false)
    /** Текущая страница рабочего стола, идёт ли листание и где на экране лежит область страниц (для привязки анимации запуска к странице). */
    val homePage = mutableIntStateOf(0)
    val pageScrolling = mutableStateOf(false)
    var pagerBounds: Rect? = null
    val appsVersion = mutableIntStateOf(0)
    val widgets = mutableStateListOf<Int>()
    val rects = mutableStateMapOf<Int, WRect>()
    /** На какой странице рабочего стола стоит виджет (id -> страница). */
    val widgetPage = mutableStateMapOf<Int, Int>()
    /** id редактируемого виджета; NO_WIDGET — никто не редактируется. Нельзя брать -1: это id первых встроенных часов. */
    val editWidget = mutableIntStateOf(NO_WIDGET)
    val qsb = mutableIntStateOf(-1)
    private var pendingId = -1
    private var pendingQsb = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        edgeToEdgeTransparent()
        // Переходы лаунчера рисует он сам; системный переход поверх даёт двойную анимацию закрытия
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        }
        host = AppWidgetHost(this, 1024)
        wm = AppWidgetManager.getInstance(this)
        // Рабочий стол — корневой экран: «Назад» никогда не закрывает лаунчер и не запускает
        // системный предпросмотр сворачивания. Открытые папки/шторка/меню перехватывают BackHandler сами.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { /* на чистом рабочем столе жест игнорируется */ }
        })
        widgets.addAll(prefs.widgets.split(",").mapNotNull { it.trim().toIntOrNull() }.distinct())
        loadWidgetPages()
        loadRects()
        val saved = prefs.qsbId
        qsb.intValue = if (saved != -1 && wm.getAppWidgetInfo(saved) != null) saved else -1
        setContent { LauncherTheme { Home(this) } }
        val pf = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, pkgReceiver, pf, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private var startedAt = 0L
    /** true, если на рабочий стол вернулись из «окон» (недавних): лаунчер был виден, но не активен — анимацию закрытия не рисуем. */
    var viaRecents = false

    /** Список приложений обновляем только при установке/удалении, а не при каждом возврате домой. */
    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            // при обновлении приложения система шлёт REMOVED (с EXTRA_REPLACING), а затем ADDED: пока оно «удалено», в списке
            // его нет, и обновлять список в этот момент нельзя. Дождёмся ADDED / REPLACED.
            if (i.action == Intent.ACTION_PACKAGE_REMOVED && i.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
            i.data?.schemeSpecificPart?.let { IconCache.evict(it) }
            // приложение удалили насовсем — забываем его, чтобы при повторной установке оно снова появилось на экране
            if (i.action == Intent.ACTION_PACKAGE_REMOVED) i.data?.schemeSpecificPart?.let { gone ->
                prefs.knownApps = prefs.knownApps.split("|").filter { it.isNotEmpty() && it != gone }.joinToString("|")
            }
            appsVersion.intValue++
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(pkgReceiver) } catch (_: Exception) {}
    }

    override fun onStart() {
        super.onStart()
        startedAt = SystemClock.elapsedRealtime()
        try { host.startListening() } catch (_: Exception) {}
    }

    override fun onStop() {
        super.onStop()
        stops.intValue++
        try { host.stopListening() } catch (_: Exception) {}
    }

    override fun onResume() {
        super.onResume()
        val now = SystemClock.elapsedRealtime()
        // при прямом возврате из приложения onStart и onResume идут подряд; из «окон» между ними проходит заметное время
        viaRecents = startedAt != 0L && now - startedAt > 350L
        startedAt = now
        resume.intValue++
        if (qsb.intValue != prefs.qsbId) qsb.intValue = prefs.qsbId
        if (qsb.intValue != -1 && wm.getAppWidgetInfo(qsb.intValue) == null) {
            qsb.intValue = -1
            prefs.qsbId = -1
        }
        if (prefs.showSearch) ensureQsb()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) goHome.intValue++
    }

    /** Запуск приложения с системным scale-up из окна лаунчера (после 110 мс видимого подъёма иконки и стола). */
    fun startApp(app: AppInfo): Boolean {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(app.cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val view = window.decorView
        val o = ActivityOptionsCompat.makeScaleUpAnimation(
            view, 0, 0,
            view.width.coerceAtLeast(1), view.height.coerceAtLeast(1)
        )
        return try { startActivity(i, o.toBundle()); true } catch (_: Exception) { false }
    }

    fun openSettings() { startActivity(Intent(this, SettingsActivity::class.java)) }

    /** Свайп вниз по рабочему столу: мгновенно раскрываем системную шторку уведомлений. */
    fun expandNotificationShade() {
        try {
            val sb = getSystemService("statusbar")
            val m = sb?.javaClass?.getMethod("expandNotificationsPanel")
            m?.invoke(sb)
        } catch (_: Throwable) {}
    }

    /** Вернуться на рабочий стол (отменяет запускаемое приложение, если оно ещё не показалось). */
    fun goHomeNow() {
        try {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }

    fun openSearch() {
        val i = packageManager.getLaunchIntentForPackage(GOOGLE_APP) ?: Intent(Intent.ACTION_WEB_SEARCH)
        try { startActivity(i) } catch (_: Exception) {}
    }

    fun openWallpapers() {
        try {
            startActivity(Intent().setComponent(ComponentName(
                "com.google.android.apps.wallpaper",
                "com.google.android.apps.wallpaper.picker.CategoryPickerActivity")))
        } catch (e: Exception) {
            try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Обои")) } catch (_: Exception) {}
        }
    }

    // ---- виджет Google «Поиск» (searchbox) ----
    /**
     * Виджет-поисковик Google имеет категорию searchbox и НЕ попадает в installedProviders
     * (там только home_screen) — поэтому ищем его через getInstalledProvidersForPackage.
     */
    fun findQsb(): AppWidgetProviderInfo? {
        val box = try {
            wm.getInstalledProvidersForPackage(GOOGLE_APP, null)
                .filter { (it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_SEARCHBOX) != 0 }
        } catch (_: Exception) { emptyList() }
        box.firstOrNull()?.let { return it }
        return try {
            wm.installedProviders.firstOrNull {
                it.provider.packageName == GOOGLE_APP &&
                    (it.provider.className.contains("Search", true) || it.provider.className.contains("Qsb", true))
            }
        } catch (_: Exception) { null }
    }

    private fun qsbOptions() = Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, AppWidgetProviderInfo.WIDGET_CATEGORY_SEARCHBOX)
    }

    fun ensureQsb(force: Boolean = false) {
        if (qsb.intValue != -1 || pendingQsb != -1) return
        if (!force && prefs.qsbAsked) return
        val p = findQsb() ?: return
        val id = host.allocateAppWidgetId()
        val o = qsbOptions()
        val ok = try { wm.bindAppWidgetIdIfAllowed(id, p.provider, o) } catch (_: Exception) { false }
        if (ok) {
            setQsb(id)
        } else {
            pendingQsb = id
            try {
                @Suppress("DEPRECATION")
                startActivityForResult(
                    Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, p.provider)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, o), 13
                )
            } catch (_: Exception) {
                host.deleteAppWidgetId(id)
                pendingQsb = -1
            }
        }
    }

    private fun setQsb(id: Int) {
        qsb.intValue = id
        prefs.qsbId = id
        prefs.qsbAsked = false
        pendingQsb = -1
    }

    // ---- виджеты ----
    fun addWidget(p: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId()
        pendingId = id
        if (wm.bindAppWidgetIdIfAllowed(id, p.provider)) {
            configureOrCommit(id)
        } else {
            @Suppress("DEPRECATION")
            startActivityForResult(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, p.provider), 11
            )
        }
    }

    /** Информация о системном виджете. У встроенных (id < 0) её нет; на части прошивок запрос с отрицательным id бросает исключение. */
    private fun safeInfo(id: Int): AppWidgetProviderInfo? =
        if (id < 0) null else runCatching { wm.getAppWidgetInfo(id) }.getOrNull()

    /** Встроенные часы Material You (как на Google Pixel). id у встроенных виджетов отрицательные, у системных положительные. */
    fun addClockWidget() {
        val id = minOf(widgets.minOrNull() ?: 0, 0) - 1
        try {
            widgetPage[id] = homePage.intValue   // нужно до defaultRect: он смотрит, что уже стоит на этой странице
            val r = defaultRect(id)
            rects[id] = r
            widgets.add(id)
            prefs.widgets = widgets.joinToString(",")
            saveWidgetPages()
            saveRects()
        } catch (e: Exception) {
            // ничего не оставляем наполовину добавленным
            widgets.remove(id); rects.remove(id); widgetPage.remove(id)
            prefs.widgets = widgets.joinToString(",")
            android.widget.Toast.makeText(this, "Не удалось добавить часы", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private fun configureOrCommit(id: Int) {
        val info = safeInfo(id)
        if (info?.configure != null) {
            try { host.startAppWidgetConfigureActivityForResult(this, id, 0, 12, null) }
            catch (e: Exception) { commit(id) }
        } else commit(id)
    }

    private fun commit(id: Int) {
        widgets.add(id)
        widgetPage[id] = homePage.intValue   // новый виджет появляется на той странице, где человек сейчас
        rects[id] = defaultRect(id)
        prefs.widgets = widgets.joinToString(",")
        saveWidgetPages()
        saveRects()
        pendingId = -1
    }

    // ---- положение и размер виджетов (dp, от левого верхнего угла главного экрана) ----
    private fun defaultRect(id: Int): WRect {
        val d = resources.displayMetrics.density
        val sw = resources.displayMetrics.widthPixels / d
        if (id < 0) {   // встроенный виджет (часы): системного провайдера нет, wm не трогаем
            val sh = resources.displayMetrics.heightPixels / d
            val side = minOf(180f, maxOf(sw - 32f, 96f))
            val pgB = widgetPage[id] ?: 0
            val below = rects.entries.filter { it.key in widgets && it.key != id && (widgetPage[it.key] ?: 0) == pgB }
                .maxOfOrNull { it.value.y + it.value.h + 8f } ?: 12f
            // если ниже уже занятого места часы не влезут на экран, ставим их сверху: иначе они окажутся за краем и не будут видны
            val y = if (below + side > sh * 0.62f) 12f else maxOf(12f, below)
            return WRect(16f, y, side, side)
        }
        val info = safeInfo(id)
        val iw = (info?.minWidth ?: 0) / d
        val w = if (iw >= 200f) sw - 32f else maxOf(iw, 110f)
        val h = maxOf((info?.minHeight ?: 0) / d, (info?.minResizeHeight ?: 0) / d, 64f)
        val pg = widgetPage[id] ?: 0
        val baseY = 12f
        val bottom = rects.entries.filter { it.key in widgets && it.key != id && (widgetPage[it.key] ?: 0) == pg }
            .maxOfOrNull { it.value.y + it.value.h + 8f } ?: baseY
        return WRect(16f, maxOf(baseY, bottom), w, h)
    }

    private fun loadRects() {
        prefs.widgetRects.split(";").forEach { item ->
            val p = item.split(":")
            if (p.size == 5) {
                val id = p[0].toIntOrNull()
                val v = p.drop(1).mapNotNull { it.toFloatOrNull() }
                if (id != null && v.size == 4) rects[id] = WRect(v[0], v[1], v[2], v[3])
            }
        }
        widgets.toList().forEach {
            if (rects[it] == null) rects[it] = runCatching { defaultRect(it) }.getOrDefault(WRect(16f, 12f, 180f, 180f))
        }
    }

    private fun loadWidgetPages() {
        prefs.widgetPages.split(";").forEach { item ->
            val p = item.split(":")
            val id = p.getOrNull(0)?.toIntOrNull()
            val pg = p.getOrNull(1)?.toIntOrNull()
            if (id != null && pg != null && id in widgets) widgetPage[id] = pg.coerceAtLeast(0)
        }
        HomeMetrics.widgetPages = widgetPage
        HomeMetrics.onWidgetPagesChanged = { saveWidgetPages() }
    }

    fun saveWidgetPages() {
        prefs.widgetPages = widgetPage.entries.filter { it.key in widgets }.joinToString(";") { "${it.key}:${it.value}" }
    }

    /** Перенести виджет на соседнюю страницу (delta = -1 влево, +1 вправо; справа от последней создаётся новая). */
    fun moveWidgetPage(id: Int, delta: Int) {
        val cur = widgetPage[id] ?: 0
        val list = parseHome(prefs.homeItems)
        val max = maxOf(list.maxOfOrNull { it.page } ?: 0, widgetPage.values.maxOrNull() ?: 0)
        val to = (cur + delta).coerceIn(0, max + 1)
        if (to == cur) return
        widgetPage[id] = to
        // убираем опустевшие страницы и сдвигаем номера (у виджетов тоже)
        val enc = list.compacted().encode()
        if (enc != prefs.homeItems) prefs.homeItems = enc
        saveWidgetPages()
    }

    fun saveRects() {
        prefs.widgetRects = rects.entries.filter { it.key in widgets }
            .joinToString(";") { (id, r) -> "$id:${r.x.roundToInt()}:${r.y.roundToInt()}:${r.w.roundToInt()}:${r.h.roundToInt()}" }
    }

    private fun cancelPending() {
        if (pendingId != -1) host.deleteAppWidgetId(pendingId)
        pendingId = -1
    }

    fun removeWidget(id: Int) {
        if (id >= 0) host.deleteAppWidgetId(id) else ClockCfg.remove(id)
        widgets.remove(id)
        rects.remove(id)
        widgetPage.remove(id)
        saveWidgetPages()
        if (editWidget.intValue == id) editWidget.intValue = NO_WIDGET
        prefs.widgets = widgets.joinToString(",")
        saveRects()
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            11 -> if (resultCode == RESULT_OK) configureOrCommit(pendingId) else cancelPending()
            12 -> if (resultCode == RESULT_OK) commit(pendingId) else cancelPending()
            13 -> if (resultCode == RESULT_OK) setQsb(pendingQsb)
                  else { host.deleteAppWidgetId(pendingQsb); pendingQsb = -1; prefs.qsbAsked = true }
        }
    }
}

fun defaultDock(ctx: Context, apps: List<AppInfo>): String {
    val pm = ctx.packageManager
    val intents = listOf(
        Intent(Intent.ACTION_DIAL),
        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING),
        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER),
        Intent(MediaStore.ACTION_IMAGE_CAPTURE)
    )
    val known = apps.map { it.pkg }.toSet()
    return intents.mapNotNull {
        try { pm.resolveActivity(it, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName } catch (e: Exception) { null }
    }.filter { it in known }.distinct().joinToString("|")
}

fun Modifier.homeGestures(onLong: (Offset) -> Unit, onUp: () -> Unit, onPinch: () -> Unit, onDown: () -> Unit = {}): Modifier =
    this.pointerInput(Unit) { detectTapGestures(onLongPress = { onLong(it) }) }
        .pointerInput(Unit) {
            // Свайп вверх: смотрим на касания в финальном проходе (после детей), чтобы не мешать переносу иконок,
            // порог небольшой, а быстрый «бросок» срабатывает по скорости, не дожидаясь длинного пути.
            val dist = 40f * density
            val flingDist = 16f * density
            val flingV = 600f * density
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                val tracker = VelocityTracker()
                var dx = 0f
                var dy = 0f
                var start = 0f
                var done = false
                do {
                    val ev = awaitPointerEvent(PointerEventPass.Final)
                    val pr = ev.changes.filter { it.pressed }
                    if (!done) {
                        if (pr.size >= 2) {
                            val d = (pr[0].position - pr[1].position).getDistance()
                            if (start == 0f) start = d
                            else if (d < start * 0.8f) { done = true; onPinch() }
                        } else if (pr.size == 1) {
                            val c = pr[0]
                            if (!c.isConsumed) {
                                tracker.addPointerInputChange(c)
                                val pc = c.positionChange()
                                dx += pc.x
                                dy += pc.y
                                if (dy < -dist && abs(dy) > abs(dx) * 1.2f) { done = true; onUp() }
                                else if (dy > dist && abs(dy) > abs(dx) * 1.2f) { done = true; onDown() }
                            }
                        }
                    }
                } while (ev.changes.any { it.pressed })
                if (!done) {
                    val vy = tracker.calculateVelocity().y
                    if (dy < -flingDist && abs(dy) > abs(dx) * 1.2f && -vy > flingV) onUp()
                    else if (dy > flingDist && abs(dy) > abs(dx) * 1.2f && vy > flingV) onDown()
                }
            }
        }

/** Появление / уход нижних окон (виджеты, обои): лёгкий подъём снизу и затухание. */
fun sheetEnter(on: Boolean, speed: Float): EnterTransition =
    if (!on) EnterTransition.None
    else slideInVertically(tween((320 / speed).toInt().coerceAtLeast(90), easing = Motion.EmphasizedDecelerate)) { it / 4 } +
        fadeIn(tween((200 / speed).toInt().coerceAtLeast(60)))

fun sheetExit(on: Boolean, speed: Float): ExitTransition =
    if (!on) ExitTransition.None
    else slideOutVertically(tween((240 / speed).toInt().coerceAtLeast(80), easing = Motion.EmphasizedAccelerate)) { it / 4 } +
        fadeOut(tween((180 / speed).toInt().coerceAtLeast(60)))

/** page — страница рабочего стола, на которой лежала иконка (-1: док, меню приложений, открытая папка — не привязано к странице). fromFolder — запущено из открытой папки. */
class Launch(val app: AppInfo, val rect: Rect, val stopsAt: Int, val seq: Int, val fromDrawer: Boolean = false, val page: Int = -1, val tile: Boolean = false, val fromFolder: Boolean = false) {
    var t0 = SystemClock.uptimeMillis()
    val p = Animatable(0f)
    var started by mutableStateOf(false)
    var reverse by mutableStateOf(false)
    var aborted = false
}

const val NO_WIDGET = Int.MIN_VALUE

val LocalOpen = staticCompositionLocalOf<(AppInfo, Rect?) -> Unit> { { _, _ -> } }
/** Запуск с растянутой иконки (плитки): анимация стартует от самой плитки, а не от обычной иконки. */
val LocalOpenTile = staticCompositionLocalOf<(AppInfo, Rect?) -> Unit> { { _, _ -> } }
/** Прогресс синхронного «приземления» иконок при возврате из приложения: 0 — старт, 1 — покой. */
val LocalLanding = staticCompositionLocalOf<() -> Float> { { 1f } }
/** Прячет/подсвечивает иконку на время запуска: только ту, на которую нажали (то же приложение в доке / на экране остаётся на месте). */
val LocalLaunchPkg = staticCompositionLocalOf<(String, Rect?) -> Boolean> { { _, _ -> false } }
/** Волна лёгкого отталкивания соседних иконок от точки запуска: origin + прогресс 0..1. */
class LaunchWave(val origin: Rect, val progress: Float)
val LocalLaunchWave = staticCompositionLocalOf<() -> LaunchWave?> { { null } }

// Официальная кривая Google Pixel Emphasized Decelerate для «выезда» приложения из иконки.
val PixelEmphasized = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

// Единая сочная пружина возврата Google Pixel: рабочий стол и все иконки приземляются синхронно.
const val LANDING_DAMPING = 0.62f
const val LANDING_STIFFNESS = 210f

fun landingOffsetYPx(p: Float, row: Int, density: Float): Float {
    val q = p.coerceIn(0f, 1f)
    // воздушное синхронное приземление иконок и дока: -14.dp -> 0.dp, без перекосов
    return -14f * (1f - q) * density
}

fun landingRotationZ(p: Float): Float = 0f

fun landingScale(p: Float, row: Int): Float {
    val q = p.coerceIn(0f, 1f)
    return 0.90f + 0.10f * q
}

/** Лёгкая волна отталкивания соседних иконок при запуске приложения (1 -> 0.96 -> 1). */
fun launchNeighborScale(self: Rect?, wave: LaunchWave?, density: Float): Float {
    if (self == null || wave == null) return 1f
    val dx = self.center.x - wave.origin.center.x
    val dy = self.center.y - wave.origin.center.y
    val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
    if (dist < 1f) return 1f   // сама нажатая иконка играет свой импульс
    val radius = 190f * density
    val prox = (1f - dist / radius).coerceIn(0f, 1f)
    if (prox <= 0f) return 1f
    val dip = sin(PI.toFloat() * wave.progress.coerceIn(0f, 1f))
    return 1f - 0.04f * prox * prox * dip
}

fun screenCornerPx(a: Activity): Float {
    val min = 24f * a.resources.displayMetrics.density
    if (Build.VERSION.SDK_INT >= 31) {
        val c = a.window.decorView.rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)
        if (c != null && c.radius > 0) return maxOf(c.radius.toFloat(), min)
    }
    return 32f * a.resources.displayMetrics.density
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Home(a: MainActivity) {
    val s = MaterialTheme.colorScheme
    val apps by produceState(emptyList<AppInfo>(), a.appsVersion.intValue) {
        value = withContext(Dispatchers.Default) { loadApps(a) }
    }
    // копия раскладки: после любого изменения, не чаще раза в пару секунд
    LaunchedEffect(prefs.homeItems, prefs.folders, prefs.dock) {
        delay(1500)
        withContext(Dispatchers.IO) { LayoutBackup.save() }
    }
    val blurOn = prefs.animsEnabled && prefs.animBlur && Build.VERSION.SDK_INT >= 31
    val animSp = (prefs.animSpeed / 100f).coerceIn(0.25f, 3f)
    val oneUiOn = prefs.animsEnabled && prefs.openAnim && prefs.animStyle == "oneui"
    val oneZoom = oneUiOn && prefs.animIconZoom
    val wallZoom = oneUiOn && prefs.animWallZoom && Build.VERSION.SDK_INT >= 33
    var drawer by remember { mutableStateOf(false) }
    var popup by remember { mutableStateOf<Offset?>(null) }
    var picker by remember { mutableStateOf(false) }
    var wallpapers by remember { mutableStateOf(false) }
    var homeMenu by remember { mutableStateOf<Offset?>(null) }   // Material You: меню по долгому нажатию, как на Pixel
    var customize by remember { mutableStateOf(false) }   // меню «Настроить» из режима правки
    var editMenu by remember { mutableStateOf(false) }    // выпадающее меню левой кнопки сверху
    var menuAnchor by remember { mutableStateOf<Rect?>(null) }
    val haptic = LocalHapticFeedback.current
    var editing by remember { mutableStateOf<AppInfo?>(null) }   // окно «Своя иконка и название»
    var diy by remember { mutableStateOf(false) }   // DIY: иконки можно ставить куда угодно, не по сетке
    var openFolder by remember { mutableStateOf<String?>(null) }   // id открытой папки
    val launches = remember { mutableStateListOf<Launch>() }
    val launchingNow = launches.any { !it.reverse }
    val scope = rememberCoroutineScope()
    val seqCounter = remember { intArrayOf(0) }
    // Синхронное приземление иконок при возврате из приложения (0 — старт, 1 — покой)
    val landing = remember { Animatable(1f) }
    // Глубина рабочего стола при запуске приложения: 0 — обычный, 1 — scale 0.89 / -18.dp / alpha 0.55
    val homeDepth = remember { Animatable(0f) }
    // Волна отталкивания соседей при запуске приложения (0 -> 1, гаснет сама)
    val launchWave = remember { Animatable(0f) }
    // Защита от повторных тапов: строго один запуск за 450 мс, без перезапуска анимации
    var isLaunching by remember { mutableStateOf(false) }
    // Прервать запуск: просим систему вернуть домой и сбрасываем флаг, приземление запустит ON_RESUME
    val abort: (Boolean) -> Unit = { sendHome ->
        launches.toList().forEach { l ->
            if (!l.reverse) {
                l.aborted = true
                l.reverse = true
                if (sendHome && l.started && a.stops.intValue == l.stopsAt) a.goHomeNow()
            }
        }
        isLaunching = false
    }
    LaunchedEffect(isLaunching) {
        if (isLaunching) {
            delay(450)
            isLaunching = false
        }
    }
    // Маски иконок считаем заранее в фоне, чтобы шторка и перекраска открывались без задержки
    LaunchedEffect(apps, prefs.iconMode) {
        if (prefs.iconMode == "themed") withContext(Dispatchers.Default) { apps.forEach { maskFor(a, it) } }
    }

    // One UI: обои слегка отдаляются, пока окно приложения раскрывается (WallpaperManager, Android 13+)
    LaunchedEffect(wallZoom) {
        if (!wallZoom || Build.VERSION.SDK_INT < 33) return@LaunchedEffect
        val wm = android.app.WallpaperManager.getInstance(a)
        // setWallpaperZoomOut скрыт из публичного SDK, вызываем через рефлексию (ошибки молча игнорируем)
        val zoomMethod = try { wm.javaClass.getMethod("setWallpaperZoomOut", android.os.IBinder::class.java, java.lang.Float.TYPE) } catch (_: Throwable) { null }
        fun zoom(v: Float) {
            try { a.window.decorView.windowToken?.let { zoomMethod?.invoke(wm, it, v) } } catch (_: Throwable) {}
        }
        try {
            snapshotFlow { if (launches.any { !it.reverse }) 1f else 0f }.collect { m -> zoom(0.4f * m.coerceIn(0f, 1f)) }
        } finally {
            zoom(0f)
        }
    }

    LaunchedEffect(a.goHome.intValue) {
        // вернулись из приложения, открытого из меню приложений, — остаёмся в меню; обычный жест «домой» меню закрывает
        drawer = drawer && launches.any { it.fromDrawer }
        popup = null; picker = false; wallpapers = false; diy = false
        EditMode.on = false; customize = false; editMenu = false; homeMenu = null
        // вернулись из приложения, открытого из папки, — папка остаётся открытой; обычный жест «домой» папку закрывает
        if (launches.none { it.fromFolder }) openFolder = null
        if (a.editWidget.intValue != NO_WIDGET) { a.editWidget.intValue = NO_WIDGET; a.saveRects() }
        // жест «домой» в любой момент запуска: дорисовали открытие и резко закрываем
        abort(false)
    }
    // Анимация запуска/закрытия принадлежит странице, на которой лежала иконка: стоит начать листать
    // или перейти на другую страницу — убираем её сразу, иначе она «всплывает» и закрывается над чужой страницей.
    LaunchedEffect(a.homePage.intValue, a.pageScrolling.value) {
        launches.toList().forEach { l ->
            if (l.page >= 0 && (l.page != a.homePage.intValue || a.pageScrolling.value)) launches.remove(l)
        }
    }
    // вернулись из приложения — в первый же кадр ON_RESUME запускаем синхронную пружину приземления
    LaunchedEffect(a.resume.intValue) {
        val shouldLand = a.hasLaunchedApp || homeDepth.value < 0.99f
        var returned = false
        launches.toList().forEach {
            if (it.started && a.stops.intValue > it.stopsAt) {
                // из «окон» на рабочий стол — без анимации (иначе рывок), из приложения — синхронное приземление
                it.reverse = true
                launches.remove(it)
                if (!a.viaRecents) returned = true
            }
        }
        isLaunching = false
        if (shouldLand || returned) {
            a.hasLaunchedApp = false
            if (prefs.animsEnabled) {
                // фиксируем стартовую позу глубины и в том же кадре запускаем пружину Google Pixel 0.62 / 210:
                // рабочий стол (0.89 -> 1, -18.dp -> 0, alpha 0.55 -> 1) и иконки/док (-14.dp -> 0, 0.90 -> 1)
                homeDepth.snapTo(1f)
                landing.snapTo(0f)
                launchWave.snapTo(0f)
                kotlinx.coroutines.coroutineScope {
                    launch { homeDepth.animateTo(0f, spring(dampingRatio = LANDING_DAMPING, stiffness = LANDING_STIFFNESS)) }
                    launch { landing.animateTo(1f, spring(dampingRatio = LANDING_DAMPING, stiffness = LANDING_STIFFNESS)) }
                }
            } else {
                homeDepth.snapTo(0f)
                landing.snapTo(1f)
            }
        }
    }
    // режим правки с минусиками есть только в Liquid Glass
    LaunchedEffect(glassUi()) { if (!glassUi()) { EditMode.on = false; customize = false; editMenu = false } }
    BackHandler(drawer || popup != null || picker || wallpapers || diy || EditMode.on || customize || editMenu || homeMenu != null || openFolder != null || a.editWidget.intValue != NO_WIDGET) {
        if (openFolder != null) openFolder = null
        else if (a.editWidget.intValue != NO_WIDGET) { a.editWidget.intValue = NO_WIDGET; a.saveRects() }
        else if (editMenu) editMenu = false
        else if (homeMenu != null) homeMenu = null
        else if (customize) customize = false
        else if (EditMode.on && !drawer && popup == null && !picker && !wallpapers) EditMode.on = false
        else if (diy && !drawer && popup == null && !picker && !wallpapers) diy = false
        else { drawer = false; popup = null; picker = false; wallpapers = false; homeMenu = null }
    }
    // пока идёт приветствие, «назад» его не закрывает
    BackHandler(!prefs.welcomeDone) {}
    LaunchedEffect(apps) {
        if (!prefs.dockInit && apps.isNotEmpty()) {
            prefs.dock = defaultDock(a, apps)
            prefs.dockInit = true
        }
    }

    val byPkg = remember(apps) { apps.associateBy { it.pkg } }
    val dockList = prefs.dock.pkgs()
    val homeList = parseHome(prefs.homeItems).map { it.appPkg } + parseFolders(prefs.folders).flatMap { it.pkgs }
    val dock = dockList.mapNotNull { byPkg[it] }

    val menuFor = { app: AppInfo ->
        buildList<MenuAction> {
            add(MenuAction(Icons.Rounded.Info, "О приложении") {
                a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}")))
            })
            if (app.pkg in dockList) add(MenuAction(Icons.Rounded.Close, "Убрать из дока") { prefs.dock = prefs.dock.delPkg(app.pkg) })
            else if (dockList.size < 5) add(MenuAction(Icons.Rounded.Add, "В док") { prefs.dock = prefs.dock.addPkg(app.pkg) })
            if (app.pkg in homeList) {
                add(MenuAction(Icons.Rounded.Add, "Ещё копию на главный экран") { homeAdd(app.pkg) })
                if (prefs.drawerEnabled) add(MenuAction(Icons.Rounded.Close, REMOVE_HOME, danger = true) { homeRemove(app.pkg) })
            } else add(MenuAction(Icons.Rounded.Add, "На главный экран") { homeAdd(app.pkg) })
            add(MenuAction(Icons.Rounded.Create, "Своя иконка и название") { editing = app })
            if (glassUi()) add(MenuAction(Icons.Rounded.Edit, "Править экран") { drawer = false; EditMode.on = true })
            add(MenuAction(Icons.Rounded.Delete, "Удалить", danger = true) {
                val uri = Uri.parse("package:${app.pkg}")
                try {
                    a.startActivity(Intent(Intent.ACTION_UNINSTALL_PACKAGE, uri))
                } catch (e: Exception) {
                    try { a.startActivity(Intent(Intent.ACTION_DELETE, uri)) }
                    catch (e2: Exception) {
                        // системное приложение или оболочка не даёт удалить — открываем страницу приложения
                        a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
                    }
                }
            })
        }
    }

    editing?.let { AppEditDialog(a, it) { editing = null } }

    val openImpl: (AppInfo, Rect?, Boolean) -> Unit = launch@{ app, r, tile ->
        // Строго один запуск за 450 мс: повторный тап не перезапускает анимацию и не открывает второе окно
        if (isLaunching) return@launch
        isLaunching = true
        // флаг сохраняется в Activity до возврата и гарантирует пружинное приземление на ON_RESUME
        a.hasLaunchedApp = true
        val rect = r
        if (prefs.animsEnabled && prefs.openAnim && rect != null) {
            val pb = a.pagerBounds
            val onPage = !drawer && pb != null && pb.contains(rect.center)
            val inFolder = openFolder != null
            // новое нажатие: старые незавершённые запуски сбрасываем, чтобы не копились скрытые иконки
            launches.clear()
            val l = Launch(app, rect, a.stops.intValue, seqCounter[0]++, drawer, if (onPage && !inFolder) a.homePage.intValue else -1, tile, inFolder)
            l.started = true
            launches.add(l)
            // Сразу запускаем видимый подъём иконки и уход рабочего стола в глубину (220 мс, Pixel Emphasized)
            scope.launch {
                homeDepth.snapTo(0f)
                homeDepth.animateTo(1f, tween(220, easing = PixelEmphasized))
            }
            // Через ~110 мс, когда подъём уже виден глазами, отдаём запуск системе с scale-up анимацией
            scope.launch {
                delay(110)
                if (!l.aborted) {
                    if (!a.startApp(app)) {
                        launches.remove(l)
                        isLaunching = false
                        a.hasLaunchedApp = false
                        homeDepth.animateTo(0f, spring(dampingRatio = LANDING_DAMPING, stiffness = LANDING_STIFFNESS))
                    }
                }
            }
        } else {
            if (!a.startApp(app)) { isLaunching = false; a.hasLaunchedApp = false }
        }
    }
    val open: (AppInfo, Rect?) -> Unit = { app, r -> openImpl(app, r, false) }
    val openTile: (AppInfo, Rect?) -> Unit = { app, r -> openImpl(app, r, true) }

    val editRemove: (AppInfo, Boolean) -> Unit = { app, inDock ->
        if (inDock) prefs.dock = prefs.dock.delPkg(app.pkg)
        else if (prefs.drawerEnabled) homeRemove(app.pkg)
        else {
            // без меню приложений «убрать с экрана» значит потерять приложение, поэтому предлагаем удалить его
            val uri = Uri.parse("package:${app.pkg}")
            try { a.startActivity(Intent(Intent.ACTION_UNINSTALL_PACKAGE, uri)) }
            catch (e: Exception) { a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)) }
        }
    }

    // Google Pixel: при запуске рабочий стол плавно приподнимается (-18.dp), масштабно уходит в глубину
    // (1 -> 0.89, alpha 1 -> 0.55, RoundedCornerShape(32.dp)) на Emphasized Decelerate; при возврате
    // опускается обратно на пружине 0.62 / 210 синхронно с приземлением всех иконок.
    LaunchedEffect(launchingNow) {
        if (launchingNow) {
            launchWave.snapTo(0f)
            launchWave.animateTo(1f, tween((420 / animSp).toInt().coerceAtLeast(90), easing = PixelEmphasized))
        } else {
            launchWave.snapTo(0f)
        }
    }

    // Мягкое масштабирование и подъём рабочего стола под открытым меню приложений / папкой
    // (scale 1 -> 0.94, translationY -8.dp, живая пружина 0.68 / 250)
    val layersScale by animateFloatAsState(
        if (drawer || openFolder != null) 0.94f else 1f,
        spring(dampingRatio = 0.68f, stiffness = 250f),
        label = "layersScale"
    )

    CompositionLocalProvider(
        LocalEditRemove provides editRemove,
        LocalOpen provides open, LocalOpenTile provides openTile, LocalLanding provides { landing.value },
        LocalLaunchPkg provides { pkg, r ->
            r != null && launches.any {
                if (it.reverse) return@any false
                val tol = minOf(it.rect.width, it.rect.height) * 0.4f
                it.app.pkg == pkg && abs(it.rect.center.x - r.center.x) < tol && abs(it.rect.center.y - r.center.y) < tol
            }
        },
        LocalLaunchWave provides {
            launches.firstOrNull { !it.reverse }?.let { LaunchWave(it.rect, launchWave.value) }
        }
    ) {
        Box(Modifier.fillMaxSize()) {
          // всё, кроме самой анимации запуска, лежит в одном слое: при включённой опции оно размывается
          Box(
            Modifier.fillMaxSize().graphicsLayer {
                var zoomSc = 1f
                val dep = homeDepth.value.coerceIn(0f, 1f)
                if (blurOn || oneZoom) {
                    val m = dep
                    if (blurOn) {
                        val r = 26f * density * m
                        if (r > 0.5f) renderEffect = BlurEffect(r, r, TileMode.Clamp)
                    }
                    if (oneZoom && m > 0f) {
                        // One UI: иконки при открытии слегка увеличиваются
                        zoomSc = 1f + 0.035f * m
                    }
                }
                val sc = zoomSc * (1f - 0.11f * dep) * layersScale
                if (abs(sc - 1f) > 0.0005f) {
                    scaleX = sc
                    scaleY = sc
                }
                val lift = -18f * density * dep
                val drawerLift = -8f * density * ((1f - layersScale) / 0.06f).coerceIn(0f, 1f)
                translationY = lift + drawerLift
                if (dep > 0.001f) {
                    alpha = 1f - 0.45f * dep
                    shape = RoundedCornerShape(32.dp)
                    clip = true
                } else if (layersScale < 0.999f) {
                    shape = RoundedCornerShape(28.dp)
                    clip = true
                } else {
                    clip = false
                    alpha = 1f
                }
            }
          ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .homeGestures(
                        onLong = {
                            if (a.editWidget.intValue == NO_WIDGET && !EditMode.on && !diy) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (glassUi()) EditMode.on = true else homeMenu = it
                            }
                        },
                        onUp = { if (a.editWidget.intValue == NO_WIDGET && !diy && !EditMode.on && prefs.drawerEnabled) drawer = true },
                        onPinch = { if (glassUi() && a.editWidget.intValue == NO_WIDGET && !diy) EditMode.on = true },
                        onDown = { if (a.editWidget.intValue == NO_WIDGET && !diy && !EditMode.on && openFolder == null) a.expandNotificationShade() }
                    )
                    .systemBarsPadding()
            ) {
                if (prefs.ghastlyGlance) GhastlyAtAGlance(Modifier.padding(top = 2.dp))
                Box(Modifier.weight(1f).fillMaxWidth()) { HomePage(a, apps, menuFor, diy, { openFolder = it }) { diy = false } }
                if (prefs.wavyDockLine) ExpressiveWavyDivider()
                if (dock.isNotEmpty()) DockRow(dock, menuFor)
                if (prefs.showSearch) QsbWidget(a)
                Spacer(Modifier.height(6.dp))
            }

            AnimatedVisibility(
                drawer,
                enter = if (prefs.animsEnabled)
                    slideInVertically(spring(dampingRatio = 0.68f, stiffness = 250f)) { it } +
                        fadeIn(tween((200 / animSp).toInt().coerceAtLeast(60)))
                else EnterTransition.None,
                exit = if (prefs.animsEnabled)
                    slideOutVertically(spring(dampingRatio = 0.68f, stiffness = 250f)) { it } +
                        fadeOut(tween((200 / animSp).toInt().coerceAtLeast(60)))
                else ExitTransition.None
            ) {
                Drawer(a, apps, { drawer = false }, menuFor)
            }

            openFolder?.let { id ->
                FolderOverlay(
                    id, byPkg, menuFor,
                    onRemove = { pkg ->
                        prefs.homeItems = parseHome(prefs.homeItems).withoutMember(pkg)
                            .withAdded(pkg, prefs.homeCols).compacted().encode()
                    },
                    onClose = { openFolder = null }
                )
            }

            if (EditMode.on && !diy) {
                EditTopBar(
                    onMenu = { r -> menuAnchor = r; editMenu = !editMenu },
                    onDone = { EditMode.on = false; editMenu = false; customize = false }
                )
            }
            if (editMenu && EditMode.on) {
                val r = menuAnchor
                if (r != null) FloatingMenu(r.center.x.roundToInt(), r.top.roundToInt(), r.bottom.roundToInt(), { editMenu = false }) {
                    MenuRow(Icons.Rounded.Add, "Добавить виджет") { editMenu = false; picker = true }
                    MenuRow(Icons.Rounded.Create, "Обои") { editMenu = false; wallpapers = true }
                    MenuRow(Icons.Rounded.Build, "Настроить") { editMenu = false; customize = true }
                    MenuRow(Icons.Rounded.Edit, "DIY-режим") { editMenu = false; EditMode.on = false; diy = true }
                    MenuRow(Icons.Rounded.SettingsIcon, "Настройки") { editMenu = false; customize = false; EditMode.on = false; a.openSettings() }
                }
            }
            homeMenu?.let { o ->
                DesktopExpressiveMenu(
                    o.x.roundToInt(), o.y.roundToInt(), o.y.roundToInt(),
                    onDismiss = { homeMenu = null },
                    onNativePicker = { picker = true },
                    onNativeWallpapers = { wallpapers = true },
                    onSettings = { a.openSettings() }
                )
            }
            AnimatedVisibility(
                customize && EditMode.on,
                enter = sheetEnter(prefs.animsEnabled, animSp), exit = sheetExit(prefs.animsEnabled, animSp)
            ) { CustomizeSheet(onSettings = { customize = false; editMenu = false; EditMode.on = false; a.openSettings() }) { customize = false } }

            AnimatedVisibility(
                picker,
                enter = sheetEnter(prefs.animsEnabled, animSp), exit = sheetExit(prefs.animsEnabled, animSp)
            ) { WidgetPicker(a) { picker = false } }
            AnimatedVisibility(
                wallpapers,
                enter = sheetEnter(prefs.animsEnabled, animSp), exit = sheetExit(prefs.animsEnabled, animSp)
            ) { WallpaperMenu(a) { wallpapers = false } }

          }
            // первый запуск: приветствие
            AnimatedVisibility(
                !prefs.welcomeDone,
                enter = fadeIn(),
                exit = fadeOut(tween(600))
            ) {
                WelcomeScreen(apps) { picked ->
                    // выбранные приложения сразу кладём на главный экран (те, что там уже есть, не дублируем)
                    val onHome = parseHome(prefs.homeItems).map { it.appPkg }.toSet()
                    picked.filter { it !in onHome }.forEach { homeAdd(it) }
                    prefs.welcomeDone = true
                }
            }
        }
    }
}

/**
 * Анимация открытия/закрытия в стиле Google Pixel: иконка раскрывается в скруглённое окно на весь экран.
 * Физика одна (пружина), настраивается только скорость. Анимацию можно прервать (назад, жест «домой», касание) —
 * тогда она рисуется на выход, а приложение не открывается. Когда возвращаешься из приложения — играет закрытие.
 */
@Composable
fun LaunchOverlay(l: Launch, all: List<Launch>, a: MainActivity, onDone: () -> Unit) {
    val s = MaterialTheme.colorScheme
    val d = LocalDensity.current
    val dm = a.resources.displayMetrics
    val screenCorner = remember { screenCornerPx(a) }
    // углы окна в конце анимации: как у экрана телефона или свои из настроек
    val cornerPx = if (prefs.animCornerAuto) screenCorner else with(d) { prefs.animCorner.dp.toPx() }
    // Скорость масштабирует жёсткость пружины: время анимации меняется в 1/speed раз, а «упругость» остаётся прежней
    val speed = (prefs.animSpeed / 100f).coerceIn(0.25f, 3f)
    val k = speed * speed
    val startColor = if (prefs.iconMode == "themed") themedColors(s, l.app.pkg).second else s.primaryContainer
    val endColor = s.surface

    val oneUi = prefs.animsEnabled && prefs.animStyle == "oneui"
    // Pixel Material 3 Expressive: мягкая пружина для плавного 120 FPS раскрытия
    val openSpec: AnimationSpec<Float> =
        if (oneUi) tween((380 / speed).toInt().coerceAtLeast(80), easing = Motion.OneUiOpen)
        else spring(dampingRatio = LANDING_DAMPING, stiffness = LANDING_STIFFNESS * k, visibilityThreshold = 0.002f)
    val warp = if (prefs.animsEnabled && prefs.animStyle == "ios") (prefs.animWarp / 100f).coerceIn(0f, 1f) else 0f
    // чем ближе иконка к верху или низу экрана, тем сильнее искривление; у центра окно просто раскрывается со скруглёнными углами
    val edge = run {
        val half = dm.heightPixels / 2f
        val dist = abs(l.rect.center.y - half) / half
        val u = ((dist - 0.25f) / 0.5f).coerceIn(0f, 1f)
        u * u * (3f - 2f * u)
    }

    LaunchedEffect(l.reverse) {
        if (!l.reverse) {
            val job = launch { l.p.animateTo(1f, openSpec) }
            // Приложение стартует, когда открытие почти закончилось: до этого момента его ещё можно отменить
            snapshotFlow { l.p.value }.first { it >= 0.85f }
            // пауза перед запуском приложения (считается от нажатия) — пока она идёт, анимацию можно отменить
            val wait = l.t0 + prefs.openDelay - SystemClock.uptimeMillis()
            if (wait > 0) delay(wait)
            // Несколько запусков подряд: приложения открываются по очереди, анимации рисуются параллельно
            snapshotFlow { all.any { it.seq < l.seq && !it.started && !it.reverse } }.first { !it }
            if (l.reverse) return@LaunchedEffect
            if (!a.startApp(l.app)) { l.reverse = true; return@LaunchedEffect }
            l.started = true
            job.join()
            val left = withTimeoutOrNull(4000) { snapshotFlow { a.stops.intValue }.first { it > l.stopsAt } }
            if (left == null) l.reverse = true
        } else {
            // прерванное открытие закрывается резко, обычное закрытие — плавнее
            val closeSpec: AnimationSpec<Float> =
                if (oneUi) tween(((if (l.aborted) 220 else 320) / speed).toInt().coerceAtLeast(60), easing = Motion.OneUiClose)
                else spring(dampingRatio = LANDING_DAMPING, stiffness = LANDING_STIFFNESS * k, visibilityThreshold = 0.002f)
            l.p.animateTo(0f, closeSpec)
            onDone()
        }
    }

    val iconPx = minOf(l.rect.width, l.rect.height)
    // Касания перехватываем, только пока окно почти закрывает экран; иначе иконки под ним живые
    val waiting by remember(l) { derivedStateOf { l.p.value > 0.9f && !l.started && !l.reverse } }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val t = l.p.value.coerceIn(0f, 1f)
            val r = l.rect
            val side = minOf(r.width, r.height)
            // в начале окно повторяет углы самой иконки (квадрат с настроенным скруглением, сквиркл и т. д.)
            val startR = if (l.tile) side * 0.3f else when (AppOverrides.shapeName(l.app.pkg)) {
                "square" -> side * prefs.squareCorner.coerceIn(0, 50) / 100f
                "glasssq" -> side * prefs.glassCorner.coerceIn(0, 50) / 100f
                "squircle" -> side * 0.35f
                "rounded" -> side * 0.22f
                else -> side / 2f
            }
            if (oneUi) {
                // One UI: окно растёт из иконки, высота чуть опережает ширину; пока оно маленькое — это «капсула»
                // (радиус = половина узкой стороны), в конце углы сходятся к углам экрана
                val th = Math.pow(t.toDouble(), 0.82).toFloat()
                val ow = r.width + (size.width - r.width) * t
                val oh = r.height + (size.height - r.height) * th
                val ocx = r.center.x + (size.width / 2f - r.center.x) * t
                val ocy = r.center.y + (size.height / 2f - r.center.y) * th
                val capsule = minOf(ow, oh) / 2f
                val toCapsule = (t / 0.2f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
                val toScreen = ((t - 0.5f) / 0.5f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
                val c1 = startR + (capsule - startR) * toCapsule
                val orad = (c1 + (cornerPx - c1) * toScreen).coerceIn(0f, capsule)
                val ofill = lerpColor(startColor, endColor, t).copy(alpha = (t * 8f).coerceIn(0f, 1f))
                drawRoundRect(
                    color = ofill, topLeft = Offset(ocx - ow / 2f, ocy - oh / 2f),
                    size = Size(ow, oh), cornerRadius = CornerRadius(orad)
                )
                return@Canvas
            }
            // окно вырастает из самой иконки, углы плавно меняются
            val x = r.left * (1f - t)
            val w = r.width + (size.width - r.width) * t
            val y: Float
            val h: Float
            if (warp > 0.01f && edge > 0.001f) {
                // у иконки внизу окно растёт вверх, у иконки вверху — вниз: сторона у иконки почти не двигается и остаётся узкой,
                // а дальний край уходит к середине экрана
                val near = Math.pow(t.toDouble(), 1.0 + 2.2 * edge).toFloat()
                // высота отстаёт от ширины (как на референсе): окно в середине пути компактное, а не на пол-экрана
                val hp = Math.pow(t.toDouble(), 1.0 + 0.45 * edge).toFloat()
                val hh = r.height + (size.height - r.height) * hp
                val lower = r.center.y > size.height / 2f
                val bottom: Float
                val top: Float
                if (lower) {
                    bottom = r.bottom + (size.height - r.bottom) * near
                    top = bottom - hh
                } else {
                    top = r.top * (1f - near)
                    bottom = top + hh
                }
                y = top
                h = bottom - top
            } else {
                y = r.top * (1f - t)
                h = r.height + (size.height - r.height) * t
            }
            val rad = (startR + (cornerPx - startR) * t).coerceAtLeast(0f)
            val fillColor = lerpColor(startColor, endColor, t).copy(alpha = (t * 6f).coerceIn(0f, 1f))
            // искривление как в iOS 27: окно тянется из иконки, сторона у иконки сужена и «стекает» к ней
            val amt = warp * edge * sin(PI.toFloat() * t)
            if (amt > 0.01f && t < 0.995f) {
                drawPath(warpedRoundRect(x, y, w, h, rad, r.center.x, r.center.y, amt), fillColor)
            } else {
                drawRoundRect(color = fillColor, topLeft = Offset(x, y), size = Size(w, h), cornerRadius = CornerRadius(rad))
            }
        }
        Box(
            Modifier
                .offset { IntOffset(l.rect.left.roundToInt(), l.rect.top.roundToInt()) }
                .size(
                    with(d) { (if (l.tile) l.rect.width else iconPx).toDp() },
                    with(d) { (if (l.tile) l.rect.height else iconPx).toDp() }
                )
                .graphicsLayer {
                    val t = l.p.value.coerceIn(0f, 1f)
                    if (oneUi) {
                        // иконка растёт и уезжает к центру окна одновременно с ним, быстро гаснет
                        val th = Math.pow(t.toDouble(), 0.82).toFloat()
                        val sc = 1f + t * 1.4f
                        scaleX = sc
                        scaleY = sc
                        translationX = (dm.widthPixels / 2f - l.rect.center.x) * t * 0.55f
                        translationY = (dm.heightPixels / 2f - l.rect.center.y) * th * 0.55f
                        alpha = (1f - t * 2.4f).coerceIn(0f, 1f)
                    } else if (warp > 0.01f) {
                        // значок остаётся маленьким внутри окна и быстро гаснет, не вырастая в огромную плитку
                        val pulse = sin(PI.toFloat() * t) * 0.08f
                        val sc = 1f + t * 0.5f + pulse
                        scaleX = sc
                        scaleY = sc
                        translationX = (dm.widthPixels / 2f - l.rect.center.x) * t * 0.35f
                        translationY = (dm.heightPixels / 2f - l.rect.center.y) * t * 0.2f
                        alpha = (1f - t * 3f).coerceIn(0f, 1f)
                    } else {
                    // упругий импульс иконки в момент раскрытия окна
                    val pulse = sin(PI.toFloat() * t) * 0.10f
                    val sc = 1f + t * 2.2f + pulse
                    scaleX = sc
                    scaleY = sc
                    translationX = (dm.widthPixels / 2f - l.rect.center.x) * t
                    translationY = (dm.heightPixels / 2f - l.rect.center.y) * t
                    alpha = (1f - t * 2f).coerceIn(0f, 1f)
                    }
                }
        ) {
            if (l.tile) AppTile(l.app, prefs.showLabels, prefs.iconSize, Modifier.fillMaxSize())
            else AppIcon(l.app, with(d) { iconPx.toDp() })
        }
        if (waiting) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(96.dp).pointerInput(l) {
                        detectTapGestures { if (!l.started && !l.reverse) { l.aborted = true; l.reverse = true } }
                    },
                    contentAlignment = Alignment.Center
                ) {}
            }
        }
    }
}


/**
 * Скруглённый прямоугольник, искривлённый к точке (ox, oy) — месту, откуда выросло окно. Точки контура, близкие к иконке
 * по вертикали, стягиваются к её горизонтали (ox): получается трапеция, узкая у иконки и широкая на дальнем краю.
 * amt 0..1 — сила; в конце анимации она падает до нуля и окно становится обычным.
 */
private fun warpedRoundRect(x: Float, y: Float, w: Float, h: Float, rad: Float, ox: Float, oy: Float, amt: Float): Path {
    val r = rad.coerceIn(0f, minOf(w, h) / 2f)
    val pts = ArrayList<Offset>(160)
    val n = 24
    val arc = 10
    fun corner(cx: Float, cy: Float, from: Int) {
        for (i in 0..arc) {
            val a = Math.toRadians((from + 90.0 * i / arc))
            pts.add(Offset(cx + r * cos(a).toFloat(), cy + r * sin(a).toFloat()))
        }
    }
    for (i in 0..n) pts.add(Offset(x + r + (w - 2 * r) * i / n, y))
    corner(x + w - r, y + r, -90)
    for (i in 0..n) pts.add(Offset(x + w, y + r + (h - 2 * r) * i / n))
    corner(x + w - r, y + h - r, 0)
    for (i in 0..n) pts.add(Offset(x + w - r - (w - 2 * r) * i / n, y + h))
    corner(x + r, y + h - r, 90)
    for (i in 0..n) pts.add(Offset(x, y + h - r - (h - 2 * r) * i / n))
    corner(x + r, y + r, 180)
    val span = maxOf(h, 1f)
    val path = Path()
    pts.forEachIndexed { i, p ->
        val far = (abs(p.y - oy) / span).coerceIn(0f, 1f)
        val pull = 0.7f * amt * (1f - far) * (1f - far * 0.5f)
        val px = ox + (p.x - ox) * (1f - pull)
        if (i == 0) path.moveTo(px, p.y) else path.lineTo(px, p.y)
    }
    path.close()
    return path
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppItem(
    app: AppInfo, labels: Boolean, labelColor: Color,
    menu: List<MenuAction>, modifier: Modifier = Modifier, size: Int = prefs.iconSize,
    /** managed: долгое нажатие и перенос обрабатывает главный экран (HomeGrid), здесь только тап. */
    managed: Boolean = false, hidden: Boolean = false, inDock: Boolean = false,
    /** не null (меню приложений): долгое нажатие и перенос на другую иконку меняют их местами; без переноса по-прежнему открывается меню */
    drag: DrawerDrag? = null, onSwap: ((String, String) -> Unit)? = null,
    /** иконка приподнята при долгом нажатии (управляется главным экраном) */
    lifted: Boolean = false
) {
    val open = LocalOpen.current
    val landing = LocalLanding.current
    val launchPkg = LocalLaunchPkg.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val ictx = LocalContext.current
    var touching by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var show by remember { mutableStateOf(false) }
    val liftedNow = lifted || held || show
    val pressScale = animateFloatAsState(
        when {
            liftedNow && prefs.springIconMorph -> 1.08f
            pressed && inDock -> 0.94f
            pressed && prefs.springIconMorph -> 0.95f
            else -> 1f
        },
        spring(dampingRatio = 0.55f, stiffness = 300f),
        label = "press"
    )
    val haptic = LocalHapticFeedback.current
    var rect by remember { mutableStateOf<Rect?>(null) }
    // на случай, если иконка уйдёт с экрана (листание), убираем её прямоугольник из списка целей переноса
    DisposableEffect(app.pkg, drag) { onDispose { drag?.rects?.remove(app.pkg) } }
    val dens = LocalDensity.current
    val sw = LocalContext.current.resources.displayMetrics.widthPixels.toFloat()
    val launchWaveFn = LocalLaunchWave.current
    val launchRect = iconRect(rect, size, dens)
    val launching = launchPkg(app.pkg, launchRect)
    // Pixel Emphasized Decelerate: нажатая иконка приподнимается вверх (-12.dp) и увеличивается (1.15x)
    val launchImpulse = remember { Animatable(0f) }
    val popDur = (220f * 100f / prefs.animSpeed.coerceIn(25, 300)).toInt().coerceAtLeast(80)
    LaunchedEffect(launching) {
        if (launching) {
            launchImpulse.snapTo(0f)
            launchImpulse.animateTo(1f, tween(popDur, easing = PixelEmphasized))
        } else launchImpulse.snapTo(0f)
    }
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth()
                .jiggle(app.pkg.hashCode(), managed)
                .onGloballyPositioned { val b = it.boundsInWindow(); rect = b; drag?.rects?.set(app.pkg, b) }
                .graphicsLayer {
                    // Синхронное приземление иконки вместе с рабочим столом при возврате из приложения
                    val p = landing()
                    var ty = 0f
                    var sc = 1f
                    if (p < 0.9995f) {
                        val row = ((rect?.top ?: 0f) / (dens.density * 82f)).roundToInt()
                        ty = landingOffsetYPx(p, row, dens.density)
                        sc = landingScale(p, row)
                    }
                    translationY = ty
                    rotationZ = landingRotationZ(p)
                    scaleX = sc
                    scaleY = sc
                    alpha = if (hidden) 0f else 1f
                }
                .then(
                    if (managed) Modifier.clickable(interactionSource = src, indication = null) {
                        if (!EditMode.on) open(app, iconRect(rect, size, dens))
                    } else if (drag != null) Modifier.pointerInput(app.pkg) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            touching = true
                            val slop = viewConfiguration.touchSlop
                            // 1 — отпустили (обычный тап), 2 — палец ушёл раньше времени (листание), null — время вышло: долгое нажатие
                            val first = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                var res = 2
                                var go = true
                                while (go) {
                                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                                    val c = ev.changes.firstOrNull { it.id == down.id }
                                    if (c == null) go = false
                                    else if (!c.pressed) { res = 1; go = false }
                                    else if ((c.position - down.position).getDistance() > slop) go = false
                                }
                                res
                            }
                            if (first == 1) { touching = false; open(app, iconRect(rect, size, dens)); return@awaitEachGesture }
                            if (first == 2) { touching = false; return@awaitEachGesture }
                            // долгое нажатие: дальше палец только тащит иконку (листание шторки не должно срабатывать)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            held = true
                            prefetchShortcuts(ictx, app.pkg)
                            var dragging = false
                            var cancelled = false
                            var go = true
                            while (go) {
                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                val c = ev.changes.firstOrNull { it.id == down.id }
                                ev.changes.forEach { it.consume() }
                                if (c == null) { cancelled = true; go = false }
                                else if (!c.pressed) go = false
                                else {
                                    if (!dragging && (c.position - down.position).getDistance() > slop) {
                                        dragging = true
                                        drag.pkg = app.pkg
                                    }
                                    if (dragging) {
                                        val g = (rect?.topLeft ?: Offset.Zero) + c.position
                                        drag.pos = g
                                        drag.target = drag.hit(g, app.pkg)
                                    }
                                }
                            }
                            held = false
                            touching = false
                            if (dragging) {
                                val t = drag.target
                                drag.pkg = null
                                drag.target = null
                                if (!cancelled && t != null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSwap?.invoke(app.pkg, t)
                                }
                            } else if (!cancelled) show = true
                        }
                    } else Modifier.combinedClickable(
                        interactionSource = src, indication = null,
                        onClick = { held = false; open(app, iconRect(rect, size, dens)) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            held = true
                            prefetchShortcuts(ictx, app.pkg)
                            show = true
                        }
                    )
                )
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.graphicsLayer {
                val wave = launchWaveFn()
                val waveSc = if (launching) 1f else launchNeighborScale(launchRect, wave, dens.density)
                var sc = pressScale.value * waveSc
                if (launching) {
                    val ip = launchImpulse.value.coerceIn(0f, 1f)
                    sc *= 1f + 0.15f * ip
                    translationY = -12f * dens.density * ip
                } else {
                    translationY = 0f
                }
                rotationZ = 0f
                scaleX = sc
                scaleY = sc
                alpha = if (hidden) 0f else 1f
            }) {
                AppIcon(app, size.dp)
            }
            if (labels) {
                Text(
                    app.label, color = labelColor, fontSize = 12.sp, maxLines = 1,
                    fontWeight = FontWeight.Bold,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(shadow = Shadow(Color.Black.copy(.35f), blurRadius = 6f)),
                    modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp)
                )
            }
        }
        if (managed && EditMode.on) {
            val remove = LocalEditRemove.current
            EditBadge(Modifier.align(Alignment.TopCenter).offset(x = (-size / 2 + 4).dp, y = (-7).dp)) { remove(app, inDock) }
        }
        if (show) {
            val r = rect
            FloatingMenu(
                r?.center?.x?.roundToInt() ?: 0, r?.top?.roundToInt() ?: 0, r?.bottom?.roundToInt() ?: 0,
                { show = false; held = false }
            ) { AppMenuContent(app, menu) { show = false; held = false } }
        }
    }
}

/** Прямоугольник самой иконки (по центру ячейки, сверху). */
private fun iconRect(cell: Rect?, sizeDp: Int, d: Density): Rect? {
    if (cell == null) return null
    val px = with(d) { sizeDp.dp.toPx() }
    val left = cell.center.x - px / 2f
    val top = cell.top + with(d) { 6.dp.toPx() }
    return Rect(left, top, left + px, top + px)
}
