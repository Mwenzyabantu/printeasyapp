package com.example.server

import com.example.data.ShopEntity
import com.example.domain.CapabilityCatalog
import com.example.domain.PricingEngine

/**
 * Self-contained, zero-CDN, offline-ready Customer Web App served directly from
 * the shop owner's Android phone.
 *
 * Automatically detects the visitor's device (phone, tablet, or laptop/desktop)
 * using both HTTP User-Agent and live viewport/pointer signals, adapting between:
 * - Phone: thumb-first single column, sticky bottom price + send bar, quick drawer info.
 * - Tablet: balanced two-column grid.
 * - Desktop/Laptop: wide 2-column studio with drag-and-drop zone + sticky live receipt sidebar.
 */
object CustomerPortalHtml {

    fun build(
        shop: ShopEntity,
        deviceName: String = "Web Browser",
        initialFormFactor: String = "desktop",
    ): String {
        val safeName = WebPageTemplate.escapeHtml(shop.name)
        val safeLoc = WebPageTemplate.escapeHtml(shop.location)
        val safeLandmark = WebPageTemplate.escapeHtml(shop.landmarkDirections)
        val safeCode = WebPageTemplate.escapeHtml(shop.shopCode)
        val safeDesc = WebPageTemplate.escapeHtml(
            shop.description.ifBlank { "Upload your file straight to the counter — no USB stick, cables, or mobile data needed." },
        )
        val safeDevice = WebPageTemplate.escapeHtml(deviceName)
        val safeFactor = when (initialFormFactor) {
            "phone", "tablet", "desktop" -> initialFormFactor
            else -> "desktop"
        }

        val statusClass = when (shop.status) {
            "paused", "busy" -> "is-paused"
            "closed" -> "is-closed"
            else -> "is-open"
        }
        val statusLabel = when (shop.status) {
            "paused", "busy" -> "Paused"
            "closed" -> "Closed"
            else -> "Open Now"
        }

        val capSettings = CapabilityCatalog.settingsFromJson(shop.capabilitiesJson)
        val enabledCaps = capSettings.filter { it.enabled }.mapNotNull { s ->
            CapabilityCatalog.defForKey(s.key)?.let { it.label to s }
        }
        val customCaps = CapabilityCatalog.customFromJson(shop.customCapabilitiesJson)
        val servicesHtml = buildString {
            enabledCaps.forEach { (lbl, s) ->
                val price = if (s.askForQuote) "Quote" else PricingEngine.formatKwacha(s.price)
                append("""<span class="chip">${WebPageTemplate.escapeHtml(lbl)} <b class="mono">$price</b></span>""")
            }
            customCaps.forEach { c ->
                val price = if (c.askForQuote) "Ask for Quote" else PricingEngine.formatKwacha(c.price)
                append("""<span class="chip">${WebPageTemplate.escapeHtml(c.name)} <b class="mono">$price</b></span>""")
            }
        }

        val deliveryText = if (!shop.deliveryAvailable) {
            "Pickup & in-shop printing only"
        } else {
            PricingEngine.formatDeliveryExamples(
                flatRateEnabled = shop.deliveryFlatRateEnabled,
                flatFee = shop.deliveryFlatFee,
                baseFee = shop.deliveryBaseRate,
                baseKm = shop.deliveryBaseKm,
                extraPerKm = shop.deliveryExtraPerKm,
            )
        }

        val contactHtml = buildString {
            if (shop.phone.isNotBlank()) {
                val p = WebPageTemplate.escapeHtml(shop.phone)
                append("""<a class="contact-pill" href="tel:$p">Call $p</a>""")
            }
            if (shop.whatsapp.isNotBlank()) {
                val w = WebPageTemplate.escapeHtml(shop.whatsapp)
                append("""<button type="button" class="contact-pill" data-copy="$w">WhatsApp $w</button>""")
            }
            if (shop.mtnNumber.isNotBlank()) {
                val m = WebPageTemplate.escapeHtml(shop.mtnNumber)
                append("""<button type="button" class="contact-pill" data-copy="$m">MTN MoMo $m</button>""")
            }
            if (shop.airtelNumber.isNotBlank()) {
                val a = WebPageTemplate.escapeHtml(shop.airtelNumber)
                append("""<button type="button" class="contact-pill" data-copy="$a">Airtel $a</button>""")
            }
        }

        return """
<!DOCTYPE html>
<html lang="en" data-device="$safeFactor">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover" />
  <meta name="theme-color" content="#0b1120" />
  <title>Print Easy — $safeName</title>
  <style>
    :root {
      --bg: #f3f6fb;
      --surface: #ffffff;
      --surface-soft: #f8fafd;
      --ink: #0f172a;
      --muted: #475569;
      --line: #dfe7f2;
      --primary: #1d4ed8;
      --primary-hover: #1e40af;
      --primary-soft: #e0ecff;
      --ok: #059669;
      --ok-soft: #e6f9f1;
      --warn: #b45309;
      --warn-soft: #fef3c7;
      --err: #dc2626;
      --err-soft: #fee2e2;
      --shadow: 0 12px 32px rgba(15, 23, 42, 0.06);
      --glass: rgba(255, 255, 255, 0.88);
      --mono: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
      --sans: system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", sans-serif;
      --r-lg: 22px;
      --r-md: 15px;
      --r-sm: 11px;
    }
    @media (prefers-color-scheme: dark) {
      :root {
        --bg: #080d1a;
        --surface: #111a2e;
        --surface-soft: #17233c;
        --ink: #f1f5f9;
        --muted: #94a3b8;
        --line: #233250;
        --primary: #4f8ef7;
        --primary-hover: #60a5fa;
        --primary-soft: rgba(59, 130, 246, 0.16);
        --ok: #34d399;
        --ok-soft: rgba(16, 185, 129, 0.16);
        --warn: #fbbf24;
        --warn-soft: rgba(245, 158, 11, 0.16);
        --err: #f87171;
        --err-soft: rgba(239, 68, 68, 0.16);
        --shadow: 0 16px 40px rgba(0, 0, 0, 0.35);
        --glass: rgba(17, 26, 46, 0.88);
      }
    }
    * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
    html, body { margin: 0; padding: 0; }
    body {
      font-family: var(--sans);
      color: var(--ink);
      background:
        radial-gradient(900px 420px at 8% -5%, var(--primary-soft), transparent 60%),
        radial-gradient(700px 360px at 96% 6%, var(--ok-soft), transparent 55%),
        var(--bg);
      line-height: 1.45;
      min-height: 100vh;
    }
    .mono { font-family: var(--mono); }
    .hidden { display: none !important; }

    /* Shell container adapts smoothly to detected device */
    .shell {
      width: 100%;
      margin: 0 auto;
      padding: 14px 14px 36px;
      max-width: 1120px;
    }
    html[data-device="phone"] .shell { max-width: 560px; padding: 12px 12px 116px; }
    html[data-device="tablet"] .shell { max-width: 820px; padding: 18px 18px 48px; }
    html[data-device="desktop"] .shell { padding: 24px 28px 56px; }

    /* Top Header */
    .header {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      margin-bottom: 16px;
      flex-wrap: wrap;
    }
    .brand { display: flex; align-items: center; gap: 12px; min-width: 0; }
    .logo {
      width: 44px; height: 44px; border-radius: 14px; flex-shrink: 0;
      background: linear-gradient(135deg, var(--primary), #2563eb);
      box-shadow: 0 8px 20px rgba(29, 78, 216, 0.28);
      display: grid; place-items: center;
    }
    .title-wrap { min-width: 0; }
    .shop-title {
      margin: 0; font-size: 1.24rem; font-weight: 800; letter-spacing: -0.025em;
      white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
    }
    html[data-device="desktop"] .shop-title { font-size: 1.48rem; }
    .shop-sub { margin: 2px 0 0; font-size: 0.82rem; color: var(--muted); }
    .badges { display: flex; align-items: center; gap: 7px; flex-wrap: wrap; }
    .status-pill, .device-pill {
      display: inline-flex; align-items: center; gap: 6px;
      padding: 6px 11px; border-radius: 999px; font-size: 0.76rem; font-weight: 700;
      border: 1px solid var(--line); background: var(--surface);
    }
    .status-pill.is-open { background: var(--ok-soft); color: var(--ok); border-color: transparent; }
    .status-pill.is-paused { background: var(--warn-soft); color: var(--warn); border-color: transparent; }
    .status-pill.is-closed { background: var(--err-soft); color: var(--err); border-color: transparent; }
    .status-dot { width: 7px; height: 7px; border-radius: 50%; background: currentColor; }
    .device-pill { color: var(--muted); font-weight: 600; }

    /* Adaptive Main Grid */
    .workspace { display: grid; gap: 16px; grid-template-columns: 1fr; }
    html[data-device="desktop"] .workspace { grid-template-columns: minmax(0, 1.55fr) minmax(320px, 0.95fr); align-items: start; }
    html[data-device="tablet"] .workspace { grid-template-columns: minmax(0, 1.25fr) minmax(260px, 0.85fr); align-items: start; }

    .sticky-col { display: grid; gap: 14px; }
    html[data-device="desktop"] .sticky-col,
    html[data-device="tablet"] .sticky-col { position: sticky; top: 20px; }

    /* Cards */
    .card {
      background: var(--surface);
      border: 1px solid var(--line);
      border-radius: var(--r-lg);
      padding: 18px;
      box-shadow: var(--shadow);
    }
    html[data-device="phone"] .card { padding: 15px; border-radius: 19px; }
    .card-head {
      display: flex; align-items: center; justify-content: space-between;
      gap: 10px; margin-bottom: 12px;
    }
    .step-badge {
      display: inline-flex; align-items: center; justify-content: center;
      width: 24px; height: 24px; border-radius: 8px;
      background: var(--primary-soft); color: var(--primary);
      font-size: 0.78rem; font-weight: 800; margin-right: 7px; flex-shrink: 0;
    }
    .card-title { margin: 0; font-size: 1rem; font-weight: 750; display: flex; align-items: center; letter-spacing: -0.015em; }
    .hint { margin: 0; font-size: 0.83rem; color: var(--muted); }

    /* File Drop Zone */
    .dropzone {
      position: relative;
      border: 2px dashed var(--primary);
      border-radius: 18px;
      padding: 26px 18px;
      text-align: center;
      background: linear-gradient(180deg, var(--primary-soft), var(--surface-soft));
      cursor: pointer;
      transition: transform 0.16s ease, border-color 0.16s ease, background 0.16s ease;
    }
    html[data-device="desktop"] .dropzone { padding: 38px 24px; }
    .dropzone:hover, .dropzone.drag-over {
      border-color: var(--primary-hover);
      transform: translateY(-1px);
      background: var(--primary-soft);
    }
    .dropzone input[type="file"] {
      position: absolute; inset: 0; width: 100%; height: 100%; opacity: 0; cursor: pointer;
    }
    .drop-icon {
      width: 52px; height: 52px; margin: 0 auto 10px; border-radius: 16px;
      background: var(--surface); border: 1px solid var(--line);
      display: grid; place-items: center; color: var(--primary);
      box-shadow: 0 6px 16px rgba(15, 23, 42, 0.08);
    }
    .drop-cta { font-size: 1.02rem; font-weight: 800; margin: 0 0 4px; }
    .drop-meta { font-size: 0.82rem; color: var(--muted); margin: 0; }
    .file-preview {
      display: flex; align-items: center; gap: 12px; text-align: left;
      background: var(--surface-soft); border: 1px solid var(--line);
      border-radius: 15px; padding: 12px; margin-top: 12px;
    }
    .thumb {
      width: 56px; height: 56px; border-radius: 12px; object-fit: cover;
      background: var(--primary-soft); color: var(--primary);
      display: grid; place-items: center; font-weight: 800; font-size: 0.78rem;
      flex-shrink: 0; overflow: hidden;
    }
    .file-info { min-width: 0; flex: 1; }
    .file-name { font-weight: 700; font-size: 0.92rem; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .file-sub { font-size: 0.78rem; color: var(--muted); margin-top: 2px; }
    .btn-mini {
      border: 1px solid var(--line); background: var(--surface); color: var(--ink);
      border-radius: 10px; padding: 7px 11px; font-size: 0.8rem; font-weight: 700; cursor: pointer;
    }

    /* Segmented Print Mode Cards */
    .mode-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; }
    html[data-device="phone"] .mode-grid { grid-template-columns: 1fr; }
    .mode-card {
      border: 1.5px solid var(--line); border-radius: 14px; padding: 11px 12px;
      background: var(--surface-soft); color: var(--ink); text-align: left;
      cursor: pointer; transition: all 0.14s ease; font-family: inherit;
    }
    .mode-card.active {
      border-color: var(--primary); background: var(--primary-soft);
      box-shadow: 0 0 0 3px color-mix(in srgb, var(--primary) 16%, transparent);
    }
    .mode-card strong { display: block; font-size: 0.9rem; margin-bottom: 2px; }
    .mode-card span { display: block; font-size: 0.76rem; color: var(--muted); }

    /* Form Controls */
    .grid-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
    @media (max-width: 460px) { .grid-2 { grid-template-columns: 1fr; } }
    .field { margin-top: 12px; }
    .field:first-child { margin-top: 0; }
    label.lbl { display: block; font-size: 0.82rem; font-weight: 700; margin-bottom: 6px; color: var(--ink); }
    input[type="text"], input[type="number"], textarea {
      width: 100%; border: 1.5px solid var(--line); border-radius: 13px;
      padding: 11px 13px; font-family: inherit; font-size: 0.95rem;
      background: var(--surface-soft); color: var(--ink); outline: none;
      transition: border-color 0.14s ease;
    }
    input[type="text"]:focus, input[type="number"]:focus, textarea:focus { border-color: var(--primary); background: var(--surface); }
    textarea { min-height: 64px; resize: vertical; }

    /* Stepper */
    .stepper {
      display: flex; align-items: center; border: 1.5px solid var(--line);
      border-radius: 13px; background: var(--surface-soft); overflow: hidden; height: 46px;
    }
    .step-btn {
      width: 48px; height: 100%; border: none; background: transparent;
      color: var(--primary); font-size: 1.35rem; font-weight: 700; cursor: pointer;
    }
    .step-btn:active { background: var(--primary-soft); }
    .stepper input {
      border: none; text-align: center; font-family: var(--mono); font-weight: 800;
      font-size: 1rem; padding: 0; background: transparent; width: 100%;
    }
    .stepper input:focus { outline: none; background: transparent; }

    /* Finishing Tiles */
    .tile-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
    .toggle-tile {
      display: flex; align-items: center; justify-content: space-between; gap: 8px;
      border: 1.5px solid var(--line); border-radius: 14px; padding: 12px;
      background: var(--surface-soft); cursor: pointer; transition: all 0.14s ease;
      font-family: inherit; color: var(--ink); text-align: left;
    }
    .toggle-tile.active {
      border-color: var(--primary); background: var(--primary-soft);
    }
    .toggle-tile .t-name { font-size: 0.88rem; font-weight: 700; }
    .toggle-tile .t-price { font-family: var(--mono); font-size: 0.78rem; color: var(--muted); }
    .toggle-tile.active .t-price { color: var(--primary); font-weight: 700; }

    /* Payment Pills */
    .pay-row { display: flex; gap: 7px; flex-wrap: wrap; }
    .pay-pill {
      border: 1.5px solid var(--line); background: var(--surface-soft); color: var(--ink);
      border-radius: 999px; padding: 9px 14px; font-size: 0.84rem; font-weight: 700;
      cursor: pointer; font-family: inherit; transition: all 0.14s ease;
    }
    .pay-pill.active {
      background: var(--primary); border-color: var(--primary); color: #fff;
    }

    /* Summary / Receipt */
    .receipt-row {
      display: flex; justify-content: space-between; align-items: center;
      font-size: 0.88rem; padding: 6px 0; color: var(--muted);
    }
    .receipt-row b { color: var(--ink); font-family: var(--mono); font-weight: 700; }
    .receipt-total {
      display: flex; justify-content: space-between; align-items: baseline;
      border-top: 1px dashed var(--line); margin-top: 8px; padding-top: 12px;
    }
    .total-amount { font-family: var(--mono); font-size: 1.75rem; font-weight: 850; color: var(--primary); letter-spacing: -0.02em; }

    /* Buttons */
    .btn {
      display: inline-flex; align-items: center; justify-content: center; gap: 8px;
      border: none; border-radius: 14px; padding: 13px 18px; font-family: inherit;
      font-size: 0.96rem; font-weight: 800; cursor: pointer; text-decoration: none;
      transition: transform 0.1s ease, background 0.14s ease;
    }
    .btn:active { transform: scale(0.985); }
    .btn-block { width: 100%; }
    .btn-primary {
      background: linear-gradient(135deg, var(--primary), #2563eb);
      color: #fff; box-shadow: 0 10px 22px rgba(29, 78, 216, 0.25);
    }
    .btn-primary:hover { background: var(--primary-hover); }
    .btn-primary:disabled { opacity: 0.6; cursor: not-allowed; }
    .btn-soft {
      background: var(--surface-soft); color: var(--ink); border: 1px solid var(--line);
    }

    /* Upload Progress Bar */
    .progress-wrap { margin-top: 10px; }
    .progress-track { height: 8px; border-radius: 999px; background: var(--line); overflow: hidden; }
    .progress-bar { height: 100%; width: 0%; background: var(--primary); transition: width 0.2s ease; }
    .progress-lbl { font-size: 0.8rem; color: var(--muted); margin-top: 5px; display: flex; justify-content: space-between; }

    /* Messages */
    .feedback { margin-top: 10px; padding: 10px 12px; border-radius: 12px; font-size: 0.86rem; font-weight: 600; display: none; }
    .feedback.err { display: block; background: var(--err-soft); color: var(--err); }
    .feedback.ok { display: block; background: var(--ok-soft); color: var(--ok); }

    /* Mobile Sticky Bottom Bar */
    .mobile-bar {
      display: none;
      position: fixed; left: 0; right: 0; bottom: 0; z-index: 40;
      padding: 12px 14px calc(12px + env(safe-area-inset-bottom));
      background: var(--glass);
      backdrop-filter: blur(18px); -webkit-backdrop-filter: blur(18px);
      border-top: 1px solid var(--line);
      box-shadow: 0 -8px 28px rgba(0, 0, 0, 0.14);
      align-items: center; gap: 12px;
    }
    html[data-device="phone"] .mobile-bar { display: flex; }
    html[data-device="phone"] #desktopSendWrap { display: none; }
    .mobile-bar .m-total { min-width: 96px; }
    .mobile-bar .m-lbl { font-size: 0.7rem; text-transform: uppercase; letter-spacing: 0.05em; color: var(--muted); }
    .mobile-bar .m-val { font-family: var(--mono); font-size: 1.28rem; font-weight: 850; color: var(--primary); }

    /* Rates & Shop Info */
    .mini-rates { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 7px; margin-bottom: 10px; }
    .mini-rate { background: var(--surface-soft); border: 1px solid var(--line); border-radius: 12px; padding: 9px; text-align: center; }
    .mini-rate span { display: block; font-size: 0.68rem; text-transform: uppercase; letter-spacing: 0.05em; color: var(--muted); }
    .mini-rate b { font-family: var(--mono); font-size: 0.96rem; }
    .chip-wrap { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 8px; }
    .chip {
      font-size: 0.76rem; background: var(--surface-soft); border: 1px solid var(--line);
      padding: 5px 9px; border-radius: 999px; color: var(--ink);
    }
    .contact-pill {
      display: inline-flex; align-items: center; gap: 5px; font-family: inherit;
      font-size: 0.78rem; font-weight: 700; text-decoration: none;
      background: var(--primary-soft); color: var(--primary); border: none;
      padding: 7px 11px; border-radius: 999px; cursor: pointer;
    }

    details.shop-details > summary {
      list-style: none; cursor: pointer; display: flex; align-items: center; justify-content: space-between;
      font-weight: 750; font-size: 0.95rem;
    }
    details.shop-details > summary::-webkit-details-marker { display: none; }

    /* Success Ticket */
    .ticket {
      text-align: center;
      padding: 28px 20px;
      background: linear-gradient(180deg, var(--ok-soft), var(--surface));
      border: 1.5px solid var(--ok);
      border-radius: var(--r-lg);
    }
    .pickup-code {
      font-family: var(--mono); font-size: 3.1rem; font-weight: 900; letter-spacing: 0.22em;
      color: var(--ok); margin: 10px 0 6px; line-height: 1;
    }

    /* Recent orders chips */
    .recent-row { display: flex; gap: 7px; flex-wrap: wrap; margin-top: 8px; }
    .recent-chip {
      text-decoration: none; font-size: 0.78rem; font-weight: 700; font-family: var(--mono);
      background: var(--surface-soft); color: var(--primary);
      border: 1px solid var(--line); border-radius: 999px; padding: 6px 11px;
    }

    /* Toast */
    .toast {
      position: fixed; top: 16px; left: 50%; transform: translateX(-50%);
      background: var(--ink); color: var(--surface); padding: 9px 16px;
      border-radius: 999px; font-size: 0.84rem; font-weight: 700;
      box-shadow: 0 10px 26px rgba(0,0,0,0.22); opacity: 0; pointer-events: none;
      transition: opacity 0.2s ease; z-index: 60;
    }
    .toast.show { opacity: 1; }

    .footer {
      text-align: center; color: var(--muted); font-size: 0.78rem;
      margin-top: 22px; display: flex; flex-direction: column; gap: 6px; align-items: center;
    }
    .footer a { color: var(--muted); text-decoration: none; font-weight: 600; }
    .footer a:hover { color: var(--primary); }
  </style>
</head>
<body>
  <div id="toast" class="toast"></div>

  <div class="shell">
    <header class="header">
      <div class="brand">
        <div class="logo">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none">
            <path d="M5 9C8.8 5.2 15.2 5.2 19 9" stroke="#93C5FD" stroke-width="2.2" stroke-linecap="round"/>
            <path d="M8.5 12.2C10.5 10.2 13.5 10.2 15.5 12.2" stroke="#DBEAFE" stroke-width="2.2" stroke-linecap="round"/>
            <rect x="6" y="14.5" width="12" height="5.5" rx="1.2" fill="#FFFFFF"/>
          </svg>
        </div>
        <div class="title-wrap">
          <h1 class="shop-title">$safeName</h1>
          <p class="shop-sub">${if (safeLoc.isNotBlank()) "$safeLoc · " else ""}${if (safeLandmark.isNotBlank()) "$safeLandmark · " else ""}Shop Code <span class="mono">$safeCode</span></p>
        </div>
      </div>
      <div class="badges">
        <span class="device-pill" id="deviceBadge">$safeDevice</span>
        <span class="status-pill $statusClass"><span class="status-dot"></span>$statusLabel</span>
      </div>
    </header>

    <!-- Main Builder View -->
    <div id="builderView" class="workspace">
      <div class="main-col" style="display:grid;gap:14px;">
        <!-- Step 1: Upload -->
        <section class="card">
          <div class="card-head">
            <h2 class="card-title"><span class="step-badge">1</span>Choose Your Files</h2>
            <span class="hint">Any size · Select one or multiple files</span>
          </div>

          <div class="dropzone" id="dropzone">
            <input id="fileInput" type="file" multiple accept=".pdf,.png,.jpg,.jpeg,.webp,.txt,*/*" />
            <div class="drop-icon">
              <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round">
                <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/>
                <polyline points="17 8 12 3 7 8"/>
                <line x1="12" y1="3" x2="12" y2="15"/>
              </svg>
            </div>
            <p class="drop-cta" id="dropCta">Drop files here or tap to browse</p>
            <p class="drop-meta">Pick one or more files — PDF pages &amp; color pages are detected automatically.</p>
          </div>

          <div id="filePreviewList" class="hidden" style="display:grid;gap:8px;margin-top:10px;"></div>
          <div id="filePreviewActions" class="hidden" style="display:flex;gap:8px;justify-content:space-between;align-items:center;margin-top:10px;">
            <span class="hint" id="fileBatchHint"></span>
            <div style="display:flex;gap:8px;">
              <button type="button" class="btn-mini" id="addMoreFilesBtn">+ Add More</button>
              <button type="button" class="btn-mini" id="removeFileBtn">Clear</button>
            </div>
          </div>
        </section>

        <!-- Step 2: Print Options -->
        <section class="card">
          <div class="card-head">
            <h2 class="card-title"><span class="step-badge">2</span>Print Options</h2>
          </div>

          <label class="lbl">Color Mode</label>
          <div class="mode-grid" id="modeGrid">
            <button type="button" class="mode-card active" data-mode="auto">
              <strong>Auto-Detect</strong>
              <span>B&amp;W stays cheap, color prints bright</span>
            </button>
            <button type="button" class="mode-card" data-mode="bw">
              <strong>Black &amp; White</strong>
              <span>${PricingEngine.formatKwacha(shop.priceBw)}/pg · best value</span>
            </button>
            <button type="button" class="mode-card" data-mode="color">
              <strong>Full Color</strong>
              <span>${PricingEngine.formatKwacha(shop.priceColor)}/pg · charts &amp; photos</span>
            </button>
          </div>

          <div class="grid-2 field">
            <div>
              <label class="lbl" for="copies">Copies</label>
              <div class="stepper">
                <button type="button" class="step-btn" id="copiesMinus" aria-label="Decrease copies">−</button>
                <input id="copies" type="number" min="1" max="100" value="1" />
                <button type="button" class="step-btn" id="copiesPlus" aria-label="Increase copies">+</button>
              </div>
            </div>
            <div>
              <label class="lbl" for="estPages">Est. Pages (non-PDF)</label>
              <input id="estPages" type="number" min="1" max="500" value="1" />
            </div>
          </div>

          <div class="field">
            <label class="lbl">Finishing (optional)</label>
            <div class="tile-grid">
              <button type="button" class="toggle-tile" data-finish="staple">
                <span class="t-name">Stapling</span>
                <span class="t-price">+${PricingEngine.formatKwacha(shop.staplePrice)}</span>
              </button>
              <button type="button" class="toggle-tile" data-finish="binding">
                <span class="t-name">Spiral Binding</span>
                <span class="t-price">+${PricingEngine.formatKwacha(shop.bindingPrice)}</span>
              </button>
              <button type="button" class="toggle-tile" data-finish="lamination">
                <span class="t-name">Lamination</span>
                <span class="t-price">+${PricingEngine.formatKwacha(shop.laminationPrice)}</span>
              </button>
              <button type="button" class="toggle-tile" data-finish="holePunch">
                <span class="t-name">Hole Punch</span>
                <span class="t-price">+${PricingEngine.formatKwacha(shop.holePunchPrice)}</span>
              </button>
            </div>
          </div>
        </section>

        <!-- Step 3: Your Details -->
        <section class="card">
          <div class="card-head">
            <h2 class="card-title"><span class="step-badge">3</span>Your Details</h2>
          </div>

          <div class="grid-2">
            <div>
              <label class="lbl" for="customerName">Your Name</label>
              <input id="customerName" type="text" maxlength="60" placeholder="e.g. Chisomo" />
            </div>
            <div>
              <label class="lbl">Pay With</label>
              <div class="pay-row" id="payRow">
                <button type="button" class="pay-pill active" data-pay="cash">Cash</button>
                <button type="button" class="pay-pill" data-pay="airtel_money">Airtel</button>
                <button type="button" class="pay-pill" data-pay="mtn_momo">MTN</button>
              </div>
            </div>
          </div>

          <div class="field">
            <label class="lbl" for="note">Note for the shop (optional)</label>
            <textarea id="note" maxlength="300" placeholder="e.g. Double-sided, print pages 1–5 only, or call when ready"></textarea>
          </div>
        </section>
      </div>

      <!-- Right Sidebar / Sticky Live Receipt + Shop Info -->
      <aside class="sticky-col">
        <section class="card">
          <div class="card-head">
            <h2 class="card-title">Order Summary</h2>
            <span class="hint mono">$safeCode</span>
          </div>
          <div class="receipt-row"><span>Printing (<span id="sumPages">1</span> pg × <span id="sumCopies">1</span>)</span><b id="sumPrint">${PricingEngine.formatKwacha(shop.priceBw)}</b></div>
          <div class="receipt-row"><span>Finishing extras</span><b id="sumFinish">K0.00</b></div>
          <div class="receipt-total">
            <div>
              <div style="font-size:0.78rem;color:var(--muted);font-weight:700;">ESTIMATED TOTAL</div>
              <div style="font-size:0.74rem;color:var(--muted);">Final total confirmed after PDF scan</div>
            </div>
            <div class="total-amount" id="liveTotal">${PricingEngine.formatKwacha(shop.priceBw)}</div>
          </div>

          <div id="desktopSendWrap" style="margin-top:14px;">
            <button type="button" class="btn btn-primary btn-block send-trigger" id="submitDesktop">Send Print Job to Counter</button>
          </div>

          <div id="progressWrap" class="progress-wrap hidden">
            <div class="progress-track"><div id="progressBar" class="progress-bar"></div></div>
            <div class="progress-lbl"><span id="progressText">Uploading…</span><span id="progressPct" class="mono">0%</span></div>
          </div>

          <div id="feedback" class="feedback"></div>
        </section>

        <!-- Track Existing Order -->
        <section class="card">
          <div class="card-head" style="margin-bottom:8px;">
            <h2 class="card-title">Track an Order</h2>
          </div>
          <div style="display:flex;gap:8px;">
            <input id="trackCodeInput" type="text" maxlength="4" inputmode="numeric" placeholder="4-digit code" class="mono" />
            <button type="button" class="btn btn-soft" id="trackGoBtn">Track</button>
          </div>
          <div id="recentWrap" class="hidden" style="margin-top:10px;">
            <div style="font-size:0.74rem;color:var(--muted);font-weight:700;">Your recent codes</div>
            <div id="recentChips" class="recent-row"></div>
          </div>
        </section>

        <!-- Collapsible Shop Info -->
        <section class="card">
          <details class="shop-details" id="shopDetails">
            <summary>
              <span>Shop Rates, Hours &amp; Contact</span>
              <span style="color:var(--primary);font-size:0.8rem;">View</span>
            </summary>
            <div style="margin-top:12px;">
              <p class="hint" style="margin-bottom:10px;">$safeDesc</p>
              <div class="mini-rates">
                <div class="mini-rate"><span>B&amp;W</span><b>${PricingEngine.formatKwacha(shop.priceBw)}</b></div>
                <div class="mini-rate"><span>Color</span><b>${PricingEngine.formatKwacha(shop.priceColor)}</b></div>
                <div class="mini-rate"><span>Binding</span><b>${PricingEngine.formatKwacha(shop.bindingPrice)}</b></div>
              </div>
              <p class="hint"><strong>Hours:</strong> ${WebPageTemplate.escapeHtml(shop.openingHours)}</p>
              <p class="hint" style="margin-top:4px;"><strong>Delivery:</strong> ${WebPageTemplate.escapeHtml(deliveryText)}</p>
              ${if (servicesHtml.isNotBlank()) """<div class="chip-wrap">$servicesHtml</div>""" else ""}
              ${if (contactHtml.isNotBlank()) """<div class="chip-wrap" style="margin-top:10px;">$contactHtml</div>""" else ""}
            </div>
          </details>
        </section>
      </aside>
    </div>

    <!-- Success Print Ticket -->
    <section id="successView" class="card hidden" style="max-width:560px;margin:0 auto;">
      <div class="ticket">
        <div style="font-size:0.76rem;text-transform:uppercase;letter-spacing:0.08em;font-weight:800;color:var(--ok);">Job Sent to Counter</div>
        <div class="pickup-code" id="pickupCode">----</div>
        <p style="margin:4px 0 10px;font-weight:600;">Show this 4-digit code at the counter when picking up.</p>
        <p id="orderSummary" class="hint mono" style="margin-bottom:16px;"></p>
        <div style="display:flex;gap:8px;justify-content:center;flex-wrap:wrap;">
          <button type="button" class="btn btn-soft" id="copyCodeBtn">Copy Code</button>
          <a class="btn btn-primary" id="trackLink" href="#">Track Live Status</a>
          <button type="button" class="btn btn-soft" id="anotherBtn">Send Another File</button>
        </div>
      </div>
    </section>

    <footer class="footer">
      <span>Powered by Print Easy · Direct Offline Local Network</span>
      <a href="/counter">Staff? Open Shop Counter PC Dashboard →</a>
    </footer>
  </div>

  <!-- Phone-Only Sticky Bottom Action Bar -->
  <div class="mobile-bar" id="mobileBar">
    <div class="m-total">
      <div class="m-lbl">Est. Total</div>
      <div class="m-val" id="mobileTotal">${PricingEngine.formatKwacha(shop.priceBw)}</div>
    </div>
    <button type="button" class="btn btn-primary send-trigger" id="submitMobile" style="flex:1;">Send to Counter</button>
  </div>

  <script>
    (function () {
      var RATES = {
        bw: ${shop.priceBw},
        color: ${shop.priceColor},
        staple: ${shop.staplePrice},
        binding: ${shop.bindingPrice},
        lamination: ${shop.laminationPrice},
        holePunch: ${shop.holePunchPrice}
      };

      var state = {
        files: [],
        mode: 'auto',
        payment: 'cash',
        finishing: { staple: false, binding: false, lamination: false, holePunch: false },
        thumbUrls: []
      };

      function fmt(n) { return 'K' + Number(n || 0).toFixed(2); }
      function humanSize(b) {
        if (b < 1024) return b + ' B';
        if (b < 1024 * 1024) return (b / 1024).toFixed(1) + ' KB';
        return (b / (1024 * 1024)).toFixed(2) + ' MB';
      }
      function toast(msg) {
        var t = document.getElementById('toast');
        t.textContent = msg;
        t.classList.add('show');
        clearTimeout(t._timer);
        t._timer = setTimeout(function () { t.classList.remove('show'); }, 2200);
      }

      // Live device detection refines layout on resize/foldables/tablets
      function detectDevice() {
        var w = window.innerWidth;
        var coarse = window.matchMedia && window.matchMedia('(pointer: coarse)').matches;
        var factor = '$safeFactor';
        if (w < 680) factor = 'phone';
        else if (w < 980) factor = coarse ? 'tablet' : 'desktop';
        else factor = 'desktop';
        document.documentElement.setAttribute('data-device', factor);

        var badge = document.getElementById('deviceBadge');
        var label = '$safeDevice';
        if (factor === 'desktop' && /Android|iPhone/i.test(label)) label = 'Laptop View';
        badge.textContent = label;

        var details = document.getElementById('shopDetails');
        if (details) details.open = (factor === 'desktop');
      }
      detectDevice();
      window.addEventListener('resize', detectDevice);

      // Update dropzone text for touch vs desktop
      if (document.documentElement.getAttribute('data-device') === 'phone') {
        document.getElementById('dropCta').textContent = 'Tap to choose file or take a photo';
      }

      // Restore remembered customer name & recent pickup codes
      try {
        var savedName = localStorage.getItem('pe_customer_name');
        if (savedName) document.getElementById('customerName').value = savedName;
      } catch (e) {}

      function loadRecentCodes() {
        try {
          var arr = JSON.parse(localStorage.getItem('pe_recent_codes') || '[]');
          var wrap = document.getElementById('recentWrap');
          var box = document.getElementById('recentChips');
          if (!arr.length) { wrap.classList.add('hidden'); return; }
          wrap.classList.remove('hidden');
          box.innerHTML = '';
          arr.slice(0, 5).forEach(function (c) {
            var a = document.createElement('a');
            a.className = 'recent-chip';
            a.href = '/order/' + encodeURIComponent(c);
            a.textContent = '#' + c;
            box.appendChild(a);
          });
        } catch (e) {}
      }
      function saveRecentCode(code) {
        try {
          var arr = JSON.parse(localStorage.getItem('pe_recent_codes') || '[]');
          arr = [code].concat(arr.filter(function (x) { return x !== code; })).slice(0, 5);
          localStorage.setItem('pe_recent_codes', JSON.stringify(arr));
          loadRecentCodes();
        } catch (e) {}
      }
      loadRecentCodes();

      // Copy buttons for phone/MoMo numbers
      document.querySelectorAll('[data-copy]').forEach(function (btn) {
        btn.addEventListener('click', function () {
          var val = btn.getAttribute('data-copy');
          if (navigator.clipboard) {
            navigator.clipboard.writeText(val).then(function () { toast('Copied ' + val); });
          } else {
            toast(val);
          }
        });
      });

      // Pricing estimate
      function updateEstimate() {
        var pages = Math.max(1, parseInt(document.getElementById('estPages').value || '1', 10));
        var copies = Math.max(1, parseInt(document.getElementById('copies').value || '1', 10));
        var unit = state.mode === 'color' ? RATES.color : RATES.bw;
        var printCost = pages * unit * copies;
        var finishCost = 0;
        if (state.finishing.staple) finishCost += RATES.staple * copies;
        if (state.finishing.binding) finishCost += RATES.binding * copies;
        if (state.finishing.lamination) finishCost += RATES.lamination * copies;
        if (state.finishing.holePunch) finishCost += RATES.holePunch * copies;
        var total = printCost + finishCost;

        document.getElementById('sumPages').textContent = String(pages);
        document.getElementById('sumCopies').textContent = String(copies);
        document.getElementById('sumPrint').textContent = fmt(printCost);
        document.getElementById('sumFinish').textContent = fmt(finishCost);
        document.getElementById('liveTotal').textContent = fmt(total);
        document.getElementById('mobileTotal').textContent = fmt(total);
      }

      // Color mode buttons
      document.querySelectorAll('#modeGrid .mode-card').forEach(function (btn) {
        btn.addEventListener('click', function () {
          document.querySelectorAll('#modeGrid .mode-card').forEach(function (b) { b.classList.remove('active'); });
          btn.classList.add('active');
          state.mode = btn.getAttribute('data-mode');
          updateEstimate();
        });
      });

      // Finishing tiles
      document.querySelectorAll('.toggle-tile').forEach(function (btn) {
        btn.addEventListener('click', function () {
          var key = btn.getAttribute('data-finish');
          state.finishing[key] = !state.finishing[key];
          btn.classList.toggle('active', state.finishing[key]);
          updateEstimate();
        });
      });

      // Payment pills
      document.querySelectorAll('#payRow .pay-pill').forEach(function (btn) {
        btn.addEventListener('click', function () {
          document.querySelectorAll('#payRow .pay-pill').forEach(function (b) { b.classList.remove('active'); });
          btn.classList.add('active');
          state.payment = btn.getAttribute('data-pay');
        });
      });

      // Copies stepper
      document.getElementById('copiesMinus').addEventListener('click', function () {
        var el = document.getElementById('copies');
        el.value = String(Math.max(1, parseInt(el.value || '1', 10) - 1));
        updateEstimate();
      });
      document.getElementById('copiesPlus').addEventListener('click', function () {
        var el = document.getElementById('copies');
        el.value = String(Math.min(100, parseInt(el.value || '1', 10) + 1));
        updateEstimate();
      });
      document.getElementById('copies').addEventListener('input', updateEstimate);
      document.getElementById('estPages').addEventListener('input', updateEstimate);
      updateEstimate();

      // Multi-file preview & drag/drop
      var dropzone = document.getElementById('dropzone');
      var fileInput = document.getElementById('fileInput');
      var previewList = document.getElementById('filePreviewList');
      var previewActions = document.getElementById('filePreviewActions');
      var batchHint = document.getElementById('fileBatchHint');

      function clearThumbUrls() {
        (state.thumbUrls || []).forEach(function (u) { try { URL.revokeObjectURL(u); } catch (e) {} });
        state.thumbUrls = [];
      }

      function renderFileList() {
        clearThumbUrls();
        if (!state.files.length) {
          previewList.classList.add('hidden');
          previewActions.classList.add('hidden');
          dropzone.classList.remove('hidden');
          return;
        }
        dropzone.classList.add('hidden');
        previewList.classList.remove('hidden');
        previewActions.classList.remove('hidden');
        previewList.innerHTML = '';
        state.files.forEach(function (file, idx) {
          var row = document.createElement('div');
          row.className = 'file-preview';
          row.style.marginTop = '0';
          var ext = (file.name.split('.').pop() || 'FILE').toUpperCase();
          var isPdf = ext === 'PDF';
          var thumbHtml = ext.slice(0, 4);
          if (file.type && file.type.indexOf('image/') === 0) {
            var u = URL.createObjectURL(file);
            state.thumbUrls.push(u);
            thumbHtml = '<img src="' + u + '" alt="preview" style="width:100%;height:100%;object-fit:cover;" />';
          }
          var thumbDiv = document.createElement('div');
          thumbDiv.className = 'thumb';
          thumbDiv.innerHTML = thumbHtml;
          var infoDiv = document.createElement('div');
          infoDiv.className = 'file-info';
          var nameDiv = document.createElement('div');
          nameDiv.className = 'file-name';
          nameDiv.textContent = file.name;
          var subDiv = document.createElement('div');
          subDiv.className = 'file-sub';
          subDiv.textContent = humanSize(file.size) + (isPdf ? ' · Pages scanned automatically' : ' · Ready to send');
          infoDiv.appendChild(nameDiv);
          infoDiv.appendChild(subDiv);
          var rmBtn = document.createElement('button');
          rmBtn.type = 'button';
          rmBtn.className = 'btn-mini';
          rmBtn.textContent = 'Remove';
          rmBtn.addEventListener('click', function () {
            state.files.splice(idx, 1);
            renderFileList();
          });
          row.appendChild(thumbDiv);
          row.appendChild(infoDiv);
          row.appendChild(rmBtn);
          previewList.appendChild(row);
        });
        batchHint.textContent = state.files.length === 1
          ? '1 file ready'
          : state.files.length + ' files ready (each gets a pickup code)';
      }

      function addSelectedFiles(fileList) {
        if (!fileList || !fileList.length) return;
        hideFeedback();
        var existing = {};
        state.files.forEach(function (f) { existing[f.name + '|' + f.size + '|' + f.lastModified] = true; });
        Array.prototype.forEach.call(fileList, function (f) {
          var key = f.name + '|' + f.size + '|' + f.lastModified;
          if (!existing[key]) {
            existing[key] = true;
            state.files.push(f);
          }
        });
        renderFileList();
      }

      fileInput.addEventListener('change', function () {
        if (fileInput.files && fileInput.files.length) addSelectedFiles(fileInput.files);
        fileInput.value = '';
      });
      document.getElementById('addMoreFilesBtn').addEventListener('click', function () {
        fileInput.click();
      });
      document.getElementById('removeFileBtn').addEventListener('click', function () {
        state.files = [];
        fileInput.value = '';
        renderFileList();
      });

      ['dragenter', 'dragover'].forEach(function (ev) {
        dropzone.addEventListener(ev, function (e) { e.preventDefault(); dropzone.classList.add('drag-over'); });
      });
      ['dragleave', 'drop'].forEach(function (ev) {
        dropzone.addEventListener(ev, function (e) { e.preventDefault(); dropzone.classList.remove('drag-over'); });
      });
      dropzone.addEventListener('drop', function (e) {
        if (e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files.length) {
          addSelectedFiles(e.dataTransfer.files);
        }
      });

      function showFeedback(msg, kind) {
        var el = document.getElementById('feedback');
        el.textContent = msg;
        el.className = 'feedback ' + kind;
        if (document.documentElement.getAttribute('data-device') === 'phone' && kind === 'err') {
          toast(msg);
        }
      }
      function hideFeedback() {
        var el = document.getElementById('feedback');
        el.className = 'feedback';
        el.textContent = '';
      }

      // Track order lookup
      document.getElementById('trackGoBtn').addEventListener('click', function () {
        var code = document.getElementById('trackCodeInput').value.trim();
        if (code.length >= 4) window.location.href = '/order/' + encodeURIComponent(code);
        else toast('Enter your 4-digit pickup code');
      });

      // Upload with real progress bar via XMLHttpRequest
      function setBusy(busy, label) {
        document.querySelectorAll('.send-trigger').forEach(function (b) {
          b.disabled = busy;
          b.textContent = label || (b.id === 'submitMobile' ? 'Send to Counter' : 'Send Print Job to Counter');
        });
      }

      function uploadSingleFile(file, idx, totalFiles, custName, baseNote, onPct) {
        return new Promise(function (resolve, reject) {
          var noteVal = totalFiles > 1
            ? ('[Batch ' + (idx + 1) + '/' + totalFiles + '] ' + baseNote).trim()
            : baseNote;
          var params = new URLSearchParams({
            name: file.name,
            customer: custName,
            copies: String(Math.max(1, parseInt(document.getElementById('copies').value || '1', 10))),
            estPages: String(Math.max(1, parseInt(document.getElementById('estPages').value || '1', 10))),
            colorMode: state.mode,
            staple: state.finishing.staple ? '1' : '0',
            binding: state.finishing.binding ? '1' : '0',
            lamination: state.finishing.lamination ? '1' : '0',
            holePunch: state.finishing.holePunch ? '1' : '0',
            payment: state.payment,
            note: noteVal.slice(0, 300)
          });
          var xhr = new XMLHttpRequest();
          xhr.open('POST', '/api/inshop/upload?' + params.toString(), true);
          xhr.setRequestHeader('Content-Type', 'application/octet-stream');
          xhr.upload.onprogress = function (e) {
            if (e.lengthComputable) onPct(Math.min(96, Math.round((e.loaded / e.total) * 100)));
          };
          xhr.onload = function () {
            var data = {};
            try { data = JSON.parse(xhr.responseText || '{}'); } catch (err) {}
            if (xhr.status < 200 || xhr.status >= 300) reject(new Error(data.error || 'Upload failed. Please try again.'));
            else resolve(data);
          };
          xhr.onerror = function () {
            reject(new Error('Could not reach the shop phone. Stay connected to the shop Wi-Fi/Hotspot.'));
          };
          xhr.send(file);
        });
      }

      function sendOrder() {
        if (!state.files.length) {
          showFeedback('Please choose at least one PDF, image, or TXT file first.', 'err');
          window.scrollTo({ top: 0, behavior: 'smooth' });
          return;
        }
        var custName = document.getElementById('customerName').value.trim() || 'Walk-in Customer';
        var baseNote = document.getElementById('note').value.trim();
        try { localStorage.setItem('pe_customer_name', custName === 'Walk-in Customer' ? '' : custName); } catch (e) {}

        var totalFiles = state.files.length;
        hideFeedback();
        setBusy(true, totalFiles > 1 ? ('Uploading ' + totalFiles + ' files…') : 'Uploading…');
        var pw = document.getElementById('progressWrap');
        var pb = document.getElementById('progressBar');
        var pt = document.getElementById('progressText');
        var pp = document.getElementById('progressPct');
        pw.classList.remove('hidden');
        pb.style.width = '5%';
        pt.textContent = totalFiles > 1 ? ('Sending file 1 of ' + totalFiles + '…') : 'Sending file to shop counter…';
        pp.textContent = '0%';

        var results = [];
        var chain = Promise.resolve();
        state.files.forEach(function (file, idx) {
          chain = chain.then(function () {
            pt.textContent = totalFiles > 1
              ? ('Sending file ' + (idx + 1) + ' of ' + totalFiles + ': ' + file.name)
              : 'Sending file to shop counter…';
            return uploadSingleFile(file, idx, totalFiles, custName, baseNote, function (pct) {
              var overall = Math.round(((idx + pct / 100) / totalFiles) * 100);
              pb.style.width = overall + '%';
              pp.textContent = overall + '%';
            }).then(function (data) {
              saveRecentCode(data.pickupCode);
              results.push(data);
            });
          });
        });

        chain.then(function () {
          setBusy(false);
          pw.classList.add('hidden');
          var first = results[0];
          if (results.length === 1) {
            document.getElementById('pickupCode').textContent = first.pickupCode;
            document.getElementById('pickupCode').style.fontSize = '';
            document.getElementById('orderSummary').textContent =
              first.fileName + ' · ' + first.totalPages + 'p (' + first.colorPages + ' color, ' + first.bwPages + ' B&W) × ' + first.copies + ' = ' + fmt(first.total);
          } else {
            var grandTotal = results.reduce(function (s, r) { return s + Number(r.total || 0); }, 0);
            document.getElementById('pickupCode').textContent = results.map(function (r) { return '#' + r.pickupCode; }).join(' · ');
            document.getElementById('pickupCode').style.fontSize = '1.8rem';
            document.getElementById('orderSummary').textContent =
              results.length + ' files queued · Total ' + fmt(grandTotal);
          }
          document.getElementById('trackLink').href = '/order/' + encodeURIComponent(first.pickupCode);
          document.getElementById('builderView').classList.add('hidden');
          document.getElementById('mobileBar').classList.add('hidden');
          document.getElementById('successView').classList.remove('hidden');
          window.scrollTo({ top: 0, behavior: 'smooth' });
        }).catch(function (err) {
          setBusy(false);
          pw.classList.add('hidden');
          showFeedback((err && err.message) || 'Upload failed. Please try again.', 'err');
        });
      }

      document.querySelectorAll('.send-trigger').forEach(function (btn) {
        btn.addEventListener('click', sendOrder);
      });

      document.getElementById('copyCodeBtn').addEventListener('click', function () {
        var code = document.getElementById('pickupCode').textContent;
        if (navigator.clipboard) navigator.clipboard.writeText(code).then(function () { toast('Copied ' + code); });
        else toast('Code: ' + code);
      });

      document.getElementById('anotherBtn').addEventListener('click', function () {
        state.files = [];
        fileInput.value = '';
        renderFileList();
        document.getElementById('note').value = '';
        document.getElementById('successView').classList.add('hidden');
        document.getElementById('builderView').classList.remove('hidden');
        if (document.documentElement.getAttribute('data-device') === 'phone') {
          document.getElementById('mobileBar').classList.remove('hidden');
        }
        updateEstimate();
      });
    })();
  </script>
</body>
</html>
        """.trimIndent()
    }
}
