// Unified Print Easy Web App — responsive PC grid / mobile single-column studio
// Works identically online (Firebase Hosting) and 100% offline over Shop Wi-Fi LAN.
// Firebase SDK loads dynamically ONLY in Online mode so walk-in LAN users need zero data.
import {
  deleteSupabaseFile,
  getSupabaseConfig,
  listSupabaseFiles,
  uploadSupabaseFile,
} from "./supabase-storage.js";

const FIREBASE_CONFIG = {
  apiKey: "AIzaSyB-0CeTOvYXvkUcaeNzjQr7SjMHJLucBg4",
  authDomain: "gen-lang-client-0139158060.firebaseapp.com",
  projectId: "gen-lang-client-0139158060",
  storageBucket: "gen-lang-client-0139158060.firebasestorage.app",
  messagingSenderId: "263730595441",
  appId: "1:263730595441:web:printeasy-connect",
};

const DATABASE_ID = "ai-studio-android-printeas-f0bf146f-ff33-4152-87fc-f304d9610916";
const RECENT_ORDERS_KEY = "printeasy_remote_orders_v2";
const LEGACY_ORDERS_KEY = "printeasy_remote_orders_v1";
const PENDING_SHOP_KEY = "printeasy_qr_target_shop";

const appEl = document.getElementById("app");
const authBtn = document.getElementById("authBtn");
const authBtnSide = document.getElementById("authBtnSide");
const sideUserBox = document.getElementById("sideUserBox");
const toastEl = document.getElementById("toast");
const connPill = document.getElementById("connPill");
const connText = document.getElementById("connText");
const connPillSide = document.getElementById("connPillSide");
const connTextSide = document.getElementById("connTextSide");
const brandSubtitle = document.getElementById("brandSubtitle");
const sidebarSubtitle = document.getElementById("sidebarSubtitle");
const chatModalHost = document.getElementById("chatModalHost");

// Runtime mode
let isDirectLanHost = false;
let directLanShop = null;
let detectedLanUrl = "";
let lanProbeTimer = null;

// Firebase lazy refs (online only)
let fb = null;
let currentUser = null;
let shopsCache = [];
let shopsLoaded = false;

// UI State
let userCoords = null;
let anchorPlace = null;
let placeQuery = "";
let placeResults = [];
let placeSearching = false;
let showPlacePanel = false;
let searchQuery = "";
let showMap = false;
let activeMapLayer = "street";
let leafletMap = null;
let activeShopTab = "rates"; // rates | info | reviews
let activeDetailView = "overview"; // overview | wizard
let wizardState = null;
let wizardDir = "next";
let activeUploadXhr = null;
let orderUnsubs = [];
let orderPollTimers = [];
let activeChatCleanup = null;

const CAPABILITY_LABELS = {
  bw_a4: "B&W A4 Printing",
  color_a4: "Color A4 Printing",
  duplex: "Double-Sided",
  a3: "A3 Large Sheet",
  photo_portrait: "Photo & Portrait",
  flyers_posters: "Flyers & Posters",
  id_card: "ID & Card Printing",
  stapling: "Stapling",
  spiral_binding: "Spiral Binding",
  thesis_binding: "Thesis Binding",
  lamination: "Lamination",
  hole_punching: "Hole Punching",
  perforation: "Perforation",
  booklet_folding: "Booklet Folding",
  cutting_trimming: "Cutting & Trimming",
};

function esc(value) {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function toast(msg) {
  toastEl.textContent = msg;
  toastEl.classList.add("show");
  clearTimeout(toast._t);
  toast._t = setTimeout(() => toastEl.classList.remove("show"), 3200);
}

function fmtSize(bytes) {
  const b = Number(bytes || 0);
  if (b < 1024) return `${b} B`;
  if (b < 1024 * 1024) return `${(b / 1024).toFixed(1)} KB`;
  if (b < 1024 * 1024 * 1024) return `${(b / (1024 * 1024)).toFixed(1)} MB`;
  return `${(b / (1024 * 1024 * 1024)).toFixed(2)} GB`;
}

function fmtDist(km) {
  if (km == null || !Number.isFinite(km)) return "";
  return km < 1 ? `${Math.round(km * 1000)} m` : `${km < 10 ? km.toFixed(1) : Math.round(km)} km`;
}

function fmtMoney(v) {
  return `K${Number(v || 0).toFixed(2)}`;
}

function fmtTime(ms) {
  try {
    return new Date(ms || Date.now()).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
  } catch {
    return "";
  }
}

function setConnectionIndicator(mode, label) {
  const cls = `conn-beacon ${mode === "lan" ? "lan" : "online"}`;
  if (connPill) connPill.className = cls;
  if (connText) connText.textContent = label;
  if (connPillSide) connPillSide.className = cls;
  if (connTextSide) connTextSide.textContent = label;
  const sub = mode === "lan" ? "Shop Wi-Fi · 0 Data" : "Studio Web";
  if (brandSubtitle) brandSubtitle.textContent = sub;
  if (sidebarSubtitle) sidebarSubtitle.textContent = sub;
}

function fetchWithTimeout(url, options = {}, timeoutMs = 1400) {
  const ctrl = new AbortController();
  const id = setTimeout(() => ctrl.abort(), timeoutMs);
  return fetch(url, { ...options, signal: ctrl.signal }).finally(() => clearTimeout(id));
}

function normalizeLanUrl(raw) {
  const clean = String(raw || "").trim().replace(/\/+$/, "");
  if (!/^https?:\/\//i.test(clean)) return "";
  return clean;
}

function showSmartQrChooser(lanUrl) {
  if (!lanUrl || isDirectLanHost || document.getElementById("smart-qr-chooser")) return;
  const overlay = document.createElement("div");
  overlay.id = "smart-qr-chooser";
  overlay.style.cssText = "position:fixed;inset:0;z-index:9999;background:rgba(15,23,42,.72);backdrop-filter:blur(8px);display:flex;align-items:center;justify-content:center;padding:20px;";
  overlay.innerHTML = `
    <div style="background:#fff;color:#0f172a;max-width:380px;width:100%;border-radius:20px;padding:22px;box-shadow:0 20px 50px rgba(0,0,0,.35);font-family:system-ui,-apple-system,sans-serif;">
      <h3 style="margin:0 0 6px;font-size:18px;">Choose How to Connect</h3>
      <p style="margin:0 0 16px;font-size:13px;color:#475569;line-height:1.45;">This QR supports both free Shop Wi-Fi (zero mobile data) and Online Ordering.</p>
      <a href="${lanUrl}" style="display:block;text-align:center;background:#16a34a;color:#fff;text-decoration:none;font-weight:700;padding:12px 16px;border-radius:12px;margin-bottom:10px;">Open on Shop Wi-Fi (0 Data)</a>
      <button id="smart-qr-online-btn" style="display:block;width:100%;background:#0f172a;color:#fff;border:none;font-weight:700;padding:12px 16px;border-radius:12px;cursor:pointer;">Continue Online</button>
    </div>
  `;
  document.body.appendChild(overlay);
  const onlineBtn = overlay.querySelector("#smart-qr-online-btn");
  if (onlineBtn) onlineBtn.addEventListener("click", () => overlay.remove());
}

function capturePendingShopFromUrl() {
  try {
    const url = new URL(window.location.href);
    const qLan = normalizeLanUrl(url.searchParams.get("lan"));
    if (qLan) {
      setTimeout(() => showSmartQrChooser(qLan), 150);
    }
    const qShop = url.searchParams.get("shop");
    if (qShop) {
      sessionStorage.setItem(PENDING_SHOP_KEY, qShop.trim());
      return qShop.trim();
    }
    if (url.pathname.startsWith("/shop/")) {
      const code = decodeURIComponent(url.pathname.replace(/^\/shop\//, "").split("/")[0] || "").trim();
      if (code) {
        sessionStorage.setItem(PENDING_SHOP_KEY, code);
        return code;
      }
    }
  } catch {
    // ignore URL parsing errors
  }
  return "";
}

function consumePendingShop() {
  try {
    const code = sessionStorage.getItem(PENDING_SHOP_KEY) || "";
    if (code) sessionStorage.removeItem(PENDING_SHOP_KEY);
    return code;
  } catch {
    return "";
  }
}

async function probeLanServer(lanUrl) {
  const clean = normalizeLanUrl(lanUrl);
  if (!clean) return null;
  try {
    const res = await fetchWithTimeout(`${clean}/api/ping`, { cache: "no-store" }, 1300);
    if (!res.ok) return null;
    const data = await res.json();
    if (data && (data.lan === true || String(data.app || "").toLowerCase().includes("print easy"))) {
      return { url: clean, shopCode: data.shopCode || "", shopName: data.shopName || "" };
    }
  } catch {
    // Unreachable or mixed-content blocked
  }
  return null;
}

function startShopLanMonitor(shop, onChange) {
  stopLanMonitor();
  if (isDirectLanHost) {
    detectedLanUrl = window.location.origin;
    setConnectionIndicator("lan", "Shop Wi-Fi · 0 data");
    return;
  }
  const check = async () => {
    const candidate = normalizeLanUrl(shop.lanServerUrl);
    if (!candidate) {
      const changed = Boolean(detectedLanUrl);
      detectedLanUrl = "";
      setConnectionIndicator("online", "Online Mode");
      if (changed) onChange?.();
      return;
    }
    const hit = await probeLanServer(candidate);
    const nextUrl = hit ? hit.url : "";
    const changed = nextUrl !== detectedLanUrl;
    detectedLanUrl = nextUrl;
    setConnectionIndicator(hit ? "lan" : "online", hit ? "Shop Wi-Fi · 0 data" : "Online Mode");
    if (changed) onChange?.();
  };
  check();
  lanProbeTimer = setInterval(check, 12000);
}

function stopLanMonitor() {
  if (lanProbeTimer) {
    clearInterval(lanProbeTimer);
    lanProbeTimer = null;
  }
}

function haversineKm(lat1, lng1, lat2, lng2) {
  const R = 6371;
  const dLat = ((lat2 - lat1) * Math.PI) / 180;
  const dLng = ((lng2 - lng1) * Math.PI) / 180;
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos((lat1 * Math.PI) / 180) *
      Math.cos((lat2 * Math.PI) / 180) *
      Math.sin(dLng / 2) ** 2;
  return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

function computeLiveStatus(shop) {
  const key = (shop.status || "active").toLowerCase();
  if (key === "closed") return { cls: "closed", label: "Closed" };
  if (key === "paused") return { cls: "lunch", label: "Paused" };
  try {
    if (shop.operatingHoursJson) {
      const parsed = JSON.parse(shop.operatingHoursJson);
      const now = new Date();
      const dayKeys = ["sun", "mon", "tue", "wed", "thu", "fri", "sat"];
      const todayKey = dayKeys[now.getDay()];
      const minsNow = now.getHours() * 60 + now.getMinutes();
      const toMins = (t) => {
        if (!t || typeof t !== "string" || !t.includes(":")) return null;
        const [h, m] = t.split(":").map(Number);
        return Number.isFinite(h) && Number.isFinite(m) ? h * 60 + m : null;
      };
      if (Array.isArray(parsed)) {
        const today = parsed.find((d) => String(d?.dayKey || "").toLowerCase() === todayKey);
        if (!today || today.open === false) return { cls: "closed", label: "Closed today" };
        const openM = toMins(today.openTime);
        const closeM = toMins(today.closeTime);
        if (openM != null && minsNow < openM) return { cls: "closed", label: `Opens ${today.openTime}` };
        if (closeM != null && minsNow >= closeM) return { cls: "closed", label: "Closed" };
        if (today.hasLunchBreak) {
          const bs = toMins(today.breakStart);
          const be = toMins(today.breakEnd);
          if (bs != null && be != null && minsNow >= bs && minsNow < be) {
            return { cls: "lunch", label: `Lunch · back ${today.breakEnd}` };
          }
        }
        return { cls: "open", label: "Open" };
      }
      const schedule = parsed.days?.[todayKey] || parsed[todayKey];
      if (schedule) {
        if (schedule.closed === true) return { cls: "closed", label: "Closed today" };
        const openM = toMins(schedule.open);
        const closeM = toMins(schedule.close);
        if (openM != null && closeM != null && (minsNow < openM || minsNow >= closeM)) {
          return { cls: "closed", label: "Closed" };
        }
        const lunchStart = toMins(schedule.lunchStart || parsed.lunchStart);
        const lunchEnd = toMins(schedule.lunchEnd || parsed.lunchEnd);
        if (lunchStart != null && lunchEnd != null && minsNow >= lunchStart && minsNow < lunchEnd) {
          return { cls: "lunch", label: `Lunch · back ${schedule.lunchEnd || parsed.lunchEnd}` };
        }
      }
    }
  } catch {
    // ignore malformed hours JSON
  }
  return { cls: "open", label: "Open" };
}

function humanizeCapKey(key) {
  if (!key) return "Service";
  return CAPABILITY_LABELS[key] || String(key).replace(/_/g, " ").replace(/\b\w/g, (c) => c.toUpperCase());
}

function parseServices(shop) {
  const rows = [];
  try {
    if (shop.capabilitiesJson) {
      const caps = JSON.parse(shop.capabilitiesJson);
      if (Array.isArray(caps)) {
        caps.forEach((c) => {
          if (c && c.enabled !== false) {
            const name = c.name || humanizeCapKey(c.key);
            const priceText = c.askForQuote
              ? "Quote"
              : `${fmtMoney(c.price)} ${c.unit ? c.unit : ""}`.trim();
            rows.push({ name: String(name), price: priceText });
          }
        });
      }
    }
    if (shop.customCapabilitiesJson) {
      const custom = JSON.parse(shop.customCapabilitiesJson);
      if (Array.isArray(custom)) {
        custom.forEach((c) => {
          if (c && c.name) {
            const priceText = c.askForQuote
              ? "Quote"
              : `${fmtMoney(c.price)} ${c.unit ? c.unit : ""}`.trim();
            rows.push({ name: String(c.name), price: priceText });
          }
        });
      }
    }
  } catch {}
  if (rows.length === 0) {
    rows.push({ name: "B&W A4 Printing", price: `${fmtMoney(shop.priceBw)} / page` });
    rows.push({ name: "Color A4 Printing", price: `${fmtMoney(shop.priceColor)} / page` });
    if (shop.staplePrice > 0) rows.push({ name: "Stapling", price: `${fmtMoney(shop.staplePrice)}` });
    if (shop.bindingPrice > 0) rows.push({ name: "Spiral Binding", price: `${fmtMoney(shop.bindingPrice)}` });
    if (shop.laminationPrice > 0) rows.push({ name: "Lamination", price: `${fmtMoney(shop.laminationPrice)}` });
    if (shop.holePunchPrice > 0) rows.push({ name: "Hole Punching", price: `${fmtMoney(shop.holePunchPrice)}` });
  }
  return rows;
}

function logoHtml(shop, large = false) {
  const cls = large ? "shop-logo lg" : "shop-logo";
  if (shop.logoBase64 && shop.logoBase64.length > 20) {
    const safeSrc = `data:image/jpeg;base64,${shop.logoBase64.replace(/[^A-Za-z0-9+/=]/g, "")}`;
    return `<div class="${cls}"><img src="${safeSrc}" alt="${esc(shop.name)} logo" /></div>`;
  }
  const initial = (shop.name || "P").trim().charAt(0).toUpperCase();
  return `<div class="${cls}">${esc(initial)}</div>`;
}

function getSavedOrderRefs() {
  try {
    const current = JSON.parse(localStorage.getItem(RECENT_ORDERS_KEY) || "[]");
    const legacy = JSON.parse(localStorage.getItem(LEGACY_ORDERS_KEY) || "[]");
    const map = new Map();
    [...current, ...legacy].forEach((r) => {
      if (r && r.orderId && !map.has(r.orderId)) map.set(r.orderId, r);
    });
    return Array.from(map.values());
  } catch {
    return [];
  }
}

function saveOrderRef(ref) {
  const list = getSavedOrderRefs().filter((x) => x.orderId !== ref.orderId);
  list.unshift({ ...ref, savedAt: ref.savedAt || Date.now() });
  localStorage.setItem(RECENT_ORDERS_KEY, JSON.stringify(list.slice(0, 60)));
}

function clearOrderWatchers() {
  orderUnsubs.forEach((u) => { try { u(); } catch {} });
  orderUnsubs = [];
  orderPollTimers.forEach((t) => clearInterval(t));
  orderPollTimers = [];
}

function closeChatModal() {
  if (activeChatCleanup) {
    try { activeChatCleanup(); } catch {}
    activeChatCleanup = null;
  }
  if (chatModalHost) chatModalHost.innerHTML = "";
}

function destroyMap() {
  if (leafletMap) {
    try { leafletMap.remove(); } catch {}
    leafletMap = null;
  }
}

function cancelActiveUpload() {
  if (activeUploadXhr) {
    try { activeUploadXhr.abort(); } catch {}
    activeUploadXhr = null;
  }
}

function navigate(path) {
  cancelActiveUpload();
  activeDetailView = "overview";
  wizardState = null;
  window.history.pushState({}, "", path);
  render();
}

window.addEventListener("popstate", () => {
  cancelActiveUpload();
  activeDetailView = "overview";
  wizardState = null;
  render();
});

document.addEventListener("click", (e) => {
  const link = e.target.closest("a[data-nav]");
  if (!link) return;
  const href = link.getAttribute("data-nav");
  if (href && href.startsWith("/")) {
    e.preventDefault();
    navigate(href);
  }
});

function syncAuthButtons(user) {
  if (user) {
    const first = (user.displayName || user.email || "Account").split(" ")[0];
    if (authBtn) {
      authBtn.textContent = `${first} · Out`;
      authBtn.classList.add("signed-in");
    }
    if (authBtnSide) {
      authBtnSide.textContent = "Sign out";
      authBtnSide.classList.add("signed-in");
    }
    if (sideUserBox) {
      sideUserBox.style.display = "block";
      sideUserBox.innerHTML = `<strong>${esc(user.displayName || "Customer")}</strong>${esc(user.email || "")}`;
    }
  } else {
    if (authBtn) {
      authBtn.textContent = "Sign in";
      authBtn.classList.remove("signed-in");
    }
    if (authBtnSide) {
      authBtnSide.textContent = "Sign in with Google";
      authBtnSide.classList.remove("signed-in");
    }
    if (sideUserBox) {
      sideUserBox.style.display = "none";
      sideUserBox.innerHTML = "";
    }
  }
}

async function handleAuthClick() {
  if (!fb) return;
  if (currentUser) {
    await fb.signOut(fb.auth);
    toast("Signed out");
    return;
  }
  try {
    await fb.signInWithPopup(fb.auth, fb.googleProvider);
  } catch (err) {
    if (err?.code === "auth/popup-blocked") {
      await fb.signInWithRedirect(fb.auth, fb.googleProvider);
    } else {
      toast(err?.message || "Could not sign in with Google.");
    }
  }
}

async function initFirebaseIfOnline() {
  if (fb || isDirectLanHost) return;
  const [appMod, authMod, fsMod] = await Promise.all([
    import("https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js"),
    import("https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js"),
    import("https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js"),
  ]);
  const app = appMod.initializeApp(FIREBASE_CONFIG);
  const auth = authMod.getAuth(app);
  const db = fsMod.getFirestore(app, DATABASE_ID);
  const googleProvider = new authMod.GoogleAuthProvider();
  fb = { app, auth, db, googleProvider, ...authMod, ...fsMod };

  if (authBtn) {
    authBtn.style.display = "inline-flex";
    authBtn.addEventListener("click", handleAuthClick);
  }
  if (authBtnSide) {
    authBtnSide.style.display = "inline-flex";
    authBtnSide.addEventListener("click", handleAuthClick);
  }

  fb.onAuthStateChanged(fb.auth, async (user) => {
    currentUser = user;
    syncAuthButtons(user);
    await loadShops();
    if (user) {
      // Preserve scanned permanent QR shop directly across login!
      const pendingShop = consumePendingShop();
      if (pendingShop && window.location.pathname === "/") {
        window.history.replaceState({}, "", `/shop/${encodeURIComponent(pendingShop)}`);
      }
    }
    render();
  });
}

async function loadShops() {
  if (isDirectLanHost && directLanShop) {
    shopsCache = [directLanShop];
    shopsLoaded = true;
    return;
  }
  if (!fb) return;
  try {
    const snap = await fb.getDocs(fb.collection(fb.db, "public_shops"));
    shopsCache = snap.docs
      .map((d) => ({ id: d.id, ...d.data() }))
      .filter((s) => s.name && s.shopCode && s.moderationStatus !== "suspended");
    shopsLoaded = true;
  } catch (err) {
    toast(err?.message || "Could not load print shops.");
    shopsLoaded = true;
  }
}

function requestGps() {
  if (!navigator.geolocation) {
    toast("GPS is not available in this browser.");
    return;
  }
  navigator.geolocation.getCurrentPosition(
    (pos) => {
      userCoords = { lat: pos.coords.latitude, lng: pos.coords.longitude, acc: pos.coords.accuracy };
      toast(`Location locked (±${Math.round(pos.coords.accuracy)} m)`);
      render();
    },
    () => toast("Allow location permission to sort by distance."),
    { enableHighAccuracy: true, timeout: 8000, maximumAge: 15000 }
  );
}

function activeOrigin() {
  if (anchorPlace) return anchorPlace;
  if (userCoords) return { lat: userCoords.lat, lng: userCoords.lng, label: "Your location" };
  return null;
}

function getFilteredShops() {
  const q = searchQuery.trim().toLowerCase();
  const origin = activeOrigin();
  const list = shopsCache
    .filter((s) => {
      if (!q) return true;
      return (
        (s.name || "").toLowerCase().includes(q) ||
        (s.shopCode || "").toLowerCase().includes(q) ||
        (s.location || "").toLowerCase().includes(q) ||
        (s.landmarkDirections || "").toLowerCase().includes(q)
      );
    })
    .map((s) => ({
      shop: s,
      dist:
        origin && Number.isFinite(s.latitude) && Number.isFinite(s.longitude)
          ? haversineKm(origin.lat, origin.lng, s.latitude, s.longitude)
          : null,
    }));
  if (origin) list.sort((a, b) => (a.dist ?? 1e9) - (b.dist ?? 1e9));
  return list;
}

async function searchPlacesByName(queryText) {
  const q = queryText.trim();
  if (q.length < 2) {
    toast("Type at least 2 letters.");
    return;
  }
  placeSearching = true;
  renderPlaceResultsOnly();
  try {
    const res = await fetch(`https://nominatim.openstreetmap.org/search?format=json&limit=5&q=${encodeURIComponent(q)}`, {
      headers: { Accept: "application/json" },
    });
    const data = await res.json();
    placeResults = Array.isArray(data)
      ? data.map((item) => ({
          lat: Number(item.lat),
          lng: Number(item.lon),
          label: String(item.display_name || q).split(",").slice(0, 2).join(", ").trim(),
          full: String(item.display_name || q),
        }))
      : [];
    if (!placeResults.length) toast(`No place found for "${q}".`);
  } catch {
    placeResults = [];
    toast("Could not reach place search.");
  } finally {
    placeSearching = false;
    renderPlaceResultsOnly();
  }
}

function renderSignInGate(message, scannedCode = "") {
  appEl.innerHTML = `
    <div class="center-card view-enter">
      <div class="brand-mark" style="width:56px;height:56px;border-radius:17px">
        <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
          <path d="M6 9V2h12v7" />
          <path d="M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2" />
          <rect x="6" y="14" width="12" height="8" rx="1" />
        </svg>
      </div>
      <h2>Welcome to Print Easy</h2>
      ${scannedCode ? `<span class="badge dist">Shop Code: ${esc(scannedCode)}</span>` : ""}
      <p class="muted" style="max-width:380px;margin:0;line-height:1.55">${esc(message)}</p>
      <button id="gateSignIn" class="btn btn-primary" type="button" style="width:100%;max-width:270px;margin-top:8px">Continue with Google</button>
    </div>
  `;
  document.getElementById("gateSignIn").addEventListener("click", handleAuthClick);
}

function renderPlaceResultsOnly() {
  const host = document.getElementById("placeHitsHost");
  if (!host) return;
  if (placeSearching) {
    host.innerHTML = `<div class="muted" style="margin-top:8px">Searching places…</div>`;
    return;
  }
  if (!placeResults.length) {
    host.innerHTML = "";
    return;
  }
  host.innerHTML = `<div class="place-hits">
    ${placeResults.map((p, idx) => `
      <button type="button" class="place-hit-btn" data-place-idx="${idx}">
        <strong>${esc(p.label)}</strong>
        <span>${esc(p.full)}</span>
      </button>
    `).join("")}
  </div>`;
  host.querySelectorAll("[data-place-idx]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const picked = placeResults[Number(btn.dataset.placeIdx)];
      if (!picked) return;
      anchorPlace = picked;
      placeQuery = picked.label;
      placeResults = [];
      showMap = true;
      renderHome();
    });
  });
}

function renderShopResultsOnly() {
  const host = document.getElementById("shopResultsHost");
  if (!host) return;
  const items = getFilteredShops();
  if (!items.length) {
    host.innerHTML = `<div class="center-card"><strong>No matching shops</strong><p class="muted">Try clearing your search filter.</p></div>`;
  } else {
    // Compact glass shop cards with staggered entrance — click to drill into details stage by stage
    host.innerHTML = `<div class="grid shops-grid">
      ${items.map(({ shop, dist }, idx) => {
        const st = computeLiveStatus(shop);
        const loc = shop.landmarkDirections || shop.location || "Pinned on map";
        const hasLan = Boolean(normalizeLanUrl(shop.lanServerUrl));
        const bwPrice = Number(shop.priceBw || 0);
        return `
          <a class="glass-card shop-card" style="--i:${idx}" href="/shop/${encodeURIComponent(shop.shopCode)}" data-nav="/shop/${encodeURIComponent(shop.shopCode)}">
            <div class="shop-card-top">
              ${logoHtml(shop)}
              <div class="shop-meta">
                <div class="shop-meta-top">
                  <h3>${esc(shop.name)}</h3>
                  ${dist != null ? `<span class="badge dist">${esc(fmtDist(dist))}</span>` : ""}
                </div>
                <p>${esc(loc)}</p>
              </div>
            </div>
            <div style="display:flex;flex-wrap:wrap;gap:6px;align-items:center">
              <span class="badge ${st.cls}"><span class="dot"></span>${esc(st.label)}</span>
              ${shop.isVerified ? `<span class="badge open">✓ Verified</span>` : ""}
              ${hasLan ? `<span class="badge lan">Shop Wi-Fi</span>` : ""}
              ${bwPrice > 0 ? `<span class="badge neutral">From ${esc(fmtMoney(bwPrice))}/pg</span>` : ""}
            </div>
            <div class="shop-card-foot">
              <span class="mono-tag">#${esc(shop.shopCode)}</span>
              <span class="open-cta">Open Studio →</span>
            </div>
          </a>
        `;
      }).join("")}
    </div>`;
  }
  if (showMap && window.L) initMap(items);
}

function renderHome() {
  stopLanMonitor();
  if (isDirectLanHost && directLanShop) {
    renderShopDetail(directLanShop.shopCode);
    return;
  }
  capturePendingShopFromUrl();
  if (!shopsLoaded) {
    appEl.innerHTML = `<div class="center-card"><div class="spinner"></div><p class="muted">Loading shops…</p></div>`;
    return;
  }

  const onlineCount = shopsCache.filter((s) => computeLiveStatus(s).open !== false).length;
  const savedOrdersCount = getSavedOrderRefs().length;
  const sbCfg = getSupabaseConfig();

  appEl.innerHTML = `
    <div class="view-enter">
      <div class="desktop-home-bento">
        <section class="hero-stage">
          <span class="hero-eyebrow"><span class="beacon-dot"></span>Instant Counter &amp; Online Printing</span>
          <h1 class="hero-title">Print any file, <span class="accent">skip the queue.</span></h1>
          <p class="hero-sub">Pick a nearby studio, preview transparent rates, and send documents online or directly over Shop Wi-Fi with zero file-size cap.</p>

          <div class="hero-search-bar">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" style="margin-left:10px;color:var(--muted);flex-shrink:0" aria-hidden="true">
              <circle cx="11" cy="11" r="8"></circle>
              <line x1="21" y1="21" x2="16.65" y2="16.65"></line>
            </svg>
            <input id="searchInput" type="search" placeholder="Search shop name, code, or landmark…" value="${esc(searchQuery)}" />
            <button id="gpsBtn" class="btn ${userCoords && !anchorPlace ? "btn-secondary" : "btn-outline"} btn-sm" type="button">${userCoords && !anchorPlace ? "Near Me ✓" : "Near Me"}</button>
            <button id="placeToggleBtn" class="btn ${showPlacePanel || anchorPlace ? "btn-secondary" : "btn-outline"} btn-sm" type="button">${anchorPlace ? esc(anchorPlace.label) : "By Place"}</button>
            <button id="mapToggleBtn" class="btn ${showMap ? "btn-primary" : "btn-outline"} btn-sm" type="button">${showMap ? "Hide Map" : "Map"}</button>
          </div>

          <div class="hero-proof">
            <span><i></i>No 25 MB limit on Wi-Fi</span>
            <span><i></i>Auto Shop Wi-Fi detection</span>
            <span><i></i>Live chat &amp; 4-digit pickup code</span>
          </div>
        </section>

        <aside class="home-side-panel">
          <div class="home-stat-tile">
            <span class="stat-label">Listed Shops</span>
            <span class="stat-val">${shopsCache.length}</span>
            <span class="stat-sub">${onlineCount} active now</span>
          </div>
          <div class="home-stat-tile">
            <span class="stat-label">My Orders</span>
            <span class="stat-val">${savedOrdersCount}</span>
            <span class="stat-sub"><a href="/orders" data-nav="/orders" style="color:var(--primary);text-decoration:none;font-weight:600">Track live →</a></span>
          </div>
          <div class="home-stat-tile span-2" style="gap:8px">
            <div style="display:flex;align-items:center;justify-content:space-between;gap:8px">
              <span class="stat-label">Cloud File Vault</span>
              <span class="badge ${sbCfg.configured ? "open" : "lunch"}">${sbCfg.configured ? "Supabase Connected" : "Setup Ready"}</span>
            </div>
            <p class="muted" style="margin:0;font-size:12px;line-height:1.4">Keep documents synced across phone, PC, and web using free Supabase Storage instead of paid Firebase Storage.</p>
            <div style="display:flex;gap:8px;flex-wrap:wrap">
              <a class="btn btn-secondary btn-sm" href="/files" data-nav="/files">Open Cloud Files →</a>
              <a class="btn btn-outline btn-sm" href="/orders" data-nav="/orders">Orders</a>
            </div>
          </div>
        </aside>
      </div>

      ${showPlacePanel ? `
        <div class="glass-card place-panel">
          <div class="place-bar">
            <input id="placeSearchInput" class="search-input" style="flex:1;min-width:180px" type="search" placeholder="Search a place (e.g. CBU, Kitwe Mall)…" value="${esc(placeQuery)}" />
            <button id="placeSearchBtn" class="btn btn-primary btn-sm" type="button" style="min-height:44px">Find</button>
            ${anchorPlace ? `<button id="clearPlaceBtn" class="btn btn-outline btn-sm" type="button" style="min-height:44px">Clear</button>` : ""}
          </div>
          <div id="placeHitsHost"></div>
        </div>
      ` : ""}

      ${showMap ? `
        <div class="map-box">
          <div id="shopMap"></div>
          <div class="map-layers">
            <button class="map-layer-btn ${activeMapLayer === "street" ? "active" : ""}" data-layer="street">Street</button>
            <button class="map-layer-btn ${activeMapLayer === "satellite" ? "active" : ""}" data-layer="satellite">Satellite</button>
            <button class="map-layer-btn ${activeMapLayer === "terrain" ? "active" : ""}" data-layer="terrain">Terrain</button>
          </div>
        </div>
      ` : ""}

      <div class="section-bar">
        <h2>Print Shops</h2>
        <span class="count-tag">${shopsCache.length}</span>
      </div>

      <div id="shopResultsHost"></div>
    </div>
  `;

  document.getElementById("searchInput").addEventListener("input", (e) => {
    searchQuery = e.target.value;
    renderShopResultsOnly();
  });
  document.getElementById("gpsBtn").addEventListener("click", () => {
    anchorPlace = null;
    requestGps();
  });
  document.getElementById("placeToggleBtn").addEventListener("click", () => {
    showPlacePanel = !showPlacePanel;
    renderHome();
  });
  document.getElementById("mapToggleBtn").addEventListener("click", () => {
    showMap = !showMap;
    renderHome();
  });

  if (showPlacePanel) {
    const placeInput = document.getElementById("placeSearchInput");
    placeInput.addEventListener("input", (e) => { placeQuery = e.target.value; });
    placeInput.addEventListener("keydown", (e) => {
      if (e.key === "Enter") {
        e.preventDefault();
        searchPlacesByName(placeInput.value);
      }
    });
    document.getElementById("placeSearchBtn").addEventListener("click", () => searchPlacesByName(placeInput.value));
    document.getElementById("clearPlaceBtn")?.addEventListener("click", () => {
      anchorPlace = null;
      placeQuery = "";
      placeResults = [];
      showPlacePanel = false;
      renderHome();
    });
    renderPlaceResultsOnly();
  }

  if (showMap) {
    appEl.querySelectorAll("[data-layer]").forEach((btn) => {
      btn.addEventListener("click", () => {
        activeMapLayer = btn.dataset.layer;
        renderHome();
      });
    });
  }
  renderShopResultsOnly();
}

function initMap(items) {
  destroyMap();
  const origin = activeOrigin();
  const center = origin
    ? [origin.lat, origin.lng]
    : items[0]?.shop?.latitude
      ? [items[0].shop.latitude, items[0].shop.longitude]
      : [-12.8024, 28.2132];
  leafletMap = L.map("shopMap").setView(center, 14);
  const tileUrl =
    activeMapLayer === "satellite"
      ? "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
      : activeMapLayer === "terrain"
        ? "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/{z}/{y}/{x}"
        : "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}";
  L.tileLayer(tileUrl, { maxZoom: 19, attribution: "© Esri, OpenStreetMap" }).addTo(leafletMap);

  if (anchorPlace) {
    L.circleMarker([anchorPlace.lat, anchorPlace.lng], { radius: 8, color: "#fff", weight: 3, fillColor: "#7c3aed", fillOpacity: 1 })
      .addTo(leafletMap).bindPopup(`<strong>${esc(anchorPlace.label)}</strong>`).openPopup();
  } else if (userCoords) {
    L.circleMarker([userCoords.lat, userCoords.lng], { radius: 8, color: "#fff", weight: 3, fillColor: "#1a56db", fillOpacity: 1 })
      .addTo(leafletMap).bindPopup("You are here");
  }

  items.forEach(({ shop, dist }) => {
    if (!Number.isFinite(shop.latitude) || !Number.isFinite(shop.longitude)) return;
    const marker = L.marker([shop.latitude, shop.longitude]).addTo(leafletMap);
    marker.bindPopup(`
      <strong>${esc(shop.name)}</strong>${dist != null ? ` · ${esc(fmtDist(dist))}` : ""}<br/>
      <a href="/shop/${encodeURIComponent(shop.shopCode)}" data-nav="/shop/${encodeURIComponent(shop.shopCode)}">Open shop →</a>
    `);
  });
}

async function estimatePdfPages(file) {
  if (!file || !file.name.toLowerCase().endsWith(".pdf")) return null;
  // Avoid buffering multi-hundred MB PDFs into memory just for page estimation
  if (file.size > 40 * 1024 * 1024) return null;
  try {
    const buf = await file.arrayBuffer();
    const text = new TextDecoder("latin1").decode(buf);
    const matches = text.match(/\/Type\s*\/Page\b/g);
    return matches && matches.length > 0 ? matches.length : null;
  } catch {
    return null;
  }
}

function isLanActiveFor(shop) {
  return isDirectLanHost || Boolean(detectedLanUrl && detectedLanUrl === normalizeLanUrl(shop.lanServerUrl));
}

function buildLanBannerHtml(shop) {
  const lanUrl = normalizeLanUrl(shop.lanServerUrl);
  if (isLanActiveFor(shop)) {
    return `
      <div class="lan-banner lan-ready">
        <div><strong>Shop Wi-Fi Connected</strong> · Unlimited file size · 0 mobile data</div>
      </div>
    `;
  }
  if (lanUrl && window.location.protocol === "https:" && lanUrl.startsWith("http://")) {
    const portalHref = `${lanUrl}/shop/${encodeURIComponent(shop.shopCode || "")}`;
    return `
      <div class="lan-banner lan-hint">
        <div><strong>Inside the shop?</strong> Switch to Shop Wi-Fi for unlimited uploads &amp; 0 data.</div>
        <a class="btn btn-primary btn-sm" href="${esc(portalHref)}">Use Shop Wi-Fi</a>
      </div>
    `;
  }
  return "";
}

function initWizardState(shop) {
  const lanOn = isLanActiveFor(shop);
  const payments = getPaymentOptions(shop);
  return {
    step: 1, // 1: File, 2: Options, 3: Details, 4: Review & Send
    files: [], // [{ file, name, pages }]
    file: null, // kept in sync with files[0]?.file for compatibility
    fileName: "",
    bwPages: 1,
    colorPages: 0,
    copies: 1,
    finishing: { staple: false, binding: false, lamination: false },
    deliveryMethod: lanOn ? "in_shop" : "pickup",
    paymentMethod: payments[0][0],
    deliveryAddress: "",
    customerName: currentUser?.displayName || "",
    customerPhone: "",
    note: "",
    submitting: false,
    progressPct: 0,
    progressText: "",
    confirmedRef: null,
    confirmedRefs: [],
    confirmedViaLan: false,
    confirmedWaUrl: "",
  };
}

function getPaymentOptions(shop) {
  const list = [
    shop.acceptsCash ? ["cash", "Cash"] : null,
    shop.acceptsMtn ? ["mtn_momo", "MTN MoMo"] : null,
    shop.acceptsAirtel ? ["airtel_money", "Airtel Money"] : null,
    shop.acceptsZamtel ? ["zamtel_money", "Zamtel"] : null,
  ].filter(Boolean);
  return list.length ? list : [["cash", "Cash"]];
}

function calcWizardTotals(shop, ws) {
  const bw = Math.max(0, Number(ws.bwPages) || 0);
  const color = Math.max(0, Number(ws.colorPages) || 0);
  const copies = Math.max(1, Number(ws.copies) || 1);
  const fileCount = Math.max(1, (ws.files || []).length);
  const printCost = (bw * Number(shop.priceBw || 0) + color * Number(shop.priceColor || 0)) * copies;
  const finCost =
    ((ws.finishing.staple ? Number(shop.staplePrice || 0) : 0) +
      (ws.finishing.binding ? Number(shop.bindingPrice || 0) : 0) +
      (ws.finishing.lamination ? Number(shop.laminationPrice || 0) : 0)) *
    fileCount;
  const parts = [];
  if (ws.finishing.staple) parts.push("Stapling");
  if (ws.finishing.binding) parts.push("Binding");
  if (ws.finishing.lamination) parts.push("Lamination");
  return {
    bw,
    color,
    copies,
    fileCount,
    finishingSummary: parts.join(", "),
    total: Math.round((printCost + finCost) * 100) / 100,
  };
}

function renderShopDetail(shopCode) {
  if (!shopsLoaded) {
    appEl.innerHTML = `<div class="center-card"><div class="spinner"></div><p class="muted">Loading shop…</p></div>`;
    return;
  }

  const shop = isDirectLanHost && directLanShop
    ? directLanShop
    : shopsCache.find((s) => (s.shopCode || "").toLowerCase() === shopCode.toLowerCase() || s.id === shopCode);

  if (!shop) {
    appEl.innerHTML = `
      <a class="back-link" href="/" data-nav="/">← Back to shops</a>
      <div class="center-card">
        <strong>Shop not found</strong>
        <p class="muted">Code "${esc(shopCode)}" is not currently listed.</p>
      </div>
    `;
    return;
  }

  const st = computeLiveStatus(shop);
  const services = parseServices(shop);
  const payments = getPaymentOptions(shop);

  if (activeDetailView === "wizard") {
    if (!wizardState) wizardState = initWizardState(shop);
    renderPrintWizard(shop, payments);
    startShopLanMonitor(shop, () => {
      const bannerHost = document.getElementById("lanBannerHost");
      if (bannerHost) bannerHost.innerHTML = buildLanBannerHtml(shop);
    });
    return;
  }

  appEl.innerHTML = `
    <div class="view-enter">
      ${!isDirectLanHost ? `<a class="back-link" href="/" data-nav="/">← All shops</a>` : ""}
      <div id="lanBannerHost">${buildLanBannerHtml(shop)}</div>

      <div class="shop-detail-grid">
        <aside class="glass-card shop-summary-card">
          <div style="display:flex;gap:14px;align-items:center">
            ${logoHtml(shop, true)}
            <div style="flex:1;min-width:0">
              <div style="display:flex;align-items:center;gap:6px;flex-wrap:wrap">
                <h1 style="margin:0;font-family:var(--font-display);font-size:20px;font-weight:800;letter-spacing:-0.025em">${esc(shop.name)}</h1>
              </div>
              <div style="display:flex;align-items:center;gap:6px;flex-wrap:wrap;margin-top:6px">
                <span class="badge ${st.cls}"><span class="dot"></span>${esc(st.label)}</span>
                ${shop.isVerified ? `<span class="badge open">✓ Verified</span>` : ""}
                <span class="mono-tag">#${esc(shop.shopCode)}</span>
              </div>
            </div>
          </div>

          <p class="muted" style="margin:0;font-size:13px;line-height:1.45">${esc(shop.landmarkDirections || shop.location || "Location pinned on map")}</p>

          <button id="startPrintBtn" class="btn btn-primary" type="button" style="width:100%">${!isDirectLanHost && !currentUser ? "Sign in & Print →" : "Send Print Job →"}</button>

          <div class="summary-list" style="margin-bottom:0">
            <div class="summary-row"><span>Hours</span><strong>${esc(shop.openingHours || "Open daily")}</strong></div>
            <div class="summary-row"><span>Payments</span><strong>${esc(payments.map(([, l]) => l).join(", ") || "Cash")}</strong></div>
            ${shop.deliveryAvailable ? `<div class="summary-row"><span>Delivery</span><strong>Available</strong></div>` : ""}
          </div>
        </aside>

        <div>
          <div class="tabs" role="tablist">
            <button type="button" class="tab-btn ${activeShopTab === "rates" ? "active" : ""}" data-tab="rates">Services &amp; Rates</button>
            <button type="button" class="tab-btn ${activeShopTab === "info" ? "active" : ""}" data-tab="info">Info &amp; Hours</button>
            ${!isDirectLanHost ? `<button type="button" class="tab-btn ${activeShopTab === "reviews" ? "active" : ""}" data-tab="reviews">Reviews</button>` : ""}
          </div>

          <div class="glass-card" id="shopTabPanel"></div>
        </div>
      </div>
    </div>
  `;

  document.getElementById("startPrintBtn").addEventListener("click", () => {
    if (!isDirectLanHost && !currentUser && !isLanActiveFor(shop)) {
      sessionStorage.setItem(PENDING_SHOP_KEY, shopCode);
      toast("Sign in with Google to submit your online order.");
      handleAuthClick();
      return;
    }
    wizardState = initWizardState(shop);
    wizardDir = "next";
    activeDetailView = "wizard";
    renderShopDetail(shopCode);
  });

  appEl.querySelectorAll("[data-tab]").forEach((btn) => {
    btn.addEventListener("click", () => {
      activeShopTab = btn.dataset.tab;
      renderShopDetail(shopCode);
    });
  });

  const panel = document.getElementById("shopTabPanel");
  if (activeShopTab === "rates") {
    panel.innerHTML = `
      <div class="rate-list" style="margin-bottom:14px">
        ${services.map((r) => `<div class="rate-row"><span>${esc(r.name)}</span><strong>${esc(r.price)}</strong></div>`).join("")}
      </div>
      <div style="font-size:12px;font-weight:600;color:var(--muted);margin-bottom:8px">Payment Methods</div>
      <div class="chips">
        ${payments.map(([, l]) => `<span class="chip">${esc(l)}</span>`).join("")}
      </div>
    `;
  } else if (activeShopTab === "info") {
    panel.innerHTML = `
      ${shop.description ? `<p style="margin:0 0 12px;font-size:13.5px;line-height:1.5">${esc(shop.description)}</p>` : ""}
      <div class="summary-list">
        <div class="summary-row"><span>Hours</span><strong>${esc(shop.openingHours || "Not specified")}</strong></div>
        <div class="summary-row"><span>Address</span><strong>${esc(shop.location || "See map pin")}</strong></div>
        ${shop.landmarkDirections ? `<div class="summary-row"><span>Landmark</span><strong>${esc(shop.landmarkDirections)}</strong></div>` : ""}
        ${shop.phone ? `<div class="summary-row"><span>Phone</span><strong>${esc(shop.phone)}</strong></div>` : ""}
      </div>
      <div class="chips">
        ${shop.phone ? `<a class="btn btn-outline btn-sm" href="tel:${esc(shop.phone)}">Call Shop</a>` : ""}
        ${!isDirectLanHost && Number.isFinite(shop.latitude) && Number.isFinite(shop.longitude)
          ? `<a class="btn btn-outline btn-sm" target="_blank" rel="noopener" href="https://maps.google.com/?q=${encodeURIComponent(shop.latitude)},${encodeURIComponent(shop.longitude)}">Directions</a>`
          : ""}
        <a class="btn btn-secondary btn-sm" href="/orders" data-nav="/orders">Track Orders</a>
      </div>
    `;
  } else if (activeShopTab === "reviews" && !isDirectLanHost) {
    panel.innerHTML = `
      <div class="shop-meta-top" style="margin-bottom:10px">
        <strong style="font-size:14px">Customer Ratings</strong>
        <span id="reviewStats" class="muted">Loading…</span>
      </div>
      <div id="reviewControls" style="margin-bottom:12px"></div>
      <div id="reviewList"></div>
    `;
    loadAndRenderReviews(shop);
  }

  startShopLanMonitor(shop, () => {
    const bannerHost = document.getElementById("lanBannerHost");
    if (bannerHost) bannerHost.innerHTML = buildLanBannerHtml(shop);
  });
}

function renderPrintWizard(shop, payments) {
  const ws = wizardState;
  const lanOn = isLanActiveFor(shop);
  const calc = calcWizardTotals(shop, ws);

  if (ws.confirmedRef) {
    const ref = ws.confirmedRef;
    const refs = Array.isArray(ws.confirmedRefs) && ws.confirmedRefs.length ? ws.confirmedRefs : [ref];
    const codesText = refs.map((r) => `#${r.pickupCode}`).join("  ·  ");
    appEl.innerHTML = `
      <div class="wizard-shell view-enter">
        <div class="pickup-box">
          <div style="font-weight:700;color:#065f46;font-size:14px">
            ${ws.confirmedViaLan
              ? (refs.length > 1 ? `${refs.length} Files Delivered on Shop Wi-Fi!` : "File Delivered on Shop Wi-Fi!")
              : (refs.length > 1 ? `${refs.length} Orders Sent to ${esc(shop.name)}` : `Order Sent to ${esc(shop.name)}`)}
          </div>
          <div class="pickup-code" style="${refs.length > 1 ? "font-size:28px;letter-spacing:0.06em" : ""}">${esc(refs.length > 1 ? codesText : ref.pickupCode)}</div>
          <p class="muted" style="margin:0 0 16px">
            ${refs.length > 1
              ? "Each file has its own pickup code. Show these codes at the counter — track them all in Orders."
              : (ws.confirmedViaLan
                ? "Your file is already queued at the counter. Show this 4-digit pickup code."
                : "Show this 4-digit pickup code. Live updates and chat are ready in Orders.")}
          </p>
          <div style="display:flex;flex-wrap:wrap;gap:8px;justify-content:center">
            ${ws.confirmedWaUrl ? `<a class="btn btn-whatsapp" target="_blank" rel="noopener" href="${esc(ws.confirmedWaUrl)}">Send File on WhatsApp</a>` : ""}
            <button id="openChatNowBtn" class="btn btn-secondary" type="button">Chat with Shop</button>
            <a class="btn btn-primary" href="/orders" data-nav="/orders">Track Orders</a>
          </div>
        </div>
        <div style="text-align:center;margin-top:12px">
          <button id="sendAnotherBtn" class="btn btn-outline btn-sm" type="button">Send More Files</button>
        </div>
      </div>
    `;
    document.getElementById("openChatNowBtn")?.addEventListener("click", () => openOrderChat(ref));
    document.getElementById("sendAnotherBtn")?.addEventListener("click", () => {
      wizardState = initWizardState(shop);
      renderPrintWizard(shop, payments);
    });
    return;
  }

  const steps = [
    { n: 1, label: "File" },
    { n: 2, label: "Options" },
    { n: 3, label: "Details" },
    { n: 4, label: "Review" },
  ];

  let bodyHtml = "";
  if (ws.step === 1) {
    const selectedFiles = ws.files || [];
    bodyHtml = `
      <h2 class="wizard-title">Select your documents</h2>
      <p class="wizard-sub">${lanOn ? "Direct Shop Wi-Fi upload — select one or more files with zero mobile data." : "Attach one or more files to detect names & PDF pages automatically."}</p>

      <div class="dropzone" id="dropzone">
        <input id="docFile" type="file" multiple />
        <div class="drop-icon">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
            <polyline points="17 8 12 3 7 8" />
            <line x1="12" y1="3" x2="12" y2="15" />
          </svg>
        </div>
        <strong style="font-size:13.5px;display:block">${selectedFiles.length ? `Tap to add more files (${selectedFiles.length} attached)` : "Tap to browse or drop multiple files"}</strong>
        <span class="muted" style="font-size:12px">Select one or many · PDF, Docs, Images, TXT, ZIP</span>
      </div>

      ${selectedFiles.length ? `
        <div style="display:flex;flex-direction:column;gap:8px;margin-bottom:12px">
          ${selectedFiles.map((entry, idx) => `
            <div class="file-chip" style="margin:0">
              <div style="min-width:0">
                <strong>${esc(entry.name)}</strong>
                <span>${esc(fmtSize(entry.file.size))}${entry.pages ? ` · ${entry.pages} pg` : ""} · Ready to send</span>
              </div>
              <button type="button" class="btn btn-outline btn-sm" data-remove-file="${idx}">Remove</button>
            </div>
          `).join("")}
          ${selectedFiles.length > 1 ? `
            <div style="display:flex;justify-content:space-between;align-items:center;font-size:12px;color:var(--muted)">
              <span>Each file gets its own pickup code. Delivery is charged once.</span>
              <button type="button" id="clearAllFilesBtn" class="btn btn-outline btn-sm">Clear all</button>
            </div>
          ` : ""}
        </div>
      ` : ""}

      ${selectedFiles.length <= 1 ? `
        <div class="field">
          <label for="fileName">Document Name</label>
          <input id="fileName" type="text" value="${esc(ws.fileName)}" placeholder="e.g. Thesis_Final.pdf" />
        </div>
      ` : ""}
    `;
  } else if (ws.step === 2) {
    bodyHtml = `
      <h2 class="wizard-title">Print options</h2>
      <p class="wizard-sub">Adjust pages, copies, finishing, and how you want to receive it.</p>

      <div class="form-grid">
        <div class="field">
          <label for="bwPages">B&amp;W Pages</label>
          <input id="bwPages" type="number" min="0" value="${esc(ws.bwPages)}" />
        </div>
        <div class="field">
          <label for="colorPages">Color Pages</label>
          <input id="colorPages" type="number" min="0" value="${esc(ws.colorPages)}" />
        </div>
        <div class="field">
          <label for="copies">Copies</label>
          <input id="copies" type="number" min="1" value="${esc(ws.copies)}" />
        </div>
      </div>

      <div class="field">
        <label>Finishing</label>
        <div class="chips">
          <button type="button" class="chip selectable ${ws.finishing.staple ? "selected" : ""}" data-finish="staple">Stapling (+${esc(fmtMoney(shop.staplePrice || 0))})</button>
          <button type="button" class="chip selectable ${ws.finishing.binding ? "selected" : ""}" data-finish="binding">Binding (+${esc(fmtMoney(shop.bindingPrice || 0))})</button>
          <button type="button" class="chip selectable ${ws.finishing.lamination ? "selected" : ""}" data-finish="lamination">Lamination (+${esc(fmtMoney(shop.laminationPrice || 0))})</button>
        </div>
      </div>

      <div class="form-grid">
        <div class="field">
          <label for="deliveryMethod">Fulfillment</label>
          <select id="deliveryMethod">
            ${lanOn ? `<option value="in_shop" ${ws.deliveryMethod === "in_shop" ? "selected" : ""}>In-Shop Counter</option>` : ""}
            <option value="pickup" ${ws.deliveryMethod === "pickup" ? "selected" : ""}>Shop Pickup</option>
            ${shop.deliveryAvailable && !lanOn ? `<option value="delivery" ${ws.deliveryMethod === "delivery" ? "selected" : ""}>Delivery</option>` : ""}
          </select>
        </div>
        <div class="field">
          <label for="paymentMethod">Payment</label>
          <select id="paymentMethod">
            ${payments.map(([k, l]) => `<option value="${esc(k)}" ${ws.paymentMethod === k ? "selected" : ""}>${esc(l)}</option>`).join("")}
          </select>
        </div>
      </div>

      <div class="total-bar">
        <span style="font-size:12.5px;font-weight:700;color:var(--muted)">Running Estimate</span>
        <strong id="wizEstTotal">${esc(fmtMoney(calc.total))}</strong>
      </div>
    `;
  } else if (ws.step === 3) {
    bodyHtml = `
      <h2 class="wizard-title">Your details</h2>
      <p class="wizard-sub">So the counter can label your job and reach you if needed.</p>

      <div class="form-grid">
        <div class="field">
          <label for="customerName">Your Name</label>
          <input id="customerName" type="text" value="${esc(ws.customerName)}" placeholder="Your name" />
        </div>
        <div class="field">
          <label for="customerPhone">Phone (optional)</label>
          <input id="customerPhone" type="tel" value="${esc(ws.customerPhone)}" placeholder="097…" />
        </div>
      </div>

      ${ws.deliveryMethod === "delivery" ? `
        <div class="field">
          <label for="deliveryAddress">Delivery Location / Directions</label>
          <input id="deliveryAddress" type="text" value="${esc(ws.deliveryAddress)}" placeholder="e.g. CBU Hostel Block A Room 12" />
        </div>
      ` : ""}

      <div class="field">
        <label for="note">Special Instructions (optional)</label>
        <textarea id="note" rows="3" placeholder="Double-sided, print pages 1–5 only, etc.">${esc(ws.note)}</textarea>
      </div>
    `;
  } else {
    const payLabel = (payments.find(([k]) => k === ws.paymentMethod) || ["", ws.paymentMethod])[1];
    const selectedFiles = ws.files || [];
    const totalSize = selectedFiles.reduce((s, f) => s + (f.file?.size || 0), 0);
    bodyHtml = `
      <h2 class="wizard-title">Review &amp; send</h2>
      <p class="wizard-sub">Double-check everything before sending to ${esc(shop.name)}.</p>

      <div class="summary-list">
        <div class="summary-row"><span>Mode</span><strong>${lanOn ? "Shop Wi-Fi (0 data · unlimited)" : "Online Order"}</strong></div>
        <div class="summary-row"><span>${selectedFiles.length > 1 ? "Files" : "File"}</span><strong>${esc(selectedFiles.length > 1 ? `${selectedFiles.length} documents` : (ws.fileName || selectedFiles[0]?.name || "Untitled"))}</strong></div>
        ${selectedFiles.length ? `<div class="summary-row"><span>Total Size</span><strong>${esc(fmtSize(totalSize))}</strong></div>` : ""}
        <div class="summary-row"><span>Pages</span><strong>${calc.bw} B&amp;W · ${calc.color} Color × ${calc.copies}</strong></div>
        <div class="summary-row"><span>Finishing</span><strong>${esc(calc.finishingSummary || "None")}</strong></div>
        <div class="summary-row"><span>Payment</span><strong>${esc(payLabel)}</strong></div>
        <div class="summary-row"><span>Customer</span><strong>${esc(ws.customerName || "Customer")}</strong></div>
        ${ws.note ? `<div class="summary-row"><span>Note</span><strong>${esc(ws.note)}</strong></div>` : ""}
      </div>

      <div class="total-bar">
        <span style="font-size:13px;font-weight:700;color:var(--muted)">Estimated Total</span>
        <strong>${esc(fmtMoney(calc.total))}</strong>
      </div>

      <div id="uploadProgressHost" class="progress-wrap" style="display:${ws.submitting ? "flex" : "none"}">
        <div class="progress-track"><div class="progress-fill" id="progressFill" style="width:${ws.progressPct}%"></div></div>
        <div class="progress-meta">
          <span id="progressLabel">${esc(ws.progressText || "Preparing…")}</span>
          <span id="progressPct">${ws.progressPct}%</span>
        </div>
      </div>
    `;
  }

  const asideFinishing = Object.entries(ws.finishing || {}).filter(([, v]) => v).map(([k]) => CAPABILITY_LABELS[k] || k).join(", ") || "None";

  appEl.innerHTML = `
    <div class="wizard-grid-shell view-enter">
      <div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:10px">
        <button id="exitWizardBtn" class="back-link" type="button" style="cursor:pointer;margin:0">← ${esc(shop.name)}</button>
        <span class="badge neutral">Step ${ws.step} of 4</span>
      </div>

      <div id="lanBannerHost">${buildLanBannerHtml(shop)}</div>

      <div class="wizard-two-col">
        <div class="glass-card">
          <div class="stepper">
            ${steps.map((s) => `
              <div class="step-item ${s.n === ws.step ? "active" : s.n < ws.step ? "done" : ""}">
                <div class="step-bar"></div>
                <span>${esc(s.label)}</span>
              </div>
            `).join("")}
          </div>

          <div id="wizardBody" class="${wizardDir === "back" ? "step-enter-back" : "step-enter"}">${bodyHtml}</div>

          <div class="wizard-foot">
            <button type="button" id="wizBackBtn" class="btn btn-outline" ${ws.submitting ? "disabled" : ""}>
              ${ws.step === 1 ? "Cancel" : "← Back"}
            </button>
            ${ws.step < 4
              ? `<button type="button" id="wizNextBtn" class="btn btn-primary">Next →</button>`
              : `<button type="button" id="wizSubmitBtn" class="btn btn-primary" ${ws.submitting ? "disabled" : ""}>${ws.submitting ? "Sending…" : lanOn && (ws.files || []).length ? ((ws.files || []).length > 1 ? `Upload ${ws.files.length} Files` : "Upload & Print") : ((ws.files || []).length > 1 ? `Submit ${ws.files.length} Orders` : "Submit Print Order")}</button>`}
          </div>
        </div>

        <aside class="wizard-aside glass-card">
          <div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:12px">
            <strong style="font-family:var(--font-display);font-size:15px">Live Job Summary</strong>
            <span class="badge ${lanOn ? "lan" : "dist"}">${lanOn ? "Wi-Fi Free" : "Online"}</span>
          </div>
          <div class="summary-list">
            <div class="summary-row"><span>Studio</span><strong>${esc(shop.name)}</strong></div>
            <div class="summary-row"><span>Files</span><strong>${(ws.files || []).length || (ws.fileName ? 1 : 0)}</strong></div>
            <div class="summary-row"><span>B&amp;W Pages</span><strong>${ws.bwPages}</strong></div>
            <div class="summary-row"><span>Color Pages</span><strong>${ws.colorPages}</strong></div>
            <div class="summary-row"><span>Copies</span><strong>${ws.copies}</strong></div>
            <div class="summary-row"><span>Finishing</span><strong>${esc(asideFinishing)}</strong></div>
            <div class="summary-row"><span>Delivery</span><strong>${ws.deliveryMethod === "delivery" ? "Delivery" : "Pickup"}</strong></div>
          </div>
          <div class="total-bar" style="margin:0">
            <span style="font-size:12.5px;font-weight:700;color:var(--muted)">Estimated Total</span>
            <strong id="wizAsideTotal">${esc(fmtMoney(calc.total))}</strong>
          </div>
          <p class="muted" style="margin:10px 0 0;font-size:11.5px;line-height:1.4">Exact total is confirmed at the counter after reviewing your pages.</p>
        </aside>
      </div>
    </div>
  `;

  document.getElementById("exitWizardBtn").addEventListener("click", () => {
    cancelActiveUpload();
    activeDetailView = "overview";
    renderShopDetail(shop.shopCode);
  });

  // Bind step inputs
  if (ws.step === 1) {
    const fileEl = document.getElementById("docFile");
    const nameEl = document.getElementById("fileName");
    const dropzone = document.getElementById("dropzone");

    const addSelectedFiles = async (fileList) => {
      const incoming = Array.from(fileList || []);
      if (!incoming.length) return;
      ws.files = ws.files || [];
      const existingKeys = new Set(ws.files.map((e) => `${e.file.name}|${e.file.size}|${e.file.lastModified}`));
      let addedCount = 0;
      let totalDetected = 0;
      for (const f of incoming) {
        const key = `${f.name}|${f.size}|${f.lastModified}`;
        if (existingKeys.has(key)) continue;
        existingKeys.add(key);
        const pages = await estimatePdfPages(f);
        ws.files.push({ file: f, name: f.name, pages: pages || 0 });
        if (pages && pages > 0) totalDetected += pages;
        addedCount += 1;
      }
      ws.file = ws.files[0]?.file || null;
      if (!ws.fileName && ws.files[0]) ws.fileName = ws.files[0].name;
      const sumDetected = ws.files.reduce((s, e) => s + (e.pages || 0), 0);
      if (sumDetected > 0) {
        ws.bwPages = sumDetected;
        ws.colorPages = 0;
      }
      if (addedCount > 0) {
        toast(totalDetected > 0
          ? `Added ${addedCount} file${addedCount === 1 ? "" : "s"} (${sumDetected} pg total)`
          : `Added ${addedCount} file${addedCount === 1 ? "" : "s"}`);
      }
      renderPrintWizard(shop, payments);
    };

    dropzone.addEventListener("dragover", (e) => { e.preventDefault(); dropzone.classList.add("drag"); });
    dropzone.addEventListener("dragleave", () => dropzone.classList.remove("drag"));
    dropzone.addEventListener("drop", async (e) => {
      e.preventDefault();
      dropzone.classList.remove("drag");
      if (e.dataTransfer?.files?.length) await addSelectedFiles(e.dataTransfer.files);
    });

    fileEl.addEventListener("change", async () => {
      await addSelectedFiles(fileEl.files);
    });
    nameEl?.addEventListener("input", (e) => { ws.fileName = e.target.value; });
    appEl.querySelectorAll("[data-remove-file]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const idx = Number(btn.dataset.removeFile);
        ws.files.splice(idx, 1);
        ws.file = ws.files[0]?.file || null;
        if (ws.files.length === 1) ws.fileName = ws.files[0].name;
        else if (!ws.files.length) ws.fileName = "";
        const sumDetected = ws.files.reduce((s, e) => s + (e.pages || 0), 0);
        ws.bwPages = sumDetected > 0 ? sumDetected : 1;
        ws.colorPages = 0;
        renderPrintWizard(shop, payments);
      });
    });
    document.getElementById("clearAllFilesBtn")?.addEventListener("click", () => {
      ws.files = [];
      ws.file = null;
      ws.fileName = "";
      ws.bwPages = 1;
      ws.colorPages = 0;
      renderPrintWizard(shop, payments);
    });
  } else if (ws.step === 2) {
    const refreshEst = () => {
      const formatted = fmtMoney(calcWizardTotals(shop, ws).total);
      const est = document.getElementById("wizEstTotal");
      const aside = document.getElementById("wizAsideTotal");
      if (est) est.textContent = formatted;
      if (aside) aside.textContent = formatted;
    };
    document.getElementById("bwPages").addEventListener("input", (e) => { ws.bwPages = Math.max(0, Number(e.target.value) || 0); refreshEst(); });
    document.getElementById("colorPages").addEventListener("input", (e) => { ws.colorPages = Math.max(0, Number(e.target.value) || 0); refreshEst(); });
    document.getElementById("copies").addEventListener("input", (e) => { ws.copies = Math.max(1, Number(e.target.value) || 1); refreshEst(); });
    document.getElementById("deliveryMethod").addEventListener("change", (e) => { ws.deliveryMethod = e.target.value; });
    document.getElementById("paymentMethod").addEventListener("change", (e) => { ws.paymentMethod = e.target.value; });
    appEl.querySelectorAll("[data-finish]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const k = btn.dataset.finish;
        ws.finishing[k] = !ws.finishing[k];
        btn.classList.toggle("selected", ws.finishing[k]);
        refreshEst();
      });
    });
  } else if (ws.step === 3) {
    document.getElementById("customerName").addEventListener("input", (e) => { ws.customerName = e.target.value; });
    document.getElementById("customerPhone").addEventListener("input", (e) => { ws.customerPhone = e.target.value; });
    document.getElementById("deliveryAddress")?.addEventListener("input", (e) => { ws.deliveryAddress = e.target.value; });
    document.getElementById("note").addEventListener("input", (e) => { ws.note = e.target.value; });
  }

  document.getElementById("wizBackBtn").addEventListener("click", () => {
    if (ws.step <= 1) {
      activeDetailView = "overview";
      renderShopDetail(shop.shopCode);
    } else {
      wizardDir = "back";
      ws.step -= 1;
      renderPrintWizard(shop, payments);
    }
  });

  document.getElementById("wizNextBtn")?.addEventListener("click", () => {
    if (ws.step === 1) {
      const hasFiles = (ws.files || []).length > 0;
      if (!hasFiles && !ws.fileName.trim()) {
        toast("Choose at least one file or enter a document name.");
        return;
      }
      if (isDirectLanHost && !hasFiles) {
        toast("Select at least one file to upload on Shop Wi-Fi.");
        return;
      }
      if (!ws.fileName.trim() && hasFiles) ws.fileName = ws.files[0].name;
    } else if (ws.step === 2) {
      if (ws.bwPages + ws.colorPages <= 0) {
        toast("Enter at least 1 B&W or color page.");
        return;
      }
    } else if (ws.step === 3) {
      if (!ws.customerName.trim()) {
        toast("Enter your name so the counter can call your job.");
        return;
      }
    }
    wizardDir = "next";
    ws.step += 1;
    renderPrintWizard(shop, payments);
  });

  document.getElementById("wizSubmitBtn")?.addEventListener("click", () => submitWizardOrder(shop, payments));
}

function uploadFileOverLanWithProgress(lanBase, qs, file, onProgress) {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    activeUploadXhr = xhr;
    xhr.open("POST", `${lanBase}/api/inshop/upload?${qs.toString()}`);
    xhr.setRequestHeader("Content-Type", file.type || "application/octet-stream");
    xhr.upload.onprogress = (ev) => {
      if (ev.lengthComputable && ev.total > 0) {
        const pct = Math.min(100, Math.round((ev.loaded / ev.total) * 100));
        onProgress(pct, `${fmtSize(ev.loaded)} / ${fmtSize(ev.total)}`);
      } else {
        onProgress(50, `${fmtSize(ev.loaded)} sent`);
      }
    };
    xhr.onload = () => {
      activeUploadXhr = null;
      try {
        const data = JSON.parse(xhr.responseText || "{}");
        if (xhr.status >= 200 && xhr.status < 300 && data.ok) resolve(data);
        else reject(new Error(data.error || `Upload failed (${xhr.status})`));
      } catch {
        reject(new Error(`Upload failed (${xhr.status})`));
      }
    };
    xhr.onerror = () => {
      activeUploadXhr = null;
      reject(new Error("Shop Wi-Fi connection dropped during upload."));
    };
    xhr.onabort = () => {
      activeUploadXhr = null;
      reject(new Error("Upload cancelled."));
    };
    xhr.send(file);
  });
}

async function submitWizardOrder(shop, payments) {
  const ws = wizardState;
  const calc = calcWizardTotals(shop, ws);
  const lanOn = isLanActiveFor(shop);
  const lanBase = isDirectLanHost ? window.location.origin : detectedLanUrl;

  ws.submitting = true;
  ws.progressPct = 5;
  ws.progressText = "Starting transfer…";
  renderPrintWizard(shop, payments);

  const updateProgressUi = (pct, text) => {
    ws.progressPct = pct;
    ws.progressText = text;
    const fill = document.getElementById("progressFill");
    const lbl = document.getElementById("progressLabel");
    const pctEl = document.getElementById("progressPct");
    if (fill) fill.style.width = `${pct}%`;
    if (lbl) lbl.textContent = text;
    if (pctEl) pctEl.textContent = `${pct}%`;
  };

  const selectedFiles = ws.files || [];
  const isBatch = selectedFiles.length > 1;

  // 1) LAN-FIRST PATH (Unlimited size, streamed directly with live progress)
  if (lanOn && lanBase && selectedFiles.length > 0) {
    try {
      const colorMode = calc.color > 0 && calc.bw === 0 ? "color" : calc.bw > 0 && calc.color === 0 ? "bw" : "auto";
      const refs = [];
      for (let i = 0; i < selectedFiles.length; i += 1) {
        const entry = selectedFiles[i];
        const perFileEst = entry.pages > 0 ? entry.pages : Math.max(1, Math.round((calc.bw + calc.color) / selectedFiles.length));
        const batchNote = [
          isBatch ? `[Batch ${i + 1}/${selectedFiles.length}]` : "",
          ws.note.trim(),
        ].filter(Boolean).join(" ").slice(0, 300);
        const qs = new URLSearchParams({
          name: entry.file.name,
          customer: ws.customerName.trim().slice(0, 60) || "Customer",
          copies: String(calc.copies),
          estPages: String(Math.max(1, perFileEst)),
          colorMode,
          staple: ws.finishing.staple ? "1" : "0",
          binding: ws.finishing.binding ? "1" : "0",
          lamination: ws.finishing.lamination ? "1" : "0",
          payment: ws.paymentMethod,
          note: batchNote,
        });
        const data = await uploadFileOverLanWithProgress(lanBase, qs, entry.file, (pct, msg) => {
          const overall = Math.round(((i + pct / 100) / selectedFiles.length) * 100);
          updateProgressUi(overall, isBatch ? `(${i + 1}/${selectedFiles.length}) ${msg}` : msg);
        });
        const savedRef = {
          shopId: shop.id,
          shopName: shop.name,
          orderId: data.id,
          pickupCode: data.pickupCode,
          fileName: data.fileName || entry.name,
          total: Number(data.total || calc.total / selectedFiles.length),
          source: "lan",
          lanUrl: lanBase,
          customerName: ws.customerName.trim() || "Customer",
        };
        saveOrderRef(savedRef);
        refs.push(savedRef);
      }
      ws.submitting = false;
      ws.confirmedRef = refs[0];
      ws.confirmedRefs = refs;
      ws.confirmedViaLan = true;
      renderPrintWizard(shop, payments);
      return;
    } catch (err) {
      if (isDirectLanHost) {
        toast(err?.message || "Upload failed on Shop Wi-Fi.");
        ws.submitting = false;
        renderPrintWizard(shop, payments);
        return;
      }
      toast("Wi-Fi dropped — submitting online order instead.");
    }
  }

  // 2) ONLINE FIRESTORE PATH
  const targets = selectedFiles.length > 0
    ? selectedFiles
    : [{ file: null, name: ws.fileName || "Document", pages: calc.bw + calc.color }];

  try {
    const refs = [];
    let firstCode = "";
    const perFileTotal = Math.round((calc.total / targets.length) * 100) / 100;

    for (let i = 0; i < targets.length; i += 1) {
      const entry = targets[i];
      updateProgressUi(Math.round(((i + 0.5) / targets.length) * 100), isBatch ? `Sending ${i + 1} of ${targets.length}…` : "Sending order online…");
      const pickupCode = String(Math.floor(1000 + Math.random() * 9000));
      if (i === 0) firstCode = pickupCode;
      const orderId = `web_${Date.now()}_${i}_${Math.random().toString(36).slice(2, 8)}`;

      const entryBw = isBatch
        ? (entry.pages > 0 ? (calc.color > 0 && calc.bw === 0 ? 0 : entry.pages) : Math.max(calc.color > 0 && calc.bw === 0 ? 0 : 1, Math.round(calc.bw / targets.length)))
        : calc.bw;
      const entryColor = isBatch
        ? (entry.pages > 0 ? (calc.color > 0 && calc.bw === 0 ? entry.pages : 0) : Math.round(calc.color / targets.length))
        : calc.color;
      const effectiveDelivery = i === 0 ? ws.deliveryMethod : "pickup";
      const batchNote = [
        isBatch ? `[Batch ${i + 1}/${targets.length}]` : "",
        ws.note.trim(),
        i > 0 && ws.deliveryMethod === "delivery" && firstCode ? `Deliver with #${firstCode}` : "",
      ].filter(Boolean).join(" · ").slice(0, 500);

      await fb.setDoc(fb.doc(fb.db, "public_shops", shop.id, "remote_orders", orderId), {
        shopId: shop.id,
        shopCode: shop.shopCode,
        shopName: shop.name,
        customerUid: currentUser.uid,
        customerName: ws.customerName.trim().slice(0, 120) || "Customer",
        customerPhone: ws.customerPhone.trim().slice(0, 40),
        fileName: (entry.name || ws.fileName || "Document").trim().slice(0, 240),
        bwPages: entryBw,
        colorPages: entryColor,
        copies: calc.copies,
        finishingSummary: calc.finishingSummary,
        deliveryMethod: effectiveDelivery,
        deliveryAddress: i === 0 ? ws.deliveryAddress.trim().slice(0, 240) : "",
        paymentMethod: ws.paymentMethod,
        paymentStatus: "unpaid",
        note: batchNote,
        folderTag: "",
        total: perFileTotal,
        pickupCode,
        status: "requested",
        source: "web",
        createdAt: fb.serverTimestamp(),
        updatedAt: fb.serverTimestamp(),
      });

      if (batchNote) {
        const msgId = `msg_${Date.now()}_${i}_${Math.random().toString(36).slice(2, 8)}`;
        await fb.setDoc(fb.doc(fb.db, "public_shops", shop.id, "remote_orders", orderId, "messages", msgId), {
          senderUid: currentUser.uid,
          senderRole: "customer",
          senderName: ws.customerName.trim().slice(0, 100) || "Customer",
          message: batchNote,
          source: "web",
          createdAt: fb.serverTimestamp(),
        });
      }

      const savedRef = {
        shopId: shop.id,
        shopName: shop.name,
        orderId,
        pickupCode,
        fileName: entry.name || ws.fileName || "Document",
        total: perFileTotal,
        source: "web",
        lanUrl: normalizeLanUrl(shop.lanServerUrl),
        customerName: ws.customerName.trim() || "Customer",
      };
      saveOrderRef(savedRef);
      refs.push(savedRef);
    }

    const cleanWa = (shop.whatsapp || shop.phone || "").replace(/[^\d]/g, "");
    const codesSummary = refs.map((r) => `#${r.pickupCode} (${r.fileName})`).join(", ");
    const waText = encodeURIComponent(
      `Hi ${shop.name}, I sent ${refs.length > 1 ? `${refs.length} Print Easy orders` : "a Print Easy order"}!\nCodes: ${codesSummary}\nEst. Total: ${fmtMoney(calc.total)}`
    );
    ws.submitting = false;
    ws.confirmedRef = refs[0];
    ws.confirmedRefs = refs;
    ws.confirmedViaLan = false;
    ws.confirmedWaUrl = cleanWa ? `https://wa.me/${cleanWa}?text=${waText}` : "";
    renderPrintWizard(shop, payments);
  } catch (err) {
    toast(err?.message || "Failed to send order.");
    ws.submitting = false;
    renderPrintWizard(shop, payments);
  }
}

async function loadAndRenderReviews(shop) {
  const statsEl = document.getElementById("reviewStats");
  const controlsEl = document.getElementById("reviewControls");
  const listEl = document.getElementById("reviewList");
  if (!statsEl || !controlsEl || !listEl || !fb || !currentUser) return;

  let hasOrdered = getSavedOrderRefs().some((r) => r.shopId === shop.id);
  if (!hasOrdered) {
    try {
      const ordSnap = await fb.getDocs(
        fb.query(fb.collection(fb.db, "public_shops", shop.id, "remote_orders"), fb.where("customerUid", "==", currentUser.uid))
      );
      hasOrdered = !ordSnap.empty;
    } catch {}
  }
  try {
    const snap = await fb.getDocs(fb.collection(fb.db, "public_shops", shop.id, "reviews"));
    const items = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
    const rated = items.filter((i) => Number(i.rating) >= 1 && Number(i.rating) <= 5);
    const avg = rated.length ? (rated.reduce((sum, i) => sum + Number(i.rating), 0) / rated.length).toFixed(1) : null;
    const likes = items.filter((i) => i.vote === "like").length;
    const dislikes = items.filter((i) => i.vote === "dislike").length;
    const mine = items.find((i) => i.reviewerUid === currentUser.uid) || { rating: 0, vote: "", comment: "" };

    statsEl.textContent = `${avg ? `★ ${avg} (${rated.length}) · ` : ""}👍 ${likes} · 👎 ${dislikes}`;

    if (hasOrdered) {
      let draftStars = Number(mine.rating) || 0;
      let draftVote = mine.vote || "";
      controlsEl.innerHTML = `
        <div class="chips" style="margin-bottom:8px">
          <button type="button" class="chip selectable ${draftVote === "like" ? "selected" : ""}" id="revLikeBtn">👍 Like</button>
          <button type="button" class="chip selectable ${draftVote === "dislike" ? "selected" : ""}" id="revDislikeBtn">👎 Dislike</button>
          ${[1, 2, 3, 4, 5].map((s) => `<button type="button" class="chip selectable ${s <= draftStars ? "selected" : ""}" data-star="${s}">★ ${s}</button>`).join("")}
        </div>
        <div class="field" style="margin-bottom:8px">
          <textarea id="revComment" rows="2" maxlength="500" placeholder="Short review (optional)">${esc(mine.comment || "")}</textarea>
        </div>
        <button type="button" id="revSaveBtn" class="btn btn-secondary btn-sm">Save Review</button>
      `;

      const save = async (nextVote, nextStars, nextComment) => {
        try {
          await fb.setDoc(fb.doc(fb.db, "public_shops", shop.id, "reviews", currentUser.uid), {
            reviewerUid: currentUser.uid,
            reviewerName: (currentUser.displayName || currentUser.email?.split("@")[0] || "Customer").slice(0, 100),
            rating: nextStars,
            vote: nextVote,
            comment: nextComment.trim().slice(0, 500),
            createdAt: mine.createdAt || fb.serverTimestamp(),
            updatedAt: fb.serverTimestamp(),
          });
          toast("Review saved");
          loadAndRenderReviews(shop);
        } catch (err) {
          toast(err?.message || "Could not save review.");
        }
      };

      controlsEl.querySelectorAll("[data-star]").forEach((btn) => {
        btn.addEventListener("click", () => {
          draftStars = Number(btn.dataset.star);
          controlsEl.querySelectorAll("[data-star]").forEach((b) => {
            b.classList.toggle("selected", Number(b.dataset.star) <= draftStars);
          });
        });
      });
      document.getElementById("revLikeBtn").addEventListener("click", () => {
        draftVote = draftVote === "like" ? "" : "like";
        save(draftVote, draftStars, document.getElementById("revComment").value);
      });
      document.getElementById("revDislikeBtn").addEventListener("click", () => {
        draftVote = draftVote === "dislike" ? "" : "dislike";
        save(draftVote, draftStars, document.getElementById("revComment").value);
      });
      document.getElementById("revSaveBtn").addEventListener("click", () => {
        save(draftVote, draftStars, document.getElementById("revComment").value);
      });
    } else {
      controlsEl.innerHTML = `<p class="muted" style="margin:0">Send an order first to rate or review this shop.</p>`;
    }

    const written = items.filter((i) => Number(i.rating) > 0 || (i.comment || "").trim().length > 0);
    listEl.innerHTML = written.length
      ? written.map((r) => `
          <div class="review-item">
            <div class="shop-meta-top">
              <strong style="font-size:13px">${esc(r.reviewerName || "Customer")}</strong>
              <span class="star-row">${Number(r.rating) > 0 ? "★".repeat(Number(r.rating)) : ""}</span>
            </div>
            ${r.comment ? `<p class="muted" style="margin:4px 0 0">${esc(r.comment)}</p>` : ""}
          </div>
        `).join("")
      : `<p class="muted" style="margin:0">No written reviews yet.</p>`;
  } catch {
    statsEl.textContent = "Unavailable";
  }
}

function statusPillClass(status) {
  const s = String(status || "").toLowerCase();
  if (s === "completed") return "status-pill done";
  if (s === "ready_for_pickup" || s === "out_for_delivery") return "status-pill ready";
  if (s === "printing" || s === "quoted") return "status-pill active";
  if (s === "cancelled" || s === "disputed") return "status-pill cancelled";
  return "status-pill";
}

function formatStatusLabel(status) {
  return String(status || "requested").replace(/_/g, " ").replace(/\b\w/g, (c) => c.toUpperCase());
}

function canCancelStatus(status) {
  const s = String(status || "").toLowerCase();
  return s === "requested" || s === "quoted";
}

function openOrderChat(orderRef) {
  closeChatModal();
  const isLanOrder = isDirectLanHost || orderRef.source === "lan";
  const lanBase = isDirectLanHost ? window.location.origin : normalizeLanUrl(orderRef.lanUrl);

  chatModalHost.innerHTML = `
    <div class="modal-backdrop" id="chatBackdrop" role="dialog" aria-modal="true" aria-label="Order Chat">
      <div class="modal-card">
        <div class="modal-header">
          <div>
            <h3>Chat · #${esc(orderRef.pickupCode)}</h3>
            <p>${esc(orderRef.shopName || "Print Shop")} · ${esc(orderRef.fileName || "Document")} (${isLanOrder ? "Wi-Fi" : "Live"})</p>
          </div>
          <button type="button" class="modal-close" id="chatCloseBtn" aria-label="Close chat">×</button>
        </div>
        <div class="chat-scroll" id="chatScroll"><div class="muted" style="text-align:center;margin:auto 0">Loading…</div></div>
        <form class="chat-composer" id="chatForm">
          <input id="chatInput" type="text" maxlength="1000" placeholder="Write a message…" required />
          <button class="btn btn-primary" type="submit" id="chatSendBtn">Send</button>
        </form>
      </div>
    </div>
  `;

  const scrollEl = document.getElementById("chatScroll");
  const inputEl = document.getElementById("chatInput");
  const sendBtn = document.getElementById("chatSendBtn");

  const renderMessages = (msgs) => {
    if (!scrollEl) return;
    if (!msgs.length) {
      scrollEl.innerHTML = `<div class="muted" style="text-align:center;margin:auto 0">No messages yet. Say hi to the shop counter.</div>`;
      return;
    }
    scrollEl.innerHTML = msgs.map((m) => {
      const mine = m.senderRole === "customer";
      return `
        <div class="chat-bubble ${mine ? "mine" : "theirs"}">
          <div class="chat-meta"><span>${esc(m.senderName || (mine ? "You" : "Shop"))}</span><span>${esc(fmtTime(m.createdAtMillis))}</span></div>
          <div>${esc(m.message)}</div>
        </div>
      `;
    }).join("");
    scrollEl.scrollTop = scrollEl.scrollHeight;
  };

  let unsub = null;
  let pollTimer = null;

  if (isLanOrder && lanBase) {
    const idOrCode = encodeURIComponent(orderRef.pickupCode || orderRef.orderId);
    const loadLanMsgs = async () => {
      try {
        const res = await fetchWithTimeout(`${lanBase}/api/orders/${idOrCode}/messages`, { cache: "no-store" }, 2000);
        if (res.ok) {
          const arr = await res.json();
          renderMessages(Array.isArray(arr) ? arr : []);
        }
      } catch {}
    };
    loadLanMsgs();
    pollTimer = setInterval(loadLanMsgs, 2500);
  } else if (fb && currentUser && orderRef.shopId && orderRef.orderId) {
    const q = fb.query(
      fb.collection(fb.db, "public_shops", orderRef.shopId, "remote_orders", orderRef.orderId, "messages"),
      fb.orderBy("createdAt", "asc")
    );
    unsub = fb.onSnapshot(q, (snap) => {
      renderMessages(snap.docs.map((d) => {
        const data = d.data();
        return {
          senderRole: data.senderRole || "customer",
          senderName: data.senderName || "User",
          message: data.message || "",
          createdAtMillis: data.createdAt?.toMillis ? data.createdAt.toMillis() : Date.now(),
        };
      }));
    }, () => {
      if (scrollEl) scrollEl.innerHTML = `<div class="muted" style="text-align:center;margin:auto 0">Could not load live messages.</div>`;
    });
  } else {
    renderMessages([]);
  }

  document.getElementById("chatForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const text = inputEl.value.trim();
    if (!text) return;
    sendBtn.disabled = true;
    const senderName = (orderRef.customerName || currentUser?.displayName || "Customer").slice(0, 100);
    try {
      if (isLanOrder && lanBase) {
        const idOrCode = encodeURIComponent(orderRef.pickupCode || orderRef.orderId);
        const res = await fetch(`${lanBase}/api/orders/${idOrCode}/messages`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ senderRole: "customer", senderName, message: text }),
        });
        if (!res.ok) throw new Error("Could not send over Shop Wi-Fi.");
        inputEl.value = "";
        const refreshed = await fetch(`${lanBase}/api/orders/${idOrCode}/messages`, { cache: "no-store" });
        if (refreshed.ok) renderMessages(await refreshed.json());
      } else if (fb && currentUser) {
        const msgId = `msg_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
        await fb.setDoc(fb.doc(fb.db, "public_shops", orderRef.shopId, "remote_orders", orderRef.orderId, "messages", msgId), {
          senderUid: currentUser.uid,
          senderRole: "customer",
          senderName,
          message: text.slice(0, 1000),
          source: "web",
          createdAt: fb.serverTimestamp(),
        });
        inputEl.value = "";
      }
    } catch (err) {
      toast(err?.message || "Message failed.");
    } finally {
      sendBtn.disabled = false;
    }
  });

  document.getElementById("chatCloseBtn").addEventListener("click", closeChatModal);
  document.getElementById("chatBackdrop").addEventListener("click", (e) => {
    if (e.target.id === "chatBackdrop") closeChatModal();
  });
  activeChatCleanup = () => {
    if (unsub) try { unsub(); } catch {}
    if (pollTimer) clearInterval(pollTimer);
  };
}

async function cancelOrderAction(orderRef, onCancelled) {
  if (!window.confirm(`Cancel order #${orderRef.pickupCode} (${orderRef.fileName})?`)) return;
  try {
    const isLanOrder = isDirectLanHost || orderRef.source === "lan";
    const lanBase = isDirectLanHost ? window.location.origin : normalizeLanUrl(orderRef.lanUrl);
    if (isLanOrder && lanBase) {
      const idOrCode = encodeURIComponent(orderRef.pickupCode || orderRef.orderId);
      const res = await fetch(`${lanBase}/api/orders/${idOrCode}/cancel`, { method: "POST" });
      if (!res.ok) throw new Error("Order cannot be cancelled at this stage.");
    } else if (fb && currentUser) {
      await fb.updateDoc(fb.doc(fb.db, "public_shops", orderRef.shopId, "remote_orders", orderRef.orderId), {
        status: "cancelled",
        updatedAt: fb.serverTimestamp(),
      });
    }
    toast(`Order #${orderRef.pickupCode} cancelled.`);
    onCancelled?.();
  } catch (err) {
    toast(err?.message || "Could not cancel order.");
  }
}

async function renderOrders() {
  stopLanMonitor();
  clearOrderWatchers();
  if (!isDirectLanHost && !currentUser) {
    renderSignInGate("Sign in with Google to track and chat on your print orders.");
    return;
  }

  let refs = getSavedOrderRefs();
  appEl.innerHTML = `
    <div class="view-enter">
      <div class="orders-top-bar">
        <div>
          <h2 style="margin:0;font-family:var(--font-display);font-size:22px;font-weight:800;letter-spacing:-0.02em">My Orders</h2>
          <p class="muted" style="margin:4px 0 0">${isDirectLanHost ? "Live counter status over Shop Wi-Fi." : "Live status, quotes, and chat with the shop counter."}</p>
        </div>
        <form id="lookupOrderForm" class="hero-search-bar" style="margin:0;min-width:280px;max-width:440px;width:100%">
          <input id="lookupCodeInput" type="text" maxlength="8" placeholder="Find order by 4-digit pickup code…" />
          <button class="btn btn-primary btn-sm" type="submit">Find</button>
        </form>
      </div>
      <div id="lookupResultHost" style="margin-bottom:14px"></div>
      <div id="ordersList" class="grid orders-grid"></div>
    </div>
  `;

  const paintCards = (list) => {
    const host = document.getElementById("ordersList");
    if (!host) return;
    if (!list.length) {
      host.innerHTML = `<div class="center-card" style="grid-column:1/-1"><strong>No orders yet</strong><p class="muted">Jobs you send show up here automatically.</p><a class="btn btn-primary" href="/" data-nav="/">${isDirectLanHost ? "Print a File" : "Browse Shops"}</a></div>`;
      return;
    }
    host.innerHTML = list.map((r, idx) => `
      <div class="glass-card" style="animation:cardStagger 0.4s cubic-bezier(0.22,1,0.36,1) both;animation-delay:${Math.min(idx * 45, 320)}ms" id="order-card-${esc(r.orderId)}">
        <div class="shop-meta-top">
          <strong style="font-size:14.5px;font-family:var(--font-display)">${esc(r.fileName || "Document")}</strong>
          <span class="badge dist">#${esc(r.pickupCode)}</span>
        </div>
        <p class="muted" id="order-meta-${esc(r.orderId)}" style="margin:5px 0 8px">${esc(r.shopName || "Print Shop")} · ${esc(fmtMoney(r.total))} · ${r.source === "lan" ? "Wi-Fi" : "Online"}</p>
        <span class="status-pill" id="order-status-${esc(r.orderId)}">Checking…</span>
        <div class="order-actions">
          <button type="button" class="btn btn-secondary btn-sm" style="min-height:42px" data-chat-id="${esc(r.orderId)}">Chat</button>
          ${!isDirectLanHost && r.source !== "lan" ? `<button type="button" class="btn btn-outline btn-sm" style="min-height:42px" data-proof-id="${esc(r.orderId)}">Pay Ref</button>` : ""}
          ${!isDirectLanHost && r.source !== "lan" ? `<button type="button" class="btn btn-outline btn-sm" style="min-height:42px" data-dispute-id="${esc(r.orderId)}">Dispute</button>` : ""}
          <button type="button" class="btn btn-danger btn-sm" style="min-height:42px;display:none" id="order-cancel-${esc(r.orderId)}" data-cancel-id="${esc(r.orderId)}">Cancel</button>
        </div>
      </div>
    `).join("");

    list.forEach((r) => {
      document.querySelector(`[data-chat-id="${CSS.escape(r.orderId)}"]`)?.addEventListener("click", () => openOrderChat(r));
      document.querySelector(`[data-proof-id="${CSS.escape(r.orderId)}"]`)?.addEventListener("click", async () => {
        if (!fb || !currentUser || !r.shopId) return;
        const refText = window.prompt("Enter your MTN MoMo / Airtel Money transaction reference:");
        if (!refText || refText.trim().length < 3) return;
        try {
          await fb.setDoc(fb.doc(fb.db, "public_shops", r.shopId, "remote_orders", r.orderId), {
            paymentProofRef: refText.trim().slice(0, 120),
            paymentProofStatus: "submitted",
            updatedAt: fb.serverTimestamp(),
          }, { merge: true });
          toast("Payment reference sent to shop!");
        } catch (err) {
          toast(err?.message || "Could not submit payment reference.");
        }
      });
      document.querySelector(`[data-dispute-id="${CSS.escape(r.orderId)}"]`)?.addEventListener("click", async () => {
        if (!fb || !currentUser || !r.shopId) return;
        const reason = window.prompt("Describe the issue with this order (sent to Founder review):");
        if (!reason || reason.trim().length < 5) return;
        try {
          const dspId = `dsp_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
          await fb.setDoc(fb.doc(fb.db, "disputes", dspId), {
            orderId: r.orderId,
            shopId: r.shopId,
            shopName: r.shopName || "Print Shop",
            pickupCode: r.pickupCode || "",
            raisedByUid: currentUser.uid,
            raisedByRole: "customer",
            reason: reason.trim().slice(0, 600),
            status: "open",
            orderTotal: Number(r.total || 0),
            createdAt: fb.serverTimestamp(),
            updatedAt: fb.serverTimestamp(),
          });
          toast("Dispute escalated to Print Easy Founder.");
        } catch (err) {
          toast(err?.message || "Could not submit dispute.");
        }
      });
      document.querySelector(`[data-cancel-id="${CSS.escape(r.orderId)}"]`)?.addEventListener("click", () => cancelOrderAction(r, () => renderOrders()));
      attachOrderWatcher(r);
    });
  };

  const attachOrderWatcher = (r) => {
    const updateBadge = (status, folderTag, paymentStatus, total) => {
      const badge = document.getElementById(`order-status-${r.orderId}`);
      const meta = document.getElementById(`order-meta-${r.orderId}`);
      const cancelBtn = document.getElementById(`order-cancel-${r.orderId}`);
      if (meta && Number.isFinite(Number(total)) && Number(total) > 0) {
        r.total = Number(total);
        meta.textContent = `${r.shopName || "Print Shop"} · ${fmtMoney(r.total)} · ${r.source === "lan" ? "Wi-Fi" : "Online"}`;
      }
      if (badge) {
        badge.className = statusPillClass(status);
        const payText = paymentStatus === "paid" ? " · Paid" : "";
        badge.textContent = (folderTag ? `${formatStatusLabel(status)} · Shelf ${folderTag}` : formatStatusLabel(status)) + payText;
      }
      if (cancelBtn) cancelBtn.style.display = canCancelStatus(status) ? "inline-flex" : "none";
    };

    if (isDirectLanHost || r.source === "lan") {
      const lanBase = isDirectLanHost ? window.location.origin : normalizeLanUrl(r.lanUrl);
      if (!lanBase) return;
      const poll = async () => {
        try {
          const res = await fetchWithTimeout(`${lanBase}/api/order-status?code=${encodeURIComponent(r.pickupCode)}`, { cache: "no-store" }, 2000);
          if (res.ok) {
            const d = await res.json();
            updateBadge(d.status, d.folderTag, d.paymentStatus, d.total);
          }
        } catch {}
      };
      poll();
      orderPollTimers.push(setInterval(poll, 4000));
    } else if (fb && r.shopId && r.orderId) {
      const unsub = fb.onSnapshot(fb.doc(fb.db, "public_shops", r.shopId, "remote_orders", r.orderId), (snap) => {
        if (!snap.exists()) {
          const badge = document.getElementById(`order-status-${r.orderId}`);
          if (badge) {
            badge.className = "status-pill cancelled";
            badge.textContent = "Unavailable";
          }
          return;
        }
        const d = snap.data();
        updateBadge(d.status, d.folderTag, d.paymentStatus, d.total);
      }, () => {
        const badge = document.getElementById(`order-status-${r.orderId}`);
        if (badge) badge.textContent = "Sign in to view";
      });
      orderUnsubs.push(unsub);
    }
  };

  paintCards(refs);

  if (!isDirectLanHost && fb && currentUser && shopsCache.length > 0) {
    let added = false;
    for (const s of shopsCache.slice(0, 25)) {
      try {
        const snap = await fb.getDocs(
          fb.query(fb.collection(fb.db, "public_shops", s.id, "remote_orders"), fb.where("customerUid", "==", currentUser.uid))
        );
        snap.docs.forEach((docSnap) => {
          const d = docSnap.data();
          if (!refs.some((x) => x.orderId === docSnap.id)) added = true;
          saveOrderRef({
            shopId: s.id,
            shopName: d.shopName || s.name || "Print Shop",
            orderId: docSnap.id,
            pickupCode: d.pickupCode || "0000",
            fileName: d.fileName || "Document",
            total: Number(d.total || 0),
            source: d.source || "web",
            lanUrl: normalizeLanUrl(s.lanServerUrl),
            customerName: d.customerName || currentUser.displayName || "Customer",
          });
        });
      } catch {}
    }
    if (added) {
      clearOrderWatchers();
      refs = getSavedOrderRefs();
      paintCards(refs);
    }
  }

  document.getElementById("lookupOrderForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const code = document.getElementById("lookupCodeInput").value.trim();
    const host = document.getElementById("lookupResultHost");
    if (!code) return;
    host.innerHTML = `<div class="muted">Searching #${esc(code)}…</div>`;
    let found = null;

    if (isDirectLanHost) {
      try {
        const res = await fetchWithTimeout(`/api/order-status?code=${encodeURIComponent(code)}`, { cache: "no-store" }, 2000);
        if (res.ok) {
          const d = await res.json();
          found = { ...d, orderId: d.id, source: "lan", lanUrl: window.location.origin };
        }
      } catch {}
    } else if (fb && currentUser) {
      for (const s of shopsCache.slice(0, 25)) {
        try {
          const snap = await fb.getDocs(
            fb.query(
              fb.collection(fb.db, "public_shops", s.id, "remote_orders"),
              fb.where("customerUid", "==", currentUser.uid),
              fb.where("pickupCode", "==", code)
            )
          );
          if (!snap.empty) {
            const d = snap.docs[0];
            found = { orderId: d.id, shopId: s.id, lanUrl: normalizeLanUrl(s.lanServerUrl), ...d.data() };
            break;
          }
        } catch {}
      }
    }

    if (!found) {
      host.innerHTML = `<div class="glass-card"><span class="muted">No order found for <strong>#${esc(code)}</strong>.</span></div>`;
      return;
    }
    const ref = {
      shopId: found.shopId || directLanShop?.id || "",
      shopName: found.shopName || directLanShop?.name || "Print Shop",
      orderId: found.orderId || found.id,
      pickupCode: found.pickupCode,
      fileName: found.fileName || "Document",
      total: Number(found.total || 0),
      source: found.source || (isDirectLanHost ? "lan" : "web"),
      lanUrl: found.lanUrl || "",
      customerName: found.customerName || "Customer",
    };
    saveOrderRef(ref);
    host.innerHTML = `
      <div class="glass-card" style="border-color:rgba(15,82,186,0.35)">
        <div class="shop-meta-top">
          <strong style="font-family:var(--font-display)">${esc(ref.fileName)}</strong>
          <span class="badge dist">#${esc(ref.pickupCode)}</span>
        </div>
        <p class="muted" style="margin:5px 0 8px">${esc(ref.shopName)} · ${esc(fmtMoney(ref.total))}</p>
        <span class="${statusPillClass(found.status)}">${esc(found.folderTag ? `${formatStatusLabel(found.status)} · Shelf ${found.folderTag}` : formatStatusLabel(found.status))}</span>
        <div class="order-actions">
          <button type="button" class="btn btn-secondary btn-sm" id="foundChatBtn">Chat</button>
          ${canCancelStatus(found.status) ? `<button type="button" class="btn btn-danger btn-sm" id="foundCancelBtn">Cancel</button>` : ""}
        </div>
      </div>
    `;
    document.getElementById("foundChatBtn")?.addEventListener("click", () => openOrderChat(ref));
    document.getElementById("foundCancelBtn")?.addEventListener("click", () => cancelOrderAction(ref, () => renderOrders()));
  });
}

async function renderCloudFiles() {
  stopLanMonitor();
  clearOrderWatchers();
  const cfg = getSupabaseConfig();
  const ownerPrefix = currentUser?.uid ? `users/${currentUser.uid}` : "shared";

  appEl.innerHTML = `
    <div class="view-enter">
      <div class="orders-top-bar">
        <div>
          <h2 style="margin:0;font-family:var(--font-display);font-size:22px;font-weight:800;letter-spacing:-0.02em">Cloud Files Vault</h2>
          <p class="muted" style="margin:4px 0 0">Powered by free Supabase Storage — access uploaded print files from any phone or PC.</p>
        </div>
        <span class="badge ${cfg.configured ? "open" : "lunch"}">${cfg.configured ? `Bucket: ${esc(cfg.bucket)}` : "Awaiting Supabase Keys"}</span>
      </div>

      <div class="vault-layout">
        <aside class="glass-card vault-upload-card">
          <h3 style="margin:0 0 6px;font-family:var(--font-display);font-size:15.5px">Upload to Cloud</h3>
          <p class="muted" style="margin:0 0 12px;font-size:12.5px">PDFs, Word docs, slides, and images stay synced everywhere via Supabase.</p>
          <div class="dropzone" style="padding:22px 14px;margin-bottom:12px">
            <input id="vaultFileInput" type="file" multiple ${cfg.configured ? "" : "disabled"} />
            <div class="drop-icon" style="width:40px;height:40px">
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="17 8 12 3 7 8"/><line x1="12" y1="3" x2="12" y2="15"/></svg>
            </div>
            <strong style="font-size:13px">${cfg.configured ? "Drop files or click to upload" : "Connect Supabase first"}</strong>
            <div class="muted" style="font-size:11.5px;margin-top:4px">${cfg.configured ? "Synced to " + esc(cfg.bucket) : "Add URL & anon key in supabase-config.js"}</div>
          </div>
          <button id="vaultRefreshBtn" class="btn btn-outline btn-sm" type="button" style="width:100%" ${cfg.configured ? "" : "disabled"}>Refresh File List</button>
          <div id="vaultUploadStatus" class="muted" style="margin-top:10px;font-size:12px"></div>
        </aside>

        <section>
          ${!cfg.configured ? `
            <div class="glass-card">
              <h3 style="margin:0 0 8px;font-family:var(--font-display);font-size:17px">Connect Your Free Supabase Storage (2 minutes)</h3>
              <p class="muted" style="margin:0 0 12px">Supabase gives you 1 GB free cloud storage (no paid Firebase Storage required).</p>
              <div class="vault-setup-steps">
                <strong>1.</strong> Sign up free at <code>https://supabase.com</code> and click <strong>New Project</strong>.<br/>
                <strong>2.</strong> Open <strong>Storage → New Bucket</strong>, name it <code>printeasy-files</code>, and toggle <strong>Public bucket</strong> (or add RLS policies for read/write).<br/>
                <strong>3.</strong> Open <strong>Project Settings → API</strong> and copy your <strong>Project URL</strong> and <strong>anon public key</strong>.<br/>
                <strong>4.</strong> Add them to <code>webapp/supabase-config.js</code> (for Web) and AI Studio Secrets (<code>SUPABASE_URL</code>, <code>SUPABASE_ANON_KEY</code>) for Android.
              </div>
            </div>
          ` : `
            <div id="vaultFilesHost" class="vault-files-grid">
              <div class="glass-card" style="grid-column:1/-1;text-align:center;padding:30px"><div class="spinner" style="margin:0 auto 10px"></div><p class="muted" style="margin:0">Loading cloud files…</p></div>
            </div>
          `}
        </section>
      </div>
    </div>
  `;

  if (!cfg.configured) return;

  const paintCloudFiles = async () => {
    const host = document.getElementById("vaultFilesHost");
    if (!host) return;
    try {
      const files = await listSupabaseFiles(ownerPrefix);
      if (!files.length) {
        host.innerHTML = `<div class="center-card" style="grid-column:1/-1;margin:0"><strong>No cloud files yet</strong><p class="muted">Upload a document on the left to sync it across your devices.</p></div>`;
        return;
      }
      host.innerHTML = files.map((f) => {
        const ext = (f.name.split(".").pop() || "FILE").slice(0, 4);
        return `
          <div class="glass-card vault-file-card">
            <div style="display:flex;gap:10px;align-items:center">
              <div class="vault-file-icon">${esc(ext)}</div>
              <div style="flex:1;min-width:0">
                <strong style="display:block;font-size:13.5px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">${esc(f.name)}</strong>
                <span class="mono-tag">${esc(fmtSize(f.size))}</span>
              </div>
            </div>
            <div style="display:flex;gap:6px;flex-wrap:wrap;margin-top:auto">
              <a class="btn btn-secondary btn-sm" href="${esc(f.publicUrl)}" target="_blank" rel="noopener" style="flex:1">Open</a>
              <button class="btn btn-outline btn-sm" type="button" data-copy-url="${esc(f.publicUrl)}">Copy Link</button>
              <button class="btn btn-danger btn-sm" type="button" data-del-path="${esc(f.path)}">Delete</button>
            </div>
          </div>
        `;
      }).join("");

      host.querySelectorAll("[data-copy-url]").forEach((btn) => {
        btn.addEventListener("click", () => {
          navigator.clipboard?.writeText(btn.getAttribute("data-copy-url") || "");
          toast("Cloud link copied!");
        });
      });
      host.querySelectorAll("[data-del-path]").forEach((btn) => {
        btn.addEventListener("click", async () => {
          const path = btn.getAttribute("data-del-path") || "";
          if (!path || !window.confirm("Delete this file from Supabase Storage?")) return;
          try {
            await deleteSupabaseFile(path);
            toast("Deleted from cloud.");
            paintCloudFiles();
          } catch (err) {
            toast(err?.message || "Delete failed.");
          }
        });
      });
    } catch (err) {
      host.innerHTML = `<div class="glass-card" style="grid-column:1/-1"><strong>Could not load files</strong><p class="muted" style="margin:6px 0 0">${esc(err?.message || "Check your Supabase bucket permissions.")}</p></div>`;
    }
  };

  document.getElementById("vaultRefreshBtn")?.addEventListener("click", paintCloudFiles);
  document.getElementById("vaultFileInput")?.addEventListener("change", async (e) => {
    const picked = Array.from(e.target.files || []);
    if (!picked.length) return;
    const status = document.getElementById("vaultUploadStatus");
    for (let i = 0; i < picked.length; i += 1) {
      const file = picked[i];
      if (status) status.textContent = `Uploading ${i + 1}/${picked.length}: ${file.name}…`;
      try {
        await uploadSupabaseFile(file, ownerPrefix);
      } catch (err) {
        toast(err?.message || `Failed to upload ${file.name}`);
      }
    }
    if (status) status.textContent = `Uploaded ${picked.length} file${picked.length === 1 ? "" : "s"}!`;
    e.target.value = "";
    paintCloudFiles();
  });

  paintCloudFiles();
}

function render() {
  destroyMap();
  clearOrderWatchers();
  stopLanMonitor();
  closeChatModal();

  const path = window.location.pathname || "/";
  const isOrders = path === "/orders";
  const isFiles = path === "/files";
  document.querySelectorAll(".nav-link, .dock-item").forEach((el) => {
    const target = el.getAttribute("data-nav");
    el.classList.toggle(
      "active",
      (target === "/orders" && isOrders) ||
        (target === "/files" && isFiles) ||
        (target === "/" && !isOrders && !isFiles)
    );
  });

  if (isOrders) {
    renderOrders();
  } else if (isFiles) {
    renderCloudFiles();
  } else if (path.startsWith("/shop/")) {
    const code = decodeURIComponent(path.replace(/^\/shop\//, "").split("/")[0] || "");
    renderShopDetail(code);
  } else {
    renderHome();
  }
}

async function bootstrap() {
  capturePendingShopFromUrl();

  // Check immediately if served directly by a Print Easy Shop Wi-Fi server
  try {
    const res = await fetchWithTimeout("/api/shop", { cache: "no-store" }, 1100);
    if (res.ok) {
      const ct = res.headers.get("content-type") || "";
      if (ct.includes("application/json")) {
        const data = await res.json();
        if (data && data.lanMode === true && data.name) {
          isDirectLanHost = true;
          directLanShop = data;
          detectedLanUrl = window.location.origin;
          shopsCache = [data];
          shopsLoaded = true;
          setConnectionIndicator("lan", "Shop Wi-Fi · 0 data");
          if (authBtn) authBtn.style.display = "none";
          if (authBtnSide) authBtnSide.style.display = "none";
          render();
          return;
        }
      }
    }
  } catch {
    // Not on direct LAN host — fall through to Online mode
  }

  setConnectionIndicator("online", "Online Mode");
  try {
    await initFirebaseIfOnline();
  } catch {
    appEl.innerHTML = `<div class="center-card"><strong>Could not connect online</strong><p class="muted">Check your internet connection or connect to a shop's Wi-Fi to print offline.</p></div>`;
  }
}

bootstrap();
