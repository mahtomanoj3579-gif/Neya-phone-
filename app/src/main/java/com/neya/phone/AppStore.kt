package com.neya.phone

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class VirtualApp(
    val label: String,
    val pkg: String,
    val apkPath: String?,
    val source: Int,
    val root: Boolean
) {
    companion object {
        const val SRC_INSTALLED = 0
        const val SRC_APK = 1
    }
}

/** Tiny JSON-in-SharedPreferences store: no database, minimal RAM. */
class AppStore(ctx: Context) {
    private val prefs = ctx.applicationContext.getSharedPreferences("neya_apps", Context.MODE_PRIVATE)

    fun list(): List<VirtualApp> {
        val arr = try {
            JSONArray(prefs.getString("apps", "[]"))
        } catch (e: Exception) {
            JSONArray()
        }
        val out = ArrayList<VirtualApp>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                VirtualApp(
                    o.getString("label"),
                    o.getString("pkg"),
                    if (o.isNull("path")) null else o.getString("path"),
                    o.optInt("src"),
                    o.optBoolean("root")
                )
            )
        }
        return out
    }

    private fun save(items: List<VirtualApp>) {
        val arr = JSONArray()
        for (a in items) {
            val o = JSONObject()
            o.put("label", a.label)
            o.put("pkg", a.pkg)
            o.put("path", a.apkPath ?: JSONObject.NULL)
            o.put("src", a.source)
            o.put("root", a.root)
            arr.put(o)
        }
        prefs.edit().putString("apps", arr.toString()).apply()
    }

    fun add(app: VirtualApp) {
        val l = ArrayList(list().filter { it.pkg != app.pkg })
        l.add(app)
        save(l)
    }

    fun remove(pkg: String) {
        val all = list()
        all.firstOrNull { it.pkg == pkg && it.source == VirtualApp.SRC_APK }?.apkPath?.let { File(it).delete() }
        save(all.filter { it.pkg != pkg })
    }

    fun setRoot(pkg: String, granted: Boolean) {
        save(list().map { if (it.pkg == pkg) it.copy(root = granted) else it })
    }
}
