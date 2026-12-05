package com.kptv.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/**
 * Discovers STRICTLY real installed launchable applications on Iconic TV / Android 9 Cloud TV OS.
 * - Zero internet required: Pinned dock apps (names, package names, and icons) are persisted locally
 *   in Device-Protected SharedPreferences and queried with Direct-Boot flags so the Bottom Dock Bar
 *   always displays pinned apps immediately on offline TV boot.
 * - Supports up to MAX_DOCK_APPS = 8 pinned apps in the bottom dock bar.
 */
class InstalledAppsRepository(private val context: Context) {

    private val prefs: android.content.SharedPreferences by lazy {
        val storageCtx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            context.createDeviceProtectedStorageContext()
        } else {
            context
        }
        storageCtx.getSharedPreferences("kptv_dock_prefs", Context.MODE_PRIVATE)
    }

    companion object {
        const val MAX_DOCK_APPS = 8
        // PackageManager.MATCH_DIRECT_BOOT_AWARE (0x00080000) | MATCH_DIRECT_BOOT_UNAWARE (0x00040000)
        private const val DIRECT_BOOT_MATCH_FLAGS = 0x00080000 or 0x00040000

        val PREFERRED_DOCK_PACKAGES = listOf(
            listOf(
                "com.google.android.youtube.tv",
                "com.google.android.youtube",
                "com.smarttube.tv",
                "com.liskovsoft.smarttubetv.beta",
                "com.liskovsoft.smarttubetv",
                "app.morphe.android.youtube"
            ),
            listOf("com.netmirror.app", "com.netmirror.tv", "com.netmirror"),
            listOf("in.startv.hotstar.dplus", "in.startv.hotstar", "com.hotstar.tv"),
            listOf("com.amazon.amazonvideo.livingroom", "com.amazon.avod.thirdpartyclient"),
            listOf("com.netflix.ninja", "com.netflix.mediaclient"),
            listOf("com.airtel.tv", "com.airtel.xstream", "tv.airtel.xstream")
        )

        @Volatile
        private var cachedInstalledApps: List<AppEntry>? = null

        @Volatile
        private var lastKnownPackageCount: Int = -1
    }

    fun invalidateCache() {
        cachedInstalledApps = null
    }

    /**
     * Returns strictly ONLY real installed launchable apps on the TV.
     * Uses Direct-Boot aware PackageManager flags + offline pinned app snapshot so pinned apps
     * always appear immediately without internet or after a cold TV reboot.
     */
    fun getAllInstalledApps(forceRefresh: Boolean = false): List<AppEntry> {
        val pm = context.packageManager

        val leanbackIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        }
        val leanbackResolved = queryIntentSafe(pm, leanbackIntent)

        val standardIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val standardResolved = queryIntentSafe(pm, standardIntent)

        val totalResolvedCount = leanbackResolved.size + standardResolved.size
        val existingCache = cachedInstalledApps
        if (!forceRefresh && existingCache != null && totalResolvedCount == lastKnownPackageCount && existingCache.isNotEmpty()) {
            return existingCache
        }

        val selfPkg = context.packageName
        val discovered = linkedMapOf<String, AppEntry>()
        val orderedPinnedList = getSavedPinnedOrder()
        val offlineSnapshotMap = getOfflinePinnedSnapshotMap()

        for (info in (leanbackResolved + standardResolved)) {
            val activityInfo = info.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == selfPkg || discovered.containsKey(pkg)) continue

            val label = info.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrEmpty() }
                ?: offlineSnapshotMap[pkg]?.optString("label")?.takeIf { it.isNotEmpty() }
                ?: pkg
            val icon = loadBestAppDrawable(pm, pkg, label, info)

            val priority = getPreferredDockPriority(pkg, label)
            val isPinned = if (orderedPinnedList != null) {
                orderedPinnedList.contains(pkg)
            } else {
                priority < 10
            }

            val effectiveOrder = if (orderedPinnedList != null && orderedPinnedList.contains(pkg)) {
                orderedPinnedList.indexOf(pkg)
            } else {
                priority
            }

            discovered[pkg] = AppEntry(
                label = label,
                packageName = pkg,
                activityName = activityInfo.name,
                icon = icon,
                isPinnedToDock = isPinned,
                dockPriority = effectiveOrder
            )
        }

        // Ensure every user-pinned app is present even during early offline boot before external packages finish mounting
        if (orderedPinnedList != null) {
            orderedPinnedList.forEachIndexed { idx, pinnedPkg ->
                if (pinnedPkg != selfPkg && !discovered.containsKey(pinnedPkg)) {
                    val fallbackEntry = loadPinnedAppOfflineFallback(pm, pinnedPkg, idx, offlineSnapshotMap[pinnedPkg])
                    if (fallbackEntry != null) {
                        discovered[pinnedPkg] = fallbackEntry
                    }
                }
            }
        }

        var sortedList = discovered.values.sortedWith(
            compareBy<AppEntry> { if (it.isPinnedToDock) 0 else 1 }
                .thenBy { it.dockPriority }
                .thenBy { it.label.lowercase() }
        )

        // If no saved pin order exists yet and we discovered apps, initialize top 4 as pinned and persist offline snapshot
        if (orderedPinnedList == null && sortedList.isNotEmpty()) {
            val initialDock = sortedList.take(4.coerceAtMost(MAX_DOCK_APPS))
            val initialPkgs = initialDock.map { it.packageName }
            sortedList = sortedList.mapIndexed { index, entry ->
                if (initialPkgs.contains(entry.packageName)) {
                    entry.copy(isPinnedToDock = true, dockPriority = initialPkgs.indexOf(entry.packageName))
                } else {
                    entry.copy(isPinnedToDock = false, dockPriority = 100 + index)
                }
            }
            savePinnedOrder(initialPkgs)
            saveOfflinePinnedSnapshot(sortedList.filter { it.isPinnedToDock })
        }

        cachedInstalledApps = sortedList
        lastKnownPackageCount = totalResolvedCount
        return sortedList
    }

    private fun loadPinnedAppOfflineFallback(
        pm: PackageManager,
        pkg: String,
        orderIndex: Int,
        cachedJson: JSONObject?
    ): AppEntry? {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) DIRECT_BOOT_MATCH_FLAGS else 0
        try {
            val appInfo = pm.getApplicationInfo(pkg, flags)
            val label = pm.getApplicationLabel(appInfo)?.toString()?.trim().takeUnless { it.isNullOrEmpty() }
                ?: cachedJson?.optString("label")?.takeIf { it.isNotEmpty() }
                ?: pkg
            val icon = try {
                pm.getApplicationIcon(appInfo)
            } catch (_: Exception) {
                decodeOfflineCachedIcon(cachedJson?.optString("iconBase64"))
                    ?: createBrandBadgeDrawable(
                        label.take(2).uppercase().ifEmpty { "TV" },
                        Color.parseColor("#0284C7"),
                        Color.parseColor("#1E293B")
                    )
            }
            return AppEntry(
                label = label,
                packageName = pkg,
                activityName = cachedJson?.optString("activityName")?.takeIf { it.isNotEmpty() },
                icon = icon,
                isPinnedToDock = true,
                dockPriority = orderIndex
            )
        } catch (_: Exception) {
            if (cachedJson != null) {
                val label = cachedJson.optString("label").ifEmpty { pkg }
                val icon = decodeOfflineCachedIcon(cachedJson.optString("iconBase64"))
                    ?: createBrandBadgeDrawable(
                        label.take(2).uppercase().ifEmpty { "TV" },
                        Color.parseColor("#0284C7"),
                        Color.parseColor("#1E293B")
                    )
                return AppEntry(
                    label = label,
                    packageName = pkg,
                    activityName = cachedJson.optString("activityName").takeIf { it.isNotEmpty() },
                    icon = icon,
                    isPinnedToDock = true,
                    dockPriority = orderIndex
                )
            }
            return null
        }
    }

    fun createBrandBadgeDrawable(badgeText: String, startColor: Int, endColor: Int): Drawable {
        val w = 128
        val h = 96
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                startColor, endColor, Shader.TileMode.CLAMP
            )
        }
        val rect = RectF(4f, 6f, (w - 4).toFloat(), (h - 6).toFloat())
        canvas.drawRoundRect(rect, 24f, 24f, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.argb(140, 255, 255, 255)
        }
        canvas.drawRoundRect(rect, 24f, 24f, borderPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (badgeText.length <= 2) 34f else 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val yPos = (h / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
        canvas.drawText(badgeText, w / 2f, yPos, textPaint)

        return BitmapDrawable(context.resources, bitmap)
    }

    private fun loadBestAppDrawable(
        pm: PackageManager,
        pkg: String,
        label: String,
        info: ResolveInfo? = null
    ): Drawable {
        if (info != null) {
            try {
                val actIcon = info.activityInfo?.loadIcon(pm)
                if (actIcon != null) return actIcon
            } catch (_: Exception) {
            }
            try {
                val resIcon = info.loadIcon(pm)
                if (resIcon != null) return resIcon
            } catch (_: Exception) {
            }
        }
        try {
            return pm.getApplicationIcon(pkg)
        } catch (_: Exception) {
        }
        val cachedSnapshot = getOfflinePinnedSnapshotMap()[pkg]
        val cachedIcon = decodeOfflineCachedIcon(cachedSnapshot?.optString("iconBase64"))
        if (cachedIcon != null) return cachedIcon

        val initials = label.trim().take(2).uppercase().ifEmpty { "TV" }
        return createBrandBadgeDrawable(
            initials,
            Color.parseColor("#0284C7"),
            Color.parseColor("#1E293B")
        )
    }

    fun getAppIconPngStream(packageName: String): java.io.ByteArrayInputStream? {
        val pm = context.packageManager
        val drawable = loadBestAppDrawable(pm, packageName, packageName, null)
        return try {
            val size = 96
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
            java.io.ByteArrayInputStream(out.toByteArray())
        } catch (_: Exception) {
            null
        }
    }

    fun toJsonArrayString(): String {
        val arr = JSONArray()
        for (app in getAllInstalledApps()) {
            val obj = JSONObject()
            obj.put("label", app.label)
            obj.put("packageName", app.packageName)
            obj.put("activityName", app.activityName ?: "")
            val iconUrl = drawableToDataUrl(app.icon) ?: ""
            obj.put("iconDataUrl", iconUrl)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun drawableToBase64Png(drawable: Drawable?): String? {
        if (drawable == null) return null
        return try {
            val size = 84
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 88, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeOfflineCachedIcon(base64Str: String?): Drawable? {
        if (base64Str.isNullOrBlank()) return null
        return try {
            val bytes = Base64.decode(base64Str, Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            BitmapDrawable(context.resources, bmp)
        } catch (_: Exception) {
            null
        }
    }

    private fun drawableToDataUrl(drawable: Drawable?): String? {
        val b64 = drawableToBase64Png(drawable) ?: return null
        return "data:image/png;base64,$b64"
    }

    fun launchByPackageOrAlias(packageNameOrAlias: String): Boolean {
        val trimmed = packageNameOrAlias.trim()
        if (trimmed.isEmpty()) return false

        val allApps = getAllInstalledApps()
        val exact = allApps.firstOrNull { it.packageName.equals(trimmed, ignoreCase = true) }
        if (exact != null && launchApp(exact)) {
            return true
        }

        val group = PREFERRED_DOCK_PACKAGES.firstOrNull { grp ->
            grp.any { it.equals(trimmed, ignoreCase = true) }
        }
        if (group != null) {
            for (candidate in group) {
                val found = allApps.firstOrNull { it.packageName.equals(candidate, ignoreCase = true) }
                if (found != null && launchApp(found)) {
                    return true
                }
            }
        }

        return tryDirectPackageLaunch(trimmed)
    }

    private fun tryDirectPackageLaunch(pkg: String): Boolean {
        val pm = context.packageManager
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                val leanback = pm.getLeanbackLaunchIntentForPackage(pkg)
                if (leanback != null) {
                    leanback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(leanback)
                    return true
                }
            }
            val standard = pm.getLaunchIntentForPackage(pkg)
            if (standard != null) {
                standard.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(standard)
                return true
            }
        } catch (_: Exception) {
        }
        return false
    }

    /**
     * Returns strictly ONLY installed/pinned apps for the bottom dock bar (up to MAX_DOCK_APPS = 8).
     * Works 100% offline without internet by reading from local PackageManager & device-protected offline cache.
     */
    fun getDockApps(): List<AppEntry> {
        val all = getAllInstalledApps()
        val savedOrder = getSavedPinnedOrder()
        val pinned = all.filter { it.isPinnedToDock }
            .sortedWith(compareBy<AppEntry> { it.dockPriority }.thenBy { it.label.lowercase() })

        if (savedOrder != null) {
            val result = pinned.take(MAX_DOCK_APPS)
            if (result.isNotEmpty()) {
                return result
            }
        }

        if (pinned.isNotEmpty()) {
            return pinned.take(MAX_DOCK_APPS)
        }

        return all.take(4.coerceAtMost(MAX_DOCK_APPS))
    }

    fun toggleDockPin(packageName: String): Boolean {
        val currentDockEntries = getDockApps().toMutableList()
        val currentDock = currentDockEntries.map { it.packageName }.toMutableList()
        val nowPinned = if (currentDock.contains(packageName)) {
            currentDock.remove(packageName)
            false
        } else {
            if (currentDock.size >= MAX_DOCK_APPS) {
                return false
            }
            currentDock.add(packageName)
            true
        }
        val finalOrder = currentDock.take(MAX_DOCK_APPS)
        savePinnedOrder(finalOrder)
        invalidateCache()
        val updatedAll = getAllInstalledApps(forceRefresh = true)
        saveOfflinePinnedSnapshot(updatedAll.filter { it.isPinnedToDock }.take(MAX_DOCK_APPS))
        return nowPinned
    }

    private fun getSavedPinnedOrder(): List<String>? {
        val raw = prefs.getString("pinned_order_csv", null) ?: return null
        val list = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        return if (list.isEmpty()) null else list
    }

    private fun savePinnedOrder(packages: List<String>) {
        prefs.edit().putString("pinned_order_csv", packages.joinToString(",")).commit()
    }

    private fun saveOfflinePinnedSnapshot(pinnedEntries: List<AppEntry>) {
        try {
            val arr = JSONArray()
            for (entry in pinnedEntries) {
                val obj = JSONObject()
                obj.put("packageName", entry.packageName)
                obj.put("label", entry.label)
                obj.put("activityName", entry.activityName ?: "")
                val b64 = drawableToBase64Png(entry.icon)
                if (!b64.isNullOrEmpty()) {
                    obj.put("iconBase64", b64)
                }
                arr.put(obj)
            }
            prefs.edit().putString("pinned_offline_snapshot_json", arr.toString()).commit()
        } catch (_: Exception) {
        }
    }

    private fun getOfflinePinnedSnapshotMap(): Map<String, JSONObject> {
        val raw = prefs.getString("pinned_offline_snapshot_json", null) ?: return emptyMap()
        return try {
            val arr = JSONArray(raw)
            val map = mutableMapOf<String, JSONObject>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val pkg = obj.optString("packageName")
                if (pkg.isNotEmpty()) {
                    map[pkg] = obj
                }
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun launchApp(entry: AppEntry): Boolean {
        if (tryDirectPackageLaunch(entry.packageName)) {
            return true
        }
        try {
            if (!entry.activityName.isNullOrEmpty()) {
                val explicit = Intent(Intent.ACTION_MAIN).apply {
                    component = ComponentName(entry.packageName, entry.activityName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(explicit)
                return true
            }
        } catch (_: Exception) {
        }
        return false
    }

    private fun getPreferredDockPriority(packageName: String, label: String): Int {
        PREFERRED_DOCK_PACKAGES.forEachIndexed { index, group ->
            if (group.any { it.equals(packageName, ignoreCase = true) }) {
                return index
            }
        }
        val lowerLabel = label.lowercase()
        if (lowerLabel.contains("youtube") || lowerLabel.contains("smarttube")) return 0
        if (lowerLabel.contains("netmirror") || lowerLabel.contains("net mirror")) return 1
        if (lowerLabel.contains("hotstar")) return 2
        if (lowerLabel.contains("prime")) return 3
        if (lowerLabel.contains("netflix")) return 4
        if (lowerLabel.contains("airtel")) return 5
        return 50
    }

    private fun queryIntentSafe(pm: PackageManager, intent: Intent): List<ResolveInfo> {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) DIRECT_BOOT_MATCH_FLAGS else 0
        return try {
            val res = pm.queryIntentActivities(intent, flags)
            if (res.isNotEmpty()) res else pm.queryIntentActivities(intent, 0)
        } catch (_: Exception) {
            try {
                pm.queryIntentActivities(intent, 0)
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
