(() => {
  const BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz";
  const VALID_GEO = /^[0-9bcdefghjkmnpqrstuvwxyz]{3,8}$/;
  const DEFAULT_RELAY = "https://ntfy.sh";
  const TOPIC_PREFIX = "kiradrop-geo-";
  const STORE_KEY = "kiradrop_geo_channels_v1";

  function encodeGeohash(lat, lon, precision = 5) {
    const len = Math.max(3, Math.min(8, precision));
    let latMin = -90, latMax = 90, lonMin = -180, lonMax = 180;
    let isEven = true, bit = 0, ch = 0, out = "";
    while (out.length < len) {
      if (isEven) {
        const mid = (lonMin + lonMax) / 2;
        if (lon >= mid) { ch |= 1 << (4 - bit); lonMin = mid; } else { lonMax = mid; }
      } else {
        const mid = (latMin + latMax) / 2;
        if (lat >= mid) { ch |= 1 << (4 - bit); latMin = mid; } else { latMax = mid; }
      }
      isEven = !isEven;
      if (bit < 4) bit++;
      else { out += BASE32[ch]; bit = 0; ch = 0; }
    }
    return out;
  }

  function normalizeHash(raw) {
    return String(raw || "").trim().toLowerCase().replace(/^#/, "").replace(/^geo_/, "")
      .split("").filter((c) => BASE32.includes(c)).join("").slice(0, 8);
  }

  function sanitizeRelay(raw) {
    const clean = String(raw || "").trim().replace(/\/+$/, "");
    return /^https:\/\//i.test(clean) && !clean.includes(" ") ? clean : DEFAULT_RELAY;
  }

  function esc(s) {
    return String(s).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;").replace(/'/g, "&#39;");
  }

  function randomFp() {
    try {
      const buf = new Uint8Array(6);
      crypto.getRandomValues(buf);
      return "w" + Array.from(buf, (b) => b.toString(16).padStart(2, "0")).join("");
    } catch (_) {
      return "w" + Date.now().toString(36);
    }
  }

  function loadStore() {
    try {
      const d = JSON.parse(localStorage.getItem(STORE_KEY) || "{}");
      return {
        relayUrl: sanitizeRelay(d.relayUrl || DEFAULT_RELAY),
        alias: String(d.alias || "Web User").slice(0, 32),
        channels: Array.isArray(d.channels) ? d.channels.map(normalizeHash).filter((h) => VALID_GEO.test(h)) : [],
        fp: String(d.fp || randomFp()),
      };
    } catch (_) {
      return { relayUrl: DEFAULT_RELAY, alias: "Web User", channels: [], fp: randomFp() };
    }
  }

  function saveStore(st) {
    try { localStorage.setItem(STORE_KEY, JSON.stringify(st)); } catch (_) {}
  }

  function initGeohashChat() {
    const chipsEl = document.getElementById("geoChips");
    const feedEl = document.getElementById("geoFeed");
    const msgInput = document.getElementById("geoMsgInput");
    const sendBtn = document.getElementById("geoSendBtn");
    const statusEl = document.getElementById("geoStatus");
    const openBtn = document.getElementById("geoOpenModalBtn");
    const modal = document.getElementById("geoModal");
    const closeBtn = document.getElementById("geoCloseModalBtn");
    const hashInput = document.getElementById("geoHashInput");
    const relayInput = document.getElementById("geoRelayInput");
    const aliasInput = document.getElementById("geoAliasInput");
    const locBtn = document.getElementById("geoUseLocBtn");
    const joinBtn = document.getElementById("geoJoinConfirmBtn");
    const precBtns = Array.from(document.querySelectorAll("[data-geo-prec]"));

    if (!chipsEl || !feedEl || !modal) return;

    const store = loadStore();
    saveStore(store);

    const sockets = new Map();
    const connStates = new Map();
    const messages = new Map();
    const seenIds = new Set();
    let activeHash = store.channels[0] || "";
    let precision = 5;

    relayInput.value = store.relayUrl;
    aliasInput.value = store.alias;

    function setGeoStatus(t, kind) {
      if (!statusEl) return;
      statusEl.textContent = t || "";
      statusEl.className = "status" + (kind ? " " + kind : "");
    }

    function render() {
      if (!store.channels.length) {
        activeHash = "";
        chipsEl.innerHTML = "";
        feedEl.innerHTML = '<div class="empty-state" style="text-align:center;margin:auto;">Tap <strong>+ Geohash</strong> to join an area channel over public HTTPS relays (connects with Android &amp; Desktop).</div>';
        return;
      }
      if (!store.channels.includes(activeHash)) activeHash = store.channels[0];
      chipsEl.innerHTML = store.channels.map((h) => {
        const st = connStates.get(h) || "OFFLINE";
        const dot = st === "CONNECTED" ? "online-dot" : (st === "CONNECTING" ? "wait-dot" : "off-dot");
        return `<span class="geo-chip" data-active="${h === activeHash}" data-geo="${esc(h)}"><span class="${dot}"></span>#${esc(h)}<button type="button" class="geo-del" data-leave="${esc(h)}" aria-label="Leave #${esc(h)}">×</button></span>`;
      }).join("");
      chipsEl.querySelectorAll("[data-geo]").forEach((el) => {
        el.addEventListener("click", () => { activeHash = el.dataset.geo; render(); });
      });
      chipsEl.querySelectorAll("[data-leave]").forEach((btn) => {
        btn.addEventListener("click", (e) => { e.stopPropagation(); leaveChannel(btn.dataset.leave); });
      });

      const list = messages.get(activeHash) || [];
      if (!list.length) {
        const st = connStates.get(activeHash) || "OFFLINE";
        feedEl.innerHTML = `<div class="empty-state" style="text-align:center;margin:auto;">Online <strong>#${esc(activeHash)}</strong> (${esc(st.toLowerCase())}). Say hello to people nearby!</div>`;
        return;
      }
      feedEl.innerHTML = list.map((m) =>
        `<div class="geo-msg${m.outgoing ? " out" : ""}"><div class="geo-msg-meta">${esc(m.from)} · ${esc(m.platform)}</div><div>${esc(m.text)}</div></div>`
      ).join("");
      feedEl.scrollTop = feedEl.scrollHeight;
    }

    function appendMsg(hash, msg) {
      if (!messages.has(hash)) messages.set(hash, []);
      const arr = messages.get(hash);
      arr.push(msg);
      if (arr.length > 100) arr.shift();
      if (hash === activeHash) render();
    }

    function connect(hash) {
      if (sockets.has(hash)) return;
      const wsBase = sanitizeRelay(store.relayUrl).replace(/^https:\/\//i, "wss://");
      const wsUrl = `${wsBase}/${TOPIC_PREFIX}${hash}/ws`;
      connStates.set(hash, "CONNECTING");
      render();
      try {
        const ws = new WebSocket(wsUrl);
        sockets.set(hash, ws);
        ws.onopen = () => { connStates.set(hash, "CONNECTED"); render(); };
        ws.onmessage = (ev) => {
          try {
            const env = JSON.parse(ev.data);
            if (env.event !== "message" || !env.message) return;
            const inner = JSON.parse(env.message);
            const id = String(inner.id || env.id || "");
            if (!id || seenIds.has(id)) return;
            seenIds.add(id);
            if (inner.fp && inner.fp === store.fp) return;
            const text = String(inner.text || "").trim();
            if (!text) return;
            appendMsg(hash, {
              id, from: String(inner.from || "Nearby").slice(0, 32),
              platform: String(inner.platform || "web"),
              text: text.slice(0, 2000), outgoing: false
            });
          } catch (_) {}
        };
        ws.onclose = () => { sockets.delete(hash); connStates.set(hash, "OFFLINE"); render(); };
        ws.onerror = () => { connStates.delete(hash); connStates.set(hash, "ERROR"); render(); };
      } catch (_) {
        connStates.set(hash, "ERROR");
        render();
      }
    }

    function joinChannel(rawHash, relayUrl, alias) {
      const h = normalizeHash(rawHash);
      if (!VALID_GEO.test(h)) {
        setGeoStatus("Enter a valid 3–8 character geohash (e.g. tdr1y or 9q8yy).", "error");
        return false;
      }
      const nextRelay = sanitizeRelay(relayUrl || store.relayUrl);
      const relayChanged = nextRelay !== store.relayUrl;
      store.relayUrl = nextRelay;
      store.alias = String(alias || store.alias || "Web User").trim().slice(0, 32) || "Web User";
      if (!store.channels.includes(h)) store.channels.push(h);
      saveStore(store);
      activeHash = h;
      if (relayChanged) {
        sockets.forEach((ws) => { try { ws.close(); } catch (_) {} });
        sockets.clear();
        store.channels.forEach(connect);
      } else {
        connect(h);
      }
      setGeoStatus(`Joined online #${h} via ${store.relayUrl}`, "ok");
      render();
      return true;
    }

    function leaveChannel(hash) {
      const ws = sockets.get(hash);
      if (ws) { try { ws.close(); } catch (_) {} sockets.delete(hash); }
      connStates.delete(hash);
      messages.delete(hash);
      store.channels = store.channels.filter((x) => x !== hash);
      saveStore(store);
      render();
    }

    async function sendMessage() {
      const text = (msgInput.value || "").trim();
      if (!activeHash) { setGeoStatus("Join a geohash channel first.", "error"); return; }
      if (!text) return;
      const id = (crypto && crypto.randomUUID) ? crypto.randomUUID() : ("w-" + Date.now() + "-" + Math.random().toString(36).slice(2, 8));
      seenIds.add(id);
      const payload = {
        v: 1, id, from: store.alias, fp: store.fp,
        platform: "web", geo: activeHash, text: text.slice(0, 2000), ts: Date.now()
      };
      appendMsg(activeHash, { id, from: store.alias, platform: "web", text: payload.text, outgoing: true });
      msgInput.value = "";
      try {
        const res = await fetch(`${sanitizeRelay(store.relayUrl)}/${TOPIC_PREFIX}${activeHash}`, {
          method: "POST", body: JSON.stringify(payload)
        });
        if (!res.ok) throw new Error(`HTTP ${res.status}`);
        setGeoStatus("");
      } catch (e) {
        setGeoStatus("Relay unreachable: " + (e.message || "offline"), "error");
      }
    }

    precBtns.forEach((btn) => {
      btn.addEventListener("click", () => {
        precision = Number(btn.dataset.geoPrec) || 5;
        precBtns.forEach((b) => b.setAttribute("aria-pressed", String(b === btn)));
        const cur = normalizeHash(hashInput.value);
        if (cur.length > precision) hashInput.value = cur.slice(0, precision);
      });
    });

    locBtn?.addEventListener("click", () => {
      if (!navigator.geolocation) {
        setGeoStatus("Geolocation unavailable in this browser. Type a geohash manually.", "error");
        return;
      }
      locBtn.disabled = true;
      navigator.geolocation.getCurrentPosition(
        (pos) => {
          hashInput.value = encodeGeohash(pos.coords.latitude, pos.coords.longitude, precision);
          locBtn.disabled = false;
        },
        () => {
          setGeoStatus("Location permission denied. Enter any geohash manually.", "error");
          locBtn.disabled = false;
        },
        { enableHighAccuracy: false, timeout: 7000 }
      );
    });

    openBtn?.addEventListener("click", () => { modal.hidden = false; hashInput.focus(); });
    closeBtn?.addEventListener("click", () => { modal.hidden = true; });
    modal.addEventListener("click", (e) => { if (e.target === modal) modal.hidden = true; });
    joinBtn?.addEventListener("click", () => {
      if (joinChannel(hashInput.value, relayInput.value, aliasInput.value)) {
        hashInput.value = "";
        modal.hidden = true;
      }
    });
    sendBtn?.addEventListener("click", sendMessage);
    msgInput?.addEventListener("keydown", (e) => { if (e.key === "Enter") sendMessage(); });

    store.channels.forEach(connect);
    render();
  }

  window.addEventListener("DOMContentLoaded", initGeohashChat);
})();
