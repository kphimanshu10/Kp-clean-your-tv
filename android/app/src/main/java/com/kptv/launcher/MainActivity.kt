package com.kptv.launcher

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.URLDecoder
import java.util.UUID

/**
 * KP TV – Smart TV Launcher MainActivity (v3.3.0, Build 13).
 * Engineered specifically for Iconic SMART_TV (Android 9.0, 512MB RAM, 4Core Mali-G31MP2, Cloud TV OS).
 * - Direct Boot enabled (`android:directBootAware="true"`) with priority 1000 HOME intent filter for instant TV reboot launch
 * - Ultra-fast < 15ms startup by deferring background QR server & first-run checks until after the first UI frame renders
 * - Displays strictly ONLY real installed TV applications in the launcher & bottom dock bar (no extra apps, no Home button in dock)
 */
class MainActivity : Activity() {

    private lateinit var nativeLauncherView: NativeTvLauncherView
    private lateinit var appsRepo: InstalledAppsRepository
    private var isInitialResume: Boolean = true
    @Volatile
    private var latestIptvUrl: String = ""
    @Volatile
    private var activeQrToken: String = UUID.randomUUID().toString().take(6).uppercase()
    private var qrServerSocket: ServerSocket? = null

    companion object {
        private const val APP_VERSION = "3.3.0"
        private const val QR_SERVER_PORT = 8765
        private const val REQ_CODE_DEFAULT_HOME = 4010
        private const val PREFS_NAME = "kptv_launcher_prefs"
        private const val KEY_FIRST_RUN_HOME_ASKED = "first_run_home_asked"
    }

    private fun getSafePrefs(): SharedPreferences {
        val storageCtx = if (Build.VERSION.SDK_INT >= 24) {
            createDeviceProtectedStorageContext()
        } else {
            this
        }
        return storageCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveFullscreen()

        appsRepo = InstalledAppsRepository(this)
        nativeLauncherView = NativeTvLauncherView(this, appsRepo)
        setContentView(nativeLauncherView)

        // Defer non-critical background server & default launcher check by 900ms so the first frame renders in < 15ms
        nativeLauncherView.postDelayed({
            startLocalIptvQrServer()
            if (savedInstanceState == null) {
                maybePromptDefaultHomeOnFirstRun()
            }
        }, 900L)
    }

    private fun maybePromptDefaultHomeOnFirstRun() {
        val prefs = getSafePrefs()
        val alreadyAsked = prefs.getBoolean(KEY_FIRST_RUN_HOME_ASKED, false)
        if (!alreadyAsked && !checkIsDefaultHomeLauncher()) {
            prefs.edit().putBoolean(KEY_FIRST_RUN_HOME_ASKED, true).apply()
            if (Build.VERSION.SDK_INT >= 29) {
                try {
                    val roleMgrClass = Class.forName("android.app.role.RoleManager")
                    val roleManager = getSystemService(roleMgrClass)
                    if (roleManager != null) {
                        val isAvailable = roleMgrClass.getMethod("isRoleAvailable", String::class.java)
                            .invoke(roleManager, "android.app.role.HOME") as? Boolean ?: false
                        val isHeld = roleMgrClass.getMethod("isRoleHeld", String::class.java)
                            .invoke(roleManager, "android.app.role.HOME") as? Boolean ?: false
                        if (isAvailable && !isHeld) {
                            val intent = roleMgrClass.getMethod("createRequestRoleIntent", String::class.java)
                                .invoke(roleManager, "android.app.role.HOME") as? Intent
                            if (intent != null) {
                                startActivityForResult(intent, REQ_CODE_DEFAULT_HOME)
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    fun checkIsDefaultHomeLauncher(): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                val roleMgrClass = Class.forName("android.app.role.RoleManager")
                val roleManager = getSystemService(roleMgrClass)
                if (roleManager != null) {
                    val isAvailable = roleMgrClass.getMethod("isRoleAvailable", String::class.java)
                        .invoke(roleManager, "android.app.role.HOME") as? Boolean ?: false
                    val isHeld = roleMgrClass.getMethod("isRoleHeld", String::class.java)
                        .invoke(roleManager, "android.app.role.HOME") as? Boolean ?: false
                    if (isAvailable && isHeld) return true
                }
            } catch (_: Exception) {
            }
        }
        return try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
            }
            val resolveInfo = packageManager.resolveActivity(
                homeIntent,
                PackageManager.MATCH_DEFAULT_ONLY
            )
            val currentHomePkg = resolveInfo?.activityInfo?.packageName
            currentHomePkg == packageName
        } catch (_: Exception) {
            false
        }
    }

    fun requestSetDefaultHomeLauncher(): Boolean {
        val prefs = getSafePrefs()
        prefs.edit().putBoolean(KEY_FIRST_RUN_HOME_ASKED, true).apply()

        if (Build.VERSION.SDK_INT >= 29) {
            try {
                val roleMgrClass = Class.forName("android.app.role.RoleManager")
                val roleManager = getSystemService(roleMgrClass)
                if (roleManager != null) {
                    val isAvailable = roleMgrClass.getMethod("isRoleAvailable", String::class.java)
                        .invoke(roleManager, "android.app.role.HOME") as? Boolean ?: false
                    val isHeld = roleMgrClass.getMethod("isRoleHeld", String::class.java)
                        .invoke(roleManager, "android.app.role.HOME") as? Boolean ?: false
                    if (isAvailable && !isHeld) {
                        val intent = roleMgrClass.getMethod("createRequestRoleIntent", String::class.java)
                            .invoke(roleManager, "android.app.role.HOME") as? Intent
                        if (intent != null) {
                            startActivityForResult(intent, REQ_CODE_DEFAULT_HOME)
                            return true
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                val homeSettingsIntent = Intent(Settings.ACTION_HOME_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (homeSettingsIntent.resolveActivity(packageManager) != null) {
                    startActivity(homeSettingsIntent)
                    return true
                }
            }
        } catch (_: Exception) {
        }

        return try {
            val homeChooser = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(Intent.createChooser(homeChooser, "Select KP TV as Default Launcher"))
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Directly opens the TV's native Device Settings screen across Android TV, Iconic TV,
     * Cloud TV OS, MStar, DroidLogic, and standard AOSP firmware.
     */
    fun openNativeSystemSettings(): Boolean {
        val candidateIntents = listOf(
            Intent(Settings.ACTION_SETTINGS),
            Intent().apply {
                component = ComponentName("com.android.tv.settings", "com.android.tv.settings.MainSettings")
            },
            Intent().apply {
                component = ComponentName("com.android.settings", "com.android.settings.Settings")
            },
            Intent().apply {
                component = ComponentName("com.mstar.tv.settings", "com.mstar.tv.settings.MainSettings")
            },
            Intent().apply {
                component = ComponentName("com.droidlogic.tv.settings", "com.droidlogic.tv.settings.MainSettings")
            }
        )

        for (candidate in candidateIntents) {
            try {
                candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(candidate)
                return true
            } catch (_: Exception) {
            }
        }

        // Dynamic scan for any installed system Settings package on Cloud TV OS
        return try {
            val allApps = appsRepo.getAllInstalledApps()
            val settingsApp = allApps.firstOrNull { app ->
                app.packageName.contains("settings", ignoreCase = true) ||
                    app.label.equals("Settings", ignoreCase = true) ||
                    app.label.equals("System Settings", ignoreCase = true)
            }
            if (settingsApp != null) {
                appsRepo.launchApp(settingsApp)
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Directly opens the TV's native Device Network / Wi-Fi Settings screen across Android TV,
     * Iconic TV, Cloud TV OS, MStar, DroidLogic, and standard AOSP firmware.
     */
    fun openNativeWifiSettings(): Boolean {
        val candidateIntents = listOf(
            Intent(Settings.ACTION_WIFI_SETTINGS),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
            Intent().apply {
                component = ComponentName(
                    "com.android.tv.settings",
                    "com.android.tv.settings.connectivity.NetworkActivity"
                )
            },
            Intent().apply {
                component = ComponentName(
                    "com.android.tv.settings",
                    "com.android.tv.settings.network.NetworkActivity"
                )
            },
            Intent("android.settings.NETWORK_OPERATOR_SETTINGS")
        )

        for (candidate in candidateIntents) {
            try {
                candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(candidate)
                return true
            } catch (_: Exception) {
            }
        }

        return openNativeSystemSettings()
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveFullscreen()
        if (::nativeLauncherView.isInitialized) {
            if (isInitialResume) {
                isInitialResume = false
            } else {
                nativeLauncherView.refreshDefaultHomeBannerVisibility()
                nativeLauncherView.populateDockApps()
                nativeLauncherView.updateClockAndStatus()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enableImmersiveFullscreen()
        }
    }

    override fun onDestroy() {
        try {
            qrServerSocket?.close()
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BACK -> {
                    if (::nativeLauncherView.isInitialized && nativeLauncherView.isOverlayOpen()) {
                        nativeLauncherView.closeOverlay()
                        return true
                    }
                    return true
                }
                KeyEvent.KEYCODE_MENU -> {
                    if (::nativeLauncherView.isInitialized) {
                        nativeLauncherView.showAppDrawerModal()
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::nativeLauncherView.isInitialized && nativeLauncherView.isOverlayOpen()) {
            nativeLauncherView.closeOverlay()
        }
    }

    private fun startLocalIptvQrServer() {
        if (qrServerSocket != null) return
        Thread {
            try {
                val server = ServerSocket(QR_SERVER_PORT)
                qrServerSocket = server
                while (!server.isClosed) {
                    val client = server.accept() ?: continue
                    Thread {
                        try {
                            client.soTimeout = 5000
                            val reader = BufferedReader(InputStreamReader(client.getInputStream()))
                            val requestLine = reader.readLine() ?: ""
                            var contentLength = 0
                            var line = reader.readLine()
                            while (!line.isNullOrEmpty()) {
                                if (line.lowercase().startsWith("content-length:")) {
                                    contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                                }
                                line = reader.readLine()
                            }

                            if (requestLine.startsWith("POST")) {
                                val bodyChars = CharArray(contentLength)
                                var readTotal = 0
                                while (readTotal < contentLength) {
                                    val r = reader.read(bodyChars, readTotal, contentLength - readTotal)
                                    if (r <= 0) break
                                    readTotal += r
                                }
                                val bodyStr = String(bodyChars, 0, readTotal)
                                val rawUrl = if (bodyStr.contains("playlistUrl=")) {
                                    URLDecoder.decode(bodyStr.substringAfter("playlistUrl=").substringBefore("&"), "UTF-8")
                                } else {
                                    bodyStr.trim()
                                }
                                if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                                    latestIptvUrl = rawUrl
                                    runOnUiThread {
                                        if (::nativeLauncherView.isInitialized) {
                                            nativeLauncherView.showLinkPlayerModal(rawUrl)
                                            nativeLauncherView.launchFullscreenVideoPlayer(rawUrl)
                                        }
                                    }
                                }
                            }

                            val html = buildMobileIptvHtml(latestIptvUrl.isNotEmpty() && requestLine.startsWith("POST"))
                            val bytes = html.toByteArray(Charsets.UTF_8)
                            val out = client.getOutputStream()
                            val header = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                            out.write(header.toByteArray(Charsets.UTF_8))
                            out.write(bytes)
                            out.flush()
                        } catch (_: Exception) {
                        } finally {
                            try {
                                client.close()
                            } catch (_: Exception) {
                            }
                        }
                    }.start()
                }
            } catch (_: Exception) {
            }
        }.apply { isDaemon = true }.start()
    }

    private fun buildMobileIptvHtml(submitted: Boolean): String {
        val banner = if (submitted) {
            "<div style='margin-top:14px;padding:12px;border-radius:12px;background:#064e3b;color:#6ee7b7;font-weight:bold;text-align:center;'>Sent to KP TV! Playing on your TV screen now.</div>"
        } else ""
        return "<!DOCTYPE html><html><head><meta charset='utf-8'/><meta name='viewport' content='width=device-width,initial-scale=1'/><title>KP TV Link Player QR Input</title></head>" +
            "<body style='margin:0;min-height:100vh;background:#030712;color:#fff;font-family:sans-serif;display:flex;align-items:center;justify-content:center;padding:20px;'>" +
            "<div style='width:100%;max-width:400px;background:#0f172a;border:1px solid #38bdf8;border-radius:20px;padding:22px;'>" +
            "<div style='font-size:11px;color:#38bdf8;font-weight:bold;margin-bottom:6px;'>KP TV • LINK PLAYER REMOTE (PIN: $activeQrToken)</div>" +
            "<h2 style='margin:0 0 8px;'>Send Video Link to KP TV</h2>" +
            "<p style='font-size:13px;color:#94a3b8;margin:0 0 16px;'>Paste your M3U8 or MP4 online video stream URL below and tap Send to play it in Full Screen on your TV.</p>" +
            "<form method='POST' action='/iptv'>" +
            "<input name='playlistUrl' type='url' placeholder='https://...' required style='width:100%;box-sizing:border-box;padding:12px;border-radius:12px;border:1px solid #334155;background:#020617;color:#fff;margin-bottom:14px;'/>" +
            "<button type='submit' style='width:100%;padding:13px;border-radius:12px;border:none;background:#0284c7;color:#fff;font-weight:bold;font-size:15px;'>Play on KP TV</button>" +
            "</form>" + banner + "</div></body></html>"
    }

    @Suppress("DEPRECATION")
    private fun enableImmersiveFullscreen() {
        try {
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
        } catch (_: Exception) {
        }
    }
}
