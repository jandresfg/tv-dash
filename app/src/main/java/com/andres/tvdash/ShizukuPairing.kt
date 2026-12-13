package com.andres.tvdash

import android.app.Notification
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * Pairs Shizuku with Wireless debugging on Android TV.
 *
 * Shizuku asks for the pairing code in a notification with an inline reply box, and Google TV
 * has no UI to answer it. This listener keeps Shizuku's "Enter pairing code" action, and
 * [PairShizukuReceiver] answers it with the code.
 *
 * One-time setup (from adb):
 *   adb shell cmd notification allow_listener com.andres.tvdash/com.andres.tvdash.ShizukuPairingListener
 */
class ShizukuPairingListener : NotificationListenerService() {
    override fun onListenerConnected() {
        instance = this
    }

    override fun onListenerDisconnected() {
        instance = null
    }

    companion object {
        @Volatile var instance: ShizukuPairingListener? = null

        /** Shizuku's current notification action that takes the pairing code, if any. */
        fun pairingAction(): Notification.Action? =
            instance?.activeNotifications.orEmpty()
                .filter { it.packageName == SHIZUKU }
                .flatMap { it.notification.actions.orEmpty().toList() }
                .firstOrNull { !it.remoteInputs.isNullOrEmpty() }
    }
}

/**
 * Sends a pairing code to Shizuku. Only the shell can send it (it holds the DUMP permission):
 *   adb shell am broadcast -n com.andres.tvdash/.PairShizukuReceiver --es code 123456
 */
class PairShizukuReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val code = intent.getStringExtra("code")
        val action = ShizukuPairingListener.pairingAction()
        when {
            code.isNullOrBlank() -> fail("no code given")
            ShizukuPairingListener.instance == null -> fail("notification access not granted")
            action == null -> fail("no Shizuku pairing notification; open Pair device with pairing code first")
            else -> {
                val fill = Intent()
                RemoteInput.addResultsToIntent(
                    action.remoteInputs,
                    fill,
                    Bundle().apply { action.remoteInputs.forEach { putCharSequence(it.resultKey, code) } },
                )
                action.actionIntent.send(context, 0, fill)
                resultData = "sent"
                Log.i(TAG, "Sent pairing code to Shizuku")
            }
        }
    }

    private fun fail(reason: String) {
        resultData = "failed: $reason"
        Log.w(TAG, "Pairing failed: $reason")
    }

    private companion object { const val TAG = "TvDashPairing" }
}

private const val SHIZUKU = "moe.shizuku.privileged.api"
