package com.printeasy.desktop.ui

import java.io.File
import java.util.Locale
import java.util.Properties

/**
 * User-selectable theme preference. SYSTEM is the default so the desktop app
 * matches Windows Light/Dark mode automatically on first launch.
 */
enum class ThemePreference(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    fun next(): ThemePreference = when (this) {
        SYSTEM -> LIGHT
        LIGHT -> DARK
        DARK -> SYSTEM
    }
}

data class DesktopUiPrefs(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val sidebarCollapsed: Boolean = false,
)

/**
 * Lightweight local persistence for Desktop UI preferences stored in
 * ~/.printeasy/ui_prefs.properties (zero extra dependencies).
 */
object DesktopPreferences {
    private val prefsFile: File by lazy {
        val dir = File(System.getProperty("user.home"), ".printeasy")
        if (!dir.exists()) dir.mkdirs()
        File(dir, "ui_prefs.properties")
    }

    fun load(): DesktopUiPrefs {
        if (!prefsFile.exists()) return DesktopUiPrefs()
        return runCatching {
            val props = Properties()
            prefsFile.inputStream().use { props.load(it) }
            val theme = props.getProperty("theme")
                ?.let { raw -> runCatching { ThemePreference.valueOf(raw) }.getOrNull() }
                ?: ThemePreference.SYSTEM
            val collapsed = props.getProperty("sidebarCollapsed")?.toBooleanStrictOrNull() ?: false
            DesktopUiPrefs(themePreference = theme, sidebarCollapsed = collapsed)
        }.getOrDefault(DesktopUiPrefs())
    }

    fun save(prefs: DesktopUiPrefs) {
        runCatching {
            val props = Properties().apply {
                setProperty("theme", prefs.themePreference.name)
                setProperty("sidebarCollapsed", prefs.sidebarCollapsed.toString())
            }
            prefsFile.outputStream().use { props.store(it, "Print Easy Desktop UI Preferences") }
        }
    }

    /**
     * Detects the host OS Light/Dark mode cleanly:
     * - Windows: queries HKCU\...\Themes\Personalize\AppsUseLightTheme (0x0 = Dark)
     * - macOS: queries `defaults read -g AppleInterfaceStyle`
     * - Linux: queries GNOME color-scheme / GTK theme preference
     * Falls back to Light (false) if unavailable.
     */
    fun detectSystemDarkTheme(): Boolean {
        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
        return when {
            os.contains("win") -> detectWindowsDarkTheme()
            os.contains("mac") -> detectMacDarkTheme()
            else -> detectLinuxDarkTheme()
        }
    }

    private fun detectWindowsDarkTheme(): Boolean = runCatching {
        val output = runProcess(
            "reg",
            "query",
            "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
            "/v",
            "AppsUseLightTheme",
        )
        // Expected line: "    AppsUseLightTheme    REG_DWORD    0x0" (dark) or "0x1" (light)
        output.contains("0x0") || Regex("""\b0\s*$""", RegexOption.MULTILINE).containsMatchIn(output)
    }.getOrDefault(false)

    private fun detectMacDarkTheme(): Boolean = runCatching {
        runProcess("defaults", "read", "-g", "AppleInterfaceStyle")
            .trim()
            .equals("Dark", ignoreCase = true)
    }.getOrDefault(false)

    private fun detectLinuxDarkTheme(): Boolean = runCatching {
        val scheme = runProcess("gsettings", "get", "org.gnome.desktop.interface", "color-scheme")
        scheme.contains("prefer-dark", ignoreCase = true)
    }.getOrDefault(false)

    private fun runProcess(vararg command: String): String {
        val proc = ProcessBuilder(*command)
            .redirectErrorStream(true)
            .start()
        val text = proc.inputStream.bufferedReader().use { it.readText() }
        proc.waitFor()
        return text
    }
}
