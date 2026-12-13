package com.andres.tvdash

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import android.os.StatFs

data class Usage(val used: Long, val total: Long) {
    val fraction: Float get() = if (total == 0L) 0f else used.toFloat() / total
}

/** One row in the RAM or storage breakdown. */
data class Entry(val name: String, val detail: String, val bytes: Long)

data class Tweaks(val screensaverOn: Boolean, val locationOn: Boolean, val animationsOn: Boolean)

/** Reads device status and runs the cleanup actions. */
class Device(private val context: Context) {

    /** Packages that "Stop all apps" never touches. */
    private val keep = setOf(
        context.packageName,
        "com.spocky.projengmenu", // Projectivy Launcher
        "moe.shizuku.privileged.api", // stopping Shizuku would kill our own privileges
    )

    private var lastCpu: LongArray? = null

    fun ram(): Usage {
        val info = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        return Usage(info.totalMem - info.availMem, info.totalMem)
    }

    fun storage(): Usage {
        val fs = StatFs(Environment.getDataDirectory().path)
        return Usage(fs.totalBytes - fs.availableBytes, fs.totalBytes)
    }

    /** CPU load since the previous call, from 0 to 1. Needs Shizuku; apps can't read /proc/stat. */
    fun cpu(): Float? {
        val fields = Shell.run("head -1 /proc/stat").split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
        if (fields.size < 4) return null
        val idle = fields[3] + fields.getOrElse(4) { 0 }
        val now = longArrayOf(fields.sum(), idle)
        val prev = lastCpu
        lastCpu = now
        if (prev == null) return null
        val total = now[0] - prev[0]
        return if (total <= 0) null else 1f - (now[1] - prev[1]).toFloat() / total
    }

    /** Hottest sensor in °C. The thermal sysfs files are unreadable for shell, so this asks thermalservice. */
    fun temperature(): Float? =
        Regex("mValue=([0-9.]+)")
            .findAll(Shell.run("dumpsys thermalservice | sed -n '/Current temperatures from HAL/,/^[^\\t]/p'"))
            .mapNotNull { it.groupValues[1].toFloatOrNull() }
            .maxOrNull()

    fun tweaks() = Tweaks(
        screensaverOn = Shell.run("settings get secure screensaver_enabled") == "1",
        locationOn = Shell.run("settings get secure location_mode") != "0",
        animationsOn = Shell.run("settings get global window_animation_scale").toFloatOrNull()?.let { it > 0f } ?: true,
    )

    fun setScreensaver(on: Boolean) { Shell.run("settings put secure screensaver_enabled ${if (on) 1 else 0}") }

    fun setLocation(on: Boolean) { Shell.run("settings put secure location_mode ${if (on) 3 else 0}") }

    fun setAnimations(on: Boolean) {
        val scale = if (on) "1.0" else "0.0"
        Shell.run(listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
            .joinToString(";") { "settings put global $it $scale" })
    }

    fun freeMemory(): String = withRamDelta { Shell.run("am kill-all") }

    /** Packages "Stop all apps" would stop. */
    fun stopCandidates(): List<String> =
        Shell.run("pm list packages -3").lines()
            .map { it.removePrefix("package:").trim() }
            .filter { it.isNotEmpty() && it !in keep }

    fun label(packageName: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (e: Exception) {
        packageName
    }

    /** RAM use per process (PSS), largest first. Needs Shizuku for dumpsys. */
    fun ramByProcess(): List<Entry> {
        val out = Shell.run("dumpsys meminfo")
        val section = out.substringAfter("Total PSS by process:", "").substringBefore("Total PSS by OOM")
        val line = Regex("""^\s*([\d,]+)K: (\S+) \(pid \d+""")
        return section.lines().mapNotNull { line.find(it) }.map { m ->
            val kb = m.groupValues[1].replace(",", "").toLong()
            val process = m.groupValues[2]
            val pkg = process.substringBefore(":")
            val name = label(pkg).let { if (it == pkg) process else it }
            val detail = buildList {
                if (name != process) add(process.substringAfter(":", "").ifEmpty { pkg })
            }.joinToString()
            Entry(name, detail, kb * 1024)
        }.sortedByDescending { it.bytes }
    }

    /**
     * Storage per app (code + data, which includes cache), largest first.
     * Grants TV Dash the usage-stats app op through Shizuku so StorageStatsManager answers live.
     */
    fun storageByApp(): List<Entry> {
        Shell.run("appops set ${context.packageName} GET_USAGE_STATS allow")
        val stats = context.getSystemService(android.app.usage.StorageStatsManager::class.java)
        val user = android.os.Process.myUserHandle()
        return context.packageManager.getInstalledApplications(0).mapNotNull { app ->
            runCatching {
                val s = stats.queryStatsForPackage(android.os.storage.StorageManager.UUID_DEFAULT, app.packageName, user)
                Entry(
                    name = label(app.packageName),
                    detail = "app ${mb(s.appBytes)} · data ${mb(s.dataBytes - s.cacheBytes)} · cache ${mb(s.cacheBytes)}",
                    bytes = s.appBytes + s.dataBytes,
                )
            }.getOrNull()
        }.filter { it.bytes > 0 }.sortedByDescending { it.bytes }
    }

    fun stopAllApps(): String {
        val packages = stopCandidates()
        val freed = withRamDelta {
            Shell.run(packages.joinToString(";") { "am force-stop $it" } + ";am kill-all")
        }
        return "Stopped ${packages.size} apps. $freed"
    }

    fun clearCaches(): String {
        val before = storage().used
        Shell.run("pm trim-caches 999G")
        return "Cleared ${mb(before - storage().used)} of cache"
    }

    fun optimizeApps(): String {
        Shell.run("cmd package bg-dexopt-job")
        return "Apps optimized"
    }

    private fun withRamDelta(action: () -> Unit): String {
        val before = ram().used
        action()
        Thread.sleep(1500)
        return "Freed ${mb(before - ram().used)} of RAM"
    }
}

fun mb(bytes: Long): String = "${(bytes.coerceAtLeast(0) / 1_000_000)} MB"

fun gb(bytes: Long): String = "%.1f GB".format(bytes / 1e9)
