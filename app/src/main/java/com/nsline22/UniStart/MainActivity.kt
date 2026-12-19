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
import android.view.inputmethod.InputMethodManager
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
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

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ThemeManager.applySystemBars(this)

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
            page.translationX = -position * page.width * 0.1f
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
                navController.setProgress(position + positionOffset)
            }

            override fun onPageSelected(position: Int) {
                val tab = when (position) {
                    0 -> BottomNavController.Tab.LOGS
                    2 -> BottomNavController.Tab.SETTINGS
                    else -> BottomNavController.Tab.HOME
                }
                navController.onPageSelected(tab)
                if (position != 0) hideKeyboard()
                fragmentAt(position)?.playEntrance()
            }
        })

        // Home is the launch destination; on recreation the pager restores its page.
        if (savedInstanceState == null) {
            binding.viewPager.setCurrentItem(1, false)
        }
        binding.viewPager.post {
            val page = binding.viewPager.currentItem
            navController.setProgress(page.toFloat())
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
    // Keyboard: the bottom nav smoothly collapses, the log panel gets the space
    // ======================================================================

    private fun setupKeyboardWatcher() {
        val root = binding.mainRoot
        root.viewTreeObserver.addOnGlobalLayoutListener {
            val visibleFrame = Rect()
            root.getWindowVisibleDisplayFrame(visibleFrame)
            val diff = root.rootView.height - visibleFrame.bottom
            val visible = diff > dp(120)
            if (visible != keyboardVisible) {
                keyboardVisible = visible
                animateBottomNav(!visible)
            }
        }
    }

    private fun animateBottomNav(visible: Boolean) {
        val nav = binding.bottomNav.bottomNavRoot
        navHeightAnimator?.cancel()

        val targetHeight = dp(76)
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
                        nav.layoutParams = nav.layoutParams.apply { height = dp(76) }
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
