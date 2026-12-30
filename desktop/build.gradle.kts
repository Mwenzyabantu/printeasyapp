import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.1.20"
    kotlin("plugin.serialization") version "2.1.20"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.20"
    id("org.jetbrains.compose") version "1.8.0"
}

group = "com.printeasy.desktop"
version = "1.0.0"

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")

    // Built-in PDF rendering, text extraction, topic search & direct printing (zero Adobe needed)
    implementation("org.apache.pdfbox:pdfbox:3.0.4")

    // QR code generation for always-on Shop Wi-Fi counter portal
    implementation("com.google.zxing:core:3.5.3")

    // Embedded LAN server & HTTP client for Firestore / Gemini tool-calling
    implementation("io.ktor:ktor-server-core:3.1.1")
    implementation("io.ktor:ktor-server-netty:3.1.1")
    implementation("io.ktor:ktor-client-core:3.1.1")
    implementation("io.ktor:ktor-client-cio:3.1.1")

    // Local offline-first SQLite database
    implementation("org.xerial:sqlite-jdbc:3.49.1.0")
}

compose.desktop {
    application {
        mainClass = "com.printeasy.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb)
            packageName = "PrintEasy"
            packageVersion = "1.0.0"
            description = "Print Easy Desktop — Print Studio, File Sync & Parallel AI Copilot"
            vendor = "Print Easy"
            copyright = "Copyright (c) 2026 Print Easy"
            // Needed so sqlite-jdbc (java.sql), Ktor Netty (jdk.unsupported/java.naming), and PDFBox/printing work after jlink
            includeAllModules = true
            windows {
                iconFile.set(project.file("installer/PrintEasy.ico"))
                menuGroup = "Print Easy"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "7a2b5d14-6c92-4f9e-b1c8-9a4e12f0c3a1"
            }
        }
    }
}
