package com.kyy.launcher

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

lateinit var prefs: Prefs

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        // GhastlyLauncher — только чистый Google Pixel Material 3 Expressive:
        // принудительно убираем унаследованные Liquid Glass и iOS-режимы даже из старых/импортированных настроек.
        prefs.uiStyle = "material"
        prefs.animStyle = "pixel"
        prefs.iconStyle = "default"
        prefs.qsbPlate = "solid"
        prefs.lockClockStretch = 100
        if (prefs.lockClockFont == "ios") prefs.lockClockFont = "theme"
        CustomFonts.init(this)
        ctx = applicationContext
        LayoutBackup.init(this)
        LayoutBackup.restoreIfEmpty()   // раскладка вдруг оказалась пустой — вернуть из копии
    }

    companion object { lateinit var ctx: Context }
}

class StateProp<T : Any>(
    private val sp: SharedPreferences,
    private val key: String,
    private val def: T,
    private val sync: Boolean = false   // true — записать на диск сразу (commit), а не отложенно (apply): для раскладки иконок
) : ReadWriteProperty<Any?, T> {
    private val st = mutableStateOf(read())

    @Suppress("UNCHECKED_CAST")
    private fun read(): T = when (def) {
        is Boolean -> sp.getBoolean(key, def)
        is Int -> sp.getInt(key, def)
        else -> sp.getString(key, def as String) ?: def
    } as T

    override fun getValue(thisRef: Any?, property: KProperty<*>): T = st.value

    override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
        st.value = value
        val e = sp.edit()
        when (value) {
            is Boolean -> e.putBoolean(key, value)
            is Int -> e.putInt(key, value)
            else -> e.putString(key, value as String)
        }
        if (sync) e.commit() else e.apply()
    }
}

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    init {
        // раньше стекло можно было мешать с Material; теперь это две отдельные темы. Кто уже включил жидкие иконки, остаётся в стекле.
        if (!sp.getBoolean("themeSplit", false)) {
            val e = sp.edit().putBoolean("themeSplit", true)
            if (sp.getBoolean("iconGlassOn", false) && sp.getString("uiStyle", "material") == "material") e.putString("uiStyle", "glass")
            e.apply()
        }
        // вид значков Liquid Glass теперь: default (обычные) / dark (тёмные) / clear (стекло) / tint (стекло с оттенком).
        // Старая настройка «светлые/тёмные» только затемняла стекло, поэтому сбрасываем её
        if (!sp.getBoolean("iconStyleV2", false)) {
            val e = sp.edit().putBoolean("iconStyleV2", true).putString("iconAppearance", "auto")
            if (sp.getString("iconStyle", "default") !in listOf("default", "dark", "clear", "tint")) e.putString("iconStyle", "default")
            e.apply()
        }
    }
    var uiStyle by StateProp(sp, "uiStyle", "material")       // material: Material You (формы, без стекла, меню Pixel по долгому нажатию); glass: Liquid Glass (всё жидкое, режим правки как на iOS)
    var glassCorner by StateProp(sp, "glassCorner", 30)       // скругление квадратных значков в теме Liquid Glass, 0..50 % стороны
    var themeMode by StateProp(sp, "themeMode", "light")   // по умолчанию нежная светлая небесно-голубая тема; system/light/dark
    var accent by StateProp(sp, "accent", "sky")             // по умолчанию небесно-голубой Material You; system или имя из Palette
    var palette by StateProp(sp, "palette", "tonal")        // стиль палитры Material You
    var contrast by StateProp(sp, "contrast", 0)            // 0..100 %
    var corner by StateProp(sp, "corner", 100)              // скругление углов 0..100 %
    var font by StateProp(sp, "font", "rounded")            // system/rounded/serif/mono или custom:файл.ttf
    var weightBoost by StateProp(sp, "weightBoost", 100)    // 0/100/200
    var iconMode by StateProp(sp, "iconMode", "themed")     // original/themed
    var iconShape by StateProp(sp, "iconShape", "cookie")
    var squareCorner by StateProp(sp, "squareCorner", 8)    // скругление углов квадратной иконки, 0..50 % стороны
    var customShape by StateProp(sp, "customShape", "")     // нарисованная форма иконки: x,y;x,y;... (‰ стороны), см. CustomShape.kt
    var duoMode by StateProp(sp, "duoMode", "off")          // двухцветная палитра: off / same (у всех одинаково) / mix (часть иконок наоборот)
    var duoPlate by StateProp(sp, "duoPlate", "rgb:FFCDE7FF")   // нежная голубая плашка (rgb:AARRGGBB)
    var duoGlyph by StateProp(sp, "duoGlyph", "rgb:FF0B67A3")   // мягкий небесный акцент
    var iconColor by StateProp(sp, "iconColor", "auto")     // auto, имя из Palette, mono_black/gray/white или rgb:AARRGGBB (свой цвет с прозрачностью)
    var iconSize by StateProp(sp, "iconSize", 56)
    // размер иконок в меню приложений; пока не задан отдельно, равен размеру на главном экране
    var drawerIconSize by StateProp(sp, "drawerIconSize", sp.getInt("iconSize", 56))
    var iconPack by StateProp(sp, "iconPack", "")           // пакет стороннего набора иконок, "" = системные
    var showLabels by StateProp(sp, "showLabels", true)
    var showSearch by StateProp(sp, "showSearch", false)
    var dockSize by StateProp(sp, "dockSize", 56)           // размер иконок в доке, dp
    var dockBg by StateProp(sp, "dockBg", true)             // фон дока
    var dockDim by StateProp(sp, "dockDim", 0)              // затемнение плашки дока, 0..100 %
    var dockBlur by StateProp(sp, "dockBlur", 0)            // размытие обоев под доком, 0..100 %
    // Liquid Glass дока (шейдер, Android 13+), те же ползунки, что у папок
    var dockGlass by StateProp(sp, "dockGlass", false)          // устаревшее: Liquid Glass удалён, только матовый Pixel-док
    var dockWidth by StateProp(sp, "dockWidth", 100)           // ширина плашки дока, % от экрана
    var dockRadius by StateProp(sp, "dockRadius", 36)          // скругление плашки дока, dp
    var homeCols by StateProp(sp, "homeCols", 4)
    var homeRows by StateProp(sp, "homeRows", 4)             // 0 = авто, иначе число рядов на главном экране (по умолчанию 4)
    var drawerCols by StateProp(sp, "drawerCols", 4)
    var drawerEnabled by StateProp(sp, "drawerEnabled", true)   // false — классический вид: меню приложений нет, все приложения лежат на рабочем столе
    var clockShapes by StateProp(sp, "clockShapes", "")         // форма встроенных часов: id:форма;... (id отрицательные)
    var animBlur by StateProp(sp, "animBlur", false)           // размытие фона во время анимации запуска (Android 12+)
    var animsEnabled by StateProp(sp, "animsEnabled", true) // общий выключатель всех анимаций
    var openAnim by StateProp(sp, "openAnim", true)
    var openDelay by StateProp(sp, "openDelay", 1000)       // пауза перед запуском приложения, мс
    var previewUnlock by StateProp(sp, "previewUnlock", false)
    var animCornerAuto by StateProp(sp, "animCornerAuto", true) // углы окна анимации запуска как у экрана телефона
    var animCorner by StateProp(sp, "animCorner", 32)       // свои углы окна анимации запуска, dp (когда animCornerAuto выключен)
    var animSpeed by StateProp(sp, "animSpeed", 100)        // 50..200 %, скорость пружины Pixel-анимации
    // стиль анимации запуска: только чистый Google Pixel
    var animStyle by StateProp(sp, "animStyle", "pixel")
    var animIconZoom by StateProp(sp, "animIconZoom", true)  // One UI: иконки и док слегка увеличиваются при открытии
    var animWallZoom by StateProp(sp, "animWallZoom", true)  // One UI: обои слегка «отъезжают» при открытии (Android 13+)
    var animWarp by StateProp(sp, "animWarp", 60)           // 0..100: насколько окно искривляется при открытии (как в iOS 27), 0 = обычная Pixel-анимация
    var unlockAnim by StateProp(sp, "unlockAnim", true)
    var unlockStyle by StateProp(sp, "unlockStyle", "pixel") // pixel/normal
    var dock by StateProp(sp, "dock", "", sync = true)
    var dockInit by StateProp(sp, "dockInit", false, sync = true)
    var home by StateProp(sp, "home", "", sync = true)                    // устаревший список pkg|pkg, только для миграции
    var homeItems by StateProp(sp, "homeItems", "", sync = true)          // pkg,page,col,row,fx,fy;... (см. HomeGrid.kt)
    var homeCleared by StateProp(sp, "homeCleared", false, sync = true)   // пользователь сам нажал «Очистить главный»: пустую раскладку из копии не возвращаем
    var homeMigrated by StateProp(sp, "homeMigrated", false, sync = true)
    var autoAddApps by StateProp(sp, "autoAddApps", true)                 // новые приложения сразу кладём на главный экран
    var knownApps by StateProp(sp, "knownApps", "", sync = true)          // pkg|pkg|… — приложения, которые лаунчер уже видел
    var folders by StateProp(sp, "folders", "", sync = true)                // id~название~pkg|pkg;... (см. Folders.kt)
    // единые настройки стекла (док, папки, поиск, меню, всплывающие окна)
    var glassTransp by StateProp(sp, "glassTransp", 70)       // 0..100 %, 100 = чистое стекло
    var glassEdge by StateProp(sp, "glassEdge", 60)           // размытие у краёв, 0..100
    var glassBend by StateProp(sp, "glassBend", 60)           // деформация (изгиб) у краёв, 0..100
    var glassRefractOn by StateProp(sp, "glassRefractOn", false) // отдельный тумблер: радужная рефракция
    var glassRefract by StateProp(sp, "glassRefract", 70)     // сила рефракции, 0..150
    var iconStyle by StateProp(sp, "iconStyle", "default")      // вид значков: только обычные Material You (default)
    var iconAppearance by StateProp(sp, "iconAppearance", "auto") // светлые / тёмные значки: light / dark / auto (по теме системы)
    var tintHue by StateProp(sp, "tintHue", 40)                 // оттенок значков, 0..360
    var tintSat by StateProp(sp, "tintSat", 65)                 // насыщенность оттенка, 0..100 %
    var iconGlassOn by StateProp(sp, "iconGlassOn", false)     // жидкие иконки: каждая иконка — стеклянная плитка, подстроенная под картинку стекла
    var iconGlassColor by StateProp(sp, "iconGlassColor", "wall")   // цвет жидких иконок: wall — по картинке стекла, имя из Palette, mono_* или rgb:AARRGGBB
    var iconGlassTransp by StateProp(sp, "iconGlassTransp", 55) // прозрачность плитки иконки, 0..100 %
    var iconGlassLiquid by StateProp(sp, "iconGlassLiquid", 65) // насколько иконки «жидкие» относительно папок, 0..100 % (у папок 100)
    var folderGlass by StateProp(sp, "folderGlass", false)         // устаревшее: Liquid Glass удалён, только матовые Pixel-папки
    var folderBlur by StateProp(sp, "folderBlur", 60)          // размытие обоев под прозрачной папкой, 0..100 %
    // Liquid Glass папок (шейдер, Android 13+): одна настройка, сила рефракции
    // свой экран блокировки: показывается после обычной разблокировки
    var lockEnabled by StateProp(sp, "lockEnabled", false)
    var lockClockX by StateProp(sp, "lockClockX", 500)       // центр часов, доли ширины экрана в ‰
    var lockClockY by StateProp(sp, "lockClockY", 230)       // центр часов, доли высоты экрана в ‰
    var lockClockScale by StateProp(sp, "lockClockScale", 100) // размер часов, 30..300 %
    var lockClockStyle by StateProp(sp, "lockClockStyle", "stack") // stack (столбиком, как на Pixel) / line
    var lockDate by StateProp(sp, "lockDate", true)
    var lockClockStretch by StateProp(sp, "lockClockStretch", 100) // устаревшее растяжение iOS-шрифта; всегда 100
    var drawerOrder by StateProp(sp, "drawerOrder", "")      // свой порядок иконок в меню приложений: pkg|pkg|... (пусто = по алфавиту)
    var lockClockGap by StateProp(sp, "lockClockGap", 70)    // расстояние между часами и минутами столбиком, 30..110 %
    var lockClockFont by StateProp(sp, "lockClockFont", "theme") // шрифт часов: theme (как в приложении), id пресета из LockClockFonts или custom:файл
    var lockFpX by StateProp(sp, "lockFpX", 500)             // центр отпечатка, доли ширины экрана в ‰
    var lockFpY by StateProp(sp, "lockFpY", 880)             // центр отпечатка, доли высоты экрана в ‰
    var lockHint by StateProp(sp, "lockHint", true)          // подпись над отпечатком («Коснитесь датчика или проведите вверх»)
    var lockFpStyle by StateProp(sp, "lockFpStyle", "pixel")   // вид значка отпечатка: pixel / rings / spiral (пока не выбрана своя картинка)
    var lockWBattery by StateProp(sp, "lockWBattery", false) // виджет «заряд батареи» под датой
    var lockWAlarm by StateProp(sp, "lockWAlarm", false)     // виджет «ближайший будильник» под датой
    var lockTorch by StateProp(sp, "lockTorch", false)       // кнопка фонарика в левом нижнем углу
    var lockCamera by StateProp(sp, "lockCamera", false)     // кнопка камеры в правом нижнем углу
    var lockFpImage by StateProp(sp, "lockFpImage", "")      // метка своей картинки на отпечатке ("" = стандартный значок)
    var lockFpFit by StateProp(sp, "lockFpFit", "fill")      // fill — заполнить круг (обрезать), fit — вписать целиком
    var lockScanMs by StateProp(sp, "lockScanMs", 450)       // сколько «сканируется» отпечаток, мс (визуально)
    var welcomeDone by StateProp(sp, "welcomeDone", false)   // экран приветствия показан
    var widgets by StateProp(sp, "widgets", "")
    var widgetRects by StateProp(sp, "widgetRects", "")      // id:x:y:w:h (dp);...
    var widgetPages by StateProp(sp, "widgetPages", "")      // id:страница;... (на какой странице стоит виджет)
    var qsbId by StateProp(sp, "qsbId", -1)
    var qsbAsked by StateProp(sp, "qsbAsked", false)
    var pageEffect by StateProp(sp, "pageEffect", "none")      // эффект листания страниц: none/cube/carousel/fade/zoom/flip
    var qsbStyle by StateProp(sp, "qsbStyle", "google")        // google — настоящий виджет Google, custom — своя строка поиска, которую можно настроить
    var qsbPlate by StateProp(sp, "qsbPlate", "solid")         // фон своей строки: solid / glass (Liquid Glass)
    var qsbTransp by StateProp(sp, "qsbTransp", 0)             // прозрачность, 0..100 % (у виджета Google — прозрачность всего виджета)
    var qsbBlur by StateProp(sp, "qsbBlur", 60)                // размытие обоев под прозрачной строкой, 0..100 %
    var qsbColor by StateProp(sp, "qsbColor", "auto")          // цвет своей строки: auto, имя из Palette, mono_*, hue:0..360
    var wavyDockLine by StateProp(sp, "wavyDockLine", true)     // волнистая линия Material You над доком
    var ghastlyGlance by StateProp(sp, "ghastlyGlance", true)   // фирменный виджет Ghastly At a Glance сверху
    var springIconMorph by StateProp(sp, "springIconMorph", true) // пружинный морфинг иконок при касании
}

val Palette: Map<String, Long> = linkedMapOf(
    "sky" to 0xFF0284C7,
    "blue" to 0xFF4285F4,
    "red" to 0xFFEA4335,
    "green" to 0xFF34A853,
    "yellow" to 0xFFFBBC04,
    "orange" to 0xFFFF7043,
    "purple" to 0xFF9C27B0,
    "pink" to 0xFFE91E63,
    "teal" to 0xFF009688,
    "gray" to 0xFF607D8B
)

fun String.addPkg(p: String) = (split("|").filter { it.isNotEmpty() && it != p } + p).joinToString("|")
fun String.delPkg(p: String) = split("|").filter { it.isNotEmpty() && it != p }.joinToString("|")
fun String.pkgs() = split("|").filter { it.isNotEmpty() }
