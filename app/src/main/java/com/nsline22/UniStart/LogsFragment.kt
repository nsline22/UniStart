package com.nsline22.UniStart

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.fragment.app.Fragment
import com.nsline22.UniStart.databinding.FragmentLogsBinding

class LogsFragment : Fragment(), AnimatedTab {

    private var _binding: FragmentLogsBinding? = null
    private val binding get() = _binding!!

    private val handler = Handler(Looper.getMainLooper())
    private var polling = false
    private var firstLoad = true

    private val pollRunnable = object : Runnable {
        override fun run() {
            refreshLogs()
            if (polling) handler.postDelayed(this, 400)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLogsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupInput()
        setupClearButton()
        loadHistory()
        playEntrance()
    }

    override fun onResume() {
        super.onResume()
        if (!polling) {
            polling = true
            handler.post(pollRunnable)
        }
    }

    override fun onPause() {
        super.onPause()
        polling = false
        handler.removeCallbacks(pollRunnable)
        hideKeyboard()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        polling = false
        handler.removeCallbacksAndMessages(null)
        _binding = null
    }

    override fun playEntrance() {
        val b = _binding ?: return
        UiAnim.entrance(listOf(b.logPanel, b.inputBar), startDelay = 30, step = 70)
    }

    private fun setupInput() {
        binding.commandEditText.setOnClickListener { showKeyboard() }
        binding.commandEditText.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) showKeyboard()
        }
        binding.commandEditText.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
                sendCommandFromInput()
                true
            } else {
                false
            }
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
            binding.outputTextView.animate()
                .alpha(0f)
                .translationY(8f)
                .setDuration(150)
                .withEndAction {
                    binding.outputTextView.text = ""
                    (activity as? MainActivity)?.clearLogs()
                    (activity as? MainActivity)?.appendToHistory("Logs cleared")
                    binding.outputTextView.translationY = 0f
                    binding.outputTextView.animate().alpha(1f).setDuration(200).start()
                }
                .start()
        }
    }

    private fun loadHistory() {
        val prefs = requireContext().getSharedPreferences("UniStartPrefs", Context.MODE_PRIVATE)
        binding.outputTextView.text = prefs.getString("command_history", "") ?: ""
        scrollToBottom(immediate = true)
    }

    private fun refreshLogs() {
        val b = _binding ?: return
        val prefs = requireContext().getSharedPreferences("UniStartPrefs", Context.MODE_PRIVATE)
        val history = prefs.getString("command_history", "") ?: ""
        if (history == b.outputTextView.text.toString()) return

        val wasAtBottom = !b.logScrollView.canScrollVertically(1)
        b.outputTextView.text = history
        if (wasAtBottom || firstLoad) scrollToBottom(immediate = firstLoad)
        firstLoad = false
    }

    private fun sendCommandFromInput() {
        val command = binding.commandEditText.text.toString().trim()
        if (command.isEmpty()) return
        (activity as? MainActivity)?.sendCustomCommand(command)
        binding.commandEditText.text.clear()
        scrollToBottom()
    }

    private fun scrollToBottom(immediate: Boolean = false) {
        val b = _binding ?: return
        b.logScrollView.post {
            if (immediate) {
                b.logScrollView.scrollTo(0, b.outputTextView.bottom)
            } else {
                b.logScrollView.smoothScrollTo(0, b.outputTextView.bottom)
            }
        }
    }

    private fun showKeyboard() {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(binding.commandEditText, InputMethodManager.SHOW_IMPLICIT)
    }

    fun hideKeyboard() {
        if (_binding == null) return
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(binding.commandEditText.windowToken, 0)
        binding.commandEditText.clearFocus()
    }
}
