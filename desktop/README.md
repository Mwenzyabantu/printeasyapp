# Print Easy Desktop (Windows)

Standalone **Kotlin / Compose Desktop** app for **Shop Owners, Staff, and Founders** — built with zero third-party print app dependencies (no Adobe Acrobat or Microsoft Office needed) and a parallel, permission-controlled **PrintEasy Copilot**.

See [ARCHITECTURE.md](ARCHITECTURE.md) for the complete blueprint.

## Option 1: Build `.exe` in the Cloud (Recommended — Zero Local CPU Needed)
A native Windows `.exe` installer cannot be cross-compiled from Linux containers (`jpackage` + WiX only run on Windows). To avoid straining your computer, this repo includes a ready-to-run GitHub Actions workflow: `.github/workflows/build-windows-exe.yml`.

1. Push/sync this project to GitHub.
2. Open the **Actions** tab → select **Build Windows Installer (.exe)**.
3. Click **Run workflow** (it builds on Microsoft's `windows-latest` cloud runner).
4. When finished, download **PrintEasy-Windows-Exe** to get your installable `PrintEasy-1.0.0.exe` (includes bundled Java runtime — no JDK needed on shop PCs).

## Option 2: Build Locally on Windows
1. Install **JDK 21** and **Gradle 9.3.1** (or open `desktop/` in IntelliJ IDEA / Android Studio).
2. Run locally:
   ```powershell
   gradle run
   ```
3. Build a native Windows installer (`.exe`):
   ```powershell
   gradle packageExe
   ```
   Output appears under `desktop/build/compose/binaries/main/exe/`.

## Optional: Office Document Conversion (`.docx`, `.pptx`, `.xlsx`)
Install LibreOffice (or bundle LibreOffice Portable alongside the app). `WindowsPrintService.convertOfficeToPdfIfAvailable(...)` automatically detects `soffice.exe` and converts Office files to PDF behind the scenes before opening them in the built-in Document Studio.
