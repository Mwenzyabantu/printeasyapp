package com.printeasy.desktop.ui

import com.printeasy.desktop.copilot.AutonomyMode
import com.printeasy.desktop.copilot.CopilotPermission
import com.printeasy.desktop.copilot.DesktopRole
import com.printeasy.desktop.copilot.SafetyCaps
import com.printeasy.desktop.print.DuplexOption
import com.printeasy.desktop.print.PaperSizeOption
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

/**
 * Complete persistent Desktop preferences saved to ~/.printeasy/ui_prefs.properties.
 * Stores appearance, user-chosen default printers, print defaults, shop rates,
 * and daily Copilot autonomy/safety defaults so users configure once and keep it forever.
 */
data class DesktopUiPrefs(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val sidebarCollapsed: Boolean = false,
    val copilotDockOpen: Boolean = false,
    // User-controlled Printer & Print Defaults (empty string = follow OS default)
    val defaultBwPrinterName: String = "",
    val defaultColorPrinterName: String = "",
    val defaultCopies: Int = 1,
    val defaultPaperSize: PaperSizeOption = PaperSizeOption.A4,
    val defaultDuplex: DuplexOption = DuplexOption.ONE_SIDED,
    val defaultSmartSplit: Boolean = true,
    // User-editable pricing rates
    val bwRateZmw: Double = 1.5,
    val colorRateZmw: Double = 5.0,
    // Daily Copilot defaults (persisted across sessions & restarts)
    val defaultCopilotMode: AutonomyMode = AutonomyMode.INTERACTIVE,
    val defaultCopilotPermissions: Set<CopilotPermission> = CopilotPermission.roleDefaults(DesktopRole.SHOP_OWNER),
    val hasCustomCopilotPermissions: Boolean = false,
    val maxAutoPrintPages: Int = 30,
    val maxAutoPrintTotalZmw: Double = 100.0,
    val requireColorApprovalAbovePages: Int = 5,
    val preSpoolCancelSeconds: Int = 3,
    val autoStartLanSync: Boolean = true,
) {
    fun safetyCaps(): SafetyCaps = SafetyCaps(
        maxAutoPrintPages = maxAutoPrintPages.coerceIn(1, 500),
        maxAutoPrintTotalZmw = maxAutoPrintTotalZmw.coerceIn(1.0, 50000.0),
        requireApprovalForColorAbovePages = requireColorApprovalAbovePages.coerceIn(0, 500),
        preSpoolCancelSeconds = preSpoolCancelSeconds.coerceIn(0, 30),
        allowDeleteOrRefund = false,
    )

    fun effectiveCopilotPermissions(role: DesktopRole): Set<CopilotPermission> {
        val roleMax = CopilotPermission.roleMaximum(role)
        return if (hasCustomCopilotPermissions) {
            defaultCopilotPermissions.intersect(roleMax)
        } else {
            CopilotPermission.roleDefaults(role)
        }
    }
}

/**
 * Lightweight local persistence for Desktop UI, Printer & Copilot preferences
 * stored in ~/.printeasy/ui_prefs.properties (zero extra dependencies).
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
                ?.let { runCatching { ThemePreference.valueOf(it) }.getOrNull() }
                ?: ThemePreference.SYSTEM
            val collapsed = props.getProperty("sidebarCollapsed")?.toBooleanStrictOrNull() ?: false
            val dockOpen = props.getProperty("copilotDockOpen")?.toBooleanStrictOrNull() ?: false
            val bwPrinter = props.getProperty("defaultBwPrinterName").orEmpty()
            val colorPrinter = props.getProperty("defaultColorPrinterName").orEmpty()
            val copies = props.getProperty("defaultCopies")?.toIntOrNull()?.coerceIn(1, 200) ?: 1
            val paper = props.getProperty("defaultPaperSize")
                ?.let { runCatching { PaperSizeOption.valueOf(it) }.getOrNull() }
                ?: PaperSizeOption.A4
            val duplex = props.getProperty("defaultDuplex")
                ?.let { runCatching { DuplexOption.valueOf(it) }.getOrNull() }
                ?: DuplexOption.ONE_SIDED
            val smartSplit = props.getProperty("defaultSmartSplit")?.toBooleanStrictOrNull() ?: true
            val bwRate = props.getProperty("bwRateZmw")?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 1.5
            val colorRate = props.getProperty("colorRateZmw")?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 5.0
            val mode = props.getProperty("defaultCopilotMode")
                ?.let { runCatching { AutonomyMode.valueOf(it) }.getOrNull() }
                ?: AutonomyMode.INTERACTIVE
            val hasCustomPerms = props.getProperty("hasCustomCopilotPermissions")?.toBooleanStrictOrNull() ?: false
            val permNames = props.getProperty("defaultCopilotPermissions")
                ?.split(',')
                ?.mapNotNull { name -> name.trim().takeIf { it.isNotEmpty() }?.let { runCatching { CopilotPermission.valueOf(it) }.getOrNull() } }
                ?.toSet()
                ?: CopilotPermission.roleDefaults(DesktopRole.SHOP_OWNER)
            val maxPages = props.getProperty("maxAutoPrintPages")?.toIntOrNull()?.coerceIn(1, 500) ?: 30
            val maxTotal = props.getProperty("maxAutoPrintTotalZmw")?.toDoubleOrNull()?.coerceIn(1.0, 50000.0) ?: 100.0
            val colorCap = props.getProperty("requireColorApprovalAbovePages")?.toIntOrNull()?.coerceIn(0, 500) ?: 5
            val cancelSec = props.getProperty("preSpoolCancelSeconds")?.toIntOrNull()?.coerceIn(0, 30) ?: 3
            val autoLan = props.getProperty("autoStartLanSync")?.toBooleanStrictOrNull() ?: true

            DesktopUiPrefs(
                themePreference = theme,
                sidebarCollapsed = collapsed,
                copilotDockOpen = dockOpen,
                defaultBwPrinterName = bwPrinter,
                defaultColorPrinterName = colorPrinter,
                defaultCopies = copies,
                defaultPaperSize = paper,
                defaultDuplex = duplex,
                defaultSmartSplit = smartSplit,
                bwRateZmw = bwRate,
                colorRateZmw = colorRate,
                defaultCopilotMode = mode,
                defaultCopilotPermissions = permNames,
                hasCustomCopilotPermissions = hasCustomPerms,
                maxAutoPrintPages = maxPages,
                maxAutoPrintTotalZmw = maxTotal,
                requireColorApprovalAbovePages = colorCap,
                preSpoolCancelSeconds = cancelSec,
                autoStartLanSync = autoLan,
            )
        }.getOrDefault(DesktopUiPrefs())
    }

    fun save(prefs: DesktopUiPrefs) {
        runCatching {
            val props = Properties().apply {
                setProperty("theme", prefs.themePreference.name)
                setProperty("sidebarCollapsed", prefs.sidebarCollapsed.toString())
                setProperty("copilotDockOpen", prefs.copilotDockOpen.toString())
                setProperty("defaultBwPrinterName", prefs.defaultBwPrinterName)
                setProperty("defaultColorPrinterName", prefs.defaultColorPrinterName)
                setProperty("defaultCopies", prefs.defaultCopies.toString())
                setProperty("defaultPaperSize", prefs.defaultPaperSize.name)
                setProperty("defaultDuplex", prefs.defaultDuplex.name)
                setProperty("defaultSmartSplit", prefs.defaultSmartSplit.toString())
                setProperty("bwRateZmw", prefs.bwRateZmw.toString())
                setProperty("colorRateZmw", prefs.colorRateZmw.toString())
                setProperty("defaultCopilotMode", prefs.defaultCopilotMode.name)
                setProperty("hasCustomCopilotPermissions", prefs.hasCustomCopilotPermissions.toString())
                setProperty(
                    "defaultCopilotPermissions",
                    prefs.defaultCopilotPermissions.joinToString(",") { it.name },
                )
                setProperty("maxAutoPrintPages", prefs.maxAutoPrintPages.toString())
                setProperty("maxAutoPrintTotalZmw", prefs.maxAutoPrintTotalZmw.toString())
                setProperty("requireColorApprovalAbovePages", prefs.requireColorApprovalAbovePages.toString())
                setProperty("preSpoolCancelSeconds", prefs.preSpoolCancelSeconds.toString())
                setProperty("autoStartLanSync", prefs.autoStartLanSync.toString())
            }
            prefsFile.outputStream().use { props.store(it, "Print Easy Desktop Preferences") }
        }
    }

    fun prefsFilePath(): String = prefsFile.absolutePath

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
