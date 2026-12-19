package com.kyy.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/**
 * Быстрая связка с GhastlyStore: открывает магазин (виджеты, обои, иконки)
 * в нужном разделе, а если приложение не установлено — ведёт в его репозиторий.
 */
object GhastlyStoreLauncher {
    const val PKG = "com.ghastlystore.app"
    private const val FALLBACK_URL = "https://github.com/ghastlyy02/GhastlyStore"

    const val SECTION_WIDGETS = "widgets"
    const val SECTION_WALLPAPERS = "wallpapers"
    const val SECTION_ICONS = "icons"

    fun open(context: Context, section: String? = null) {
        val launch = context.packageManager.getLaunchIntentForPackage(PKG)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (section != null) {
                launch.putExtra("open_section", section)
                launch.putExtra("section", section)
            }
            if (runCatching { context.startActivity(launch) }.isSuccess) return
        }
        val url = if (section == null) FALLBACK_URL else "$FALLBACK_URL#-$section"
        val ok = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (!ok) Toast.makeText(context, "GhastlyStore не установлен", Toast.LENGTH_SHORT).show()
    }

    fun openWallpaperPicker(context: Context) {
        val ok = runCatching {
            context.startActivity(
                Intent(android.app.WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (ok) return
        val ok2 = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_SET_WALLPAPER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (!ok2) open(context, SECTION_WALLPAPERS)
    }
}
