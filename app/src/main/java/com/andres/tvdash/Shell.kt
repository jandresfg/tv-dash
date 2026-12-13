package com.andres.tvdash

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

/**
 * Runs shell commands with adb shell privileges through Shizuku.
 *
 * Shizuku 13 hides `newProcess` from its public API, so it is called through
 * reflection. Every call blocks; run it off the main thread.
 */
object Shell {
    enum class State { NOT_RUNNING, NO_PERMISSION, READY }

    fun state(): State = try {
        when {
            !Shizuku.pingBinder() -> State.NOT_RUNNING
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> State.NO_PERMISSION
            else -> State.READY
        }
    } catch (e: Throwable) {
        State.NOT_RUNNING
    }

    private val newProcess by lazy {
        Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        ).apply { isAccessible = true }
    }

    fun run(command: String): String {
        val process = newProcess.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
        val out = process.inputStream.bufferedReader().readText()
        process.errorStream.bufferedReader().readText()
        process.waitFor()
        return out.trim()
    }
}
