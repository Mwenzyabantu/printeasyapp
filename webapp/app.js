import { initializeApp } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js";
import {
  getAuth,
  GoogleAuthProvider,
  onAuthStateChanged,
  signInWithPopup,
  signInWithRedirect,
  signOut,
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js";
import {
  collection,
  doc,
  getDocs,
  getFirestore,
  onSnapshot,
  serverTimestamp,
  setDoc,
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";

// Public Firebase web configuration matching app/google-services.json
const FIREBASE_CONFIG = {
  apiKey: "AIzaSyB-0CeTOvYXvkUcaeNzjQr7SjMHJLucBg4",
  authDomain: "gen-lang-client-0139158060.firebaseapp.com",
  projectId: "gen-lang-client-0139158060",
  storageBucket: "gen-lang-client-0139158060.firebasestorage.app",
  messagingSenderId: "263730595441",
  appId: "1:263730595441:web:printeasy-connect",
};

const DATABASE_ID = "ai-studio-android-printeas-f0bf146f-ff33-4152-87fc-f304d9610916";
const RECENT_ORDERS_KEY = "printeasy_remote_orders_v1";

const app = initializeApp(FIREBASE_CONFIG);
const auth = getAuth(app);
const db = getFirestore(app, DATABASE_ID);
const googleProvider = new GoogleAuthProvider();

const appEl = document.getElementById("app");
const authBtn = document.getElementById("authBtn");
const toastEl = document.getElementById("toast");

let currentUser = null;
let shopsCache = [];
let shopsLoaded = false;
let userCoords = null;
let searchQuery = "";
let showMap = false;
let activeMapLayer = "street";
let leafletMap = null;
let orderUnsubs = [];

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

function fmtDist(km) {
  if (km == null || !Number.isFinite(km)) return "";
  return km < 1 ? `${Math.round(km * 1000)} m` : `${km < 10 ? km.toFixed(1) : Math.round(km)} km`;
}

function fmtMoney(v) {
  return `K${Number(v || 0).toFixed(2)}`;
}

function computeLiveStatus(shop) {
  const key = (shop.status || "active").toLowerCase();
  if (key === "closed") return { cls: "closed", label: "Shop closed" };
  if (key === "paused") return { cls: "lunch", label: "Paused" };
  try {
    if (shop.operatingHoursJson) {
      const oh = JSON.parse(shop.operatingHoursJson);
      const now = new Date();
      const day = now.getDay(); // 0=Sun..6=Sat
      const dayKeys = ["sun", "mon", "tue", "wed", "thu", "fri", "sat"];
      const schedule = oh.days?.[dayKeys[day]] || oh[dayKeys[day]];
      const minsNow = now.getHours() * 60 + now.getMinutes();
      const toMins = (t) => {
        if (!t || typeof t !== "string" || !t.includes(":")) return null;
        const [h, m] = t.split(":").map(Number);
        return Number.isFinite(h) && Number.isFinite(m) ? h * 60 + m : null;
      };
      if (schedule) {
        if (schedule.closed === true) return { cls: "closed", label: "Closed today" };
        const openM = toMins(schedule.open);
        const closeM = toMins(schedule.close);
        if (openM != null && closeM != null && (minsNow < openM || minsNow >= closeM)) {
          return { cls: "closed", label: "Shop closed" };
        }
        const lunchStart = toMins(schedule.lunchStart || oh.lunchStart);
        const lunchEnd = toMins(schedule.lunchEnd || oh.lunchEnd);
        if (lunchStart != null && lunchEnd != null && minsNow >= lunchStart && minsNow < lunchEnd) {
          return { cls: "lunch", label: `On lunch · back ${schedule.lunchEnd || oh.lunchEnd}` };
        }
      }
    }
  } catch {
    // Fallback to status flag
  }
  return { cls: "open", label: "Shop open" };
}

function parseServices(shop) {
  const rows = [
    { name: "Black & White Printing (A4)", price: `${fmtMoney(shop.priceBw)} / page` },
    { name: "Color Printing (A4)", price: `${fmtMoney(shop.priceColor)} / page` },
  ];
  try {
    if (shop.capabilitiesJson) {
      const caps = JSON.parse(shop.capabilitiesJson);
      if (Array.isArray(caps)) {
        caps.forEach((c) => {
          if (c && c.enabled !== false && c.name) {
            rows.push({
              name: String(c.name),
              price: c.price != null ? fmtMoney(c.price) : "Ask shop",
            });
          }
        });
      }
    }
    if (shop.customCapabilitiesJson) {
      const custom = JSON.parse(shop.customCapabilitiesJson);
      if (Array.isArray(custom)) {
        custom.forEach((c) => {
          if (c && c.name) {
            rows.push({
              name: String(c.name),
              price: c.price != null ? fmtMoney(c.price) : "Ask shop",
            });
          }
        });
      }
    }
  } catch {
    // Fallback to standard finishing rates
  }
  if (rows.length === 2) {
    if (shop.staplePrice > 0) rows.push({ name: "Stapling", price: fmtMoney(shop.staplePrice) });
    if (shop.bindingPrice > 0) rows.push({ name: "Spiral Binding", price: fmtMoney(shop.bindingPrice) });
    if (shop.laminationPrice > 0) rows.push({ name: "Lamination", price: fmtMoney(shop.laminationPrice) });
    if (shop.holePunchPrice > 0) rows.push({ name: "Hole Punching", price: fmtMoney(shop.holePunchPrice) });
  }
  return rows;
}

function logoHtml(shop) {
  if (shop.logoBase64 && shop.logoBase64.length > 20) {
    const safeSrc = `data:image/jpeg;base64,${shop.logoBase64.replace(/[^A-Za-z0-9+/=]/g, "")}`;
    return `<div class="shop-logo"><img src="${safeSrc}" alt="${esc(shop.name)} logo" /></div>`;
  }
  const initial = (shop.name || "P").trim().charAt(0).toUpperCase();
  return `<div class="shop-logo">${esc(initial)}</div>`;
}

function getSavedOrderRefs() {
  try {
    return JSON.parse(localStorage.getItem(RECENT_ORDERS_KEY) || "[]");
  } catch {
    return [];
  }
}

function saveOrderRef(ref) {
  const list = getSavedOrderRefs().filter((x) => x.orderId !== ref.orderId);
  list.unshift(ref);
  localStorage.setItem(RECENT_ORDERS_KEY, JSON.stringify(list.slice(0, 40)));
}

function clearOrderListeners() {
  orderUnsubs.forEach((u) => {
    try { u(); } catch {}
  });
  orderUnsubs = [];
}

function destroyMap() {
  if (leafletMap) {
    try { leafletMap.remove(); } catch {}
    leafletMap = null;
  }
}

function navigate(path) {
  window.history.pushState({}, "", path);
  render();
}

window.addEventListener("popstate", () => render());
document.addEventListener("click", (e) => {
  const link = e.target.closest("a[data-nav]");
  if (!link) return;
  const href = link.getAttribute("data-nav");
  if (href && href.startsWith("/")) {
    e.preventDefault();
    navigate(href);
  }
});

authBtn.addEventListener("click", async () => {
  if (currentUser) {
    await signOut(auth);
    toast("Signed out");
    return;
  }
  try {
    await signInWithPopup(auth, googleProvider);
  } catch (err) {
    if (err?.code === "auth/popup-blocked") {
      await signInWithRedirect(auth, googleProvider);
    } else {
      toast(err?.message || "Could not sign in with Google.");
    }
  }
});

onAuthStateChanged(auth, async (user) => {
  currentUser = user;
  if (user) {
    const label = (user.displayName || user.email || "Account").split(" ")[0];
    authBtn.textContent = `${label} · Out`;
    authBtn.classList.add("signed-in");
    await loadShops();
  } else {
    authBtn.textContent = "Sign in";
    authBtn.classList.remove("signed-in");
    shopsLoaded = false;
    shopsCache = [];
  }
  render();
});

async function loadShops() {
  if (!currentUser) return;
  try {
    const snap = await getDocs(collection(db, "public_shops"));
    shopsCache = snap.docs
      .map((d) => ({ id: d.id, ...d.data() }))
      .filter((s) => s.name && s.shopCode);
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
    () => toast("Could not get GPS location. Allow location permission and try again."),
    { enableHighAccuracy: true, timeout: 8000, maximumAge: 15000 }
  );
}

function getFilteredShops() {
  const q = searchQuery.trim().toLowerCase();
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
        userCoords && Number.isFinite(s.latitude) && Number.isFinite(s.longitude)
          ? haversineKm(userCoords.lat, userCoords.lng, s.latitude, s.longitude)
          : null,
    }));
  if (userCoords) list.sort((a, b) => (a.dist ?? 1e9) - (b.dist ?? 1e9));
  return list;
}

function renderSignInGate(message) {
  appEl.innerHTML = `
    <div class="center-card">
      <div class="brand-icon" style="width:52px;height:52px;border-radius:16px">
        <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2">
          <path d="M6 9V2h12v7" />
          <path d="M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2" />
          <rect x="6" y="14" width="12" height="8" rx="1" />
        </svg>
      </div>
      <h2 style="margin:4px 0 0">Print Easy Online</h2>
      <p class="muted" style="max-width:420px;margin:0">${esc(message)}</p>
      <button id="gateSignIn" class="btn btn-primary" type="button" style="margin-top:8px">Continue with Google</button>
    </div>
  `;
  document.getElementById("gateSignIn").addEventListener("click", () => authBtn.click());
}

function renderHome() {
  if (!currentUser) {
    renderSignInGate("Sign in with Google to browse nearby print shops, view live prices, and send remote print orders from any browser—no shop Wi-Fi required.");
    return;
  }
  if (!shopsLoaded) {
    appEl.innerHTML = `<div class="center-card"><div class="spinner"></div><p class="muted">Loading print shops...</p></div>`;
    return;
  }

  const items = getFilteredShops();
  appEl.innerHTML = `
    <section class="hero">
      <h1>Print from anywhere</h1>
      <p>Pick a shop, check live rates &amp; open hours, and send your print order online with a 4-digit pickup code.</p>
    </section>

    <div class="toolbar">
      <input id="searchInput" class="search-input" type="search" placeholder="Search shop name, code, or landmark..." value="${esc(searchQuery)}" />
      <button id="gpsBtn" class="btn btn-outline" type="button">${userCoords ? "Near Me ✓" : "Near Me"}</button>
      <button id="mapToggleBtn" class="btn ${showMap ? "btn-primary" : "btn-secondary"}" type="button">${showMap ? "Hide Map" : "Show Map"}</button>
    </div>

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

    ${items.length === 0
      ? `<div class="center-card"><strong>No matching shops found</strong><p class="muted">Try clearing your search or refreshing the page.</p></div>`
      : `<div class="grid">
          ${items.map(({ shop, dist }) => {
            const st = computeLiveStatus(shop);
            const loc = shop.location || shop.landmarkDirections || "Location pinned on map";
            return `
              <a class="card shop-card" href="/shop/${encodeURIComponent(shop.shopCode)}" data-nav="/shop/${encodeURIComponent(shop.shopCode)}">
                ${logoHtml(shop)}
                <div class="shop-meta">
                  <div class="shop-meta-top">
                    <h3>${esc(shop.name)}</h3>
                    ${dist != null ? `<span class="dist-badge">${esc(fmtDist(dist))}</span>` : ""}
                  </div>
                  <p>${esc(loc)}</p>
                  <span class="status-row"><span class="dot ${st.cls}"></span>${esc(st.label)}</span>
                </div>
              </a>
            `;
          }).join("")}
        </div>`
    }
  `;

  document.getElementById("searchInput").addEventListener("input", (e) => {
    searchQuery = e.target.value;
    renderHome();
  });
  document.getElementById("gpsBtn").addEventListener("click", requestGps);
  document.getElementById("mapToggleBtn").addEventListener("click", () => {
    showMap = !showMap;
    renderHome();
  });

  if (showMap && window.L) {
    initMap(items);
    appEl.querySelectorAll("[data-layer]").forEach((btn) => {
      btn.addEventListener("click", () => {
        activeMapLayer = btn.dataset.layer;
        renderHome();
      });
    });
  }
}

function initMap(items) {
  destroyMap();
  const center = userCoords
    ? [userCoords.lat, userCoords.lng]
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
  L.tileLayer(tileUrl, { maxZoom: 19, attribution: "© Esri, OpenStreetMap contributors" }).addTo(leafletMap);

  if (userCoords) {
    L.circleMarker([userCoords.lat, userCoords.lng], {
      radius: 8,
      color: "#fff",
      weight: 3,
      fillColor: "#1A73E8",
      fillOpacity: 1,
    }).addTo(leafletMap).bindPopup("You are here");
  }

  items.forEach(({ shop }) => {
    if (!Number.isFinite(shop.latitude) || !Number.isFinite(shop.longitude)) return;
    const marker = L.marker([shop.latitude, shop.longitude]).addTo(leafletMap);
    marker.bindPopup(`
      <strong>${esc(shop.name)}</strong><br/>
      <small>${esc(shop.location || shop.landmarkDirections || "")}</small><br/>
      <a href="/shop/${encodeURIComponent(shop.shopCode)}" data-nav="/shop/${encodeURIComponent(shop.shopCode)}">Open shop &amp; print →</a>
    `);
  });
}

async function estimatePdfPages(file) {
  if (!file || !file.name.toLowerCase().endsWith(".pdf")) return null;
  try {
    const buf = await file.arrayBuffer();
    const text = new TextDecoder("latin1").decode(buf);
    const matches = text.match(/\/Type\s*\/Page\b/g);
    return matches && matches.length > 0 ? matches.length : null;
  } catch {
    return null;
  }
}

function renderShopDetail(shopCode) {
  if (!currentUser) {
    renderSignInGate("Sign in with Google to view this print shop and send an online print order.");
    return;
  }
  if (!shopsLoaded) {
    appEl.innerHTML = `<div class="center-card"><div class="spinner"></div><p class="muted">Loading shop...</p></div>`;
    return;
  }

  const shop = shopsCache.find((s) => (s.shopCode || "").toLowerCase() === shopCode.toLowerCase() || s.id === shopCode);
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
  const payments = [
    shop.acceptsCash ? ["cash", "Cash"] : null,
    shop.acceptsMtn ? ["mtn_momo", "MTN MoMo"] : null,
    shop.acceptsAirtel ? ["airtel_money", "Airtel Money"] : null,
    shop.acceptsZamtel ? ["zamtel_money", "Zamtel"] : null,
  ].filter(Boolean);
  if (payments.length === 0) payments.push(["cash", "Cash"]);

  appEl.innerHTML = `
    <a class="back-link" href="/" data-nav="/">← All print shops</a>

    <div class="card">
      <div style="display:flex;gap:14px;align-items:center">
        ${logoHtml(shop)}
        <div style="flex:1;min-width:0">
          <h2 style="margin:0;font-size:20px">${esc(shop.name)}</h2>
          <div class="status-row">
            <span>${esc(shop.openingHours || "Operating hours not set")}</span>
            <span>·</span>
            <span class="dot ${st.cls}"></span>
            <span>${esc(st.label)}</span>
          </div>
        </div>
      </div>
      ${shop.description ? `<p class="muted" style="margin:12px 0 0">${esc(shop.description)}</p>` : ""}
      <p class="muted" style="margin:10px 0 12px">📍 ${esc(shop.location || shop.landmarkDirections || "Location pinned on map")}</p>
      <div class="chips">
        ${shop.phone ? `<a class="btn btn-outline" style="min-height:40px" href="tel:${esc(shop.phone)}">Call</a>` : ""}
        <a class="btn btn-outline" style="min-height:40px" target="_blank" rel="noopener" href="https://maps.google.com/?q=${encodeURIComponent(shop.latitude)},${encodeURIComponent(shop.longitude)}">Directions</a>
      </div>

      <h3 class="section-title">Services &amp; Rates</h3>
      <div class="rate-list">
        ${services.map((r) => `<div class="rate-row"><span>${esc(r.name)}</span><strong>${esc(r.price)}</strong></div>`).join("")}
      </div>

      <h3 class="section-title">Payment Methods</h3>
      <div class="chips">
        ${payments.map(([, label]) => `<span class="chip">${esc(label)}</span>`).join("")}
      </div>
    </div>

    <div id="orderSection" class="card" style="margin-top:14px">
      <h3 style="margin:0 0 4px">Send Remote Print Order</h3>
      <p class="muted" style="margin:0 0 14px">Not on the shop's Wi-Fi? Place your order online here and get a 4-digit pickup code instantly.</p>

      <form id="orderForm">
        <div class="field">
          <label for="docFile">Attach Document (auto-detects name &amp; PDF pages)</label>
          <input id="docFile" type="file" accept=".pdf,.doc,.docx,.jpg,.jpeg,.png" />
        </div>

        <div class="field">
          <label for="fileName">Document Name</label>
          <input id="fileName" type="text" required placeholder="e.g. Assignment.pdf" />
        </div>

        <div class="form-grid">
          <div class="field">
            <label for="bwPages">B&amp;W Pages</label>
            <input id="bwPages" type="number" min="0" value="1" />
          </div>
          <div class="field">
            <label for="colorPages">Color Pages</label>
            <input id="colorPages" type="number" min="0" value="0" />
          </div>
          <div class="field">
            <label for="copies">Copies</label>
            <input id="copies" type="number" min="1" value="1" />
          </div>
        </div>

        <div class="field">
          <label>Finishing</label>
          <div class="chips">
            <button type="button" class="chip selectable" data-finish="staple">Stapling (+${esc(fmtMoney(shop.staplePrice || 0))})</button>
            <button type="button" class="chip selectable" data-finish="binding">Binding (+${esc(fmtMoney(shop.bindingPrice || 0))})</button>
            <button type="button" class="chip selectable" data-finish="lamination">Lamination (+${esc(fmtMoney(shop.laminationPrice || 0))})</button>
          </div>
        </div>

        <div class="form-grid">
          <div class="field">
            <label for="deliveryMethod">Fulfillment</label>
            <select id="deliveryMethod">
              <option value="pickup">Shop Pickup</option>
              ${shop.deliveryAvailable ? `<option value="delivery">Delivery</option>` : ""}
            </select>
          </div>
          <div class="field">
            <label for="paymentMethod">Payment Method</label>
            <select id="paymentMethod">
              ${payments.map(([k, l]) => `<option value="${esc(k)}">${esc(l)}</option>`).join("")}
            </select>
          </div>
        </div>

        <div id="deliveryAddressWrap" class="field" style="display:none">
          <label for="deliveryAddress">Delivery Location / Directions</label>
          <input id="deliveryAddress" type="text" placeholder="e.g. CBU Hostel Block A Room 12" />
        </div>

        <div class="form-grid">
          <div class="field">
            <label for="customerName">Your Name</label>
            <input id="customerName" type="text" required value="${esc(currentUser.displayName || "")}" />
          </div>
          <div class="field">
            <label for="customerPhone">Phone (optional)</label>
            <input id="customerPhone" type="tel" placeholder="097..." />
          </div>
        </div>

        <div class="field">
          <label for="note">Instructions for shop (optional)</label>
          <textarea id="note" rows="2" placeholder="Double-sided, print pages 1–5 only, etc."></textarea>
        </div>

        <div class="total-bar">
          <div>
            <div style="font-size:12px;font-weight:700;color:var(--muted)">Estimated Total</div>
            <div id="finishingHint" class="muted">No finishing selected</div>
          </div>
          <strong id="estTotal">${fmtMoney(shop.priceBw || 0)}</strong>
        </div>

        <button id="submitOrderBtn" class="btn btn-primary" style="width:100%" type="submit">Submit Print Order</button>
      </form>
    </div>
  `;

  const finishing = { staple: false, binding: false, lamination: false };
  const bwEl = document.getElementById("bwPages");
  const colorEl = document.getElementById("colorPages");
  const copiesEl = document.getElementById("copies");
  const fileEl = document.getElementById("docFile");
  const fileNameEl = document.getElementById("fileName");
  const deliveryEl = document.getElementById("deliveryMethod");
  const addrWrap = document.getElementById("deliveryAddressWrap");
  const totalEl = document.getElementById("estTotal");
  const hintEl = document.getElementById("finishingHint");

  function calcTotal() {
    const bw = Math.max(0, Number(bwEl.value) || 0);
    const color = Math.max(0, Number(colorEl.value) || 0);
    const copies = Math.max(1, Number(copiesEl.value) || 1);
    const printCost = ((bw * Number(shop.priceBw || 0)) + (color * Number(shop.priceColor || 0))) * copies;
    const finCost =
      (finishing.staple ? Number(shop.staplePrice || 0) : 0) +
      (finishing.binding ? Number(shop.bindingPrice || 0) : 0) +
      (finishing.lamination ? Number(shop.laminationPrice || 0) : 0);
    const parts = [];
    if (finishing.staple) parts.push("Stapling");
    if (finishing.binding) parts.push("Binding");
    if (finishing.lamination) parts.push("Lamination");
    hintEl.textContent = parts.length ? parts.join(", ") : "No finishing selected";
    totalEl.textContent = fmtMoney(printCost + finCost);
    return { bw, color, copies, finishingSummary: parts.join(", "), total: Math.round((printCost + finCost) * 100) / 100 };
  }

  [bwEl, colorEl, copiesEl].forEach((el) => el.addEventListener("input", calcTotal));
  deliveryEl.addEventListener("change", () => {
    addrWrap.style.display = deliveryEl.value === "delivery" ? "flex" : "none";
  });

  appEl.querySelectorAll("[data-finish]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const k = btn.dataset.finish;
      finishing[k] = !finishing[k];
      btn.classList.toggle("selected", finishing[k]);
      calcTotal();
    });
  });

  fileEl.addEventListener("change", async () => {
    const file = fileEl.files?.[0];
    if (!file) return;
    if (!fileNameEl.value.trim()) fileNameEl.value = file.name;
    const pages = await estimatePdfPages(file);
    if (pages && pages > 0) {
      bwEl.value = String(pages);
      colorEl.value = "0";
      toast(`Detected ${pages} page${pages === 1 ? "" : "s"} in PDF`);
      calcTotal();
    }
  });

  calcTotal();

  document.getElementById("orderForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const btn = document.getElementById("submitOrderBtn");
    const calc = calcTotal();
    if (calc.bw + calc.color <= 0) {
      toast("Enter at least 1 B&W or color page.");
      return;
    }
    btn.disabled = true;
    btn.textContent = "Sending order...";

    const pickupCode = String(Math.floor(1000 + Math.random() * 9000));
    const orderId = `web_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
    const fileName = fileNameEl.value.trim().slice(0, 240);
    const customerName = document.getElementById("customerName").value.trim().slice(0, 120) || "Web Customer";
    const customerPhone = document.getElementById("customerPhone").value.trim().slice(0, 40);
    const deliveryMethod = deliveryEl.value;
    const deliveryAddress = document.getElementById("deliveryAddress").value.trim().slice(0, 240);
    const paymentMethod = document.getElementById("paymentMethod").value;
    const note = document.getElementById("note").value.trim().slice(0, 500);

    try {
      await setDoc(doc(db, "public_shops", shop.id, "remote_orders", orderId), {
        shopId: shop.id,
        shopCode: shop.shopCode,
        shopName: shop.name,
        customerUid: currentUser.uid,
        customerName,
        customerPhone,
        fileName,
        bwPages: calc.bw,
        colorPages: calc.color,
        copies: calc.copies,
        finishingSummary: calc.finishingSummary,
        deliveryMethod,
        deliveryAddress,
        paymentMethod,
        paymentStatus: "unpaid",
        note,
        folderTag: "",
        total: calc.total,
        pickupCode,
        status: "requested",
        source: "web",
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });

      saveOrderRef({ shopId: shop.id, shopName: shop.name, orderId, pickupCode, fileName, total: calc.total });

      const cleanWa = (shop.whatsapp || shop.phone || "").replace(/[^\d]/g, "");
      const waText = encodeURIComponent(
        `Hi ${shop.name}, I just sent a Print Easy order!\nPickup Code: ${pickupCode}\nFile: ${fileName}\nPages: ${calc.bw} B&W, ${calc.color} Color x${calc.copies}\nEst. Total: ${fmtMoney(calc.total)}`
      );

      document.getElementById("orderSection").innerHTML = `
        <div class="pickup-box">
          <div style="font-weight:700;color:#15803d">Order Sent to ${esc(shop.name)}!</div>
          <div class="pickup-code">${esc(pickupCode)}</div>
          <p class="muted" style="margin:0 0 14px">Save this 4-digit pickup code. The shop owner receives your order live in Print Easy.</p>
          <div style="display:flex;flex-wrap:wrap;gap:8px;justify-content:center">
            ${cleanWa ? `<a class="btn btn-whatsapp" target="_blank" rel="noopener" href="https://wa.me/${cleanWa}?text=${waText}">Send File on WhatsApp</a>` : ""}
            <a class="btn btn-primary" href="/orders" data-nav="/orders">Track Order Live</a>
          </div>
        </div>
      `;
    } catch (err) {
      toast(err?.message || "Failed to send order. Please try again.");
      btn.disabled = false;
      btn.textContent = "Submit Print Order";
    }
  });
}

function renderOrders() {
  clearOrderListeners();
  if (!currentUser) {
    renderSignInGate("Sign in with Google to track your online print orders in real time.");
    return;
  }

  const refs = getSavedOrderRefs();
  appEl.innerHTML = `
    <a class="back-link" href="/" data-nav="/">← Browse shops</a>
    <h2 style="margin:0 0 4px">Track Orders</h2>
    <p class="muted" style="margin:0 0 16px">Live updates straight from the print shop counter.</p>
    <div id="ordersList" class="grid">
      ${refs.length === 0
        ? `<div class="center-card" style="grid-column:1/-1"><strong>No online orders yet</strong><p class="muted">Orders you submit from this browser will update live here.</p><a class="btn btn-primary" href="/" data-nav="/">Find a Shop</a></div>`
        : refs.map((r) => `
          <div class="card" id="order-card-${esc(r.orderId)}">
            <div class="shop-meta-top">
              <strong>${esc(r.fileName)}</strong>
              <span class="dist-badge">${esc(r.pickupCode)}</span>
            </div>
            <p class="muted" style="margin:6px 0">${esc(r.shopName)} · ${esc(fmtMoney(r.total))}</p>
            <span class="chip" id="order-status-${esc(r.orderId)}">Checking live status...</span>
          </div>
        `).join("")
      }
    </div>
  `;

  refs.forEach((r) => {
    const unsub = onSnapshot(
      doc(db, "public_shops", r.shopId, "remote_orders", r.orderId),
      (snap) => {
        const badge = document.getElementById(`order-status-${r.orderId}`);
        if (!badge) return;
        if (!snap.exists()) {
          badge.textContent = "Removed or unavailable";
          return;
        }
        const d = snap.data();
        const label = (d.status || "requested").replace(/_/g, " ").replace(/\b\w/g, (c) => c.toUpperCase());
        badge.textContent = d.folderTag ? `${label} · Shelf ${d.folderTag}` : label;
      },
      () => {
        const badge = document.getElementById(`order-status-${r.orderId}`);
        if (badge) badge.textContent = "Sign in as the order owner to view";
      }
    );
    orderUnsubs.push(unsub);
  });
}

function render() {
  destroyMap();
  clearOrderListeners();

  const path = window.location.pathname || "/";
  document.querySelectorAll(".nav-pill").forEach((el) => {
    el.classList.toggle("active", el.getAttribute("data-nav") === path);
  });

  if (path === "/orders") {
    renderOrders();
  } else if (path.startsWith("/shop/")) {
    const code = decodeURIComponent(path.replace(/^\/shop\//, "").split("/")[0] || "");
    renderShopDetail(code);
  } else {
    renderHome();
  }
}

render();
