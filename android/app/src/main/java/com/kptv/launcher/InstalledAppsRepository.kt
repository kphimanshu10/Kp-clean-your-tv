package com.kptv.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/**
 * Discovers real installed launchable applications on Iconic TV / Android 9 Cloud TV OS
 * and guarantees every default & installed app has a crisp, visible icon matching the reference dock.
 */
class InstalledAppsRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("kptv_dock_prefs", Context.MODE_PRIVATE)

    data class DefaultAppPreset(
        val id: String,
        val label: String,
        val candidatePackages: List<String>,
        val webFallbackUrl: String,
        val startColor: Int,
        val endColor: Int,
        val badgeText: String
    )

    companion object {
        val DEFAULT_DOCK_PRESETS = listOf(
            DefaultAppPreset(
                id = "youtube",
                label = "YouTube",
                candidatePackages = listOf(
                    "com.google.android.youtube.tv",
                    "com.google.android.youtube",
                    "com.smarttube.tv",
                    "com.liskovsoft.smarttubetv.beta",
                    "com.liskovsoft.smarttubetv"
                ),
                webFallbackUrl = "https://www.youtube.com/tv",
                startColor = Color.parseColor("#FF0000"),
                endColor = Color.parseColor("#CC0000"),
                badgeText = "YT"
            ),
            DefaultAppPreset(
                id = "netmirror",
                label = "Net Mirror TV",
                candidatePackages = listOf(
                    "com.netmirror.app",
                    "com.netmirror.tv",
                    "com.netmirror",
                    "com.netflix.ninja",
                    "com.netflix.mediaclient"
                ),
                webFallbackUrl = "https://netmirror.app",
                startColor = Color.parseColor("#0A0A0D"),
                endColor = Color.parseColor("#050507"),
                badgeText = "N"
            ),
            DefaultAppPreset(
                id = "hotstar",
                label = "Hotstar",
                candidatePackages = listOf(
                    "in.startv.hotstar.dplus",
                    "in.startv.hotstar",
                    "com.hotstar.tv"
                ),
                webFallbackUrl = "https://www.hotstar.com",
                startColor = Color.parseColor("#071342"),
                endColor = Color.parseColor("#050D33"),
                badgeText = "HS"
            ),
            DefaultAppPreset(
                id = "prime",
                label = "Prime Video",
                candidatePackages = listOf(
                    "com.amazon.amazonvideo.livingroom",
                    "com.amazon.avod.thirdpartyclient"
                ),
                webFallbackUrl = "https://www.primevideo.com",
                startColor = Color.parseColor("#00A8E1"),
                endColor = Color.parseColor("#0284C7"),
                badgeText = "PV"
            ),
            DefaultAppPreset(
                id = "airtel",
                label = "Airtel TV",
                candidatePackages = listOf(
                    "com.airtel.tv",
                    "com.airtel.xstream",
                    "tv.airtel.xstream"
                ),
                webFallbackUrl = "https://www.airtelxstream.in",
                startColor = Color.parseColor("#E11D48"),
                endColor = Color.parseColor("#881337"),
                badgeText = "AX"
            )
        )

        val PREFERRED_DOCK_PACKAGES = DEFAULT_DOCK_PRESETS.map { it.candidatePackages }
    }

    fun getAllInstalledApps(includeDefaultPresetsIfMissing: Boolean = true): List<AppEntry> {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val discovered = linkedMapOf<String, AppEntry>()

        val leanbackIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        }
        val leanbackResolved = queryIntentSafe(pm, leanbackIntent)

        val standardIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val standardResolved = queryIntentSafe(pm, standardIntent)

        val orderedPinnedList = getSavedPinnedOrder()

        for (info in (leanbackResolved + standardResolved)) {
            val activityInfo = info.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == selfPkg || discovered.containsKey(pkg)) continue

            val label = info.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
            val icon = loadBestAppDrawable(pm, pkg, label, info)

            val priority = getPreferredDockPriority(pkg, label)
            val isPinned = if (orderedPinnedList != null) {
                orderedPinnedList.contains(pkg)
            } else {
                priority < 4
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

        // Also scan getInstalledApplications for any launchable TV apps on Cloud TV OS that omit standard categories
        try {
            val allPackages = pm.getInstalledApplications(0)
            for (appInfo in allPackages) {
                val pkg = appInfo.packageName ?: continue
                if (pkg == selfPkg || discovered.containsKey(pkg)) continue
                val launchIntent = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    pm.getLeanbackLaunchIntentForPackage(pkg)
                } else null) ?: pm.getLaunchIntentForPackage(pkg) ?: continue

                val label = pm.getApplicationLabel(appInfo)?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
                val icon = loadBestAppDrawable(pm, pkg, label, null)
                val priority = getPreferredDockPriority(pkg, label)
                discovered[pkg] = AppEntry(
                    label = label,
                    packageName = pkg,
                    activityName = launchIntent.component?.className,
                    icon = icon,
                    isPinnedToDock = priority < 4,
                    dockPriority = priority
                )
            }
        } catch (_: Exception) {
        }

        // Ensure default dock presets are always visible with crisp custom icons matching the reference layout
        if (includeDefaultPresetsIfMissing) {
            DEFAULT_DOCK_PRESETS.forEachIndexed { index, preset ->
                val alreadyFound = discovered.values.any { entry ->
                    preset.candidatePackages.any { it.equals(entry.packageName, ignoreCase = true) } ||
                        entry.label.contains(preset.label, ignoreCase = true)
                }
                if (!alreadyFound) {
                    val primaryPkg = preset.candidatePackages.first()
                    val customIcon = createBrandBadgeDrawable(
                        preset.badgeText,
                        preset.startColor,
                        preset.endColor
                    )
                    val isPinned = if (orderedPinnedList != null) {
                        orderedPinnedList.contains(primaryPkg)
                    } else {
                        index < 4
                    }
                    discovered[primaryPkg] = AppEntry(
                        label = preset.label,
                        packageName = primaryPkg,
                        activityName = null,
                        icon = customIcon,
                        isPinnedToDock = isPinned,
                        dockPriority = index
                    )
                }
            }
        }

        return discovered.values.sortedWith(
            compareBy<AppEntry> { it.dockPriority }.thenBy { it.label.lowercase() }
        )
    }

    fun createBrandBadgeDrawable(badgeText: String, startColor: Int, endColor: Int): Drawable {
        val w = 136
        val h = 104
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                startColor, endColor, Shader.TileMode.CLAMP
            )
        }
        val rect = RectF(4f, 6f, (w - 4).toFloat(), (h - 6).toFloat())
        canvas.drawRoundRect(rect, 26f, 26f, bgPaint)

        when (badgeText) {
            "YT", "▶" -> {
                val playPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = Color.WHITE
                }
                val path = Path().apply {
                    moveTo(54f, 34f)
                    lineTo(90f, 52f)
                    lineTo(54f, 70f)
                    close()
                }
                canvas.drawPath(path, playPaint)
            }
            "N" -> {
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                    color = Color.argb(60, 255, 255, 255)
                }
                canvas.drawRoundRect(rect, 26f, 26f, borderPaint)

                val darkRed = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = Color.parseColor("#B1060F")
                }
                val brightRed = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = Color.parseColor("#E50914")
                }
                canvas.drawRect(49f, 22f, 60f, 82f, darkRed)
                canvas.drawRect(76f, 22f, 87f, 82f, darkRed)
                val ribbon = Path().apply {
                    moveTo(49f, 22f)
                    lineTo(60f, 22f)
                    lineTo(87f, 82f)
                    lineTo(76f, 82f)
                    close()
                }
                canvas.drawPath(ribbon, brightRed)
            }
            "HS" -> {
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                    color = Color.argb(90, 96, 165, 250)
                }
                canvas.drawRoundRect(rect, 26f, 26f, borderPaint)

                // Golden/cyan shooting star arc
                val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 4.5f
                    strokeCap = Paint.Cap.ROUND
                    color = Color.parseColor("#FACC15")
                }
                val arcRect = RectF(32f, 18f, 104f, 56f)
                canvas.drawArc(arcRect, 195f, 145f, false, arcPaint)

                val t1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 20f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val t2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 23f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("Disney+", w / 2f, 56f, t1)
                canvas.drawText("hotstar", w / 2f, 79f, t2)
            }
            "PV" -> {
                val t1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 24f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("prime", w / 2f, 44f, t1)
                canvas.drawText("video", w / 2f, 67f, t1)

                val smilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 4.5f
                    strokeCap = Paint.Cap.ROUND
                    color = Color.WHITE
                }
                val smileRect = RectF(36f, 64f, 100f, 86f)
                canvas.drawArc(smileRect, 20f, 140f, false, smilePaint)
            }
            else -> {
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2.5f
                    color = Color.argb(140, 255, 255, 255)
                }
                canvas.drawRoundRect(rect, 26f, 26f, borderPaint)

                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = if (badgeText.length <= 2) 36f else 28f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val yPos = (h / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
                canvas.drawText(badgeText, w / 2f, yPos, textPaint)
            }
        }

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
            val appIcon = pm.getApplicationIcon(pkg)
            if (appIcon != null) return appIcon
        } catch (_: Exception) {
        }
        val initials = label.trim().take(2).uppercase().ifEmpty { "TV" }
        return createBrandBadgeDrawable(
            initials,
            Color.parseColor("#0284C7"),
            Color.parseColor("#1E293B")
        )
    }

    fun getAppIconPngStream(packageName: String): java.io.ByteArrayInputStream? {
        val pm = context.packageManager
        val preset = DEFAULT_DOCK_PRESETS.firstOrNull { grp ->
            grp.candidatePackages.any { it.equals(packageName, ignoreCase = true) }
        }
        val drawable = try {
            pm.getApplicationIcon(packageName)
        } catch (_: Exception) {
            if (preset != null) {
                createBrandBadgeDrawable(preset.badgeText, preset.startColor, preset.endColor)
            } else {
                loadBestAppDrawable(pm, packageName, packageName, null)
            }
        }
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
        for (app in getAllInstalledApps(includeDefaultPresetsIfMissing = true)) {
            val obj = JSONObject()
            obj.put("label", app.label)
            obj.put("packageName", app.packageName)
            obj.put("activityName", app.activityName ?: "")
            val iconUrl = drawableToDataUrl(app.icon) ?: "https://kptv.local/app-icon/${app.packageName}.png"
            obj.put("iconDataUrl", iconUrl)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun drawableToDataUrl(drawable: Drawable?): String? {
        if (drawable == null) return null
        return try {
            val size = 96
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 90, out)
            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            "data:image/png;base64,$b64"
        } catch (_: Exception) {
            null
        }
    }

    fun launchByPackageOrAlias(packageNameOrAlias: String): Boolean {
        val trimmed = packageNameOrAlias.trim()
        if (trimmed.isEmpty()) return false

        val allApps = getAllInstalledApps(includeDefaultPresetsIfMissing = false)
        val exact = allApps.firstOrNull { it.packageName.equals(trimmed, ignoreCase = true) }
        if (exact != null && launchApp(exact)) {
            return true
        }

        val preset = DEFAULT_DOCK_PRESETS.firstOrNull { p ->
            p.id.equals(trimmed, ignoreCase = true) ||
                p.candidatePackages.any { it.equals(trimmed, ignoreCase = true) }
        }
        if (preset != null) {
            for (candidate in preset.candidatePackages) {
                val found = allApps.firstOrNull { it.packageName.equals(candidate, ignoreCase = true) }
                if (found != null && launchApp(found)) {
                    return true
                }
                if (tryDirectPackageLaunch(candidate)) {
                    return true
                }
            }
            val labelMatch = allApps.firstOrNull {
                it.label.contains(preset.label, ignoreCase = true) ||
                    it.label.contains(preset.id, ignoreCase = true)
            }
            if (labelMatch != null && launchApp(labelMatch)) {
                return true
            }
        }

        if (tryDirectPackageLaunch(trimmed)) {
            return true
        }

        if (preset != null) {
            return try {
                val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(preset.webFallbackUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(viewIntent)
                true
            } catch (_: Exception) {
                false
            }
        }

        return false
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

    fun getDockApps(): List<AppEntry> {
        val all = getAllInstalledApps(includeDefaultPresetsIfMissing = true)
        val pinned = all.filter { it.isPinnedToDock }
            .sortedWith(compareBy<AppEntry> { it.dockPriority }.thenBy { it.label.lowercase() })

        if (pinned.size >= 4) {
            return pinned.take(4)
        }

        val remaining = all.filter { !it.isPinnedToDock }
        return (pinned + remaining).take(4)
    }

    fun toggleDockPin(packageName: String): Boolean {
        val currentDock = getDockApps().map { it.packageName }.toMutableList()
        val nowPinned = if (currentDock.contains(packageName)) {
            currentDock.remove(packageName)
            false
        } else {
            currentDock.add(0, packageName)
            true
        }
        savePinnedOrder(currentDock.take(4))
        return nowPinned
    }

    private fun getSavedPinnedOrder(): List<String>? {
        val raw = prefs.getString("pinned_order_csv", null) ?: return null
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun savePinnedOrder(packages: List<String>) {
        prefs.edit().putString("pinned_order_csv", packages.joinToString(",")).apply()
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
        if (lowerLabel.contains("airtel")) return 4
        return 50
    }

    private fun queryIntentSafe(pm: PackageManager, intent: Intent): List<ResolveInfo> {
        return try {
            pm.queryIntentActivities(intent, 0)
        } catch (_: Exception) {
            emptyList()
        }
    }
}
