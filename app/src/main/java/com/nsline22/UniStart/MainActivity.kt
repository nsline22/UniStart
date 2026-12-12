package com.nsline22.UniStart

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.*
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.nsline22.UniStart.databinding.ActivityMainBinding
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val uuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private var bluetoothSocket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null
    private var inputStream: InputStream? = null
    private var isConnected = false

    private val handler = Handler(Looper.getMainLooper())
    private val statusUpdateInterval = 1000L
    private val timeSyncInterval = 600000L
    private val REQUEST_PERMISSION_CODE = 1001

    private lateinit var sharedPreferences: SharedPreferences
    private val PREFS_NAME = "UniStartPrefs"
    private var devicePinCode = "9374"

    private var esp32Time = "--:--:--"
    private var esp32Date = "—/—"

    private val dataBuffer = StringBuilder()

    companion object {
        var instance: MainActivity? = null
    }

    private val statusUpdateRunnable = object : Runnable {
        override fun run() {
            if (isConnected) {
                sendCommandSilent("S")
            }
            handler.postDelayed(this, statusUpdateInterval)
        }
    }

    private val timeSyncRunnable = object : Runnable {
        override fun run() {
            if (isConnected) {
                syncTimeWithESP32Silent()
            }
            handler.postDelayed(this, timeSyncInterval)
        }
    }

    private fun requestBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val permission = Manifest.permission.BLUETOOTH_CONNECT
            val isGranted = ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

            if (!isGranted) {
                ActivityCompat.requestPermissions(this, arrayOf(permission), REQUEST_PERMISSION_CODE)
            } else {
                setupBluetooth()
            }
        } else {
            val locationPermission = Manifest.permission.ACCESS_FINE_LOCATION
            val isGranted = ContextCompat.checkSelfPermission(this, locationPermission) == PackageManager.PERMISSION_GRANTED

            if (!isGranted) {
                ActivityCompat.requestPermissions(this, arrayOf(locationPermission), REQUEST_PERMISSION_CODE)
            } else {
                setupBluetooth()
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSION_CODE) {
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
    }

    private fun showSettingsDialog() {
        val message = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            "Bluetooth permission is required. Please grant it in settings."
        } else {
            "Location permission is required for Bluetooth. Please grant it in settings."
        }

        val builder = com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
        builder.setTitle("Permission needed")
        builder.setMessage(message)
        builder.setPositiveButton("Open app settings") { _, _ ->
            val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            val uri = android.net.Uri.fromParts("package", packageName, null)
            intent.data = uri
            startActivity(intent)
        }
        builder.setNegativeButton("Exit") { _, _ -> finish() }
        builder.setCancelable(false)
        builder.show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            setTheme(R.style.Theme_Nsline22_Legacy)
        }

        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        instance = this

        sharedPreferences = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        applySavedTheme()
        devicePinCode = sharedPreferences.getString("device_pin", "0000") ?: "0000"

        initViews()
        setupButtons()
        updateUIForConnectedState(false)
        resetAllValues()

        requestBluetoothPermission()
        BottomNav.bind(this, binding.bottomNav, BottomNav.Tab.HOME)
        clearLogs()
        playEntranceAnimation()
    }

    private fun playEntranceAnimation() {
        UiAnim.entrance(
            listOf(
                binding.timeTextView,
                binding.dateTextView,
                binding.rowIgnitionStarter,
                binding.rowLed,
                binding.rowTemps,
                binding.rowVoltageFuel,
                binding.connectButton
            ),
            startDelay = 60,
            step = 60
        )
    }

    private fun applySavedTheme() {
        if (!::sharedPreferences.isInitialized) return

        val theme = sharedPreferences.getInt("app_theme", 2)
        when (theme) {
            0 -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            1 -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            2 -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        }
    }

    private fun initViews() {
        val indicator = binding.connectionIndicator
        val drawable = ContextCompat.getDrawable(this, R.drawable.connection_indicator)?.mutate()
        drawable?.setTint(ContextCompat.getColor(this, R.color.disconnected_color))
        indicator.background = drawable
    }

    @SuppressLint("MissingPermission")
    private fun setupBluetooth() {
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
        if (bluetoothAdapter == null) {
            showMessage("Bluetooth not supported")
            return
        }
    }

    fun clearLogs() {
        val prefs = getSharedPreferences("UniStartPrefs", MODE_PRIVATE)
        prefs.edit().putString("command_history", "").apply()
    }

    fun openLogsWithClear() {
        clearLogs()
        val intent = Intent(this, LogActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        startActivity(intent)
        overridePendingTransition(R.anim.us_fade_in, R.anim.us_fade_out)
    }

    private fun setupButtons() {
        // Connect button
        binding.connectButton.setDebouncedClickListener(2000L) {
            UiAnim.pressBounce(binding.connectButton)
            if (isConnected) disconnectBluetooth() else {
                val deviceAddress = sharedPreferences.getString("selected_device", null)
                if (deviceAddress != null) {
                    connectToDevice(deviceAddress)
                } else {
                    showMessage("No device selected. Please run onboarding again.")
                }
            }
        }

        // Unlock button
        binding.buttonU.setDebouncedClickListener(2000L) {
            UiAnim.pressBounce(binding.buttonU)
            sendCommand(devicePinCode)
            addToCommandHistory("> Unlock PIN sent")
        }

        binding.ignitionContainer.setOnClickListener {
            UiAnim.pressBounce(binding.rowIgnitionStarter)
            sendCommand("1")
        }

        binding.starterContainer.setOnClickListener {
            UiAnim.pressBounce(binding.rowIgnitionStarter)
            sendCommand("2")
        }

        binding.ledContainer.setOnClickListener {
            UiAnim.pressBounce(binding.rowLed)
            sendCommand("L")
        }

        // "Tap to Change" half of the LED pill
        binding.ledChangeButton.setOnClickListener {
            UiAnim.pressBounce(binding.ledDot)
            sendCommand("L")
        }
    }

    /** Purple dot next to "Tap to Change" pulses while the LED is ON. */
    private fun setLedDotActive(active: Boolean) {
        val dot = binding.ledDot
        dot.clearAnimation()
        if (active) {
            dot.startAnimation(android.view.animation.AnimationUtils.loadAnimation(this, R.anim.us_pulse))
        } else {
            dot.alpha = 1f
        }
    }

    /** Rounded highlight behind Fuel Level grows with the reported fuel percentage. */
    private fun updateFuelHighlight(percent: Int?) {
        val highlight = binding.fuelHighlight
        val container = binding.fuelContainer
        if (percent == null) {
            highlight.animate().alpha(0f).setDuration(250).start()
            return
        }
        val maxWidth = (container.width * 0.86f).toInt()
        if (maxWidth <= 0) {
            container.post { updateFuelHighlight(percent) }
            return
        }
        val targetWidth = (maxWidth * (percent.coerceIn(0, 100) / 100f)).toInt()
            .coerceAtLeast(resources.getDimensionPixelSize(R.dimen.fuel_highlight_min))
        highlight.animate().alpha(1f).setDuration(250).start()
        val animator = android.animation.ValueAnimator.ofInt(highlight.width, targetWidth)
        animator.duration = 500
        animator.interpolator = android.view.animation.DecelerateInterpolator(1.5f)
        animator.addUpdateListener {
            val params = highlight.layoutParams
            params.width = it.animatedValue as Int
            highlight.layoutParams = params
        }
        animator.start()
    }

    @SuppressLint("MissingPermission")
    private fun connectToDevice(deviceAddress: String) {
        showMessage("Connecting...")
        startBlinkingIndicator()

        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
        if (bluetoothAdapter == null) {
            showMessage("Bluetooth not supported")
            stopBlinkingIndicator()
            return
        }

        val device = bluetoothAdapter.getRemoteDevice(deviceAddress)
        if (device == null) {
            showMessage("Device not found")
            stopBlinkingIndicator()
            return
        }

        Thread {
            try {
                bluetoothSocket = device.createRfcommSocketToServiceRecord(uuid)
                bluetoothSocket?.connect()

                outputStream = bluetoothSocket?.outputStream
                inputStream = bluetoothSocket?.inputStream

                runOnUiThread {
                    isConnected = true
                    binding.connectButtonText.text = getString(R.string.disconnect)
                    showMessage("Connected to ${device.name}")
                    updateUIForConnectedState(true)
                    stopBlinkingIndicator()

                    startDataReceiving()
                    handler.postDelayed(statusUpdateRunnable, statusUpdateInterval)

                    handler.postDelayed({
                        syncTimeWithESP32()
                    }, 2000)

                    handler.postDelayed(timeSyncRunnable, timeSyncInterval)
                }
            } catch (e: IOException) {
                runOnUiThread {
                    showMessage("Connection error: ${e.message}")
                    disconnectBluetooth()
                    stopBlinkingIndicator()
                }
            }
        }.start()
    }

    private fun startDataReceiving() {
        Thread {
            val buffer = ByteArray(1024)
            var bytes: Int

            while (isConnected) {
                try {
                    bytes = inputStream?.read(buffer) ?: -1
                    if (bytes > 0) {
                        val receivedData = String(buffer, 0, bytes)
                        dataBuffer.append(receivedData)

                        var newlineIndex = dataBuffer.indexOf("\n")
                        while (newlineIndex != -1) {
                            val line = dataBuffer.substring(0, newlineIndex).trim()
                            dataBuffer.delete(0, newlineIndex + 1)

                            if (line.isNotEmpty()) {
                                runOnUiThread {
                                    processReceivedLine(line)
                                }
                            }

                            newlineIndex = dataBuffer.indexOf("\n")
                        }
                    }
                } catch (e: IOException) {
                    if (isConnected) {
                        runOnUiThread {
                            showMessage("Data receive error: ${e.message}")
                            disconnectBluetooth()
                        }
                    }
                    break
                } catch (e: Exception) {
                    if (isConnected) {
                        runOnUiThread {
                            showMessage("Data receive error: ${e.message}")
                            disconnectBluetooth()
                        }
                    }
                    break
                }
            }
        }.start()
    }

    private fun processReceivedLine(line: String) {
        when {
            line.startsWith("I-") -> {
                val status = if (line.contains("1")) "ON" else "OFF"
                UiAnim.setTextAnimated(binding.ignitionStatus, status)
            }
            line.startsWith("S-") -> {
                val status = if (line.contains("1")) "ON" else "OFF"
                UiAnim.setTextAnimated(binding.starterStatus, status)
            }
            line.startsWith("L-") -> {
                val on = line.contains("1")
                UiAnim.setTextAnimated(binding.ledStatus, if (on) "ON" else "OFF")
                setLedDotActive(on)
            }
            line.startsWith("T-") -> {
                val timeData = line.substring(2).trim()
                if (timeData.length >= 19) {
                    val datePart = timeData.substring(0, 10)
                    val timePart = timeData.substring(11, 19)

                    val dateComponents = datePart.split("-")
                    if (dateComponents.size == 3) {
                        esp32Date = "${dateComponents[2]}/${dateComponents[1]}"
                    }

                    esp32Time = timePart

                    UiAnim.setTextCrossfade(binding.timeTextView, esp32Time)
                    UiAnim.setTextCrossfade(binding.dateTextView, esp32Date)
                }
            }
            line.startsWith("V-") -> {
                val voltage = line.substring(2).trim()
                UiAnim.setTextAnimated(binding.voltageStatus, "${voltage}V")
            }
            line.startsWith("ETEMP-") -> {
                val temp = line.substring(6).trim()
                val value = if (temp.isNotEmpty() && temp != "nan" && temp != "-127.00") "${temp}°C" else "—°C"
                UiAnim.setTextAnimated(binding.engineTempStatus, value)
            }
            line.startsWith("STEMP-") -> {
                val temp = line.substring(6).trim()
                val value = if (temp.isNotEmpty() && temp != "nan" && temp != "-127.00") "${temp}°C" else "—°C"
                UiAnim.setTextAnimated(binding.streetTempStatus, value)
            }
            line.startsWith("F-") -> {
                val fuelLevel = line.substring(2).trim()
                if (fuelLevel.isNotEmpty() && fuelLevel != "nan") {
                    val fuelInt = fuelLevel.toFloatOrNull()?.toInt() ?: 0
                    UiAnim.setTextAnimated(binding.fuelLevel, "$fuelInt %")
                    updateFuelHighlight(fuelInt)
                } else {
                    UiAnim.setTextAnimated(binding.fuelLevel, "— %")
                    updateFuelHighlight(null)
                }
            }
            else -> {
                if (line.isNotEmpty() && !line.startsWith("I-") && !line.startsWith("S-") &&
                    !line.startsWith("L-") && !line.startsWith("T-") && !line.startsWith("V-") &&
                    !line.startsWith("ETEMP-") && !line.startsWith("STEMP-") && !line.startsWith("F-")) {

                    val filteredLine = if (line.contains(devicePinCode)) {
                        line.replace(devicePinCode, "****")
                    } else {
                        line
                    }
                    addToCommandHistory(filteredLine)
                }
            }
        }
    }

    fun syncTimeWithESP32() {
        if (!isConnected) {
            showMessage("Not connected to ESP32")
            return
        }

        val calendar = Calendar.getInstance()
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val currentTime = dateFormat.format(calendar.time)

        val syncCommand = "D:$currentTime"

        sendCommandSilent(syncCommand)

        addToCommandHistory("Time synced: $currentTime")
        showMessage("Time synchronized")
    }

    private fun syncTimeWithESP32Silent() {
        if (!isConnected) return

        val calendar = Calendar.getInstance()
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val currentTime = dateFormat.format(calendar.time)

        val syncCommand = "D:$currentTime"
        sendCommandSilent(syncCommand)
    }

    private fun startBlinkingIndicator() {
        runOnUiThread {
            val indicator = binding.connectionIndicator
            val animation = android.view.animation.AnimationUtils.loadAnimation(this, R.anim.blink_animation)
            indicator.startAnimation(animation)
            val drawable = ContextCompat.getDrawable(this, R.drawable.connection_indicator)?.mutate()
            drawable?.setTint(ContextCompat.getColor(this, R.color.connecting_color))
            indicator.background = drawable
        }
    }

    private fun stopBlinkingIndicator() {
        runOnUiThread {
            val indicator = binding.connectionIndicator
            indicator.clearAnimation()
            indicator.alpha = 1f
            val drawable = ContextCompat.getDrawable(this, R.drawable.connection_indicator)?.mutate()
            drawable?.setTint(ContextCompat.getColor(this, R.color.disconnected_color))
            indicator.background = drawable
        }
    }

    private fun disconnectBluetooth() {
        try {
            handler.removeCallbacks(statusUpdateRunnable)
            handler.removeCallbacks(timeSyncRunnable)
            isConnected = false
            bluetoothSocket?.close()
            outputStream?.close()
            inputStream?.close()
        } catch (e: IOException) {
            showMessage("Disconnect error: ${e.message}")
        } finally {
            bluetoothSocket = null
            outputStream = null
            inputStream = null

            runOnUiThread {
                binding.connectButtonText.text = getString(R.string.connect)
                updateUIForConnectedState(false)
                showMessage("Disconnected")
                stopBlinkingIndicator()

                esp32Time = "--:--:--"
                esp32Date = "—/—"

                resetAllValues()
            }
        }
    }

    private fun resetAllValues() {
        runOnUiThread {
            binding.ignitionStatus.text = "OFF"
            binding.starterStatus.text = "OFF"
            binding.ledStatus.text = "OFF"
            binding.voltageStatus.text = "0.0V"
            binding.engineTempStatus.text = "—°C"
            binding.streetTempStatus.text = "—°C"
            binding.fuelLevel.text = "— %"
            binding.timeTextView.text = esp32Time
            binding.dateTextView.text = esp32Date
            setLedDotActive(false)
            updateFuelHighlight(null)
        }
    }

    private fun sendCommand(command: String) {
        sendCommandToESP32(command, shouldLog = true)
    }

    fun sendCommandSilent(command: String) {
        sendCommandToESP32(command, shouldLog = false)
    }

    fun sendCommandDirectly(command: String) {
        runOnUiThread {
            sendCommandToESP32(command, shouldLog = true)
        }
    }

    private fun sendCommandToESP32(command: String, shouldLog: Boolean) {
        if (!isConnected) {
            showMessage("Not connected to ESP32")
            if (shouldLog) {
                val filteredCommand = if (command.contains(devicePinCode)) {
                    command.replace(devicePinCode, "****")
                } else {
                    command
                }
                addToCommandHistory("> $filteredCommand (not connected)")
            }
            return
        }

        val cleanCommand = command.trim()

        if (shouldLog) {
            val filteredCommand = if (cleanCommand.contains(devicePinCode)) {
                cleanCommand.replace(devicePinCode, "****")
            } else {
                cleanCommand
            }
            addToCommandHistory("> $filteredCommand")
        }

        Thread {
            try {
                val commandToSend = if (cleanCommand.endsWith("\n")) cleanCommand else "$cleanCommand\n"
                outputStream?.write(commandToSend.toByteArray())
                outputStream?.flush()
            } catch (e: IOException) {
                runOnUiThread {
                    showMessage("Send error: ${e.message}")
                    addToCommandHistory("Error: ${e.message}")
                    disconnectBluetooth()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    showMessage("Unexpected error: ${e.message}")
                }
            }
        }.start()
    }

    private fun addToCommandHistory(text: String) {
        val prefs = getSharedPreferences("UniStartPrefs", MODE_PRIVATE)
        val currentHistory = prefs.getString("command_history", "") ?: ""

        val newHistory = if (currentHistory.isEmpty()) {
            text
        } else {
            "$currentHistory\n$text"
        }

        val limitedHistory = if (newHistory.length > 5000) {
            newHistory.lines().takeLast(100).joinToString("\n")
        } else {
            newHistory
        }

        prefs.edit().putString("command_history", limitedHistory).apply()
    }

    private fun updateUIForConnectedState(connected: Boolean) {
        binding.connectButtonText.text = if (connected) getString(R.string.disconnect) else getString(R.string.connect)
        handler.postDelayed({
            val indicator = binding.connectionIndicator
            val color = if (connected) {
                ContextCompat.getColor(this, R.color.connected_color)
            } else {
                ContextCompat.getColor(this, R.color.disconnected_color)
            }
            val drawable = ContextCompat.getDrawable(this, R.drawable.connection_indicator)?.mutate()
            drawable?.setTint(color)
            indicator.background = drawable
        }, 500)
    }

    public override fun onResume() {
        super.onResume()
        applySavedTheme()
        devicePinCode = sharedPreferences.getString("device_pin", "0000") ?: "0000"
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        disconnectBluetooth()
        handler.removeCallbacksAndMessages(null)
    }
}