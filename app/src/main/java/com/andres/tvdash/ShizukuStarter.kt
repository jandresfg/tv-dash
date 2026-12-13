package com.andres.tvdash

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Presses Shizuku's "Start" button (Start via Wireless debugging) for the user.
 *
 * Shizuku's main screen can't be navigated with a TV remote: D-pad focus stops on the cards and
 * never reaches the buttons inside them, and Shizuku has no public intent to start itself. This
 * accessibility service watches only Shizuku's windows and clicks Start once, right after the
 * user presses "Start Shizuku" in TV Dash ([arm]). Otherwise it does nothing.
 *
 * One-time setup (from adb):
 *   adb shell settings put secure enabled_accessibility_services com.andres.tvdash/com.andres.tvdash.ShizukuStarterService
 *   adb shell settings put secure accessibility_enabled 1
 */
class ShizukuStarterService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (SystemClock.elapsedRealtime() > armedUntil) return
        val root = rootInActiveWindow ?: return
        if (root.packageName != SHIZUKU_PACKAGE) return
        val start = root.findAccessibilityNodeInfosByText("Start")
            .firstOrNull { it.text?.toString() == "Start" }
            ?: return
        val clickable = generateSequence(start) { it.parent }.firstOrNull { it.isClickable } ?: return
        if (clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            armedUntil = 0
            Log.i(TAG, "Pressed Start in Shizuku")
            returnWhenRunning(attempts = 20)
        }
    }

    /** Brings TV Dash back once Shizuku answers, instead of leaving the user on Shizuku's log screen. */
    private fun returnWhenRunning(attempts: Int) {
        handler.postDelayed({
            if (Shell.state() != Shell.State.NOT_RUNNING) {
                startActivity(
                    Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                )
            } else if (attempts > 1) {
                returnWhenRunning(attempts - 1)
            }
        }, 1000)
    }

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    override fun onInterrupt() {}

    companion object {
        private const val TAG = "TvDashStarter"

        /** Clicks are allowed until this time (elapsedRealtime), so the service acts once per request. */
        @Volatile private var armedUntil = 0L

        fun isEnabled(context: Context): Boolean {
            val me = ComponentName(context, ShizukuStarterService::class.java).flattenToString()
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            return enabled?.split(':')?.any { it.equals(me, ignoreCase = true) } == true
        }

        /** Opens Shizuku and, when the service is enabled, presses Start within the next 30 seconds. */
        fun startShizuku(context: Context) {
            if (isEnabled(context)) armedUntil = SystemClock.elapsedRealtime() + 30_000
            val pm = context.packageManager
            val intent = pm.getLeanbackLaunchIntentForPackage(SHIZUKU_PACKAGE)
                ?: pm.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
                ?: return
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        }
    }
}

const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
