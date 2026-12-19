package com.nsline22.UniStart

import android.Manifest
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewTreeObserver
import android.view.inputmethod.InputMethodManager
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.nsline22.UniStart.databinding.ActivityMainBinding
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: BottomNavController
    private lateinit var sharedPreferences: SharedPreferences

    private val uuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var bluetoothSocket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null
    private var inputStream: InputStream? = null

    private var isConnected = false
    private var isConnecting = false
    private var keyboardVisible = false
    private var navHeightAnimator: ValueAnimator? = null

    // API 30+ keyboard/insets animation state. On older versions the legacy
    // global-layout watcher below drives the bottom nav on its own.
    private lateinit var insetHost: View
    private var legacyKeyboardLayoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null
    private var pagerProgress = 1f
    private var navFullHeight = 0
    private var currentImeBottom = 0
    private var currentNavHeight = 0
    private var targetImeBottom = 0
    private var preparedImeAnimation: WindowInsetsAnimationCompat? = null
    private var pendingTargetInsets: WindowInsetsCompat? = null
    private var pendingImeStartBottom = 0
    private var pendingNavStartHeight = 0
    private var activeImeAnimation: WindowInsetsAnimationCompat? = null
    private var imeAnimStartBottom = 0
    private var imeAnimEndBottom = 0
    private var navAnimStartHeight = 0
    private var navAnimEndHeight = 0
    private var imeAnimEndInsets: WindowInsetsCompat? = null

    private val handler = Handler(Looper.getMainLooper())
    private val statusUpdateInterval = 1000L
    private val timeSyncInterval = 600000L
    private val REQUEST_PERMISSION_CODE = 1001

    private val PREFS_NAME = "UniStartPrefs"
    private var devicePinCode = "9374"

    private val dataBuffer = StringBuilder()

    private val _state = MutableLiveData(VehicleState())
    val state: LiveData<VehicleState> get() = _state

    companion object {
        var instance: MainActivity? = null
    }


    private val statusUpdateRunnable = object : Runnable {
        override fun run() {
            if (isConnected) sendCommandSilent("S")
            handler.postDelayed(this, statusUpdateInterval)
        }
    }

    private val timeSyncRunnable = object : Runnable {
        override fun run() {
            if (isConnected) syncTimeWithESP32Silent()
            handler.postDelayed(this, timeSyncInterval)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Draw behind the system bars; the root padding applied in
            // setupAnimatedKeyboardWatcher() keeps the content clear of them.
            WindowCompat.setDecorFitsSystemWindows(window, false)
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ThemeManager.applySystemBars(this)

        navFullHeight = binding.bottomNav.bottomNavRoot.layoutParams.height
            .takeIf { it > 0 } ?: dp(76)
        currentNavHeight = navFullHeight

        instance = this
        sharedPreferences = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        devicePinCode = sharedPreferences.getString("device_pin", "0000") ?: "0000"

        setupPager(savedInstanceState)
        setupBackHandling()
        setupKeyboardWatcher()
        requestBluetoothPermission()
    }

    // ======================================================================
    // Navigation
    // ======================================================================

    private fun setupPager(savedInstanceState: Bundle?) {
        binding.viewPager.adapter = MainPagerAdapter(this)
        binding.viewPager.offscreenPageLimit = 2
        binding.viewPager.setPageTransformer { page, position ->
            val distance = kotlin.math.abs(position).coerceIn(0f, 1f)
            page.alpha = 0.35f + (1f - distance) * 0.65f
            val scale = 0.92f + (1f - distance) * 0.08f
            page.scaleX = scale
            page.scaleY = scale
        }

        navController = BottomNavController(this, binding.bottomNav) { tab ->
            binding.viewPager.setCurrentItem(tab.index, true)
        }
        navController.bind(BottomNavController.Tab.HOME)

        binding.viewPager.registerOnPageChangeCallback(object :
            androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(
                position: Int,
                positionOffset: Float,
                positionOffsetPixels: Int
            ) {
                pagerProgress = position + positionOffset
                navController.setProgress(pagerProgress)
            }

            override fun onPageSelected(position: Int) {
                val tab = when (position) {
                    0 -> BottomNavController.Tab.LOGS
                    2 -> BottomNavController.Tab.SETTINGS
                    else -> BottomNavController.Tab.HOME
                }
                navController.onPageSelected(tab)
                if (position != 0) hideKeyboard()
                // Settings replays from onResume, once per tab visit, so it
                // is not restarted twice by both callbacks.
                if (position != 2) fragmentAt(position)?.playEntrance()
            }
        })

        // Home is the launch destination; on recreation the pager restores its page.
        if (savedInstanceState == null) {
            binding.viewPager.setCurrentItem(1, false)
        }
        binding.viewPager.post {
            val page = binding.viewPager.currentItem
            pagerProgress = page.toFloat()
            navController.setProgress(pagerProgress)
        }
    }

    private fun setupBackHandling() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (keyboardVisible) {
                    hideKeyboard()
                } else if (binding.viewPager.currentItem != 1) {
                    binding.viewPager.setCurrentItem(1, true)
                } else {
                    finish()
                }
            }
        })
    }

    private fun fragmentAt(position: Int): AnimatedTab? {
        val tag = "f$position"
        val fragment = supportFragmentManager.findFragmentByTag(tag)
        return fragment as? AnimatedTab
    }

    fun openLogsAndSend(command: String) {
        binding.viewPager.setCurrentItem(0, true)
        clearLogs()
        handler.postDelayed({ sendCommandDirectly(command) }, 180)
    }

    // ======================================================================
    // Keyboard: on API 30+ the bottom nav and the Logs input row follow the
    // animated IME insets together. API 24-29 keeps the legacy layout fallback.
    // ======================================================================

    private fun setupKeyboardWatcher() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            setupAnimatedKeyboardWatcher()
        } else {
            setupLegacyKeyboardWatcher()
        }
    }

    /**
     * API 30+: draw edge-to-edge and drive the root padding + bottom nav height
     * from the animated IME insets. The Logs input row then moves in one motion
     * with the keyboard instead of jumping when the window resizes and moving
     * again when the bottom nav collapses.
     */
    private fun setupAnimatedKeyboardWatcher() {
        // Pad the AppCompat content container rather than mainRoot: overlays added
        // directly to android.R.id.content (TopToast) then stay clear of the status
        // bar as well, exactly like they did before going edge-to-edge.
        val root = findViewById<View>(android.R.id.content) ?: binding.mainRoot
        insetHost = root

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            handleWindowInsets(insets)
            // This container owns the system-bar/IME avoidance for its whole
            // subtree, so descendants must not apply the same insets again.
            WindowInsetsCompat.CONSUMED
        }

        ViewCompat.setWindowInsetsAnimationCallback(
            root,
            object : WindowInsetsAnimationCompat.Callback(
                WindowInsetsAnimationCompat.Callback.DISPATCH_MODE_STOP
            ) {
                override fun onPrepare(animation: WindowInsetsAnimationCompat) {
                    if (!isImeAnimation(animation)) return
                    // Record what is on screen now. The animation's end state is
                    // delivered to onApplyWindowInsets right after this callback.
                    preparedImeAnimation = animation
                    activeImeAnimation = null
                    pendingTargetInsets = null
                    pendingImeStartBottom = currentImeBottom
                    pendingNavStartHeight = currentNavHeight
                }

                override fun onStart(
                    animation: WindowInsetsAnimationCompat,
                    bounds: WindowInsetsAnimationCompat.BoundsCompat
                ): WindowInsetsAnimationCompat.BoundsCompat {
                    if (!isImeAnimation(animation)) return bounds

                    val startFromPrepared = preparedImeAnimation === animation
                    val endInsets = pendingTargetInsets
                    val endIme = endInsets?.let { imeBottomOf(it) }
                        ?: ViewCompat.getRootWindowInsets(root)?.let { imeBottomOf(it) }
                        ?: targetImeBottom
                    targetImeBottom = endIme

                    imeAnimStartBottom =
                        if (startFromPrepared) pendingImeStartBottom else currentImeBottom
                    navAnimStartHeight =
                        if (startFromPrepared) pendingNavStartHeight else currentNavHeight
                    imeAnimEndBottom = endIme
                    navAnimEndHeight = if (endIme > 0) 0 else navFullHeight
                    imeAnimEndInsets = endInsets

                    preparedImeAnimation = null
                    pendingTargetInsets = null
                    activeImeAnimation = animation
                    return bounds
                }

                override fun onProgress(
                    insets: WindowInsetsCompat,
                    runningAnimations: MutableList<WindowInsetsAnimationCompat>
                ): WindowInsetsCompat {
                    val animation = activeImeAnimation ?: return insets
                    if (runningAnimations.none { it === animation }) return insets

                    val imeNow = imeBottomOf(insets)
                    val span = imeAnimEndBottom - imeAnimStartBottom
                    val fraction = if (span != 0) {
                        ((imeNow - imeAnimStartBottom).toFloat() / span).coerceIn(0f, 1f)
                    } else {
                        1f
                    }
                    val interpolatedNav = (navAnimStartHeight +
                        (navAnimEndHeight - navAnimStartHeight) * fraction).roundToInt()
                    // The keyboard reaches the bottom nav before it reaches the pages:
                    // never let the nav's top (the input row's anchor) move down while
                    // the IME is still rising, so the Logs input row only ever moves up.
                    val minNav = minNavHeight(imeNow, safeBarsOf(insets).bottom)
                    applyImeFrame(
                        insets = insets,
                        imeBottom = imeNow,
                        navHeight = maxOf(interpolatedNav, minNav),
                        keyboardShownTarget = imeAnimEndBottom > 0
                    )
                    keyboardVisible = imeNow > 0
                    return insets
                }

                override fun onEnd(animation: WindowInsetsAnimationCompat) {
                    if (!isImeAnimation(animation)) return
                    when {
                        animation === activeImeAnimation -> finishImeAnimation()
                        animation === preparedImeAnimation -> {
                            // Cancelled before it started: the layout never left the
                            // start state, so there is nothing to undo.
                            preparedImeAnimation = null
                            pendingTargetInsets = null
                        }
                    }
                }
            }
        )
    }

    /** Static / settled insets: apply the final state immediately. */
    private fun handleWindowInsets(insets: WindowInsetsCompat) {
        val imeBottom = imeBottomOf(insets)
        targetImeBottom = imeBottom

        val pending = preparedImeAnimation
        if (pending != null) {
            // End state of a keyboard animation about to start. Keep the current
            // layout until onStart/onProgress drive it frame by frame.
            pendingTargetInsets = insets
            // API 30 can cancel an animation between onPrepare and onStart without
            // dispatching onEnd. If that happens, settle on the end state.
            insetHost.post {
                if (preparedImeAnimation === pending &&
                    activeImeAnimation == null &&
                    pendingTargetInsets === insets
                ) {
                    preparedImeAnimation = null
                    pendingTargetInsets = null
                    applyStaticInsets(insets)
                }
            }
            return
        }

        // No animation is running (or one was cancelled without onEnd and the
        // window has settled): apply the state immediately.
        activeImeAnimation = null
        pendingTargetInsets = null
        imeAnimEndInsets = null
        applyStaticInsets(insets)
    }

    private fun applyStaticInsets(insets: WindowInsetsCompat) {
        val imeBottom = imeBottomOf(insets)
        applySafeInsets(insets, imeBottom)
        val keyboardShown = imeBottom > 0
        val navHeight = if (keyboardShown) {
            minNavHeight(imeBottom, safeBarsOf(insets).bottom)
        } else {
            navFullHeight
        }
        applyNavState(height = navHeight, collapse = keyboardShown)
        currentImeBottom = imeBottom
        keyboardVisible = keyboardShown
    }

    private fun applyImeFrame(
        insets: WindowInsetsCompat,
        imeBottom: Int,
        navHeight: Int,
        keyboardShownTarget: Boolean
    ) {
        applySafeInsets(insets, imeBottom)
        applyNavState(navHeight, collapse = keyboardShownTarget)
        currentImeBottom = imeBottom
    }

    /** Root padding: status bar/cutout on top, nav bar or animated IME at the bottom. */
    private fun applySafeInsets(insets: WindowInsetsCompat, imeBottom: Int) {
        val bars = safeBarsOf(insets)
        val root = insetHost
        val bottom = maxOf(bars.bottom, imeBottom)
        if (root.paddingLeft != bars.left || root.paddingTop != bars.top ||
            root.paddingRight != bars.right || root.paddingBottom != bottom
        ) {
            root.setPadding(bars.left, bars.top, bars.right, bottom)
        }
    }

    private fun safeBarsOf(insets: WindowInsetsCompat) = insets.getInsets(
        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
    )

    /**
     * Smallest bottom-nav height that keeps the pages' bottom edge (the nav's top)
     * from moving down below its resting position for this IME height. Without it
     * the nav would start collapsing while the IME only covers the system nav bar,
     * briefly dragging the Logs input row down before the keyboard pushes it up.
     */
    private fun minNavHeight(imeBottom: Int, barsBottom: Int): Int =
        (navFullHeight - maxOf(0, imeBottom - barsBottom)).coerceAtLeast(0)

    /**
     * The bottom nav gives its 76dp to the pages while the keyboard is open.
     * Height is interpolated with the IME animation so the Logs input row moves
     * in one continuous motion.
     */
    private fun applyNavState(height: Int, collapse: Boolean) {
        val nav = binding.bottomNav.bottomNavRoot
        val clamped = height.coerceIn(0, navFullHeight)
        val wasGone = nav.visibility != View.VISIBLE

        if (clamped > 0 || !collapse) {
            if (wasGone) {
                nav.visibility = View.VISIBLE
                // While the nav was GONE its pager progress updates were skipped;
                // re-sync the pill/selection once it has been laid out again.
                syncBottomNavAfterLayout()
            }
        }
        if (nav.layoutParams.height != clamped) {
            nav.layoutParams.height = clamped
            nav.requestLayout()
        }
        currentNavHeight = clamped
        if (clamped == 0 && collapse) {
            nav.visibility = View.GONE
        }
    }

    private fun finishImeAnimation() {
        val endReached = currentImeBottom == imeAnimEndBottom
        if (endReached) {
            // onProgress normally lands exactly on the end frame; snap here so a
            // dropped final progress callback cannot leave a few pixels behind.
            val endInsets = imeAnimEndInsets
            if (endInsets != null) {
                applySafeInsets(endInsets, imeAnimEndBottom)
                val barsBottom = safeBarsOf(endInsets).bottom
                applyNavState(
                    maxOf(navAnimEndHeight, minNavHeight(imeAnimEndBottom, barsBottom)),
                    collapse = imeAnimEndBottom > 0
                )
            } else {
                applyNavState(navAnimEndHeight, collapse = imeAnimEndBottom > 0)
            }
        } else {
            // Interrupted mid-flight: keep the current frame; the next animation
            // or the settled WindowInsets dispatch takes over.
            applyNavState(currentNavHeight, collapse = currentImeBottom > 0)
        }
        keyboardVisible = currentImeBottom > 0
        targetImeBottom = currentImeBottom
        activeImeAnimation = null
        preparedImeAnimation = null
        pendingTargetInsets = null
        imeAnimEndInsets = null
    }

    private fun syncBottomNavAfterLayout() {
        if (!::navController.isInitialized) return
        binding.bottomNav.bottomNavRoot.doOnLayout {
            if (::navController.isInitialized) navController.setProgress(pagerProgress)
        }
    }

    private fun imeBottomOf(insets: WindowInsetsCompat): Int =
        insets.getInsets(WindowInsetsCompat.Type.ime()).bottom

    private fun isImeAnimation(animation: WindowInsetsAnimationCompat): Boolean =
        (animation.typeMask and WindowInsetsCompat.Type.ime()) != 0

    /**
     * API 24-29 fallback: the window still resizes for the keyboard (adjustResize)
     * and the legacy visible-frame check collapses/expands the bottom nav.
     */
    private fun setupLegacyKeyboardWatcher() {
        val root = binding.mainRoot
        val listener = ViewTreeObserver.OnGlobalLayoutListener {
            val visibleFrame = Rect()
            root.getWindowVisibleDisplayFrame(visibleFrame)
            val diff = root.rootView.height - visibleFrame.bottom
            val visible = diff > dp(120)
            if (visible != keyboardVisible) {
                keyboardVisible = visible
                animateBottomNav(!visible)
            }
        }
        legacyKeyboardLayoutListener = listener
        root.viewTreeObserver.addOnGlobalLayoutListener(listener)
    }

    private fun animateBottomNav(visible: Boolean) {
        val nav = binding.bottomNav.bottomNavRoot
        navHeightAnimator?.cancel()

        val targetHeight = navFullHeight
        val from = if (nav.visibility == View.VISIBLE) nav.height else 0
        val to = if (visible) targetHeight else 0

        if (visible && nav.visibility != View.VISIBLE) {
            nav.visibility = View.VISIBLE
            nav.layoutParams.height = 0
            nav.requestLayout()
        }

        navHeightAnimator = ValueAnimator.ofInt(from, to).apply {
            duration = 240
            addUpdateListener { animator ->
                nav.layoutParams = nav.layoutParams.apply { height = animator.animatedValue as Int }
                nav.requestLayout()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (visible) {
                        nav.layoutParams = nav.layoutParams.apply { height = targetHeight }
                        nav.requestLayout()
                        nav.alpha = 1f
                    } else {
                        nav.visibility = View.GONE
                    }
                }
            })
            start()
        }
    }

    fun hideKeyboard() {
        try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(binding.viewPager.windowToken, 0)
            currentFocus?.clearFocus()
        } catch (_: Exception) {
        }
    }

    // ======================================================================
    // Bluetooth
    // ======================================================================

    private fun requestBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val permission = Manifest.permission.BLUETOOTH_CONNECT
            val granted = ContextCompat.checkSelfPermission(this, permission) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                ActivityCompat.requestPermissions(this, arrayOf(permission), REQUEST_PERMISSION_CODE)
            } else {
                setupBluetooth()
            }
        } else {
            val permission = Manifest.permission.ACCESS_FINE_LOCATION
            val granted = ContextCompat.checkSelfPermission(this, permission) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                ActivityCompat.requestPermissions(this, arrayOf(permission), REQUEST_PERMISSION_CODE)
            } else {
                setupBluetooth()
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_PERMISSION_CODE) return
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            setupBluetooth()
        } else {
            val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Manifest.permission.BLUETOOTH_CONNECT
            } else {
                Manifest.permission.ACCESS_FINE_LOCATION
            }
            if (!ActivityCompat.shouldShowRequestPermissionRationale(this, permission)) {
                showSettingsDialog()
            } else {
                showMessage("Permission needed for Bluetooth")
                handler.postDelayed({ requestBluetoothPermission() }, 1500)
            }
        }
    }

    private fun showSettingsDialog() {
        val message = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            "Bluetooth permission is required. Please grant it in settings."
        } else {
            "Location permission is required for Bluetooth. Please grant it in settings."
        }
        val builder = com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("Permission needed")
            .setMessage(message)
            .setPositiveButton("Open app settings") { _, _ ->
                startActivity(
                    Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.fromParts("package", packageName, null)
                    )
                )
            }
            .setNegativeButton("Exit") { _, _ -> finish() }
            .setCancelable(false)
        val dialog = builder.show()
        val surface = ThemeColors.color(this, R.attr.usDialogSurface)
        val outline = ThemeColors.color(this, R.attr.usDividerDark)
        val background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadius = 26f * resources.displayMetrics.density
            setColor(surface)
            setStroke(
                (1.2f * resources.displayMetrics.density).toInt().coerceAtLeast(1),
                outline
            )
        }
        dialog.window?.setBackgroundDrawable(background)
        listOf(
            androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE,
            androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE
        ).forEach { which ->
            dialog.getButton(which)?.setOnTouchListener { v, event ->
                if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) Haptics.tap(v)
                false
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun setupBluetooth() {
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
        if (bluetoothAdapter == null) showMessage("Bluetooth not supported")
    }

    fun toggleConnection() {
        if (isConnected) {
            disconnectBluetooth()
            return
        }
        if (isConnecting) return

        val address = sharedPreferences.getString("selected_device", null)
        if (address.isNullOrEmpty()) {
            showMessage("No device selected. Please run onboarding again.")
            return
        }
        connectToDevice(address)
    }

    @SuppressLint("MissingPermission")
    private fun connectToDevice(deviceAddress: String) {
        isConnecting = true
        updateState { it.copy(connecting = true, connected = false) }
        showMessage("Connecting…")

        bluetoothAdapter = bluetoothAdapter ?: BluetoothAdapter.getDefaultAdapter()
        if (bluetoothAdapter == null || !bluetoothAdapter!!.isEnabled) {
            showMessage("Bluetooth is disabled")
            isConnecting = false
            updateState { it.copy(connecting = false) }
            return
        }

        Thread {
            try {
                val device = bluetoothAdapter!!.getRemoteDevice(deviceAddress)
                bluetoothSocket = device.createRfcommSocketToServiceRecord(uuid)
                bluetoothSocket?.connect()

                outputStream = bluetoothSocket?.outputStream
                inputStream = bluetoothSocket?.inputStream

                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    isConnected = true
                    isConnecting = false
                    updateState { it.copy(connected = true, connecting = false) }
                    showMessage("Connected to ${device.name ?: "device"}")
                    startDataReceiving()
                    handler.postDelayed(statusUpdateRunnable, statusUpdateInterval)
                    handler.postDelayed({ syncTimeWithESP32() }, 2000)
                    handler.postDelayed(timeSyncRunnable, timeSyncInterval)
                }
            } catch (e: Exception) {
                handler.post {
                    if (!isFinishing && !isDestroyed) {
                        showMessage("Connection error: ${e.message}")
                        disconnectBluetooth(showToast = false)
                    }
                }
            }
        }.start()
    }

    private fun startDataReceiving() {
        Thread {
            val buffer = ByteArray(1024)
            while (isConnected) {
                try {
                    val bytes = inputStream?.read(buffer) ?: -1
                    if (bytes > 0) {
                        dataBuffer.append(String(buffer, 0, bytes))
                        var newlineIndex = dataBuffer.indexOf("\n")
                        while (newlineIndex != -1) {
                            val line = dataBuffer.substring(0, newlineIndex).trim()
                            dataBuffer.delete(0, newlineIndex + 1)
                            if (line.isNotEmpty()) {
                                handler.post { processReceivedLine(line) }
                            }
                            newlineIndex = dataBuffer.indexOf("\n")
                        }
                    }
                } catch (e: Exception) {
                    if (isConnected) {
                        handler.post {
                            if (!isFinishing && !isDestroyed) {
                                showMessage("Data receive error: ${e.message}")
                                disconnectBluetooth(showToast = false)
                            }
                        }
                    }
                    break
                }
            }
        }.start()
    }

    private fun flagValue(line: String): Boolean {
        val value = line.substringAfter('-', "").trim()
        return value.startsWith("1") || value.equals("true", ignoreCase = true)
    }

    private fun processReceivedLine(line: String) {
        when {
            line.startsWith("I-") -> updateState { it.copy(ignitionOn = flagValue(line)) }
            line.startsWith("S-") -> updateState { it.copy(starterOn = flagValue(line)) }
            line.startsWith("L-") -> updateState { it.copy(ledOn = flagValue(line)) }
            line.startsWith("T-") -> {
                val timeData = line.substring(2).trim()
                if (timeData.length >= 19) {
                    val datePart = timeData.substring(0, 10)
                    val timePart = timeData.substring(11, 19)
                    val dateComponents = datePart.split("-")
                    val prettyDate = if (dateComponents.size == 3) {
                        "${dateComponents[2]}/${dateComponents[1]}"
                    } else {
                        "--/--"
                    }
                    updateState { it.copy(time = timePart, date = prettyDate) }
                }
            }
            line.startsWith("V-") -> {
                val voltage = line.substring(2).trim().toFloatOrNull()
                updateState { it.copy(voltage = voltage) }
            }
            line.startsWith("ETEMP-") -> {
                val temp = line.substring(6).trim()
                val value = if (temp == "nan" || temp == "-127.00") null else temp.toFloatOrNull()
                updateState { it.copy(engineTemp = value) }
            }
            line.startsWith("STEMP-") -> {
                val temp = line.substring(6).trim()
                val value = if (temp == "nan" || temp == "-127.00") null else temp.toFloatOrNull()
                updateState { it.copy(streetTemp = value) }
            }
            line.startsWith("F-") -> {
                val fuel = line.substring(2).trim()
                val value = if (fuel == "nan") null else fuel.toFloatOrNull()?.toInt()
                updateState { it.copy(fuel = value) }
            }
            else -> {
                appendToHistory(maskPin(line))
            }
        }
    }

    fun sendIgnition() = sendCommand("1")

    fun sendStarter() = sendCommand("2")

    fun toggleLed() = sendCommand("L")

    fun sendUnlock() {
        sendCommand(devicePinCode)
        appendToHistory("> Unlock PIN sent")
    }

    fun sendCustomCommand(command: String) = sendCommand(command)

    fun sendCommandSilent(command: String) {
        sendCommandToESP32(command, shouldLog = false)
    }

    fun sendCommandDirectly(command: String) {
        sendCommandToESP32(command, shouldLog = true)
    }

    fun syncTimeWithESP32() {
        if (!isConnected) {
            showMessage("Not connected to ESP32")
            return
        }
        val currentTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            .format(Calendar.getInstance().time)
        sendCommandSilent("D:$currentTime")
        appendToHistory("Time synced: $currentTime")
        showMessage("Time synchronized")
    }

    private fun syncTimeWithESP32Silent() {
        if (!isConnected) return
        val currentTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            .format(Calendar.getInstance().time)
        sendCommandSilent("D:$currentTime")
    }

    private fun sendCommand(command: String) {
        sendCommandToESP32(command, shouldLog = true)
    }

    private fun sendCommandToESP32(command: String, shouldLog: Boolean) {
        if (!isConnected) {
            showMessage("Not connected to ESP32")
            if (shouldLog) appendToHistory("> ${maskPin(command)} (not connected)")
            return
        }

        val cleanCommand = command.trim()
        if (shouldLog) appendToHistory("> ${maskPin(cleanCommand)}")

        Thread {
            try {
                val payload = if (cleanCommand.endsWith("\n")) cleanCommand else "$cleanCommand\n"
                outputStream?.write(payload.toByteArray())
                outputStream?.flush()
            } catch (e: IOException) {
                handler.post {
                    if (!isFinishing && !isDestroyed) {
                        showMessage("Send error: ${e.message}")
                        appendToHistory("Error: ${e.message}")
                        disconnectBluetooth(showToast = false)
                    }
                }
            }
        }.start()
    }

    private fun maskPin(text: String): String =
        if (text.contains(devicePinCode)) text.replace(devicePinCode, "****") else text

    fun appendToHistory(text: String) {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val current = prefs.getString("command_history", "") ?: ""
        val merged = if (current.isEmpty()) text else "$current\n$text"
        val limited = if (merged.length > 8000) {
            merged.lines().takeLast(200).joinToString("\n")
        } else {
            merged
        }
        prefs.edit().putString("command_history", limited).apply()
    }

    fun clearLogs() {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit().putString("command_history", "").apply()
    }

    fun reloadPin() {
        devicePinCode = sharedPreferences.getString("device_pin", "0000") ?: "0000"
    }

    private fun disconnectBluetooth(showToast: Boolean = true) {
        handler.removeCallbacks(statusUpdateRunnable)
        handler.removeCallbacks(timeSyncRunnable)
        isConnected = false
        isConnecting = false

        try {
            bluetoothSocket?.close()
            outputStream?.close()
            inputStream?.close()
        } catch (_: IOException) {
        } finally {
            bluetoothSocket = null
            outputStream = null
            inputStream = null
            dataBuffer.setLength(0)
            updateState { VehicleState() }
            if (showToast) showMessage("Disconnected")
        }
    }

    private fun updateState(block: (VehicleState) -> VehicleState) {
        _state.value = block(_state.value ?: VehicleState())
    }

    // ======================================================================
    // Lifecycle
    // ======================================================================

    override fun onResume() {
        super.onResume()
        reloadPin()
        ThemeManager.applySystemBars(this)
    }

    override fun onDestroy() {
        navHeightAnimator?.cancel()
        legacyKeyboardLayoutListener?.let {
            binding.mainRoot.viewTreeObserver.removeOnGlobalLayoutListener(it)
        }
        legacyKeyboardLayoutListener = null
        super.onDestroy()
        instance = null
        disconnectBluetooth(showToast = false)
        handler.removeCallbacksAndMessages(null)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

/** Implemented by pages that replay their entrance animation when selected. */
interface AnimatedTab {
    fun playEntrance()
}
