package com.nsline22.UniStart

import android.app.Activity
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment

object MessageUtils {

    fun showMessage(view: View, message: String) {
        val activity = view.context.findActivity()
        if (activity != null && !activity.isFinishing) {
            TopToast.show(activity, message)
        } else {
            Toast.makeText(view.context, message, Toast.LENGTH_SHORT).show()
        }
    }

    fun showMessageLong(view: View, message: String) = showMessage(view, message)
}

// Debounce click listener - предотвращает множественные нажатия
fun View.setDebouncedClickListener(debounceTime: Long = 1000L, action: (View) -> Unit) {
    var lastClickTime = 0L
    setOnClickListener { view ->
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastClickTime >= debounceTime) {
            lastClickTime = currentTime
            action(view)
        }
    }
}

fun Activity.showMessage(message: String) {
    val rootView = findViewById<View>(android.R.id.content)
    MessageUtils.showMessage(rootView, message)
}

fun Activity.showMessageLong(message: String) = showMessage(message)

fun Fragment.showMessage(message: String) {
    view?.let { MessageUtils.showMessage(it, message) }
}

fun Fragment.showMessageLong(message: String) = showMessage(message)
