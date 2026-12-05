package com.kptv.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.os.Build

/**
 * Setopbox / HDMI & AV Input Source Launcher for Iconic TV (Android 9, Cloud TV OS / Mali-G31MP2).
 * Directly opens the user's selected source (HDMI 1, HDMI 2, or AV) via Android TV Input Framework
 * passthrough URI, Cloud TV / MStar / Amlogic / Allwinner / Realtek TV intents, or installed TV input apps.
 */
object SetopboxHelper {

    fun attemptDirectInputSwitch(context: Context, port: String): Boolean {
        val normalizedPort = port.trim().lowercase()
        if (attemptTvInputPassthrough(context, normalizedPort)) {
            return true
        }
        return attemptSystemTvInputIntent(context, normalizedPort)
    }

    private fun attemptTvInputPassthrough(context: Context, port: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return false
        return try {
            val tif = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
                ?: return false
            val inputs = tif.tvInputList
            if (inputs.isEmpty()) return false

            val matchedInput: TvInputInfo? = if (port == "av") {
                inputs.firstOrNull { info ->
                    val label = info.loadLabel(context)?.toString()?.lowercase() ?: ""
                    val id = info.id.lowercase()
                    info.type == TvInputInfo.TYPE_COMPOSITE ||
                        info.type == TvInputInfo.TYPE_COMPONENT ||
                        info.type == TvInputInfo.TYPE_SVIDEO ||
                        label.contains("av") ||
                        label.contains("composite") ||
                        id.contains("av") ||
                        id.contains("cvbs")
                }
            } else {
                val hdmiInputs = inputs.filter { it.type == TvInputInfo.TYPE_HDMI }
                val targetIndex = if (port == "hdmi2") 1 else 0
                hdmiInputs.firstOrNull { info ->
                    val label = info.loadLabel(context)?.toString()?.lowercase() ?: ""
                    val id = info.id.lowercase()
                    if (port == "hdmi2") {
                        label.contains("hdmi 2") || label.contains("hdmi2") || id.contains("hdmi2") || id.contains("hw1")
                    } else {
                        label.contains("hdmi 1") || label.contains("hdmi1") || id.contains("hdmi1") || id.contains("hw0")
                    }
                } ?: hdmiInputs.getOrNull(targetIndex) ?: hdmiInputs.firstOrNull()
            }

            val finalInput = matchedInput ?: inputs.firstOrNull() ?: return false
            val passthroughUri = TvContract.buildChannelUriForPassthroughInput(finalInput.id)
            val viewIntent = Intent(Intent.ACTION_VIEW, passthroughUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun attemptSystemTvInputIntent(context: Context, port: String = "hdmi1"): Boolean {
        val pm = context.packageManager
        val sourceCode = when (port) {
            "av" -> 1
            "hdmi2" -> 24
            else -> 23 // HDMI 1 standard MStar / Cloud TV OS input source ID
        }

        // 1. Try common Cloud TV OS / MStar / Amlogic / Allwinner explicit TV action intents
        val actionIntents = listOf(
            "com.mstar.tv.intent.action.START_TV",
            "android.intent.action.TV_INPUT",
            "com.cultraview.tv.action.SOURCE",
            "com.droidlogic.tvinput.action.VIEW"
        )
        for (act in actionIntents) {
            try {
                val actIntent = Intent(act).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra("source", port)
                    putExtra("input_source", sourceCode)
                    putExtra("inputSource", sourceCode)
                    putExtra("port", port)
                }
                if (actIntent.resolveActivity(pm) != null) {
                    context.startActivity(actIntent)
                    return true
                }
            } catch (_: Exception) {
            }
        }

        // 2. Try known TV Player & Source packages across Cloud TV OS, MStar, Amlogic (Mali-G31MP2), Allwinner, Realtek, MediaTek
        val candidatePackages = listOf(
            "com.mstar.tv.tvplayer.ui",
            "com.mstar.android.tvplayer.ui",
            "com.droidlogic.tvinput",
            "com.droidlogic.app.tv",
            "com.droidlogic.tv.settings",
            "com.softwinner.tv",
            "com.softwinner.awlivetv",
            "com.cultraview.tv",
            "com.wisdom.tv",
            "com.cloudtv.tv",
            "com.android.tv",
            "com.google.android.tv",
            "com.mediatek.wwtv.tvcenter",
            "com.realtek.tv",
            "com.skyworth.tv"
        )
        for (pkg in candidatePackages) {
            try {
                val leanback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    pm.getLeanbackLaunchIntentForPackage(pkg)
                } else null
                val intent = leanback ?: pm.getLaunchIntentForPackage(pkg)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    intent.putExtra("source", port)
                    intent.putExtra("input_source", sourceCode)
                    intent.putExtra("inputSource", sourceCode)
                    intent.putExtra("port", port)
                    context.startActivity(intent)
                    return true
                }
            } catch (_: Exception) {
            }
        }

        // 3. Dynamic scan for any installed system TV / HDMI / Source app on Cloud TV OS
        try {
            val allApps = InstalledAppsRepository(context).getAllInstalledApps(includeDefaultPresetsIfMissing = false)
            val tvApp = allApps.firstOrNull { app ->
                val p = app.packageName.lowercase()
                val l = app.label.lowercase()
                p.contains("tvinput") || p.contains("tvplayer") || p.contains("livetv") || p.contains("hdmi") ||
                    l == "tv" || l == "live tv" || l == "hdmi" || l == "av" || l == "source" || l == "input"
            }
            if (tvApp != null) {
                val leanback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    pm.getLeanbackLaunchIntentForPackage(tvApp.packageName)
                } else null
                val launch = leanback
                    ?: pm.getLaunchIntentForPackage(tvApp.packageName)
                    ?: if (!tvApp.activityName.isNullOrEmpty()) {
                        Intent(Intent.ACTION_MAIN).apply {
                            component = ComponentName(tvApp.packageName, tvApp.activityName)
                        }
                    } else null
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    launch.putExtra("source", port)
                    launch.putExtra("input_source", sourceCode)
                    launch.putExtra("inputSource", sourceCode)
                    context.startActivity(launch)
                    return true
                }
            }
        } catch (_: Exception) {
        }

        return false
    }
}
