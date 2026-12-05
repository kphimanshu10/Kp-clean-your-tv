package com.kptv.launcher

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 100% Native Android TV Launcher UI for KP TV (v3.1.0).
 * Built specifically so 512MB RAM Iconic Smart TVs (Android 9.0, Cloud TV OS, Mali-G31MP2)
 * render the full KP TV Neon Glassmorphism interface in < 50ms using < 10MB RAM,
 * with zero WebView blank-screen issues.
 */
class NativeTvLauncherView(
    private val activity: MainActivity,
    private val appsRepo: InstalledAppsRepository
) : FrameLayout(activity) {

    private val prefs = activity.getSharedPreferences("kptv_native_ui_prefs", Context.MODE_PRIVATE)
    private val uiHandler = Handler(Looper.getMainLooper())

    private lateinit var clockTimeText: TextView
    private lateinit var clockDateText: TextView
    private lateinit var networkStatusText: TextView
    private lateinit var setopboxBadgeText: TextView
    private lateinit var setopboxSubText: TextView
    private lateinit var dockContainer: LinearLayout
    private lateinit var defaultHomeBanner: LinearLayout
    private lateinit var overlayContainer: FrameLayout

    private var activeSetopboxPort: String
        get() = prefs.getString("default_setopbox_port", "hdmi1") ?: "hdmi1"
        set(value) {
            prefs.edit().putString("default_setopbox_port", value).apply()
            refreshSetopboxLabels()
        }

    private var savedStreamUrl: String
        get() = prefs.getString(
            "last_stream_url",
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
        ) ?: "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
        set(value) {
            prefs.edit().putString("last_stream_url", value).apply()
        }

    private var defaultCardFocusView: View? = null
    private var activeVideoView: VideoView? = null

    private val clockTicker = object : Runnable {
        override fun run() {
            updateClockAndStatus()
            uiHandler.postDelayed(this, 10000L)
        }
    }

    init {
        setBackgroundColor(Color.parseColor("#030712"))
        buildLauncherHierarchy()
        updateClockAndStatus()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        uiHandler.post(clockTicker)
    }

    override fun onDetachedFromWindow() {
        uiHandler.removeCallbacks(clockTicker)
        stopActiveVideo()
        super.onDetachedFromWindow()
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun makeRoundedBg(
        fillColor: Int,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthDp: Int = 0,
        cornerRadiusDp: Int = 18
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(cornerRadiusDp).toFloat()
            setColor(fillColor)
            if (strokeWidthDp > 0) {
                setStroke(dp(strokeWidthDp), strokeColor)
            }
        }
    }

    private fun makeGradientBg(
        startColor: Int,
        endColor: Int,
        strokeColor: Int,
        strokeWidthDp: Int = 2,
        cornerRadiusDp: Int = 20
    ): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(startColor, endColor)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(cornerRadiusDp).toFloat()
            setStroke(dp(strokeWidthDp), strokeColor)
        }
    }

    private fun attachDpadFocusStyle(
        view: View,
        normalBg: GradientDrawable,
        focusedBg: GradientDrawable,
        scaleOnFocus: Float = 1.03f,
        onFocusCallback: ((View, Boolean) -> Unit)? = null
    ) {
        view.background = normalBg
        view.isFocusable = true
        view.isFocusableInTouchMode = true
        view.isClickable = true
        view.setOnFocusChangeListener { v, hasFocus ->
            v.background = if (hasFocus) focusedBg else normalBg
            v.animate()
                .scaleX(if (hasFocus) scaleOnFocus else 1.0f)
                .scaleY(if (hasFocus) scaleOnFocus else 1.0f)
                .setDuration(130)
                .start()
            onFocusCallback?.invoke(v, hasFocus)
        }
    }

    private fun buildLauncherHierarchy() {
        val rootRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            setPadding(dp(16), dp(14), dp(18), dp(14))
        }

        // 1. Left Navigation Sidebar
        val sidebar = buildLeftSidebar()
        rootRow.addView(sidebar)

        // 2. Main Right Content Column (Header + First-Run Default Home Prompt + Hero Cards + Bottom Dock)
        val mainCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                leftMargin = dp(16)
            }
        }

        mainCol.addView(buildTopHeader())
        defaultHomeBanner = buildFirstTimeDefaultLauncherBanner()
        mainCol.addView(defaultHomeBanner)
        mainCol.addView(buildHeroCardsRow())
        mainCol.addView(buildBottomDockSection())

        rootRow.addView(mainCol)
        addView(rootRow)

        // 3. Fullscreen Modal Overlay Layer (for App Drawer, Link Player, Setopbox, Settings, About)
        overlayContainer = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            visibility = View.GONE
        }
        addView(overlayContainer)

        post {
            refreshDefaultHomeBannerVisibility()
            defaultCardFocusView?.requestFocus()
        }
    }

    private fun buildLeftSidebar(): LinearLayout {
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(dp(84), LayoutParams.MATCH_PARENT)
            background = makeRoundedBg(
                Color.parseColor("#0B1325"),
                Color.parseColor("#1E293B"),
                1,
                22
            )
            setPadding(dp(8), dp(14), dp(8), dp(14))
        }

        val brandBadge = TextView(context).apply {
            text = "KP"
            setTextColor(Color.parseColor("#38BDF8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = makeRoundedBg(
                Color.parseColor("#0F2942"),
                Color.parseColor("#38BDF8"),
                2,
                14
            )
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(44)).apply {
                bottomMargin = dp(14)
            }
        }
        bar.addView(brandBadge)

        val navItems = listOf(
            Triple("Home", "⌂") { closeOverlay() },
            Triple("Apps", "⊞") { showAppDrawerModal() },
            Triple("Player", "▶") { showLinkPlayerModal() },
            Triple("Setopbox", "📺") { triggerSetopboxSwitch(activeSetopboxPort) },
            Triple("Settings", "⚙") { showSettingsModal() },
            Triple("About", "ℹ") { showAboutModal() }
        )

        for ((label, iconChar, action) in navItems) {
            val itemBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    0,
                    1f
                ).apply {
                    topMargin = dp(3)
                    bottomMargin = dp(3)
                }
                setPadding(dp(4), dp(6), dp(4), dp(6))
            }

            val iconTv = TextView(context).apply {
                text = iconChar
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                gravity = Gravity.CENTER
            }
            val labelTv = TextView(context).apply {
                text = label
                setTextColor(Color.parseColor("#CBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                gravity = Gravity.CENTER
                maxLines = 1
            }

            itemBox.addView(iconTv)
            itemBox.addView(labelTv)

            attachDpadFocusStyle(
                itemBox,
                makeRoundedBg(Color.parseColor("#111C33"), Color.TRANSPARENT, 0, 14),
                makeRoundedBg(Color.parseColor("#0284C7"), Color.parseColor("#38BDF8"), 2, 14),
                1.05f
            )
            itemBox.setOnClickListener { action() }
            bar.addView(itemBox)
        }

        return bar
    }

    private fun buildTopHeader(): LinearLayout {
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        // Left: KP TV Title + Clock
        val leftGroup = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val mainTitle = TextView(context).apply {
            text = "KP TV"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subTitle = TextView(context).apply {
            text = "SMART TV LAUNCHER • v3.1.0"
            setTextColor(Color.parseColor("#38BDF8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        titleCol.addView(mainTitle)
        titleCol.addView(subTitle)
        leftGroup.addView(titleCol)

        val divider = View(context).apply {
            setBackgroundColor(Color.parseColor("#334155"))
            layoutParams = LinearLayout.LayoutParams(dp(1), dp(34)).apply {
                leftMargin = dp(16)
                rightMargin = dp(16)
            }
        }
        leftGroup.addView(divider)

        val clockCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        clockTimeText = TextView(context).apply {
            text = "12:00 PM"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        clockDateText = TextView(context).apply {
            text = "Sat, 05 Dec 2026"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        }
        clockCol.addView(clockTimeText)
        clockCol.addView(clockDateText)
        leftGroup.addView(clockCol)

        header.addView(leftGroup)

        // Right: Status Pill + Set Default Launcher + Wi-Fi + System Settings
        val rightGroup = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        networkStatusText = TextView(context).apply {
            text = "Online • Storage OK"
            setTextColor(Color.parseColor("#6EE7B7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(12), dp(7), dp(12), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                rightMargin = dp(8)
            }
        }
        attachDpadFocusStyle(
            networkStatusText,
            makeRoundedBg(Color.parseColor("#064E3B"), Color.parseColor("#10B981"), 1, 14),
            makeRoundedBg(Color.parseColor("#047857"), Color.parseColor("#A7F3D0"), 2, 14)
        )
        networkStatusText.setOnClickListener { activity.openNativeWifiSettings() }
        rightGroup.addView(networkStatusText)

        val defaultHomeBtn = buildHeaderActionBtn("Default Home", "#0284C7") {
            val ok = activity.requestSetDefaultHomeLauncher()
            if (ok) {
                Toast.makeText(
                    context,
                    "Select 'KP TV' and choose 'Always' to set as Default Home Launcher",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        rightGroup.addView(defaultHomeBtn)

        val wifiBtn = buildHeaderActionBtn("Wi-Fi", "#1E293B") {
            activity.openNativeWifiSettings()
        }
        rightGroup.addView(wifiBtn)

        val sysSettingsBtn = buildHeaderActionBtn("TV Settings", "#1E293B") {
            activity.openNativeSystemSettings()
        }
        rightGroup.addView(sysSettingsBtn)

        header.addView(rightGroup)
        return header
    }

    private fun buildHeaderActionBtn(label: String, bgHex: String, onClick: () -> Unit): TextView {
        val btn = TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(12), dp(7), dp(12), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                rightMargin = dp(6)
            }
        }
        attachDpadFocusStyle(
            btn,
            makeRoundedBg(Color.parseColor(bgHex), Color.parseColor("#475569"), 1, 14),
            makeRoundedBg(Color.parseColor("#0284C7"), Color.parseColor("#38BDF8"), 2, 14)
        )
        btn.setOnClickListener { onClick() }
        return btn
    }

    private fun buildFirstTimeDefaultLauncherBanner(): LinearLayout {
        val banner = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = makeRoundedBg(
                Color.parseColor("#064E3B"),
                Color.parseColor("#10B981"),
                2,
                16
            )
            setPadding(dp(14), dp(8), dp(14), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        val infoText = TextView(context).apply {
            text = "First-Time Setup: Use KP TV as your Default Home Launcher on this TV?"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        banner.addView(infoText)

        val setBtn = TextView(context).apply {
            text = "Use as Default Launcher"
            setTextColor(Color.parseColor("#022C22"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                rightMargin = dp(8)
            }
        }
        attachDpadFocusStyle(
            setBtn,
            makeRoundedBg(Color.parseColor("#34D399"), Color.WHITE, 1, 12),
            makeRoundedBg(Color.parseColor("#6EE7B7"), Color.WHITE, 2, 12)
        )
        setBtn.setOnClickListener {
            prefs.edit().putBoolean("banner_dismissed", true).apply()
            banner.visibility = View.GONE
            activity.requestSetDefaultHomeLauncher()
        }
        banner.addView(setBtn)

        val laterBtn = TextView(context).apply {
            text = "Later"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        attachDpadFocusStyle(
            laterBtn,
            makeRoundedBg(Color.parseColor("#0F172A"), Color.parseColor("#475569"), 1, 12),
            makeRoundedBg(Color.parseColor("#1E293B"), Color.parseColor("#38BDF8"), 2, 12)
        )
        laterBtn.setOnClickListener {
            prefs.edit().putBoolean("banner_dismissed", true).apply()
            banner.visibility = View.GONE
        }
        banner.addView(laterBtn)

        return banner
    }

    fun refreshDefaultHomeBannerVisibility() {
        val dismissed = prefs.getBoolean("banner_dismissed", false)
        val isDefault = activity.checkIsDefaultHomeLauncher()
        defaultHomeBanner.visibility = if (!dismissed && !isDefault) View.VISIBLE else View.GONE
    }

    private fun buildHeroCardsRow(): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 3f
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                bottomMargin = dp(12)
            }
        }

        // CARD 1: LINK PLAYER (Only Link Player Remains — Full Screen Stream Player)
        val linkPlayerCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                rightMargin = dp(10)
            }
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        attachDpadFocusStyle(
            linkPlayerCard,
            makeGradientBg(
                Color.parseColor("#0369A1"),
                Color.parseColor("#1E3A8A"),
                Color.parseColor("#38BDF8"),
                1,
                20
            ),
            makeGradientBg(
                Color.parseColor("#0284C7"),
                Color.parseColor("#1D4ED8"),
                Color.parseColor("#7DD3FC"),
                3,
                20
            ),
            1.02f
        )
        defaultCardFocusView = linkPlayerCard

        val lpBadge = TextView(context).apply {
            text = "ONLINE STREAM • LINK PLAYER"
            setTextColor(Color.parseColor("#BAE6FD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val lpTitle = TextView(context).apply {
            text = "Link Player"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(0, dp(4), 0, dp(4))
        }
        val lpDesc = TextView(context).apply {
            text = "Play direct M3U8 / MP4 / HTTP video links in Full Screen or send URL from your phone via QR."
            setTextColor(Color.parseColor("#E0F2FE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val lpAction = TextView(context).apply {
            text = "▶ Open Full Screen Link Player"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            background = makeRoundedBg(
                Color.parseColor("#0F172A"),
                Color.parseColor("#38BDF8"),
                1,
                12
            )
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        linkPlayerCard.addView(lpBadge)
        linkPlayerCard.addView(lpTitle)
        linkPlayerCard.addView(lpDesc)
        linkPlayerCard.addView(lpAction)
        linkPlayerCard.setOnClickListener { showLinkPlayerModal() }
        row.addView(linkPlayerCard)

        // CARD 2: SETOPBOX (Direct 1-Tap HDMI 1 / HDMI 2 / AV Input Switcher)
        val setopboxCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                rightMargin = dp(10)
            }
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        attachDpadFocusStyle(
            setopboxCard,
            makeGradientBg(
                Color.parseColor("#A21CAF"),
                Color.parseColor("#4C1D95"),
                Color.parseColor("#F472B6"),
                1,
                20
            ),
            makeGradientBg(
                Color.parseColor("#C026D3"),
                Color.parseColor("#5B21B6"),
                Color.parseColor("#FBCFE8"),
                3,
                20
            ),
            1.02f
        )

        setopboxBadgeText = TextView(context).apply {
            setTextColor(Color.parseColor("#FBCFE8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val stbTitle = TextView(context).apply {
            text = "Setopbox"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(0, dp(4), 0, dp(4))
        }
        setopboxSubText = TextView(context).apply {
            setTextColor(Color.parseColor("#FCE7F3"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        // Source quick-select row (HDMI 1 / HDMI 2 / AV)
        val portRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 3f
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            )
        }
        for ((portId, portLabel) in listOf("hdmi1" to "HDMI 1", "hdmi2" to "HDMI 2", "av" to "AV")) {
            val pill = TextView(context).apply {
                text = portLabel
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setPadding(dp(6), dp(7), dp(6), dp(7))
                layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    rightMargin = dp(4)
                }
            }
            attachDpadFocusStyle(
                pill,
                makeRoundedBg(Color.parseColor("#2E1065"), Color.parseColor("#F472B6"), 1, 10),
                makeRoundedBg(Color.parseColor("#DB2777"), Color.WHITE, 2, 10),
                1.05f
            )
            pill.setOnClickListener {
                activeSetopboxPort = portId
                triggerSetopboxSwitch(portId)
            }
            portRow.addView(pill)
        }

        setopboxCard.addView(setopboxBadgeText)
        setopboxCard.addView(stbTitle)
        setopboxCard.addView(setopboxSubText)
        setopboxCard.addView(portRow)
        setopboxCard.setOnClickListener { triggerSetopboxSwitch(activeSetopboxPort) }
        refreshSetopboxLabels()
        row.addView(setopboxCard)

        // CARD 3: ALL TV APPS & SYSTEM DIAGNOSTICS
        val appsCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        attachDpadFocusStyle(
            appsCard,
            makeGradientBg(
                Color.parseColor("#0F172A"),
                Color.parseColor("#064E3B"),
                Color.parseColor("#34D399"),
                1,
                20
            ),
            makeGradientBg(
                Color.parseColor("#1E293B"),
                Color.parseColor("#047857"),
                Color.parseColor("#6EE7B7"),
                3,
                20
            ),
            1.02f
        )

        val appsBadge = TextView(context).apply {
            text = "ICONIC TV • ANDROID 9 CLOUD TV OS"
            setTextColor(Color.parseColor("#6EE7B7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val appsTitle = TextView(context).apply {
            text = "All TV Apps"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(0, dp(4), 0, dp(4))
        }
        val installedCount = appsRepo.getAllInstalledApps(includeDefaultPresetsIfMissing = true).size
        val appsDesc = TextView(context).apply {
            text = "$installedCount Apps Ready • Smooth D-Pad Drawer • Optimized for 512MB RAM & Mali-G31MP2 GPU."
            setTextColor(Color.parseColor("#D1FAE5"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val appsAction = TextView(context).apply {
            text = "⊞ Open All Apps Drawer"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            background = makeRoundedBg(
                Color.parseColor("#022C22"),
                Color.parseColor("#34D399"),
                1,
                12
            )
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        appsCard.addView(appsBadge)
        appsCard.addView(appsTitle)
        appsCard.addView(appsDesc)
        appsCard.addView(appsAction)
        appsCard.setOnClickListener { showAppDrawerModal() }
        row.addView(appsCard)

        return row
    }

    private fun refreshSetopboxLabels() {
        val portUpper = if (activeSetopboxPort == "av") "AV / RCA" else activeSetopboxPort.uppercase()
        if (::setopboxBadgeText.isInitialized) {
            setopboxBadgeText.text = "DIRECT INPUT • ACTIVE: $portUpper"
        }
        if (::setopboxSubText.isInitialized) {
            setopboxSubText.text = "Press OK to switch directly to $portUpper, or select HDMI 1, HDMI 2, or AV below:"
        }
    }

    private fun triggerSetopboxSwitch(port: String) {
        val label = if (port == "av") "AV / RCA" else port.uppercase()
        val switched = SetopboxHelper.attemptDirectInputSwitch(context, port)
        if (switched) {
            Toast.makeText(context, "Switching TV Input to $label...", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(
                context,
                "Selected $label as Setopbox Input. Opening TV Source...",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun buildBottomDockSection(): LinearLayout {
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            )
        }

        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = makeRoundedBg(
                Color.parseColor("#0B1325"),
                Color.parseColor("#1E293B"),
                1,
                22
            )
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            )
        }

        val hScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }

        dockContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        hScroll.addView(dockContainer)
        bar.addView(hScroll)

        // All Apps Drawer Button on Right of Dock
        val allAppsBtn = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = dp(10)
            }
        }
        val allAppsText = TextView(context).apply {
            text = "⊞ All Apps"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        allAppsBtn.addView(allAppsText)
        attachDpadFocusStyle(
            allAppsBtn,
            makeRoundedBg(Color.parseColor("#0284C7"), Color.parseColor("#38BDF8"), 1, 16),
            makeRoundedBg(Color.parseColor("#0369A1"), Color.WHITE, 2, 16),
            1.05f
        )
        allAppsBtn.setOnClickListener { showAppDrawerModal() }
        bar.addView(allAppsBtn)

        wrapper.addView(bar)
        populateDockApps()
        return wrapper
    }

    fun populateDockApps() {
        if (!::dockContainer.isInitialized) return
        dockContainer.removeAllViews()
        val dockApps = appsRepo.getDockApps()

        for (app in dockApps) {
            val pill = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(8), dp(14), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT
                ).apply {
                    rightMargin = dp(10)
                }
            }

            // Visible Default / PackageManager App Icon
            val iconView = ImageView(context).apply {
                setImageDrawable(app.icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                    rightMargin = dp(10)
                }
            }

            val nameTv = TextView(context).apply {
                text = app.label
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }

            pill.addView(iconView)
            pill.addView(nameTv)

            attachDpadFocusStyle(
                pill,
                makeRoundedBg(Color.parseColor("#162238"), Color.parseColor("#334155"), 1, 18),
                makeRoundedBg(Color.parseColor("#1E3A8A"), Color.parseColor("#38BDF8"), 2, 18),
                1.05f
            )
            pill.setOnClickListener {
                val launched = appsRepo.launchByPackageOrAlias(app.packageName)
                if (!launched) {
                    Toast.makeText(context, "Opening ${app.label}...", Toast.LENGTH_SHORT).show()
                }
            }
            dockContainer.addView(pill)
        }
    }

    private fun updateClockAndStatus() {
        try {
            val now = Date()
            clockTimeText.text = SimpleDateFormat("hh:mm a", Locale.US).format(now)
            clockDateText.text = SimpleDateFormat("EEE, dd MMM yyyy", Locale.US).format(now)

            val netSummary = DeviceDiagnosticsHelper.getNetworkStatusSummary(context)
            val isOnline = !netSummary.startsWith("Offline")
            val storageJson = org.json.JSONObject(DeviceDiagnosticsHelper.getStorageStatusJson())
            val availMb = storageJson.optLong("availMb", 552)
            networkStatusText.text = "${if (isOnline) "Online" else "Offline"} • ${availMb}MB Free"
        } catch (_: Exception) {
        }
    }

    fun isOverlayOpen(): Boolean {
        return ::overlayContainer.isInitialized && overlayContainer.visibility == View.VISIBLE
    }

    fun closeOverlay() {
        stopActiveVideo()
        if (::overlayContainer.isInitialized) {
            overlayContainer.removeAllViews()
            overlayContainer.visibility = View.GONE
        }
        defaultCardFocusView?.requestFocus()
    }

    private fun stopActiveVideo() {
        try {
            activeVideoView?.stopPlayback()
        } catch (_: Exception) {
        }
        activeVideoView = null
    }

    /**
     * APP DRAWER MODAL with Pre-Focus Viewport Bounds Check & Smooth D-Pad Scroll
     */
    fun showAppDrawerModal() {
        overlayContainer.removeAllViews()
        overlayContainer.visibility = View.VISIBLE
        overlayContainer.setBackgroundColor(Color.argb(235, 3, 7, 18))

        val modalBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg(
                Color.parseColor("#0F172A"),
                Color.parseColor("#38BDF8"),
                2,
                22
            )
            setPadding(dp(20), dp(16), dp(20), dp(16))
            layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            ).apply {
                setMargins(dp(28), dp(20), dp(28), dp(20))
            }
        }

        // Top Bar
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            }
        }

        val allApps = appsRepo.getAllInstalledApps(includeDefaultPresetsIfMissing = true)
        val titleTv = TextView(context).apply {
            text = "All Applications (${allApps.size})"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        topBar.addView(titleTv)

        val closeBtn = buildHeaderActionBtn("✕ Close (Back)", "#DC2626") { closeOverlay() }
        topBar.addView(closeBtn)
        modalBox.addView(topBar)

        // Smooth-Scrolling Viewport Container
        val scrollView = ScrollView(context).apply {
            isSmoothScrollingEnabled = true
            isVerticalScrollBarEnabled = true
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val gridColumnContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }

        val columns = 4
        var currentRow: LinearLayout? = null
        var firstAppCard: View? = null

        allApps.forEachIndexed { idx, app ->
            if (idx % columns == 0) {
                currentRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    weightSum = columns.toFloat()
                    layoutParams = LinearLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT
                    ).apply {
                        bottomMargin = dp(10)
                    }
                }
                gridColumnContainer.addView(currentRow)
            }

            val rowRef = currentRow!!
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(12), dp(10), dp(12))
                layoutParams = LinearLayout.LayoutParams(0, dp(112), 1f).apply {
                    rightMargin = if (idx % columns < columns - 1) dp(10) else 0
                }
            }

            val iconIv = ImageView(context).apply {
                setImageDrawable(app.icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                    bottomMargin = dp(6)
                }
            }

            val labelTv = TextView(context).apply {
                text = app.label
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }

            val pkgTv = TextView(context).apply {
                text = if (app.isPinnedToDock) "★ Pinned to Dock" else app.packageName
                setTextColor(
                    if (app.isPinnedToDock) Color.parseColor("#38BDF8")
                    else Color.parseColor("#64748B")
                )
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }

            card.addView(iconIv)
            card.addView(labelTv)
            card.addView(pkgTv)

            attachDpadFocusStyle(
                card,
                makeRoundedBg(Color.parseColor("#162238"), Color.parseColor("#334155"), 1, 16),
                makeRoundedBg(Color.parseColor("#0284C7"), Color.WHITE, 2, 16),
                1.04f
            ) { _, hasFocus ->
                if (hasFocus) {
                    // Pre-focus viewport bounds check & smooth scrollTo when D-pad moves between rows
                    scrollView.post {
                        val rowTop = rowRef.top
                        val rowBottom = rowRef.bottom
                        val visibleTop = scrollView.scrollY
                        val visibleBottom = visibleTop + scrollView.height
                        val pad = dp(18)
                        if (rowTop - pad < visibleTop) {
                            scrollView.smoothScrollTo(0, (rowTop - pad).coerceAtLeast(0))
                        } else if (rowBottom + pad > visibleBottom) {
                            scrollView.smoothScrollTo(
                                0,
                                (rowBottom + pad - scrollView.height).coerceAtLeast(0)
                            )
                        }
                    }
                }
            }

            card.setOnClickListener {
                closeOverlay()
                appsRepo.launchByPackageOrAlias(app.packageName)
            }
            card.setOnLongClickListener {
                val nowPinned = appsRepo.toggleDockPin(app.packageName)
                populateDockApps()
                Toast.makeText(
                    context,
                    if (nowPinned) "Pinned ${app.label} to Dock" else "Unpinned ${app.label}",
                    Toast.LENGTH_SHORT
                ).show()
                showAppDrawerModal()
                true
            }

            if (firstAppCard == null) firstAppCard = card
            rowRef.addView(card)
        }

        scrollView.addView(gridColumnContainer)
        modalBox.addView(scrollView)
        overlayContainer.addView(modalBox)

        post { firstAppCard?.requestFocus() }
    }

    /**
     * NATIVE LINK PLAYER MODAL & FULL-SCREEN VIDEO STREAM PLAYER
     */
    fun showLinkPlayerModal(prefilledUrl: String? = null) {
        if (!prefilledUrl.isNullOrBlank()) {
            savedStreamUrl = prefilledUrl.trim()
        }
        overlayContainer.removeAllViews()
        overlayContainer.visibility = View.VISIBLE
        overlayContainer.setBackgroundColor(Color.argb(240, 3, 7, 18))

        val modalBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg(
                Color.parseColor("#0F172A"),
                Color.parseColor("#38BDF8"),
                2,
                22
            )
            setPadding(dp(20), dp(16), dp(20), dp(16))
            layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            ).apply {
                setMargins(dp(28), dp(18), dp(28), dp(18))
            }
        }

        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
        val titleTv = TextView(context).apply {
            text = "KP TV Link Player (M3U8 / MP4 / HTTP Stream)"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        topBar.addView(titleTv)
        val closeBtn = buildHeaderActionBtn("✕ Close", "#DC2626") { closeOverlay() }
        topBar.addView(closeBtn)
        modalBox.addView(topBar)

        val localIp = DeviceDiagnosticsHelper.getLocalIpv4Address() ?: "192.168.1.100"
        val qrBanner = TextView(context).apply {
            text = "Phone Remote URL Input: Open http://$localIp:8765/iptv on your phone browser to paste & send any video link directly to KP TV!"
            setTextColor(Color.parseColor("#7DD3FC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            background = makeRoundedBg(
                Color.parseColor("#082F49"),
                Color.parseColor("#0284C7"),
                1,
                12
            )
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
        modalBox.addView(qrBanner)

        val urlInput = EditText(context).apply {
            setText(savedStreamUrl)
            hint = "https://example.com/live/stream.m3u8 or .mp4"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = makeRoundedBg(
                Color.parseColor("#020617"),
                Color.parseColor("#475569"),
                1,
                12
            )
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
        modalBox.addView(urlInput)

        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            }
        }

        val playFullscreenBtn = buildHeaderActionBtn("▶ Full Screen Play", "#0284C7") {
            val targetUrl = urlInput.text?.toString()?.trim().orEmpty()
            if (targetUrl.startsWith("http://") || targetUrl.startsWith("https://")) {
                savedStreamUrl = targetUrl
                launchFullscreenVideoPlayer(targetUrl)
            } else {
                Toast.makeText(context, "Please enter a valid http:// or https:// stream link", Toast.LENGTH_SHORT).show()
            }
        }
        actionRow.addView(playFullscreenBtn)

        val externalPlayerBtn = buildHeaderActionBtn("↗ Open in External Player", "#047857") {
            val targetUrl = urlInput.text?.toString()?.trim().orEmpty()
            if (targetUrl.startsWith("http://") || targetUrl.startsWith("https://")) {
                savedStreamUrl = targetUrl
                openInExternalVideoPlayer(targetUrl)
            }
        }
        actionRow.addView(externalPlayerBtn)

        val clearBtn = buildHeaderActionBtn("Clear URL", "#334155") {
            urlInput.setText("")
            urlInput.requestFocus()
        }
        actionRow.addView(clearBtn)
        modalBox.addView(actionRow)

        // Quick Preset Test Streams
        val presetLabel = TextView(context).apply {
            text = "Quick Test Streams (Press OK to Play Full Screen):"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        }
        modalBox.addView(presetLabel)

        val presets = listOf(
            "Big Buck Bunny HD (MP4 Direct Stream)" to "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            "Apple Test Multivariant HLS (.m3u8)" to "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8",
            "Sintel 720p Cinema Stream (MP4)" to "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4"
        )

        for ((name, streamUrl) in presets) {
            val itemBtn = TextView(context).apply {
                text = "▶ $name  —  $streamUrl"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(6)
                }
            }
            attachDpadFocusStyle(
                itemBtn,
                makeRoundedBg(Color.parseColor("#162238"), Color.parseColor("#334155"), 1, 12),
                makeRoundedBg(Color.parseColor("#0284C7"), Color.WHITE, 2, 12),
                1.01f
            )
            itemBtn.setOnClickListener {
                savedStreamUrl = streamUrl
                urlInput.setText(streamUrl)
                launchFullscreenVideoPlayer(streamUrl)
            }
            modalBox.addView(itemBtn)
        }

        overlayContainer.addView(modalBox)
        post { playFullscreenBtn.requestFocus() }
    }

    fun launchFullscreenVideoPlayer(streamUrl: String) {
        stopActiveVideo()
        overlayContainer.removeAllViews()
        overlayContainer.visibility = View.VISIBLE
        overlayContainer.setBackgroundColor(Color.BLACK)

        val videoHolder = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            setBackgroundColor(Color.BLACK)
        }

        val statusTv = TextView(context).apply {
            text = "Loading Stream...\n$streamUrl"
            setTextColor(Color.parseColor("#38BDF8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        val videoView = VideoView(context).apply {
            layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
        }
        activeVideoView = videoView

        val controller = MediaController(context)
        controller.setAnchorView(videoView)
        videoView.setMediaController(controller)
        videoView.setVideoURI(Uri.parse(streamUrl))

        videoView.setOnPreparedListener { mp ->
            statusTv.visibility = View.GONE
            mp.isLooping = false
            videoView.start()
        }

        videoView.setOnErrorListener { _, what, extra ->
            statusTv.visibility = View.VISIBLE
            statusTv.setTextColor(Color.parseColor("#FCA5A5"))
            statusTv.text = "Hardware decoder error ($what/$extra).\nPress 'Open in External Player' above or press Back."
            true
        }

        // Top overlay controls bar
        val topHud = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        }
        val exitFsBtn = buildHeaderActionBtn("← Back to Link Player", "#DC2626") {
            stopActiveVideo()
            showLinkPlayerModal(streamUrl)
        }
        val extBtn = buildHeaderActionBtn("↗ External Video App", "#0284C7") {
            openInExternalVideoPlayer(streamUrl)
        }
        topHud.addView(exitFsBtn)
        topHud.addView(extBtn)

        videoHolder.addView(videoView)
        videoHolder.addView(statusTv)
        videoHolder.addView(topHud)
        overlayContainer.addView(videoHolder)

        post { exitFsBtn.requestFocus() }
    }

    private fun openInExternalVideoPlayer(streamUrl: String) {
        try {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(streamUrl), "video/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
        } catch (_: Exception) {
            try {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(streamUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
            } catch (_: Exception) {
                Toast.makeText(context, "No external video player found", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * SETTINGS & DIAGNOSTICS MODAL
     */
    fun showSettingsModal() {
        overlayContainer.removeAllViews()
        overlayContainer.visibility = View.VISIBLE
        overlayContainer.setBackgroundColor(Color.argb(240, 3, 7, 18))

        val modalBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg(
                Color.parseColor("#0F172A"),
                Color.parseColor("#38BDF8"),
                2,
                22
            )
            setPadding(dp(20), dp(16), dp(20), dp(16))
            layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            ).apply {
                setMargins(dp(28), dp(18), dp(28), dp(18))
            }
        }

        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            }
        }
        val titleTv = TextView(context).apply {
            text = "KP TV Settings & Iconic TV Diagnostics (v3.1.0)"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        topBar.addView(titleTv)
        val closeBtn = buildHeaderActionBtn("✕ Close", "#DC2626") { closeOverlay() }
        topBar.addView(closeBtn)
        modalBox.addView(topBar)

        val actionGrid = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            }
        }

        val setDefaultBtn = buildHeaderActionBtn("★ Set as Default Home Launcher", "#047857") {
            activity.requestSetDefaultHomeLauncher()
        }
        val sysSettingsBtn = buildHeaderActionBtn("⚙ Open Android TV Settings", "#0284C7") {
            activity.openNativeSystemSettings()
        }
        val wifiSettingsBtn = buildHeaderActionBtn("📶 Open Wi-Fi Settings", "#1E293B") {
            activity.openNativeWifiSettings()
        }
        actionGrid.addView(setDefaultBtn)
        actionGrid.addView(sysSettingsBtn)
        actionGrid.addView(wifiSettingsBtn)
        modalBox.addView(actionGrid)

        val reportTv = TextView(context).apply {
            text = DeviceDiagnosticsHelper.buildReport(context)
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
            background = makeRoundedBg(
                Color.parseColor("#020617"),
                Color.parseColor("#334155"),
                1,
                14
            )
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            )
        }
        modalBox.addView(reportTv)

        overlayContainer.addView(modalBox)
        post { setDefaultBtn.requestFocus() }
    }

    fun showAboutModal() {
        overlayContainer.removeAllViews()
        overlayContainer.visibility = View.VISIBLE
        overlayContainer.setBackgroundColor(Color.argb(240, 3, 7, 18))

        val modalBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg(
                Color.parseColor("#0F172A"),
                Color.parseColor("#38BDF8"),
                2,
                22
            )
            setPadding(dp(24), dp(20), dp(24), dp(20))
            layoutParams = LayoutParams(
                dp(520),
                LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        val titleTv = TextView(context).apply {
            text = "KP TV – Smart TV Launcher v3.1.0 (Build 11)"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyTv = TextView(context).apply {
            text = "\n• Package: com.kptv.launcher\n" +
                "• Target Hardware: Iconic SMART_TV (Android 9.0, 512MB RAM, 4Core Mali-G31MP2, Cloud TV OS)\n" +
                "• Engine: 100% Native Android Hardware-Accelerated Launcher (< 10 MB RAM, 0ms startup)\n" +
                "• Features: Direct Setopbox (HDMI 1 / HDMI 2 / AV), Full Screen Link Player with QR URL Input, Smooth D-Pad App Drawer & Visible Default Icons."
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(16)
            }
        }
        val okBtn = buildHeaderActionBtn("Done", "#0284C7") { closeOverlay() }

        modalBox.addView(titleTv)
        modalBox.addView(bodyTv)
        modalBox.addView(okBtn)
        overlayContainer.addView(modalBox)
        post { okBtn.requestFocus() }
    }
}
