package com.neya.phone

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/**
 * Engine abstraction. Everything the UI needs from a "virtual phone" goes through here, so a real
 * sandbox engine (BlackBox / VirtualApp style) can be plugged in later without touching the UI.
 */
interface VirtualEngine {
    val name: String

    /** True only when apps really run inside a sandbox with an emulated su binary. */
    val rootSupported: Boolean

    /** Returns an error message, or null on success. */
    fun launch(activity: Activity, app: VirtualApp): String?

    fun loadIcon(context: Context, app: VirtualApp): Drawable?
}

/**
 * Compat engine: no sandbox. Imported apps are opened on the real phone
 * (APKs that are not installed yet are handed to the system installer first).
 */
class CompatEngine : VirtualEngine {
    override val name = "Compat (launcher mode, no sandbox)"
    override val rootSupported = false

    private fun installed(c: Context, pkg: String): Boolean =
        try {
            c.packageManager.getPackageInfo(pkg, 0)
            true
        } catch (e: Exception) {
            false
        }

    override fun launch(activity: Activity, app: VirtualApp): String? {
        val pm = activity.packageManager
        if (installed(activity, app.pkg)) {
            val i = pm.getLaunchIntentForPackage(app.pkg)
                ?: return "${app.label} has no launchable screen"
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activity.startActivity(i)
            return null
        }
        val path = app.apkPath ?: return "${app.label} is not installed"
        val f = File(path)
        if (!f.exists()) return "APK file is missing, please import it again"
        if (Build.VERSION.SDK_INT >= 26 && !pm.canRequestPackageInstalls()) {
            activity.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.packageName))
            )
            return "Allow 'Install unknown apps' for NEYA Phone, then tap the app again"
        }
        val uri = FileProvider.getUriForFile(activity, activity.packageName + ".files", f)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        activity.startActivity(i)
        return null
    }

    override fun loadIcon(context: Context, app: VirtualApp): Drawable? {
        try {
            val pm = context.packageManager
            if (installed(context, app.pkg)) return pm.getApplicationIcon(app.pkg)
            val p = app.apkPath ?: return null
            val pi = pm.getPackageArchiveInfo(p, 0) ?: return null
            val ai = pi.applicationInfo ?: return null
            ai.sourceDir = p
            ai.publicSourceDir = p
            return ai.loadIcon(pm)
        } catch (e: Throwable) {
            return null
        }
    }
}
