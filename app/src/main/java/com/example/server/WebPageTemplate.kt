package com.example.server

import com.example.data.ShopEntity
import com.example.domain.PricingEngine

/**
 * Self-contained, zero-CDN, offline HTML/CSS/JS web portals served straight from
 * the shop's Android phone over Wi-Fi / Mobile Hotspot (zero mobile data required).
 */
object WebPageTemplate {

    fun escapeHtml(raw: String): String {
        val out = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                '&' -> out.append("&amp;")
                '<' -> out.append("&lt;")
                '>' -> out.append("&gt;")
                '"' -> out.append("&quot;")
                '\'' -> out.append("&#39;")
                else -> out.append(ch)
            }
        }
        return out.toString()
    }

    fun escapeJson(raw: String): String {
        val out = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch.code < 0x20) out.append("\\u%04x".format(ch.code)) else out.append(ch)
            }
        }
        return out.toString()
    }

    private fun sharedStyles(): String = """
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
        padding: 18px 14px 44px;
      }
      .wrap { max-width: 680px; margin: 0 auto; }
      .wrap-wide { max-width: 1120px; margin: 0 auto; }
      .mono { font-family: var(--mono); }
      .topbar {
        display: flex; align-items: center; justify-content: space-between;
        gap: 12px; flex-wrap: wrap; margin-bottom: 16px;
      }
      .brand { display: flex; align-items: center; gap: 12px; min-width: 0; }
      .logo {
        width: 44px; height: 44px; border-radius: 14px;
        background: linear-gradient(135deg, #1d4ed8, #2563eb 60%, #0ea5e9);
        display: grid; place-items: center; flex-shrink: 0;
        box-shadow: 0 8px 20px rgba(29, 78, 216, 0.28);
      }
      h1 { margin: 0; font-size: 1.24rem; letter-spacing: -0.02em; }
      .sub { margin: 0; font-size: 0.84rem; color: var(--muted); }
      .card {
        background: var(--surface); border: 1px solid var(--line);
        border-radius: var(--r-lg); padding: 20px; margin-bottom: 14px;
        box-shadow: var(--shadow);
      }
      .card h2 { margin: 0 0 6px; font-size: 1.05rem; letter-spacing: -0.01em; }
      .pill {
        display: inline-flex; align-items: center; gap: 6px;
        padding: 5px 11px; border-radius: 999px;
        font-size: 0.76rem; font-weight: 700; white-space: nowrap;
        background: var(--primary-soft); color: var(--primary);
      }
      .pill.ok { background: var(--ok-soft); color: var(--ok); }
      .pill.warn { background: var(--warn-soft); color: var(--warn); }
      .pill.err { background: var(--err-soft); color: var(--err); }
      .pill.neutral { background: var(--surface-soft); color: var(--muted); border: 1px solid var(--line); }
      .dot { width: 7px; height: 7px; border-radius: 50%; background: currentColor; }
      .btn {
        display: inline-flex; align-items: center; justify-content: center; gap: 7px;
        border: none; border-radius: var(--r-sm); padding: 10px 14px;
        font-family: inherit; font-size: 0.88rem; font-weight: 700;
        cursor: pointer; text-decoration: none; transition: transform 0.1s ease, opacity 0.15s ease;
      }
      .btn:active { transform: scale(0.98); }
      .btn-sm { padding: 7px 11px; font-size: 0.79rem; border-radius: 10px; }
      .btn-primary { background: var(--primary); color: #fff; }
      .btn-primary:hover { background: var(--primary-hover); }
      .btn-ok { background: var(--ok); color: #fff; }
      .btn-ghost {
        background: var(--surface-soft); color: var(--ink);
        border: 1px solid var(--line);
      }
      .btn-ghost:hover { border-color: var(--primary); color: var(--primary); }
      .nav-links { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
      .footer { text-align: center; color: var(--muted); font-size: 0.78rem; margin-top: 18px; }
    """.trimIndent()

    private fun logoSvg(): String = """
      <svg width="24" height="24" viewBox="0 0 24 24" fill="none" aria-hidden="true">
        <path d="M5 9C8.8 5.2 15.2 5.2 19 9" stroke="#BFDBFE" stroke-width="2.2" stroke-linecap="round"/>
        <path d="M8.5 12.2C10.5 10.2 13.5 10.2 15.5 12.2" stroke="#EFF6FF" stroke-width="2.2" stroke-linecap="round"/>
        <rect x="6" y="14.5" width="12" height="5.5" rx="1.4" fill="#FFFFFF"/>
      </svg>
    """.trimIndent()

    /**
     * Adaptive customer-facing offline In-Shop upload & pricing portal served at `/` and `/in-shop`.
     */
    fun buildInShopPortal(
        shop: ShopEntity,
        deviceName: String = "Web Browser",
        formFactor: String = "desktop",
    ): String = CustomerPortalHtml.build(shop, deviceName, formFactor)

    /**
     * Shop Counter PC Dashboard served at `/counter` so staff can filter, download,
     * and update customer print jobs from any laptop or desktop on the same Wi-Fi.
     */
    fun buildCounterDashboard(shop: ShopEntity): String {
        val safeName = escapeHtml(shop.name)
        return """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover" />
  <title>Counter Queue — $safeName</title>
  <style>
    ${sharedStyles()}
    .live-dot {
      width: 8px; height: 8px; border-radius: 50%; background: var(--ok);
      box-shadow: 0 0 0 4px var(--ok-soft); animation: pulse 2s ease-in-out infinite;
    }
    @keyframes pulse { 0%,100% { opacity: 1; } 50% { opacity: 0.45; } }
    .stats {
      display: grid; grid-template-columns: repeat(4, minmax(0, 1fr));
      gap: 10px; margin-bottom: 14px;
    }
    .stat {
      background: var(--surface); border: 1px solid var(--line);
      border-radius: var(--r-md); padding: 14px 16px;
      cursor: pointer; text-align: left; font-family: inherit; color: var(--ink);
      transition: border-color 0.15s ease, transform 0.1s ease;
    }
    .stat:hover { border-color: var(--primary); }
    .stat.active { border-color: var(--primary); background: var(--primary-soft); }
    .stat-lbl { font-size: 0.72rem; text-transform: uppercase; letter-spacing: 0.06em; color: var(--muted); font-weight: 700; }
    .stat-val { font-family: var(--mono); font-size: 1.55rem; font-weight: 800; margin-top: 2px; }
    .toolbar {
      display: flex; gap: 10px; align-items: center; justify-content: space-between;
      flex-wrap: wrap; margin-bottom: 14px;
    }
    .search-box {
      flex: 1; min-width: 220px; position: relative;
    }
    .search-box input {
      width: 100%; border: 1px solid var(--line); border-radius: var(--r-sm);
      padding: 10px 14px 10px 36px; font-family: inherit; font-size: 0.9rem;
      background: var(--surface-soft); color: var(--ink); outline: none;
    }
    .search-box input:focus { border-color: var(--primary); }
    .search-ico {
      position: absolute; left: 12px; top: 50%; transform: translateY(-50%);
      color: var(--muted); pointer-events: none;
    }
    .filters { display: flex; gap: 6px; flex-wrap: wrap; }
    .f-btn {
      border: 1px solid var(--line); background: var(--surface-soft); color: var(--muted);
      border-radius: 999px; padding: 7px 12px; font-family: inherit;
      font-size: 0.8rem; font-weight: 700; cursor: pointer;
    }
    .f-btn.active {
      background: var(--primary); border-color: var(--primary); color: #fff;
    }
    .table-wrap { overflow-x: auto; }
    .table { width: 100%; border-collapse: collapse; }
    .table th, .table td {
      text-align: left; padding: 12px 10px; border-bottom: 1px solid var(--line);
      font-size: 0.88rem; vertical-align: middle;
    }
    .table th {
      font-size: 0.72rem; text-transform: uppercase; letter-spacing: 0.06em;
      color: var(--muted); font-weight: 700; white-space: nowrap;
    }
    .table tr:last-child td { border-bottom: none; }
    .code-badge {
      display: inline-flex; align-items: center; font-family: var(--mono);
      font-size: 1.05rem; font-weight: 800; letter-spacing: 0.08em;
      background: var(--primary-soft); color: var(--primary);
      padding: 4px 10px; border-radius: 10px;
    }
    .actions { display: flex; gap: 6px; flex-wrap: wrap; align-items: center; }
    .mobile-cards { display: none; gap: 10px; flex-direction: column; }
    .job-card {
      border: 1px solid var(--line); border-radius: var(--r-md);
      background: var(--surface-soft); padding: 14px;
    }
    .job-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; margin-bottom: 8px; }
    .job-meta { font-size: 0.83rem; color: var(--muted); margin: 4px 0 10px; }
    .empty {
      text-align: center; padding: 38px 16px; color: var(--muted);
    }
    .empty strong { display: block; color: var(--ink); font-size: 1rem; margin-bottom: 4px; }
    .sync-note { font-size: 0.78rem; color: var(--muted); display: inline-flex; align-items: center; gap: 7px; }
    @media (max-width: 780px) {
      .stats { grid-template-columns: repeat(2, minmax(0, 1fr)); }
      .table-wrap { display: none; }
      .mobile-cards { display: flex; }
    }
  </style>
</head>
<body>
  <div class="wrap-wide">
    <header class="topbar">
      <div class="brand">
        <div class="logo">${logoSvg()}</div>
        <div>
          <h1>$safeName — Counter Queue</h1>
          <p class="sync-note"><span class="live-dot"></span><span id="syncText">Live LAN sync · Updates every 4s</span></p>
        </div>
      </div>
      <nav class="nav-links">
        <button class="btn btn-ghost" type="button" id="refreshBtn">Refresh</button>
        <a class="btn btn-ghost" href="/poster">Poster</a>
        <a class="btn btn-primary" href="/">Customer Portal</a>
      </nav>
    </header>

    <section class="stats" id="statsBar">
      <button type="button" class="stat active" data-filter="all">
        <div class="stat-lbl">All Jobs</div>
        <div class="stat-val" id="cntAll">0</div>
      </button>
      <button type="button" class="stat" data-filter="new">
        <div class="stat-lbl">New / Waiting</div>
        <div class="stat-val" id="cntNew">0</div>
      </button>
      <button type="button" class="stat" data-filter="printing">
        <div class="stat-lbl">Printing</div>
        <div class="stat-val" id="cntPrinting">0</div>
      </button>
      <button type="button" class="stat" data-filter="ready">
        <div class="stat-lbl">Ready for Pickup</div>
        <div class="stat-val" id="cntReady">0</div>
      </button>
    </section>

    <main class="card">
      <div class="toolbar">
        <div class="search-box">
          <svg class="search-ico" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><circle cx="11" cy="11" r="7"/><path d="M20 20l-3.5-3.5"/></svg>
          <input id="searchInput" type="search" placeholder="Search pickup code, customer, file, or folder…" autocomplete="off" />
        </div>
        <div class="filters" id="filterPills">
          <button type="button" class="f-btn active" data-filter="all">All</button>
          <button type="button" class="f-btn" data-filter="new">New</button>
          <button type="button" class="f-btn" data-filter="printing">Printing</button>
          <button type="button" class="f-btn" data-filter="ready">Ready</button>
          <button type="button" class="f-btn" data-filter="done">Done</button>
        </div>
      </div>

      <div id="queueContainer">
        <div class="empty"><strong>Loading live print queue…</strong>Please keep the Print Easy shop phone nearby.</div>
      </div>
    </main>

    <footer class="footer">Print Easy Counter Studio · Direct Local Wi-Fi (Zero Mobile Data)</footer>
  </div>

  <script>
    (function () {
      var allOrders = [];
      var activeFilter = 'all';
      var query = '';
      var container = document.getElementById('queueContainer');
      var syncText = document.getElementById('syncText');

      function esc(s) {
        return String(s || '').replace(/[&<>"']/g, function (c) {
          return {'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c];
        });
      }

      function groupFor(o) {
        var k = String(o.statusKey || '').toLowerCase();
        var l = String(o.status || '').toLowerCase();
        if (k === 'printing' || l === 'printing') return 'printing';
        if (k === 'ready_for_pickup' || k === 'out_for_delivery' || l === 'ready' || l === 'delivering') return 'ready';
        if (k === 'completed' || k === 'cancelled' || l === 'completed' || l === 'cancelled') return 'done';
        return 'new';
      }

      function pillClass(o) {
        var g = groupFor(o);
        if (g === 'ready') return 'ok';
        if (g === 'printing') return 'warn';
        if (g === 'done') return 'neutral';
        return '';
      }

      function payLabel(m) {
        var v = String(m || '').toLowerCase();
        if (v === 'airtel_money') return 'Airtel Money';
        if (v === 'mtn_momo') return 'MTN MoMo';
        if (v === 'mobile_money') return 'Mobile Money';
        return 'Cash';
      }

      function updateFilterUi() {
        document.querySelectorAll('[data-filter]').forEach(function (el) {
          el.classList.toggle('active', el.getAttribute('data-filter') === activeFilter);
        });
      }

      function setStatus(orderId, status, btn) {
        if (btn) btn.disabled = true;
        fetch('/api/orders/' + encodeURIComponent(orderId) + '/status', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ status: status })
        })
          .then(loadQueue)
          .catch(function () { if (btn) btn.disabled = false; });
      }

      function render() {
        var counts = { all: allOrders.length, new: 0, printing: 0, ready: 0, done: 0 };
        allOrders.forEach(function (o) { counts[groupFor(o)]++; });
        document.getElementById('cntAll').textContent = counts.all;
        document.getElementById('cntNew').textContent = counts.new;
        document.getElementById('cntPrinting').textContent = counts.printing;
        document.getElementById('cntReady').textContent = counts.ready;

        var filtered = allOrders.filter(function (o) {
          if (activeFilter !== 'all' && groupFor(o) !== activeFilter) return false;
          if (!query) return true;
          var hay = [o.pickupCode, o.customerName, o.fileName, o.folderTag, o.status].join(' ').toLowerCase();
          return hay.indexOf(query) !== -1;
        });

        if (!allOrders.length) {
          container.innerHTML = '<div class="empty"><strong>Queue is empty</strong>Ask walk-in customers to scan your counter QR code to send files here.</div>';
          return;
        }
        if (!filtered.length) {
          container.innerHTML = '<div class="empty"><strong>No matching jobs</strong>Try clearing your search or switching status filters.</div>';
          return;
        }

        var rows = filtered.map(function (o) {
          var folderHtml = o.folderTag
            ? '<div style="margin-top:5px;"><span class="pill warn">' + esc(o.folderTag) + '</span></div>'
            : '';
          var payBadge = '<span class="pill ' + (o.paymentStatus === 'paid' ? 'ok' : 'neutral') + '">' +
            esc(payLabel(o.paymentMethod)) + (o.paymentStatus === 'paid' ? ' · Paid' : '') + '</span>';
          var dlBtn = o.hasFile
            ? '<a class="btn btn-ghost btn-sm" href="/api/orders/' + encodeURIComponent(o.id) + '/file">Download</a>'
            : '';
          var trackBtn = '<a class="btn btn-ghost btn-sm" href="/order/' + encodeURIComponent(o.pickupCode) + '" target="_blank" rel="noopener">Ticket</a>';
          var stActions =
            dlBtn +
            '<button type="button" class="btn btn-ghost btn-sm" data-id="' + esc(o.id) + '" data-st="printing">Printing</button>' +
            '<button type="button" class="btn btn-ok btn-sm" data-id="' + esc(o.id) + '" data-st="ready_for_pickup">Ready</button>' +
            '<button type="button" class="btn btn-primary btn-sm" data-id="' + esc(o.id) + '" data-st="completed">Done</button>' +
            trackBtn;

          return '<tr>' +
            '<td><span class="code-badge">' + esc(o.pickupCode) + '</span>' + folderHtml + '</td>' +
            '<td><strong>' + esc(o.customerName) + '</strong><div class="sub">' + esc(o.fileName) + '</div></td>' +
            '<td><strong>' + o.totalPages + 'p</strong> <span class="sub">(' + o.colorPages + 'C/' + o.bwPages + 'BW) × ' + o.copies + '</span><div class="sub">' + esc(o.finishing || 'Standard') + '</div></td>' +
            '<td><div class="mono" style="font-weight:800;">K' + Number(o.total).toFixed(2) + '</div><div style="margin-top:4px;">' + payBadge + '</div></td>' +
            '<td><span class="pill ' + pillClass(o) + '">' + esc(o.status) + '</span></td>' +
            '<td><div class="actions">' + stActions + '</div></td>' +
            '</tr>';
        }).join('');

        var cards = filtered.map(function (o) {
          var folderHtml = o.folderTag ? '<span class="pill warn">' + esc(o.folderTag) + '</span> ' : '';
          var dlBtn = o.hasFile
            ? '<a class="btn btn-ghost btn-sm" href="/api/orders/' + encodeURIComponent(o.id) + '/file">Download</a>'
            : '';
          return '<div class="job-card">' +
            '<div class="job-head"><span class="code-badge">' + esc(o.pickupCode) + '</span><span class="pill ' + pillClass(o) + '">' + esc(o.status) + '</span></div>' +
            '<div><strong>' + esc(o.customerName) + '</strong> · ' + esc(o.fileName) + '</div>' +
            '<div class="job-meta">' + o.totalPages + 'p (' + o.colorPages + 'C/' + o.bwPages + 'BW) × ' + o.copies + ' · ' + esc(o.finishing || 'Standard') +
            ' · <strong class="mono">K' + Number(o.total).toFixed(2) + '</strong> (' + esc(payLabel(o.paymentMethod)) + ')</div>' +
            '<div style="margin-bottom:8px;">' + folderHtml + '</div>' +
            '<div class="actions">' + dlBtn +
            '<button type="button" class="btn btn-ghost btn-sm" data-id="' + esc(o.id) + '" data-st="printing">Printing</button>' +
            '<button type="button" class="btn btn-ok btn-sm" data-id="' + esc(o.id) + '" data-st="ready_for_pickup">Ready</button>' +
            '<button type="button" class="btn btn-primary btn-sm" data-id="' + esc(o.id) + '" data-st="completed">Done</button>' +
            '</div></div>';
        }).join('');

        container.innerHTML =
          '<div class="table-wrap"><table class="table"><thead><tr>' +
          '<th>Code / Folder</th><th>Customer &amp; File</th><th>Spec</th><th>Total &amp; Pay</th><th>Status</th><th>Actions</th>' +
          '</tr></thead><tbody>' + rows + '</tbody></table></div>' +
          '<div class="mobile-cards">' + cards + '</div>';

        container.querySelectorAll('button[data-id]').forEach(function (btn) {
          btn.addEventListener('click', function () {
            setStatus(btn.getAttribute('data-id'), btn.getAttribute('data-st'), btn);
          });
        });
      }

      function loadQueue() {
        fetch('/api/orders')
          .then(function (r) { return r.json(); })
          .then(function (orders) {
            allOrders = Array.isArray(orders) ? orders : [];
            var now = new Date();
            syncText.textContent = 'Live · Updated ' + now.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' });
            render();
          })
          .catch(function () {
            syncText.textContent = 'Reconnecting to shop phone…';
          });
      }

      document.querySelectorAll('[data-filter]').forEach(function (el) {
        el.addEventListener('click', function () {
          activeFilter = el.getAttribute('data-filter');
          updateFilterUi();
          render();
        });
      });
      document.getElementById('searchInput').addEventListener('input', function (e) {
        query = e.target.value.trim().toLowerCase();
        render();
      });
      document.getElementById('refreshBtn').addEventListener('click', loadQueue);

      loadQueue();
      setInterval(loadQueue, 4000);
    })();
  </script>
</body>
</html>
        """.trimIndent()
    }

    /**
     * Customer live order status tracker served at `/order/<code>`.
     */
    fun buildOrderTracker(pickupCode: String): String {
        val safeCode = escapeHtml(pickupCode)
        return """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover" />
  <title>Order #$safeCode — Print Easy</title>
  <style>
    ${sharedStyles()}
    .hero {
      text-align: center; padding: 26px 20px; border-radius: var(--r-lg);
      background: var(--surface); border: 1px solid var(--line);
      box-shadow: var(--shadow); margin-bottom: 14px;
      transition: border-color 0.25s ease, background 0.25s ease;
    }
    .hero.ready {
      border-color: var(--ok);
      background: linear-gradient(180deg, var(--ok-soft), var(--surface) 65%);
    }
    .hero-lbl {
      font-size: 0.72rem; text-transform: uppercase; letter-spacing: 0.1em;
      color: var(--muted); font-weight: 700;
    }
    .pickup {
      font-family: var(--mono); font-size: 2.9rem; font-weight: 800;
      letter-spacing: 0.22em; color: var(--primary); margin: 6px 0 10px;
      padding-left: 0.22em;
    }
    .hero.ready .pickup { color: var(--ok); }
    .ready-banner {
      display: none; margin: 12px auto 0; max-width: 420px;
      padding: 10px 14px; border-radius: var(--r-sm);
      background: var(--ok); color: #fff; font-weight: 700; font-size: 0.92rem;
    }
    .hero.ready .ready-banner { display: block; }
    .folder-box {
      display: none; margin-top: 12px; padding: 12px 14px;
      border-radius: var(--r-md); border: 1.5px solid var(--warn);
      background: var(--warn-soft); color: var(--warn);
      font-weight: 700; font-size: 0.94rem;
    }
    .steps {
      display: grid; grid-template-columns: repeat(4, minmax(0, 1fr));
      gap: 8px; margin: 6px 0 4px;
    }
    .step {
      text-align: center; position: relative; padding-top: 4px;
    }
    .step-node {
      width: 34px; height: 34px; border-radius: 50%; margin: 0 auto 7px;
      display: grid; place-items: center; font-weight: 800; font-size: 0.82rem;
      border: 2px solid var(--line); background: var(--surface-soft); color: var(--muted);
      transition: all 0.25s ease;
    }
    .step.done .step-node {
      background: var(--ok); border-color: var(--ok); color: #fff;
    }
    .step.active .step-node {
      background: var(--primary); border-color: var(--primary); color: #fff;
      box-shadow: 0 0 0 5px var(--primary-soft);
    }
    .step.ready-now .step-node {
      background: var(--ok); border-color: var(--ok); color: #fff;
      box-shadow: 0 0 0 5px var(--ok-soft);
    }
    .step-title { font-size: 0.78rem; font-weight: 700; color: var(--muted); }
    .step.done .step-title, .step.active .step-title, .step.ready-now .step-title { color: var(--ink); }
    .detail-grid {
      display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px;
    }
    .detail-item {
      background: var(--surface-soft); border: 1px solid var(--line);
      border-radius: var(--r-md); padding: 12px 14px;
    }
    .detail-lbl { font-size: 0.71rem; text-transform: uppercase; letter-spacing: 0.06em; color: var(--muted); font-weight: 700; }
    .detail-val { font-size: 0.95rem; font-weight: 700; margin-top: 3px; word-break: break-word; }
    .detail-full { grid-column: 1 / -1; }
    .total-row {
      display: flex; justify-content: space-between; align-items: center;
      margin-top: 12px; padding-top: 14px; border-top: 1px solid var(--line);
    }
    .total-amt { font-family: var(--mono); font-size: 1.55rem; font-weight: 800; color: var(--primary); }
    .toast {
      position: fixed; bottom: 22px; left: 50%; transform: translateX(-50%);
      background: var(--ink); color: var(--surface); padding: 10px 16px;
      border-radius: 999px; font-size: 0.85rem; font-weight: 700;
      opacity: 0; pointer-events: none; transition: opacity 0.2s ease;
    }
    .toast.show { opacity: 1; }
    @media (max-width: 480px) {
      .detail-grid { grid-template-columns: 1fr; }
      .pickup { font-size: 2.35rem; }
      .step-title { font-size: 0.71rem; }
    }
  </style>
</head>
<body>
  <div class="wrap">
    <header class="topbar">
      <div class="brand">
        <div class="logo">${logoSvg()}</div>
        <div>
          <h1>Live Print Tracker</h1>
          <p class="sub" id="pollNote">Updates automatically every 3 seconds</p>
        </div>
      </div>
      <a class="btn btn-ghost" href="/">← Back to Portal</a>
    </header>

    <section class="hero" id="heroCard">
      <div class="hero-lbl">Your Pickup Code</div>
      <div class="pickup" id="pickupVal">$safeCode</div>
      <div style="display:flex;gap:8px;justify-content:center;flex-wrap:wrap;align-items:center;">
        <span class="pill" id="statusPill"><span class="dot"></span>Checking status…</span>
        <button type="button" class="btn btn-ghost btn-sm" id="copyBtn">Copy Code</button>
      </div>
      <div class="ready-banner" id="readyBanner">Your prints are ready! Say code #$safeCode at the counter.</div>
      <div class="folder-box" id="folderBox"></div>
    </section>

    <section class="card" aria-label="Order progress">
      <h2 style="margin-bottom:14px;">Progress</h2>
      <div class="steps" id="stepsTrack">
        <div class="step" data-step="0"><div class="step-node">1</div><div class="step-title">Received</div></div>
        <div class="step" data-step="1"><div class="step-node">2</div><div class="step-title">Printing</div></div>
        <div class="step" data-step="2"><div class="step-node">3</div><div class="step-title">Ready</div></div>
        <div class="step" data-step="3"><div class="step-node">4</div><div class="step-title">Completed</div></div>
      </div>
    </section>

    <section class="card" id="detailsCard">
      <h2>Print Details</h2>
      <div id="statusBody"><p class="sub">Connecting to the shop phone…</p></div>
    </section>

    <footer class="footer">Keep this tab open to watch your order live · Direct Local Wi-Fi</footer>
  </div>
  <div class="toast" id="toast"></div>

  <script>
    (function () {
      var code = '$safeCode';
      var hero = document.getElementById('heroCard');
      var statusPill = document.getElementById('statusPill');
      var folderBox = document.getElementById('folderBox');
      var body = document.getElementById('statusBody');
      var pollNote = document.getElementById('pollNote');
      var toastEl = document.getElementById('toast');
      var stepEls = document.querySelectorAll('.step');

      function esc(s) {
        return String(s || '').replace(/[&<>"']/g, function (c) {
          return {'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c];
        });
      }

      function toast(msg) {
        toastEl.textContent = msg;
        toastEl.classList.add('show');
        clearTimeout(toast._t);
        toast._t = setTimeout(function () { toastEl.classList.remove('show'); }, 2200);
      }

      function payLabel(m) {
        var v = String(m || '').toLowerCase();
        if (v === 'airtel_money') return 'Airtel Money';
        if (v === 'mtn_momo') return 'MTN MoMo';
        if (v === 'mobile_money') return 'Mobile Money';
        return 'Cash at Counter';
      }

      function stepIndexFor(st) {
        var k = String(st || '').toLowerCase();
        if (k === 'completed') return 3;
        if (k === 'ready_for_pickup' || k === 'out_for_delivery') return 2;
        if (k === 'printing') return 1;
        return 0;
      }

      function updateSteps(idx, isReady) {
        stepEls.forEach(function (el, i) {
          el.classList.remove('done', 'active', 'ready-now');
          var node = el.querySelector('.step-node');
          if (i < idx || (idx === 3 && i === 3)) {
            el.classList.add('done');
            node.textContent = '✓';
          } else if (i === idx) {
            el.classList.add(isReady ? 'ready-now' : 'active');
            node.textContent = isReady ? '✓' : String(i + 1);
          } else {
            node.textContent = String(i + 1);
          }
        });
      }

      document.getElementById('copyBtn').addEventListener('click', function () {
        if (navigator.clipboard) {
          navigator.clipboard.writeText(code).then(function () { toast('Copied #' + code); });
        } else {
          toast('Pickup code: #' + code);
        }
      });

      function poll() {
        fetch('/api/order-status?code=' + encodeURIComponent(code))
          .then(function (r) { return r.json().then(function (d) { return { ok: r.ok, d: d }; }); })
          .then(function (res) {
            var now = new Date();
            pollNote.textContent = 'Live · Checked ' + now.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' });
            if (!res.ok) {
              statusPill.className = 'pill err';
              statusPill.innerHTML = '<span class="dot"></span>Not Found';
              body.innerHTML = '<p class="sub">No active order was found for pickup code <strong class="mono">' + esc(code) + '</strong>. Double-check the 4 digits with the counter.</p>';
              return;
            }
            var o = res.d;
            var st = String(o.status || '').toLowerCase();
            var isReady = st === 'ready_for_pickup' || st === 'out_for_delivery';
            var isCancelled = st === 'cancelled' || st === 'disputed';
            hero.classList.toggle('ready', isReady);
            statusPill.className = 'pill ' + (isReady || st === 'completed' ? 'ok' : st === 'printing' ? 'warn' : isCancelled ? 'err' : '');
            statusPill.innerHTML = '<span class="dot"></span>' + esc(o.statusLabel || o.status);

            if (o.folderTag) {
              folderBox.style.display = 'block';
              folderBox.textContent = 'Stored in: ' + o.folderTag;
            } else {
              folderBox.style.display = 'none';
            }

            if (!isCancelled) {
              updateSteps(stepIndexFor(st), isReady);
            }

            var payText = payLabel(o.paymentMethod) + (o.paymentStatus === 'paid' ? ' (Paid)' : ' (Pay at counter)');
            body.innerHTML =
              '<div class="detail-grid">' +
                '<div class="detail-item detail-full"><div class="detail-lbl">Document</div><div class="detail-val">' + esc(o.fileName) + '</div></div>' +
                '<div class="detail-item"><div class="detail-lbl">Customer</div><div class="detail-val">' + esc(o.customerName || 'Walk-in') + '</div></div>' +
                '<div class="detail-item"><div class="detail-lbl">Pages &amp; Copies</div><div class="detail-val">' + o.totalPages + 'p (' + o.colorPages + ' Color, ' + o.bwPages + ' B&amp;W) × ' + o.copies + '</div></div>' +
                '<div class="detail-item"><div class="detail-lbl">Finishing</div><div class="detail-val">' + esc(o.finishing || 'None') + '</div></div>' +
                '<div class="detail-item"><div class="detail-lbl">Payment</div><div class="detail-val">' + esc(payText) + '</div></div>' +
                (o.eta ? '<div class="detail-item detail-full"><div class="detail-lbl">Estimated Turnaround</div><div class="detail-val">' + esc(o.eta) + '</div></div>' : '') +
              '</div>' +
              '<div class="total-row">' +
                '<div><div class="detail-lbl">Total Amount</div><div class="sub">Confirmed by shop phone scan</div></div>' +
                '<div class="total-amt">K' + Number(o.total).toFixed(2) + '</div>' +
              '</div>';
          })
          .catch(function () {
            pollNote.textContent = 'Reconnecting to shop phone…';
          });
      }

      poll();
      setInterval(poll, 3000);
    })();
  </script>
</body>
</html>
        """.trimIndent()
    }

    /**
     * Printable A4 counter poster page served at `/poster` for shop laptops.
     */
    fun buildPrintablePoster(shop: ShopEntity): String {
        val safeName = escapeHtml(shop.name)
        val safeLoc = escapeHtml(shop.location)
        val safeCode = escapeHtml(shop.shopCode)
        val safeHours = escapeHtml(shop.openingHours)
        val safePhone = escapeHtml(shop.phone)
        return """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Counter Poster — $safeName</title>
  <style>
    body { margin: 0; font-family: system-ui, sans-serif; background: #f1f5f9; color: #0f172a; padding: 24px; }
    .sheet { max-width: 680px; margin: 0 auto; background: #fff; border-radius: 20px; overflow: hidden; box-shadow: 0 12px 32px rgba(15,23,42,.1); }
    .band { background: linear-gradient(135deg, #1d4ed8, #2563eb 65%, #0ea5e9); color: #fff; padding: 36px 24px; text-align: center; }
    .band h1 { margin: 0; font-size: 2rem; }
    .band p { margin: 8px 0 0; color: #dbeafe; font-size: 1.05rem; }
    .body { padding: 32px 28px; text-align: center; }
    .code { display: inline-block; font-family: ui-monospace, monospace; font-size: 1.8rem; font-weight: 800; letter-spacing: 0.12em; background: #eff6ff; color: #1d4ed8; padding: 10px 22px; border-radius: 12px; margin: 10px 0 18px; }
    .steps { text-align: left; max-width: 440px; margin: 18px auto; font-size: 1.02rem; line-height: 1.75; }
    .rates { display: flex; justify-content: center; gap: 20px; flex-wrap: wrap; border-top: 1px solid #e2e8f0; padding-top: 18px; margin-top: 18px; font-weight: 700; color: #1d4ed8; }
    .foot { color: #64748b; font-size: 0.88rem; margin-top: 16px; }
    .print-btn { margin-top: 18px; background: #1d4ed8; color: #fff; border: none; border-radius: 10px; padding: 12px 24px; font-size: 1rem; font-weight: 700; cursor: pointer; }
    @media print { body { background: #fff; padding: 0; } .sheet { box-shadow: none; } .print-btn { display: none; } }
  </style>
</head>
<body>
  <div class="sheet">
    <div class="band">
      <h1>$safeName</h1>
      <p>Fast Offline &amp; Online Printing — No USB Stick Needed</p>
    </div>
    <div class="body">
      <div>Shop Code</div>
      <div class="code">$safeCode</div>
      <p style="margin:0;color:#475569;">Open your browser on this shop's Wi-Fi / Hotspot and go to:</p>
      <p id="portalUrl" style="font-family:ui-monospace,monospace;font-size:1.25rem;font-weight:700;color:#0f172a;margin:8px 0;"></p>
      <ol class="steps">
        <li>Connect to the shop Wi-Fi or scan our counter QR code</li>
        <li>Upload your PDF, photo, or document</li>
        <li>Pick B&amp;W / Color, copies &amp; finishing</li>
        <li>Show your <strong>4-digit Pickup Code</strong> at the counter</li>
      </ol>
      <div class="rates">
        <span>B&amp;W: ${PricingEngine.formatKwacha(shop.priceBw)}/pg</span>
        <span>Color: ${PricingEngine.formatKwacha(shop.priceColor)}/pg</span>
        <span>Binding: ${PricingEngine.formatKwacha(shop.bindingPrice)}</span>
      </div>
      <div class="foot">$safeLoc · Open $safeHours ${if (safePhone.isNotBlank()) "· $safePhone" else ""}</div>
      <button class="print-btn" onclick="window.print()">Print This Poster</button>
    </div>
  </div>
  <script>document.getElementById('portalUrl').textContent = window.location.origin + '/';</script>
</body>
</html>
        """.trimIndent()
    }
}
