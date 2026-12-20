package com.neya.phone

import android.app.Activity
import android.content.Context
import android.graphics.drawable.Drawable
import top.niunaijun.blackbox.BlackBoxCore
import java.io.File

/** Everything the UI needs from the virtual phone. */
interface VirtualEngine {
    val name: String

    /** True when apps run inside the sandbox with the emulated su layer. */
    val rootSupported: Boolean

    /** Installs the app INSIDE the virtual phone. Returns an error message or null. */
    fun install(context: Context, app: VirtualApp): String?

    /** Opens the app INSIDE the virtual phone. Returns an error message or null. */
    fun launch(activity: Activity, app: VirtualApp): String?

    fun uninstall(app: VirtualApp)

    fun loadIcon(context: Context, app: VirtualApp): Drawable?
}

/** Real sandbox engine (BlackBox core) with the built-in fake-su root layer. */
class BoxEngine : VirtualEngine {
    private val userId = 0

    override val name = "NEYA Virtual Engine (BlackBox core)"
    override val rootSupported = true

    private fun core(): BlackBoxCore = BlackBoxCore.get()

    override fun install(context: Context, app: VirtualApp): String? {
        return try {
            val r = if (app.source == VirtualApp.SRC_APK && app.apkPath != null) {
                core().installPackageAsUser(File(app.apkPath), userId)
            } else {
                core().installPackageAsUser(app.pkg, userId)
            }
            if (r.success) null else (r.msg ?: "Install failed")
        } catch (e: Throwable) {
            "Install failed: " + e.message
        }
    }

    override fun launch(activity: Activity, app: VirtualApp): String? {
        return try {
            if (!core().isInstalled(app.pkg, userId)) {
                return "${app.label} is not installed inside NEYA Phone. Remove it and import again."
            }
            if (core().launchApk(app.pkg, userId)) null else "Could not open ${app.label}"
        } catch (e: Throwable) {
            "Could not open ${app.label}: " + e.message
        }
    }

    override fun uninstall(app: VirtualApp) {
        try {
            core().uninstallPackageAsUser(app.pkg, userId)
        } catch (e: Throwable) {
            // ignore: app list entry is removed anyway
        }
    }

    override fun loadIcon(context: Context, app: VirtualApp): Drawable? {
        try {
            val pm = context.packageManager
            try {
                return pm.getApplicationIcon(app.pkg)
            } catch (e: Exception) {
                // not installed on the real phone, read icon from the stored APK
            }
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
