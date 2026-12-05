package com.kptv.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.os.Build

data class TvInputSourceOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val inputId: String? = null
)

/**
 * Setopbox / HDMI & AV Input Source Launcher for Iconic TV (Android 9, Cloud TV OS / Mali-G31MP2).
 * Directly opens the user's selected source (HDMI 1, HDMI 2, HDMI 3, AV, ATV, DTV, or System Source Menu)
 * via Android TV Input Framework passthrough URI, Cloud TV / MStar / Amlogic / Allwinner / Realtek TV intents,
 * or installed TV input apps.
 */
object SetopboxHelper {

    fun getAvailableTvSources(context: Context): List<TvInputSourceOption> {
        val list = mutableListOf<TvInputSourceOption>()

        // 1. Query Android TV Input Framework (TvInputManager) for hardware-reported inputs if available
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            try {
                val tif = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
                val hardwareInputs = tif?.tvInputList.orEmpty()
                for (info in hardwareInputs) {
                    val label = info.loadLabel(context)?.toString()?.trim().orEmpty()
                    if (label.isNotEmpty()) {
                        val typeDesc = when (info.type) {
                            TvInputInfo.TYPE_HDMI -> "Hardware HDMI Input"
                            TvInputInfo.TYPE_COMPOSITE -> "Composite AV Input"
                            TvInputInfo.TYPE_COMPONENT -> "Component Video Input"
                            TvInputInfo.TYPE_TUNER -> "TV Tuner Input"
                            else -> "System TV Input"
                        }
                        list.add(
                            TvInputSourceOption(
                                id = "tif:${info.id}",
                                title = label,
                                subtitle = typeDesc,
                                inputId = info.id
                            )
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }

        // 2. Always include standard Smart TV / Cloud TV OS input sources
        val standardSources = listOf(
            TvInputSourceOption(
                id = "hdmi1",
                title = "HDMI 1",
                subtitle = "Set-Top Box / DTH / HDMI 1"
            ),
            TvInputSourceOption(
                id = "hdmi2",
                title = "HDMI 2",
                subtitle = "HDMI 2 / ARC"
            ),
            TvInputSourceOption(
                id = "hdmi3",
                title = "HDMI 3",
                subtitle = "HDMI 3 Port"
            ),
            TvInputSourceOption(
                id = "av",
                title = "AV / RCA Input",
                subtitle = "Composite Video (Yellow / White / Red)"
            ),
            TvInputSourceOption(
                id = "atv",
                title = "ATV / Cable TV",
                subtitle = "Analog TV Tuner"
            ),
            TvInputSourceOption(
                id = "dtv",
                title = "DTV / Antenna",
                subtitle = "Digital Terrestrial TV"
            ),
            TvInputSourceOption(
                id = "source_menu",
                title = "System TV Source Menu",
                subtitle = "Open Native TV Input / Source Selector"
            )
        )

        for (std in standardSources) {
            if (list.none { it.title.equals(std.title, ignoreCase = true) }) {
                list.add(std)
            }
        }

        return list
    }

    fun formatSourceLabel(port: String): String {
        val normalized = port.trim().lowercase()
        return when {
            normalized == "hdmi1" -> "HDMI 1"
            normalized == "hdmi2" -> "HDMI 2"
            normalized == "hdmi3" -> "HDMI 3"
            normalized == "av" -> "AV Input"
            normalized == "atv" -> "ATV"
            normalized == "dtv" -> "DTV"
            normalized == "source_menu" -> "TV Source Menu"
            normalized.startsWith("tif:") -> port.substringAfter("tif:").substringAfterLast("/")
            else -> port.uppercase()
        }
    }

    fun attemptDirectInputSwitch(context: Context, port: String): Boolean {
        val rawPort = port.trim()
        if (rawPort.startsWith("tif:") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            val tifId = rawPort.removePrefix("tif:")
            try {
                val passthroughUri = TvContract.buildChannelUriForPassthroughInput(tifId)
                val viewIntent = Intent(Intent.ACTION_VIEW, passthroughUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(viewIntent)
                return true
            } catch (_: Exception) {
            }
        }

        val normalizedPort = rawPort.lowercase()
        if (normalizedPort != "source_menu" && attemptTvInputPassthrough(context, normalizedPort)) {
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

            val matchedInput: TvInputInfo? = when (port) {
                "av" -> {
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
                }
                "atv", "dtv" -> {
                    inputs.firstOrNull { info ->
                        val label = info.loadLabel(context)?.toString()?.lowercase() ?: ""
                        val id = info.id.lowercase()
                        info.type == TvInputInfo.TYPE_TUNER ||
                            label.contains(port) ||
                            label.contains("tuner") ||
                            label.contains("tv") ||
                            id.contains("tuner")
                    }
                }
                else -> {
                    val hdmiInputs = inputs.filter { it.type == TvInputInfo.TYPE_HDMI }
                    val targetIndex = when (port) {
                        "hdmi2" -> 1
                        "hdmi3" -> 2
                        else -> 0
                    }
                    hdmiInputs.firstOrNull { info ->
                        val label = info.loadLabel(context)?.toString()?.lowercase() ?: ""
                        val id = info.id.lowercase()
                        when (port) {
                            "hdmi2" -> label.contains("hdmi 2") || label.contains("hdmi2") || id.contains("hdmi2") || id.contains("hw1")
                            "hdmi3" -> label.contains("hdmi 3") || label.contains("hdmi3") || id.contains("hdmi3") || id.contains("hw2")
                            else -> label.contains("hdmi 1") || label.contains("hdmi1") || id.contains("hdmi1") || id.contains("hw0")
                        }
                    } ?: hdmiInputs.getOrNull(targetIndex) ?: hdmiInputs.firstOrNull()
                }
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
            "atv" -> 0
            "av" -> 1
            "dtv" -> 28
            "hdmi2" -> 24
            "hdmi3" -> 25
            else -> 23 // HDMI 1 standard MStar / Cloud TV OS input source ID
        }

        // 1. Try common Cloud TV OS / MStar / Amlogic / Allwinner / Android TV explicit source intents
        val actionIntents = listOf(
            "com.android.tv.action.OPEN_INPUTS",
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
            "com.cvte.tv.source",
            "com.hisilicon.tvui",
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
            val allApps = InstalledAppsRepository(context).getAllInstalledApps()
            val tvApp = allApps.firstOrNull { app ->
                val p = app.packageName.lowercase()
                val l = app.label.lowercase()
                p.contains("tvinput") || p.contains("tvplayer") || p.contains("livetv") || p.contains("hdmi") ||
                    p.contains("source") ||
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
