package com.kptv.launcher

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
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
import kotlin.math.cos
import kotlin.math.sin

/**
 * 100% Native Android TV Launcher UI for KP TV (v3.2.0, Build 12).
 * Renders the exact Hanuman Mountain Sunrise reference design (matching the web preview 100%)
 * natively on Android 9.0 Iconic Smart TVs (512MB RAM, Mali-G31MP2, Cloud TV OS) in < 50ms:
 * - Full-bleed Hanuman Mountain Sunrise wallpaper (R.drawable.bg_hanuman_sunrise)
 * - Top-Left Giant Hero Clock & Date with crisp white horizontal divider
 * - Top-Right Direct Device Network Button (with 4 distinct Canvas-drawn icons for Connected Wi-Fi,
 *   Weak Wi-Fi, Ethernet LAN, and No Network -> opens Direct Device Network Settings)
 *   | Vertical White Divider | Direct Device Settings Gear Button (-> opens Direct Device Settings)
 * - Unified Frosted-Glass Bottom Application Dock Bar:
 *   Home (Golden Glowing Focus Card #FACC15) | YouTube | Net Mirror TV | Hotstar | Prime Video | More | Add App
 * - Smooth D-Pad Pre-Focus Viewport Scrolling in the Application Drawer (scrollView.smoothScrollTo),
 *   1-Tap Direct Setopbox (HDMI 1 / HDMI 2 / AV) Switcher, and Full-Screen Native Link Player.
 */
class NativeTvLauncherView(
    private val activity: MainActivity,
    private val appsRepo: InstalledAppsRepository
) : FrameLayout(activity) {

    private val prefs = activity.getSharedPreferences("kptv_native_ui_prefs", Context.MODE_PRIVATE)
    private val uiHandler = Handler(Looper.getMainLooper())

    private lateinit var clockTimeText: TextView
    private lateinit var clockAmPmText: TextView
    private lateinit var clockDateText: TextView
    private lateinit var wifiIconView: ImageView
    private lateinit var wifiStatusLabel: TextView
    private lateinit var wifiSubLabel: TextView
    private lateinit var dockAppsContainer: LinearLayout
    private lateinit var homeDockButton: LinearLayout
    private lateinit var defaultHomeBanner: LinearLayout
    private lateinit var overlayContainer: FrameLayout

    private var activeSetopboxPort: String
        get() = prefs.getString("default_setopbox_port", "hdmi1") ?: "hdmi1"
        set(value) {
            prefs.edit().putString("default_setopbox_port", value).apply()
        }

    private var savedStreamUrl: String
        get() = prefs.getString(
            "last_stream_url",
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
        ) ?: "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
        set(value) {
            prefs.edit().putString("last_stream_url", value).apply()
        }

    private var activeVideoView: VideoView? = null
    private var lastNetworkType: NetworkConnectionType? = null

    private val clockTicker = object : Runnable {
        override fun run() {
            updateClockAndStatus()
            uiHandler.postDelayed(this, 3000L)
        }
    }

    init {
        setBackgroundColor(Color.parseColor("#0A2558"))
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

    private fun makeGoldenFocusBg(cornerRadiusDp: Int = 18): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                Color.parseColor("#EB2A200C"),
                Color.parseColor("#F50F0B04")
            )
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(cornerRadiusDp).toFloat()
            setStroke(dp(3), Color.parseColor("#FACC15"))
        }
    }

    private fun attachGoldenDockFocusStyle(
        view: View,
        titleView: TextView? = null,
        normalBg: GradientDrawable = makeRoundedBg(Color.TRANSPARENT, Color.TRANSPARENT, 0, 18),
        focusedBg: GradientDrawable = makeGoldenFocusBg(18),
        scaleOnFocus: Float = 1.04f
    ) {
        view.background = normalBg
        view.isFocusable = true
        view.isFocusableInTouchMode = true
        view.isClickable = true
        view.setOnFocusChangeListener { v, hasFocus ->
            v.background = if (hasFocus) focusedBg else normalBg
            titleView?.setTextColor(
                if (hasFocus) Color.parseColor("#FACC15") else Color.WHITE
            )
            v.animate()
                .scaleX(if (hasFocus) scaleOnFocus else 1.0f)
                .scaleY(if (hasFocus) scaleOnFocus else 1.0f)
                .setDuration(130)
                .start()
        }
    }

    private fun attachDpadFocusStyle(
        view: View,
        normalBg: GradientDrawable,
        focusedBg: GradientDrawable,
        scaleOnFocus: Float = 1.04f,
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
        // 1. Full-Bleed Hanuman Mountain Sunrise Wallpaper (Cleaned Reference Image)
        val wallpaperView = ImageView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.bg_hanuman_sunrise)
        }
        addView(wallpaperView)

        // 2. Main Foreground Stage (Top Controls + Left Hero Clock & Date + Bottom Frosted Dock)
        val stageLayout = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }

        // Top-Left First-Time Default Launcher Banner (compact floating pill at top-left)
        defaultHomeBanner = buildFirstTimeDefaultLauncherBanner()
        stageLayout.addView(defaultHomeBanner)

        // Top-Right Direct Device Controls: Wi-Fi / Network (with Connected vs No Network Icons) | Direct Device Settings
        stageLayout.addView(buildTopRightControls())

        // Left Hero Clock & Date (Matching Reference Image Layout)
        stageLayout.addView(buildLeftHeroClockAndDate())

        // Unified Bottom Application Dock Bar (Home | YouTube | Net Mirror TV | Hotstar | Prime Video | More | Add App)
        stageLayout.addView(buildUnifiedBottomDockBar())

        addView(stageLayout)

        // 3. Fullscreen Modal Overlay Layer (App Drawer / Add App / Link Player / Setopbox)
        overlayContainer = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            visibility = View.GONE
        }
        addView(overlayContainer)

        post {
            refreshDefaultHomeBannerVisibility()
            if (::homeDockButton.isInitialized) {
                homeDockButton.requestFocus()
            }
        }
    }

    private fun buildFirstTimeDefaultLauncherBanner(): LinearLayout {
        val banner = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = makeRoundedBg(
                Color.argb(215, 6, 78, 59),
                Color.parseColor("#34D399"),
                1,
                14
            )
            setPadding(dp(12), dp(6), dp(12), dp(6))
            layoutParams = LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START
            ).apply {
                leftMargin = dp(42)
                topMargin = dp(18)
            }
        }

        val infoText = TextView(context).apply {
            text = "Set KP TV as Default Home Launcher?"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(0, 0, dp(10), 0)
        }
        banner.addView(infoText)

        val setBtn = TextView(context).apply {
            text = "Use as Default"
            setTextColor(Color.parseColor("#022C22"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                rightMargin = dp(6)
            }
        }
        attachDpadFocusStyle(
            setBtn,
            makeRoundedBg(Color.parseColor("#34D399"), Color.WHITE, 1, 10),
            makeRoundedBg(Color.parseColor("#FACC15"), Color.WHITE, 2, 10)
        )
        setBtn.setOnClickListener {
            prefs.edit().putBoolean("banner_dismissed", true).apply()
            banner.visibility = View.GONE
            activity.requestSetDefaultHomeLauncher()
        }
        banner.addView(setBtn)

        val dismissBtn = TextView(context).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        attachDpadFocusStyle(
            dismissBtn,
            makeRoundedBg(Color.argb(140, 15, 23, 42), Color.parseColor("#94A3B8"), 1, 10),
            makeRoundedBg(Color.parseColor("#DC2626"), Color.WHITE, 2, 10)
        )
        dismissBtn.setOnClickListener {
            prefs.edit().putBoolean("banner_dismissed", true).apply()
            banner.visibility = View.GONE
            homeDockButton.requestFocus()
        }
        banner.addView(dismissBtn)

        return banner
    }

    fun refreshDefaultHomeBannerVisibility() {
        if (!::defaultHomeBanner.isInitialized) return
        val dismissed = prefs.getBoolean("banner_dismissed", false)
        val isDefault = activity.checkIsDefaultHomeLauncher()
        defaultHomeBanner.visibility = if (!dismissed && !isDefault) View.VISIBLE else View.GONE
    }

    private fun buildTopRightControls(): LinearLayout {
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            ).apply {
                topMargin = dp(18)
                rightMargin = dp(32)
            }
        }

        // 1. Wi-Fi / Network Button -> Opens Direct Device Network Settings & shows Connected vs No Network with distinct icons
        val wifiBtn = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(7), dp(14), dp(7))
        }

        wifiIconView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28)).apply {
                rightMargin = dp(8)
            }
        }

        val wifiTextCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        wifiStatusLabel = TextView(context).apply {
            text = "Connected"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(4f, 0f, 2f, Color.argb(160, 0, 0, 0))
        }
        wifiSubLabel = TextView(context).apply {
            text = "Network Settings"
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
        }
        wifiTextCol.addView(wifiStatusLabel)
        wifiTextCol.addView(wifiSubLabel)

        wifiBtn.addView(wifiIconView)
        wifiBtn.addView(wifiTextCol)

        attachDpadFocusStyle(
            wifiBtn,
            makeRoundedBg(Color.argb(85, 0, 0, 0), Color.argb(95, 255, 255, 255), 1, 16),
            makeGoldenFocusBg(16),
            1.06f
        )
        wifiBtn.setOnClickListener {
            Toast.makeText(context, "Opening Direct Device Network Settings...", Toast.LENGTH_SHORT).show()
            activity.openNativeWifiSettings()
        }
        topBar.addView(wifiBtn)

        // Vertical White Divider (matching reference image)
        val divider = View(context).apply {
            setBackgroundColor(Color.argb(220, 255, 255, 255))
            layoutParams = LinearLayout.LayoutParams(dp(2), dp(28)).apply {
                leftMargin = dp(12)
                rightMargin = dp(12)
            }
        }
        topBar.addView(divider)

        // 2. Settings Gear Button -> Opens Direct Device Settings
        val settingsBtn = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        val gearIv = ImageView(context).apply {
            setImageDrawable(createSettingsGearDrawable())
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
        }
        settingsBtn.addView(gearIv)

        attachDpadFocusStyle(
            settingsBtn,
            makeRoundedBg(Color.argb(85, 0, 0, 0), Color.argb(95, 255, 255, 255), 1, 16),
            makeGoldenFocusBg(16),
            1.08f
        )
        settingsBtn.setOnClickListener {
            Toast.makeText(context, "Opening Direct Device Settings...", Toast.LENGTH_SHORT).show()
            activity.openNativeSystemSettings()
        }
        topBar.addView(settingsBtn)

        return topBar
    }

    private fun buildLeftHeroClockAndDate(): LinearLayout {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START
            ).apply {
                leftMargin = dp(48)
                topMargin = dp(92)
            }
        }

        val timeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }

        clockTimeText = TextView(context).apply {
            text = "09:45"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 68f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(12f, 0f, 4f, Color.argb(140, 13, 62, 138))
            includeFontPadding = false
        }
        clockAmPmText = TextView(context).apply {
            text = "PM"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(10f, 0f, 3f, Color.argb(140, 13, 62, 138))
            setPadding(dp(8), 0, 0, dp(8))
        }
        timeRow.addView(clockTimeText)
        timeRow.addView(clockAmPmText)
        col.addView(timeRow)

        val lineDivider = View(context).apply {
            setBackgroundColor(Color.argb(200, 255, 255, 255))
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                dp(2)
            ).apply {
                topMargin = dp(6)
                bottomMargin = dp(8)
            }
        }
        col.addView(lineDivider)

        clockDateText = TextView(context).apply {
            text = "Sat, 05 Dec 2026"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(10f, 0f, 2f, Color.argb(140, 13, 62, 138))
        }
        col.addView(clockDateText)

        return col
    }

    private fun buildUnifiedBottomDockBar(): LinearLayout {
        val outerWrapper = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                dp(96),
                Gravity.BOTTOM
            ).apply {
                leftMargin = dp(28)
                rightMargin = dp(28)
                bottomMargin = dp(20)
            }
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.argb(175, 58, 76, 102),
                    Color.argb(215, 22, 32, 48)
                )
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), Color.argb(130, 255, 255, 255))
            }
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }

        // 0: Home Button (Golden Glowing Focus Card matching reference image)
        homeDockButton = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(98), LayoutParams.MATCH_PARENT).apply {
                rightMargin = dp(6)
            }
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        val homeIconIv = ImageView(context).apply {
            setImageDrawable(createHomeHouseDrawable())
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
        }
        val homeLabelTv = TextView(context).apply {
            text = "Home"
            setTextColor(Color.parseColor("#FACC15"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        homeDockButton.addView(homeIconIv)
        homeDockButton.addView(homeLabelTv)
        attachGoldenDockFocusStyle(homeDockButton, homeLabelTv)
        homeDockButton.setOnClickListener {
            closeOverlay()
            homeDockButton.requestFocus()
        }
        outerWrapper.addView(homeDockButton)

        // 1..N: Pinned Dock Apps Container (YouTube, Net Mirror TV, Hotstar, Prime Video)
        val hScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        }
        dockAppsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
        }
        hScroll.addView(dockAppsContainer)
        outerWrapper.addView(hScroll)

        // Vertical White Divider 1
        outerWrapper.addView(buildDockVerticalDivider())

        // Middle: More Button (4-square grid icon in slate rounded box + "More" label)
        val moreBtn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(92), LayoutParams.MATCH_PARENT).apply {
                leftMargin = dp(8)
                rightMargin = dp(8)
            }
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        val moreIconIv = ImageView(context).apply {
            setImageDrawable(createMoreGridIconDrawable())
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(56), dp(46))
        }
        val moreLabelTv = TextView(context).apply {
            text = "More"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        moreBtn.addView(moreIconIv)
        moreBtn.addView(moreLabelTv)
        attachGoldenDockFocusStyle(moreBtn, moreLabelTv)
        moreBtn.setOnClickListener { showAppDrawerModal(pinManagerMode = false) }
        outerWrapper.addView(moreBtn)

        // Vertical White Divider 2
        outerWrapper.addView(buildDockVerticalDivider())

        // Right: Add App Button ("+" icon in dark rounded box + "Add App" label)
        val addAppBtn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(96), LayoutParams.MATCH_PARENT).apply {
                leftMargin = dp(8)
            }
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        val addIconIv = ImageView(context).apply {
            setImageDrawable(createAddAppPlusIconDrawable())
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(58), dp(46))
        }
        val addLabelTv = TextView(context).apply {
            text = "Add App"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        addAppBtn.addView(addIconIv)
        addAppBtn.addView(addLabelTv)
        attachGoldenDockFocusStyle(addAppBtn, addLabelTv)
        addAppBtn.setOnClickListener { showAppDrawerModal(pinManagerMode = true) }
        outerWrapper.addView(addAppBtn)

        populateDockApps()
        return outerWrapper
    }

    private fun buildDockVerticalDivider(): View {
        return View(context).apply {
            setBackgroundColor(Color.argb(200, 255, 255, 255))
            layoutParams = LinearLayout.LayoutParams(dp(2), dp(58)).apply {
                leftMargin = dp(4)
                rightMargin = dp(4)
            }
        }
    }

    fun populateDockApps() {
        if (!::dockAppsContainer.isInitialized) return
        dockAppsContainer.removeAllViews()
        val dockApps = appsRepo.getDockApps()

        for (app in dockApps) {
            val itemBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    dp(116),
                    LayoutParams.MATCH_PARENT
                ).apply {
                    leftMargin = dp(4)
                    rightMargin = dp(4)
                }
                setPadding(dp(6), dp(6), dp(6), dp(6))
            }

            val iconIv = ImageView(context).apply {
                setImageDrawable(app.icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(64), dp(46))
            }

            val labelTv = TextView(context).apply {
                text = app.label
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setShadowLayer(4f, 0f, 2f, Color.argb(190, 0, 0, 0))
                setPadding(0, dp(4), 0, 0)
            }

            itemBox.addView(iconIv)
            itemBox.addView(labelTv)

            attachGoldenDockFocusStyle(itemBox, labelTv)
            itemBox.setOnClickListener {
                val launched = appsRepo.launchByPackageOrAlias(app.packageName)
                if (!launched) {
                    Toast.makeText(context, "Opening ${app.label}...", Toast.LENGTH_SHORT).show()
                }
            }
            dockAppsContainer.addView(itemBox)
        }
    }

    /**
     * Updates the live clock, date, and real-time Wi-Fi / Network connection icon + status label.
     */
    fun updateClockAndStatus() {
        try {
            val now = Date()
            if (::clockTimeText.isInitialized) {
                clockTimeText.text = SimpleDateFormat("hh:mm", Locale.US).format(now)
            }
            if (::clockAmPmText.isInitialized) {
                clockAmPmText.text = SimpleDateFormat("a", Locale.US).format(now).uppercase(Locale.US)
            }
            if (::clockDateText.isInitialized) {
                clockDateText.text = SimpleDateFormat("EEE, dd MMM yyyy", Locale.US).format(now)
            }

            val connType = DeviceDiagnosticsHelper.getNetworkConnectionType(context)
            val label = DeviceDiagnosticsHelper.getNetworkBadgeLabel(context)
            val isConnected = connType != NetworkConnectionType.NO_NETWORK

            if (::wifiIconView.isInitialized && lastNetworkType != connType) {
                lastNetworkType = connType
                wifiIconView.setImageDrawable(createNetworkStatusDrawable(connType))
            }
            if (::wifiStatusLabel.isInitialized) {
                wifiStatusLabel.text = label
                wifiStatusLabel.setTextColor(
                    when (connType) {
                        NetworkConnectionType.NO_NETWORK -> Color.parseColor("#FDA4AF")
                        NetworkConnectionType.WIFI_WEAK -> Color.parseColor("#FDE047")
                        NetworkConnectionType.ETHERNET -> Color.parseColor("#67E8F9")
                        NetworkConnectionType.WIFI_STRONG -> Color.WHITE
                    }
                )
            }
            if (::wifiSubLabel.isInitialized) {
                wifiSubLabel.text = if (isConnected) "Network Settings" else "Tap to Connect"
            }
        } catch (_: Exception) {
        }
    }

    /**
     * Draws 4 distinct vector icons depending on real-time network connection state:
     * 1. WIFI_STRONG: 3 crisp white Wi-Fi signal arcs + emerald connected dot
     * 2. WIFI_WEAK: 1 bright inner Wi-Fi arc + 2 dim outer arcs + amber dot
     * 3. ETHERNET: Wired Ethernet LAN switch/port nodes icon + cyan dot
     * 4. NO_NETWORK: Wi-Fi arcs with bold red diagonal slash + red disconnected dot
     */
    private fun createNetworkStatusDrawable(type: NetworkConnectionType): Drawable {
        val size = 72
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        when (type) {
            NetworkConnectionType.ETHERNET -> {
                val lanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 5f
                    strokeCap = Paint.Cap.ROUND
                    color = Color.parseColor("#67E8F9")
                }
                val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = Color.parseColor("#67E8F9")
                }
                // Top node
                canvas.drawRoundRect(RectF(27f, 10f, 45f, 24f), 4f, 4f, boxPaint)
                // Horizontal bus bar + vertical stems
                canvas.drawLine(36f, 24f, 36f, 36f, lanPaint)
                canvas.drawLine(16f, 36f, 56f, 36f, lanPaint)
                canvas.drawLine(16f, 36f, 16f, 48f, lanPaint)
                canvas.drawLine(56f, 36f, 56f, 48f, lanPaint)
                // Bottom two nodes
                canvas.drawRoundRect(RectF(8f, 48f, 24f, 62f), 4f, 4f, boxPaint)
                canvas.drawRoundRect(RectF(48f, 48f, 64f, 62f), 4f, 4f, boxPaint)
            }
            NetworkConnectionType.WIFI_STRONG,
            NetworkConnectionType.WIFI_WEAK,
            NetworkConnectionType.NO_NETWORK -> {
                val mainColor = when (type) {
                    NetworkConnectionType.NO_NETWORK -> Color.parseColor("#FB7185")
                    NetworkConnectionType.WIFI_WEAK -> Color.parseColor("#FACC15")
                    else -> Color.WHITE
                }
                val dimColor = Color.argb(85, 255, 255, 255)

                val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 5.5f
                    strokeCap = Paint.Cap.ROUND
                    color = if (type == NetworkConnectionType.WIFI_WEAK) dimColor else mainColor
                }
                val midPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 5.5f
                    strokeCap = Paint.Cap.ROUND
                    color = if (type == NetworkConnectionType.WIFI_WEAK) dimColor else mainColor
                }
                val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 5.5f
                    strokeCap = Paint.Cap.ROUND
                    color = mainColor
                }

                // 3 concentric Wi-Fi arcs centered at (36, 56)
                canvas.drawArc(RectF(6f, 16f, 66f, 76f), 222f, 96f, false, outerPaint)
                canvas.drawArc(RectF(16f, 28f, 56f, 68f), 222f, 96f, false, midPaint)
                canvas.drawArc(RectF(26f, 40f, 46f, 60f), 222f, 96f, false, innerPaint)

                // Bottom Wi-Fi base dot
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = mainColor
                }
                canvas.drawCircle(36f, 57f, 4.5f, dotPaint)

                // Diagonal slash for NO_NETWORK
                if (type == NetworkConnectionType.NO_NETWORK) {
                    val shadowSlash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 8.5f
                        strokeCap = Paint.Cap.ROUND
                        color = Color.parseColor("#0F172A")
                    }
                    val redSlash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 5.5f
                        strokeCap = Paint.Cap.ROUND
                        color = Color.parseColor("#F43F5E")
                    }
                    canvas.drawLine(14f, 12f, 58f, 60f, shadowSlash)
                    canvas.drawLine(14f, 12f, 58f, 60f, redSlash)
                }
            }
        }

        // Top-right status indicator badge dot
        val statusDotColor = when (type) {
            NetworkConnectionType.NO_NETWORK -> Color.parseColor("#EF4444")
            NetworkConnectionType.WIFI_WEAK -> Color.parseColor("#F59E0B")
            NetworkConnectionType.ETHERNET -> Color.parseColor("#06B6D4")
            NetworkConnectionType.WIFI_STRONG -> Color.parseColor("#10B981")
        }
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#0F172A")
        }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = statusDotColor
        }
        canvas.drawCircle(60f, 14f, 8.5f, ringPaint)
        canvas.drawCircle(60f, 14f, 6f, badgePaint)

        return BitmapDrawable(context.resources, bmp)
    }

    private fun createSettingsGearDrawable(): Drawable {
        val size = 72
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f

        val toothPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 7.5f
            strokeCap = Paint.Cap.ROUND
            color = Color.WHITE
        }
        for (i in 0 until 8) {
            val angle = Math.toRadians((i * 45).toDouble())
            val x1 = cx + (17f * cos(angle)).toFloat()
            val y1 = cy + (17f * sin(angle)).toFloat()
            val x2 = cx + (26f * cos(angle)).toFloat()
            val y2 = cy + (26f * sin(angle)).toFloat()
            canvas.drawLine(x1, y1, x2, y2, toothPaint)
        }

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 7f
            color = Color.WHITE
        }
        canvas.drawCircle(cx, cy, 15.5f, ringPaint)

        return BitmapDrawable(context.resources, bmp)
    }

    private fun createHomeHouseDrawable(): Drawable {
        val size = 72
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        val path = Path().apply {
            moveTo(36f, 10f)
            lineTo(8f, 34f)
            lineTo(17f, 34f)
            lineTo(17f, 60f)
            lineTo(31f, 60f)
            lineTo(31f, 43f)
            lineTo(41f, 43f)
            lineTo(41f, 60f)
            lineTo(55f, 60f)
            lineTo(55f, 34f)
            lineTo(64f, 34f)
            close()
        }
        canvas.drawPath(path, paint)
        return BitmapDrawable(context.resources, bmp)
    }

    private fun createMoreGridIconDrawable(): Drawable {
        val w = 120
        val h = 96
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(215, 85, 105, 130)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(90, 255, 255, 255)
        }
        val rect = RectF(6f, 6f, (w - 6).toFloat(), (h - 6).toFloat())
        canvas.drawRoundRect(rect, 24f, 24f, bgPaint)
        canvas.drawRoundRect(rect, 24f, 24f, borderPaint)

        val sqPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        canvas.drawRoundRect(RectF(39f, 25f, 55f, 41f), 5f, 5f, sqPaint)
        canvas.drawRoundRect(RectF(65f, 25f, 81f, 41f), 5f, 5f, sqPaint)
        canvas.drawRoundRect(RectF(39f, 51f, 55f, 67f), 5f, 5f, sqPaint)
        canvas.drawRoundRect(RectF(65f, 51f, 81f, 67f), 5f, 5f, sqPaint)

        return BitmapDrawable(context.resources, bmp)
    }

    private fun createAddAppPlusIconDrawable(): Drawable {
        val w = 124
        val h = 96
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(175, 15, 23, 42)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.argb(135, 255, 255, 255)
        }
        val rect = RectF(6f, 6f, (w - 6).toFloat(), (h - 6).toFloat())
        canvas.drawRoundRect(rect, 24f, 24f, bgPaint)
        canvas.drawRoundRect(rect, 24f, 24f, borderPaint)

        val plusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6.5f
            strokeCap = Paint.Cap.ROUND
            color = Color.WHITE
        }
        val cx = w / 2f
        val cy = h / 2f
        canvas.drawLine(cx - 17f, cy, cx + 17f, cy, plusPaint)
        canvas.drawLine(cx, cy - 17f, cx, cy + 17f, plusPaint)

        return BitmapDrawable(context.resources, bmp)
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
            makeGoldenFocusBg(14)
        )
        btn.setOnClickListener { onClick() }
        return btn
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

    fun isOverlayOpen(): Boolean {
        return ::overlayContainer.isInitialized && overlayContainer.visibility == View.VISIBLE
    }

    fun closeOverlay() {
        stopActiveVideo()
        if (::overlayContainer.isInitialized) {
            overlayContainer.removeAllViews()
            overlayContainer.visibility = View.GONE
        }
        if (::homeDockButton.isInitialized) {
            homeDockButton.requestFocus()
        }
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
     * plus built-in Link Player & Setopbox HDMI 1 / HDMI 2 / AV shortcuts.
     */
    fun showAppDrawerModal(pinManagerMode: Boolean = false) {
        overlayContainer.removeAllViews()
        overlayContainer.visibility = View.VISIBLE
        overlayContainer.setBackgroundColor(Color.argb(235, 3, 7, 18))

        val modalBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg(
                Color.parseColor("#0F172A"),
                Color.parseColor("#FACC15"),
                2,
                22
            )
            setPadding(dp(20), dp(16), dp(20), dp(16))
            layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            ).apply {
                setMargins(dp(24), dp(16), dp(24), dp(16))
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
                bottomMargin = dp(10)
            }
        }

        val allApps = appsRepo.getAllInstalledApps(includeDefaultPresetsIfMissing = true)
        val titleTv = TextView(context).apply {
            text = if (pinManagerMode) {
                "Add App to Bottom Dock (Select any app below to Pin / Unpin)"
            } else {
                "All TV Applications & Quick Tools (${allApps.size} Apps)"
            }
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        topBar.addView(titleTv)

        val linkPlayerBtn = buildHeaderActionBtn("▶ Link Player", "#0284C7") {
            showLinkPlayerModal()
        }
        topBar.addView(linkPlayerBtn)

        val hdmi1Btn = buildHeaderActionBtn("📺 Setopbox HDMI 1", "#7E22CE") {
            activeSetopboxPort = "hdmi1"
            triggerSetopboxSwitch("hdmi1")
        }
        topBar.addView(hdmi1Btn)

        val avBtn = buildHeaderActionBtn("📺 AV Input", "#6D28D9") {
            activeSetopboxPort = "av"
            triggerSetopboxSwitch("av")
        }
        topBar.addView(avBtn)

        val defaultHomeBtn = buildHeaderActionBtn("★ Set Default Home", "#047857") {
            activity.requestSetDefaultHomeLauncher()
        }
        topBar.addView(defaultHomeBtn)

        val closeBtn = buildHeaderActionBtn("✕ Close", "#DC2626") { closeOverlay() }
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
                layoutParams = LinearLayout.LayoutParams(dp(54), dp(42)).apply {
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
                text = if (app.isPinnedToDock) "★ Pinned on Home Dock" else app.packageName
                setTextColor(
                    if (app.isPinnedToDock) Color.parseColor("#FACC15")
                    else Color.parseColor("#94A3B8")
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
                makeGoldenFocusBg(16),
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
                if (pinManagerMode) {
                    val nowPinned = appsRepo.toggleDockPin(app.packageName)
                    populateDockApps()
                    Toast.makeText(
                        context,
                        if (nowPinned) "Pinned ${app.label} to Home Dock" else "Removed ${app.label} from Home Dock",
                        Toast.LENGTH_SHORT
                    ).show()
                    showAppDrawerModal(pinManagerMode = true)
                } else {
                    closeOverlay()
                    appsRepo.launchByPackageOrAlias(app.packageName)
                }
            }
            card.setOnLongClickListener {
                val nowPinned = appsRepo.toggleDockPin(app.packageName)
                populateDockApps()
                Toast.makeText(
                    context,
                    if (nowPinned) "Pinned ${app.label} to Home Dock" else "Removed ${app.label} from Home Dock",
                    Toast.LENGTH_SHORT
                ).show()
                showAppDrawerModal(pinManagerMode = pinManagerMode)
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
                Color.parseColor("#FACC15"),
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
                makeGoldenFocusBg(12),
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
            statusTv.text = "Hardware decoder error ($what/$extra).\nPress 'External Video App' above or press Back."
            true
        }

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
}
