package com.andres.tvdash

/** What a confirmation popup says before an action or setting change runs. */
data class Explanation(val title: String, val what: String, val performance: String, val goAhead: String)

object Explanations {
    val freeMemory = Explanation(
        title = "Free memory",
        what = "Closes the apps Android keeps cached in the background so they reopen quickly " +
            "(command: am kill-all). The app on screen, the launcher and system services keep running. " +
            "Nothing is stopped for good: Android refills the cache as you open apps again.",
        performance = "Frees a little RAM right now (usually 20–100 MB), which helps if you're about to open " +
            "a heavy app. The apps it closes start from scratch next time, so reopening them is a bit slower. " +
            "The gain lasts until the cache fills up again.",
        goAhead = "Free memory",
    )

    fun stopAllApps(apps: List<String>) = Explanation(
        title = "Stop all apps",
        what = "Force-stops every installed app except Projectivy, TV Dash and Shizuku " +
            "(command: am force-stop for each app, then am kill-all). A force-stopped app stays fully stopped, " +
            "including its background services, until you open it again.\n\n" +
            "Will stop: " + apps.ifEmpty { listOf("nothing, no other apps are installed") }.joinToString(", ") + ".",
        performance = "Frees the most RAM of any action (100 MB or more if a streaming app was open) and stops " +
            "background work such as Stremio's streaming server. Playback, downloads and anything an app was " +
            "doing in the background end. Every app opens from scratch next time and may forget where you were.",
        goAhead = "Stop apps",
    )

    val clearCaches = Explanation(
        title = "Clear caches",
        what = "Deletes the cache files of every app: thumbnails, artwork, temporary video chunks " +
            "(command: pm trim-caches). Logins, settings and downloads stay. " +
            "Projectivy's wallpaper may be cleared and need to be set again.",
        performance = "Frees storage. That only speeds things up when storage is nearly full; Android slows " +
            "down below about 10–15% free. Afterwards apps download their images again, so menus and " +
            "first launches are slower for a while. If you have plenty of free storage, there's little to gain.",
        goAhead = "Clear caches",
    )

    val optimizeApps = Explanation(
        title = "Optimize apps",
        what = "Compiles the code of your most-used apps ahead of time, based on how you use them " +
            "(command: cmd package bg-dexopt-job). Android normally does this on its own when the device " +
            "is idle; this runs it now. It takes about 30–60 seconds.",
        performance = "Apps start and scroll faster afterwards, most noticeably after app updates, which reset " +
            "the optimization. The CPU is busy while it runs, so the TV may lag until it finishes. " +
            "There's no lasting downside.",
        goAhead = "Optimize",
    )

    fun screensaver(turningOn: Boolean) = if (turningOn) Explanation(
        title = "Turn screensaver on",
        what = "Turns the screensaver back on (setting: screensaver_enabled = 1). The ambient screensaver " +
            "app is disabled, so Android may show a blank screen or a basic clock instead of photos.",
        performance = "No effect while you use apps. While the screensaver runs it uses some RAM and CPU, " +
            "and photo screensavers also use network.",
        goAhead = "Turn on",
    ) else Explanation(
        title = "Turn screensaver off",
        what = "Turns the screensaver off (setting: screensaver_enabled = 0). When idle, the TV goes straight " +
            "to sleep after the timeout in Settings > System > Energy.",
        performance = "Nothing runs in the background to draw a screensaver, which saves RAM and CPU while idle. " +
            "No effect while you use apps.",
        goAhead = "Turn off",
    )

    fun location(turningOn: Boolean) = if (turningOn) Explanation(
        title = "Turn location on",
        what = "Turns location services on in high-accuracy mode (setting: location_mode = 3). Apps and " +
            "Google Play Services can then ask for the device's location, estimated from Wi-Fi networks nearby.",
        performance = "Play Services does a bit more background work. A TV rarely needs location: streaming " +
            "apps take your region from your account and IP address.",
        goAhead = "Turn on",
    ) else Explanation(
        title = "Turn location off",
        what = "Turns location services off (setting: location_mode = 0). Apps can't get the device's location.",
        performance = "Slightly less background work for Google Play Services. Streaming apps keep working; " +
            "they take your region from your account and IP address.",
        goAhead = "Turn off",
    )

    fun animations(turningOn: Boolean) = if (turningOn) Explanation(
        title = "Turn animations on",
        what = "Sets window, transition and animator scales back to 1x, the Android default " +
            "(settings: window_animation_scale, transition_animation_scale, animator_duration_scale).",
        performance = "Menus and screens slide and fade again. It looks smoother, but every transition takes " +
            "longer and can stutter on this hardware.",
        goAhead = "Turn on",
    ) else Explanation(
        title = "Turn animations off",
        what = "Sets window, transition and animator scales to 0, so screens switch instantly " +
            "(settings: window_animation_scale, transition_animation_scale, animator_duration_scale).",
        performance = "The interface feels much snappier and the GPU does less work. Transitions cut instead " +
            "of sliding, and a few apps' loading spinners may look frozen.",
        goAhead = "Turn off",
    )
}
