# Print Easy Desktop (Windows) — Architecture & Blueprint

## 1. Vision & Core Differentiators
Print Easy Desktop is a **native Windows command center** for **Shop Owners, Counter Staff, and Founders** (with a modular role slot ready for Customers later). It eliminates third-party print tools completely—no Adobe Acrobat, no Microsoft Word, no PowerPoint, no external viewers.

Two flagship capabilities make it uniquely marketable:
1. **Built-In Document Studio & Direct Windows Print Controller** — Receive any file (PDF, DOCX, PPTX, XLSX, images, TXT), inspect every page with thumbnails, auto-detect B&W vs. Color per page, select specific pages/ranges, configure duplex/N-up/scaling/paper size/printer routing, quote exact Kwacha pricing, and print directly through the Windows Print Spooler.
2. **Parallel Agentic PrintEasy Copilot** — Think **VS Code Copilot / Google AI Studio Agent Mode**, built specifically for print shops. Operators can type or speak instructions (*"Print only pages covering cell biology from this textbook, color diagrams in color, text in B&W, double-sided, quote first"*), run **multiple Copilot agents in parallel in the background**, minimize them while serving walk-in customers, and receive **clickable Windows toast notifications** that jump directly back into the exact Copilot thread.

---

## 2. Technology Stack (Kotlin Multiplatform + Compose Desktop)
| Layer | Technology | Why |
|---|---|---|
| UI Shell | **Compose Desktop (Material 3, JVM 21)** | Reuses Kotlin models & mental model from Android; native MSI/EXE via `jpackage`; fast dark/light theme & keyboard shortcuts |
| Shared Logic | Pure Kotlin (`PricingEngine`, `AiRoleScope`, `ShopModels`, `CapabilityCatalog`) | Identical pricing & role rules across Android, Web, and Windows |
| Document Rendering & Intelligence | **Apache PDFBox 3.x** (+ optional headless **LibreOffice Portable** converter for Office files) | Renders thumbnails, extracts exact per-page text, samples RGB saturation for B&W vs. Color, prints natively via `PDFPageable` without Adobe |
| Windows Printing | **JVM `PrintServiceLookup` + `javax.print` + `PrinterJob`** | Enumerates real USB/Wi-Fi printers (Canon/Epson/HP/Brother), reads duplex/color/paper capabilities, routes B&W & Color sub-jobs cleanly |
| Receipt Printing (Future Phase) | ESC/POS raw byte stream via USB/Network port | 58mm / 80mm pickup slips & receipts |
| Local Database | **SQLite** (offline-first queue + Copilot session history + audit logs) | Zero lost orders if internet drops |
| Cloud Sync | **Firebase Firestore** (`gen-lang-client-0139158060`, DB `ai-studio-android-printeas-f0bf146f-ff33-4152-87fc-f304d9610916`) via Google OAuth loopback | Live two-way sync with Android & Web |
| Always-On LAN Server | Embedded **Ktor Netty** server + ZXing Smart QR | Laptop serves customers over shop Wi-Fi far more reliably than a phone hotspot |
| Voice Input | Push-to-talk / continuous mic capture -> Gemini audio transcription (same workflow as Android `AiVoiceTranscriber`) | Hands-free operation at busy counters |
| Packaging | Gradle `compose.desktop.application.nativeDistributions` (`MSI` & `EXE`) | Clean Windows Start Menu entry, desktop shortcut, system tray & startup toggle |

---

## 3. Built-In Document Studio (Zero Third-Party Apps)
### File Intake Pipeline
```
Incoming File (Queue / LAN Wi-Fi / WhatsApp Drag-Drop / Multi-File Batch)
        │
        ▼
  Format Router
   ├─ PDF  ──────────────────────────────┐
   ├─ PNG / JPG / WEBP / BMP ──► Image-to-PDF wrapper ──┤
   ├─ TXT / CSV / MD ──────────► Styled-text PDF renderer┤
   └─ DOC/DOCX/PPT/PPTX/XLS/XLSX ► Bundled/Detected Headless LibreOffice (--headless --convert-to pdf)
                                         │
                                         ▼
                              Normalized Working PDF
                                         │
              ┌──────────────────────────┴──────────────────────────┐
              ▼                                                     ▼
   DocumentIntelligenceEngine                              Live Thumbnail &
   - Per-page text index (search / topic matching)         Preview Canvas
   - Per-page RGB saturation color detection               - Click pages to include/exclude
   - Compact range builder ("12-15, 28, 44-51")            - Toggle B&W / Color per page
   - Auto keyword highlights                               - Rotate, reorder, crop, N-up
              │                                                     │
              └──────────────────────────┬──────────────────────────┘
                                         ▼
                              WindowsPrintService
   - Smart Split Mode: sends Color pages to Color Printer (or color tray/mode)
     and B&W pages to B&W Laser Printer (cheaper toner!)
   - Single-Printer Mode: sends combined job with exact PrintRequestAttributeSet
   - Options: Copies, Duplex (One-Sided / Long Edge / Short Edge), Paper (A4/A3/Letter),
     Orientation (Auto/Portrait/Landscape), Scaling (Fit / Actual / Shrink), Collate, N-Up (1/2/4/6)
```

---

## 4. Parallel Agentic PrintEasy Copilot Architecture

### 4.1 Three Autonomy Modes (Like VS Code Copilot / AI Studio Agent Mode)
| Mode | Behavior | Best For |
|---|---|---|
| **Ask** (Read-Only) | Scans documents, answers questions, builds tables, recommends pages & price. **Never** edits orders, sends messages, or prints. | Training new staff, checking tricky pricing |
| **Interactive** (Approve-First) | Runs analysis tools automatically, then displays an **Action Plan Card** (selected pages, B&W/Color split, printer, total Kwacha, customer message) with **Approve & Run / Edit / Cancel**. | Default safe shop mode |
| **Autopilot** (Scoped Autonomous) | Executes every **permitted** action automatically without blocking—stops and pings the operator ONLY if an action exceeds a **Safety Cap** or requires an unchecked permission. | Rush hours & high-volume shops |

### 4.2 Granular Permission Matrix (Per Role & Per Session)
Every Copilot session carries an explicit `Set<CopilotPermission>` intersected with the signed-in operator's role cap:

| Permission | Default (Owner) | Default (Staff) | Default (Founder) |
|---|---|---|---|
| `READ_DOCUMENTS` | ON | ON | OFF (privacy!) |
| `SEARCH_CONTENT` | ON | ON | OFF |
| `AUTO_SELECT_PAGES` | ON | ON | OFF |
| `COMPUTE_QUOTES` | ON | ON | OFF |
| `SEND_QUOTES` | Interactive | Interactive | OFF |
| `UPDATE_ORDER_STATUS` | Interactive | Interactive | OFF |
| `REPLY_CUSTOMER_CHAT` | Interactive | Ask | OFF |
| `LOG_FINANCE_STOCK` | Interactive | OFF | OFF |
| `TRIGGER_PRINT_JOB` | Ask (Manual toggle for Autopilot) | Ask | OFF |
| `PLATFORM_ANALYTICS` | OFF | OFF | ON |
| `SEND_BROADCASTS` | OFF | OFF | Interactive |

### 4.3 Safety Caps (Even in Autopilot Mode)
Prevent runaway toner/paper waste with hard configurable guardrails:
- `maxAutoPrintPages` (default: `30` pages — anything larger pauses for approval)
- `maxAutoPrintTotalZmw` (default: `K100.00`)
- `requireApprovalForColorAbovePages` (default: `5` color pages)
- `allowDeleteOrRefund` (always `false` in Autopilot — human click required)
- **Pre-spool Cancel Window:** 3-second countdown toast before sending to the Windows Print Spooler when Autopilot triggers a print job.

### 4.4 Parallel Multi-Instance Engine & Notifications
Each operator can spawn **unlimited parallel Copilot threads** (e.g., *Thread #1: Analyzing 214-page Bio Textbook*, *Thread #2: Quote for Thesis #4821*, *Thread #3: Weekly Finance Summary*):
- Managed by `CopilotSessionManager` using isolated coroutine scopes (`SupervisorJob` per session).
- **Minimize to Background:** Collapsing a session moves it into the bottom/sidebar **Live Agents Bar** showing live status spinner, percentage/step label (`"Scanning page 88/214..."`, `"Waiting approval"`, `"Done"`).
- **Clickable Desktop Notifications:** Uses Windows Toast / System Tray notifications with `sessionId` payload. Clicking the notification brings the window to front and opens **that exact Copilot thread** immediately.
- **Full Audit Log:** Every tool call, argument, permission check, approval/denial, and printer spool result is recorded with timestamp and operator name.

### 4.5 End-to-End Example: *"Print only the cell biology pages"*
1. Customer hands over `Biology_Textbook_214p.pdf` (dropped onto Document Studio or sent via LAN QR).
2. Operator opens a Copilot session (voice or text):
   > *"Print only the pages covering cell biology. Put diagrams in color, text in B&W, double-sided, quote first."*
3. Copilot executes tools in the background (operator can minimize and serve another customer!):
   - `scan_document(docId)` → indexes 214 pages & detects RGB color pages
   - `search_pages_by_topic(docId, "cell biology")` → matches 18 pages (`42-48, 51, 90-99`) with confidence scores & snippets
   - `detect_color_pages(docId, pages)` → splits into **4 Color** (`43, 45, 92, 95`) and **14 B&W**
   - `calculate_price(bw=14, color=4, duplex=true)` → e.g., `K41.00` (shows savings vs. all-color `K90.00`!)
   - `build_print_plan(...)` → creates dual-route or single-printer plan
4. **Notification fires:** *"Cell Biology plan ready — 18 pages (4 Color, 14 B&W) · K41.00. Click to review."*
5. Operator clicks notification → lands directly in that exact thread → reviews highlighted matched pages → clicks **Approve & Print** (or in Autopilot with `TRIGGER_PRINT_JOB` ON and within safety caps, Copilot spools immediately after a 3-second cancel countdown!).

---

## 5. Role Isolation (Same Strict Privacy as Android)
- **Shop Owner:** Full access to shop queue, documents, printers, finance, supplies, staff PINs, LAN server, and Copilot.
- **Staff / Clerk:** Assigned PIN/role profile. Access to queue, Document Studio, printing, and restricted Copilot permissions (Owner toggles what Staff can touch).
- **Founder:** Platform overview, privacy-safe shop metadata (NO access to shop revenues, profits, customer lists, or customer files), team approvals, feedback chat, disputes, announcements, and Founder Copilot.
- **Customer (Future Module):** Cleanly plugs into the same `AppRole` switcher later without changing the core engine.

---

## 6. Phased Delivery Roadmap
1. **Phase 1 (Foundation — Scaffolded Now in `desktop/`):** Standalone Compose Desktop project, PDFBox `DocumentIntelligenceEngine`, `WindowsPrintService`, `CopilotContracts` + parallel `CopilotSessionManager`, and navigable Desktop Shell UI.
2. **Phase 2 (Document Studio & Live Cloud):** Full PDF thumbnail grid viewer, per-page color/selection editor, LibreOffice headless auto-convert, Google OAuth loopback login, and Firestore live sync.
3. **Phase 3 (Gemini Tool-Calling + Voice + LAN Server):** Connect `CopilotSessionManager` to Gemini structured tool-calling + voice transcription, embed Ktor LAN server with Smart QR card, and Windows Toast deep-link handler.
4. **Phase 4 (Windows Polish & Installer):** System tray daemon, startup toggle, signed `.msi` installer via `jpackage`, thermal receipt slip support (58mm/80mm), and auto-update channel.
