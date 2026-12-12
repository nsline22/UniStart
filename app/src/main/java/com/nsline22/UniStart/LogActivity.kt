package com.nsline22.UniStart

import android.os.Bundle
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import com.nsline22.UniStart.databinding.ActivityLogBinding

class LogActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLogBinding
    private var isFirstLoad = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLogBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupViews()
        setupClearButton()
        loadCommandHistory()

        BottomNav.bind(this, binding.bottomNav, BottomNav.Tab.LOGS)

        // Entrance animation for the panel and input bar
        UiAnim.entrance(listOf(binding.logPanel, binding.inputBar), startDelay = 60, step = 90)

        startLogUpdates()
    }

    private fun setupViews() {
        setupCommandInput()
    }

    private fun setupCommandInput() {
        binding.commandEditText.setOnClickListener {
            showKeyboard()
        }

        binding.commandEditText.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                showKeyboard()
            }
        }

        binding.commandEditText.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
                sendCommandFromInput()
                return@setOnKeyListener true
            }
            return@setOnKeyListener false
        }

        binding.commandEditText.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                sendCommandFromInput()
                true
            } else {
                false
            }
        }

        binding.buttonSend.setOnClickListener {
            UiAnim.pressBounce(binding.buttonSend)
            sendCommandFromInput()
        }
    }

    private fun setupClearButton() {
        binding.clearLogsButton.setOnClickListener {
            UiAnim.pressBounce(binding.clearLogsButton)
            // Fade the old logs out, clear, fade back in.
            binding.outputTextView.animate()
                .alpha(0f).translationY(8f)
                .setDuration(160)
                .withEndAction {
                    clearLogs()
                    binding.outputTextView.translationY = 0f
                    binding.outputTextView.animate().alpha(1f).setDuration(200).start()
                }
                .start()
        }
    }

    private fun clearLogs() {
        binding.outputTextView.text = ""
        val prefs = getSharedPreferences("UniStartPrefs", MODE_PRIVATE)
        prefs.edit().putString("command_history", "").apply()
        addToLogs("Logs cleared")
    }

    private fun startLogUpdates() {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val runnable = object : Runnable {
            override fun run() {
                updateLogsFromSharedPreferences()
                handler.postDelayed(this, 500)
            }
        }
        handler.post(runnable)
    }

    private fun updateLogsFromSharedPreferences() {
        val prefs = getSharedPreferences("UniStartPrefs", MODE_PRIVATE)
        val currentHistory = prefs.getString("command_history", "") ?: ""
        val currentText = binding.outputTextView.text.toString()

        if (currentHistory != currentText) {
            binding.outputTextView.text = currentHistory

            if (shouldScrollToBottom()) {
                scrollToBottom()
            }
        }

        if (isFirstLoad) {
            isFirstLoad = false
        }
    }

    private fun showKeyboard() {
        try {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(binding.commandEditText, InputMethodManager.SHOW_IMPLICIT)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun hideKeyboard() {
        try {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(binding.commandEditText.windowToken, 0)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun sendCommandFromInput() {
        val command = binding.commandEditText.text.toString().trim()
        if (command.isNotEmpty()) {
            // Only send the command; MainActivity writes it to the log.
            sendCommandToMainActivity(command)

            binding.commandEditText.text.clear()
            scrollToBottom()
        }
    }

    private fun sendCommandToMainActivity(command: String) {
        MainActivity.instance?.sendCommandDirectly(command)
    }

    private fun addToLogs(text: String) {
        val currentText = binding.outputTextView.text.toString()
        val newText = if (currentText.isEmpty()) {
            text
        } else {
            "$currentText\n$text"
        }
        binding.outputTextView.text = newText
        scrollToBottom()

        val prefs = getSharedPreferences("UniStartPrefs", MODE_PRIVATE)
        prefs.edit().putString("command_history", newText).apply()
    }

    private fun shouldScrollToBottom(): Boolean {
        return isFirstLoad || binding.commandEditText.text?.isNotEmpty() == true
    }

    private fun scrollToBottom() {
        binding.logScrollView.post {
            binding.logScrollView.smoothScrollTo(0, binding.outputTextView.bottom)
        }
    }

    private fun loadCommandHistory() {
        val prefs = getSharedPreferences("UniStartPrefs", MODE_PRIVATE)
        val history = prefs.getString("command_history", "")
        history?.let {
            if (it.isNotEmpty()) {
                binding.outputTextView.text = it
                scrollToBottom()
            }
        }
    }

    override fun onBackPressed() {
        hideKeyboard()
        super.onBackPressed()
        overridePendingTransition(R.anim.us_fade_in, R.anim.us_fade_out)
    }

    override fun onPause() {
        super.onPause()
        hideKeyboard()
    }
}
