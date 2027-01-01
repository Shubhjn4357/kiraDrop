(() => {
  const CHUNK_SIZE = 16 * 1024;
  const MAX_BUFFER = 512 * 1024;

  let pc = null;
  let dc = null;
  let bc = null;
  let incomingMeta = null;
  let incomingChunks = [];
  let incomingBytes = 0;

  function randomRoomCode() {
    const chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    let out = "";
    for (let i = 0; i < 6; i++) out += chars[Math.floor(Math.random() * chars.length)];
    return out;
  }

  function encodeDesc(desc) {
    const json = JSON.stringify({ type: desc.type, sdp: desc.sdp });
    const bytes = new TextEncoder().encode(json);
    let bin = "";
    for (let i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
    return btoa(bin);
  }

  function decodeDesc(code) {
    const bin = atob(code.trim());
    const bytes = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
    const parsed = JSON.parse(new TextDecoder().decode(bytes));
    if (!parsed || !parsed.type || !parsed.sdp) throw new Error("Invalid session code");
    return new RTCSessionDescription(parsed);
  }

  function waitForIceComplete(peer) {
    if (peer.iceGatheringState === "complete") return Promise.resolve();
    return new Promise((resolve) => {
      const timer = setTimeout(resolve, 2600);
      peer.addEventListener("icegatheringstatechange", () => {
        if (peer.iceGatheringState === "complete") {
          clearTimeout(timer);
          resolve();
        }
      });
    });
  }

  function sanitizeFileName(name) {
    return String(name || "received_file").replace(/[\\/:*?"<>|]/g, "_").slice(0, 120);
  }

  const ICE_CONFIG = {
    iceServers: [
      { urls: "stun:stun.l.google.com:19302" },
      { urls: "stun:stun.cloudflare.com:3478" },
    ],
  };
  const SIGNAL_RELAY = "https://ntfy.sh";

  async function relayTopic(room) {
    const clean = String(room || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
    try {
      const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(`kiradrop-p2p-sig-v2:${clean}`));
      const hex = Array.from(new Uint8Array(buf)).slice(0, 10).map((b) => b.toString(16).padStart(2, "0")).join("");
      return `kiradrop-p2p-${hex}`;
    } catch (_) {
      return `kiradrop-p2p-room-${clean.toLowerCase()}`;
    }
  }

  function resetPeerBase() {
    try { if (dc) dc.close(); } catch (_) {}
    try { if (pc) pc.close(); } catch (_) {}
    dc = null;
    return new RTCPeerConnection(ICE_CONFIG);
  }

  function initWebRtcDrop() {
    const statusEl = document.getElementById("rtcStatus");
    const createBtn = document.getElementById("rtcCreateOfferBtn");
    const acceptOfferBtn = document.getElementById("rtcAcceptOfferBtn");
    const applyAnswerBtn = document.getElementById("rtcApplyAnswerBtn");
    const localCodeEl = document.getElementById("rtcLocalCode");
    const remoteCodeEl = document.getElementById("rtcRemoteCode");
    const copyCodeBtn = document.getElementById("rtcCopyCodeBtn");
    const fileInput = document.getElementById("rtcFileInput");
    const mediaInput = document.getElementById("rtcMediaInput");
    const folderInput = document.getElementById("rtcFolderInput");
    const dropzoneEl = document.getElementById("rtcDropzone");
    const queueWrapEl = document.getElementById("rtcQueueWrap");
    const queueListEl = document.getElementById("rtcQueueList");
    const queueSummaryEl = document.getElementById("rtcQueueSummary");
    const clearQueueBtn = document.getElementById("rtcClearQueueBtn");
    const noteToggleBtn = document.getElementById("rtcTileText");
    const noteBoxEl = document.getElementById("rtcNoteBox");
    const noteTextEl = document.getElementById("rtcNoteText");
    const noteAddBtn = document.getElementById("rtcNoteAddBtn");
    const noteCancelBtn = document.getElementById("rtcNoteCancelBtn");
    const cancelSendBtn = document.getElementById("rtcCancelSendBtn");
    const sendBtn = document.getElementById("rtcSendBtn");
    const progressEl = document.getElementById("rtcProgress");
    const receivedListEl = document.getElementById("rtcReceivedList");
    const roomInput = document.getElementById("rtcRoomInput");
    const roomHostBtn = document.getElementById("rtcRoomHostBtn");
    const roomJoinBtn = document.getElementById("rtcRoomJoinBtn");
    const newRoomBtn = document.getElementById("rtcNewRoomBtn");
    const rtcQrBox = document.getElementById("rtcQrBox");
    const rtcShareLink = document.getElementById("rtcShareLink");
    const rtcCopyLinkBtn = document.getElementById("rtcCopyLinkBtn");

    let queuedFiles = [];
    let cancelSendFlag = false;
    let activeRelayEs = null;

    if (!statusEl || !roomInput) return;

    function closeRelayStream() {
      if (activeRelayEs) {
        try { activeRelayEs.close(); } catch (_) {}
        activeRelayEs = null;
      }
    }

    function fmtSize(n) {
      return n >= 1048576 ? (n / 1048576).toFixed(1) + " MB" : (n >= 1024 ? (n / 1024).toFixed(1) + " KB" : n + " B");
    }

    function updateSendEnabled() {
      if (sendBtn) sendBtn.disabled = !(dc && dc.readyState === "open" && queuedFiles.length > 0);
    }

    function renderQueue() {
      if (!queueWrapEl || !queueListEl) return;
      const total = queuedFiles.reduce((acc, f) => acc + (f.size || 0), 0);
      queueWrapEl.hidden = queuedFiles.length === 0;
      if (queueSummaryEl) queueSummaryEl.textContent = `${queuedFiles.length} item(s) · ${fmtSize(total)}`;
      queueListEl.replaceChildren();
      queuedFiles.forEach((f, idx) => {
        const row = document.createElement("div");
        row.className = "q-item";
        if (f.type && f.type.startsWith("image/")) {
          const img = document.createElement("img");
          img.className = "q-thumb";
          img.src = URL.createObjectURL(f);
          row.appendChild(img);
        } else {
          const badge = document.createElement("div");
          badge.className = "q-thumb";
          badge.textContent = (f.name.split(".").pop() || "FILE").slice(0, 4).toUpperCase();
          row.appendChild(badge);
        }
        const meta = document.createElement("div");
        meta.className = "q-meta";
        const nameEl = document.createElement("div");
        nameEl.className = "q-name";
        nameEl.textContent = f.webkitRelativePath || f.name;
        const szEl = document.createElement("div");
        szEl.className = "q-size";
        szEl.textContent = fmtSize(f.size);
        meta.appendChild(nameEl);
        meta.appendChild(szEl);
        const del = document.createElement("button");
        del.type = "button";
        del.className = "q-del";
        del.textContent = "×";
        del.setAttribute("aria-label", "Remove " + f.name);
        del.onclick = () => { queuedFiles.splice(idx, 1); renderQueue(); };
        row.appendChild(meta);
        row.appendChild(del);
        queueListEl.appendChild(row);
      });
      updateSendEnabled();
    }

    function addToQueue(files) {
      Array.from(files || []).forEach((f) => {
        const dup = queuedFiles.some((x) => x.name === f.name && x.size === f.size && x.lastModified === f.lastModified);
        if (!dup) queuedFiles.push(f);
      });
      renderQueue();
    }

    function setRtcStatus(text, kind) {
      statusEl.textContent = text;
      statusEl.className = "status" + (kind ? " " + kind : "");
    }

    function setProgress(pct) {
      if (!progressEl) return;
      progressEl.hidden = pct <= 0 && pct !== 100;
      progressEl.value = Math.max(0, Math.min(100, Math.round(pct)));
    }

    function getRelayParams() {
      const hostVal = (document.getElementById("hostInput")?.value || "").trim();
      const portVal = (document.getElementById("portInput")?.value || "53317").trim();
      const isHttps = document.getElementById("protoHttps")?.getAttribute("aria-pressed") === "true";
      if (!hostVal) return null;
      return { host: hostVal, port: portVal, tls: isHttps };
    }

    function getRelayBase() {
      const r = getRelayParams();
      if (!r) return "";
      const proto = r.tls ? "https" : "http";
      if (window.location.protocol === "https:" && proto === "http") return "";
      if (/^https?:\/\//i.test(r.host)) {
        const clean = r.host.replace(/\/+$/, "");
        if (window.location.protocol === "https:" && clean.startsWith("http://")) return "";
        return clean;
      }
      return `${proto}://${r.host}:${r.port}`;
    }

    function getCleanRoom() {
      return (roomInput.value || "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 12);
    }

    function renderRoomQr() {
      const room = getCleanRoom();
      if (!room) return;
      const isHttp = window.location.protocol === "http:" || window.location.protocol === "https:";
      const base = isHttp ? (window.location.origin + window.location.pathname) : "";
      const p = new URLSearchParams();
      p.set("mode", "p2p");
      p.set("room", room);
      const relay = getRelayParams();
      if (relay && relay.host && /^[a-zA-Z0-9.-]+$/.test(relay.host)) {
        p.set("host", relay.host);
        p.set("port", relay.port);
        if (relay.tls) p.set("tls", "1");
      }
      const shareUrl = isHttp ? `${base}?${p.toString()}` : `kiradrop://room/${room}?${p.toString()}`;
      if (rtcShareLink) rtcShareLink.textContent = shareUrl;
      if (rtcQrBox && window.KiraQR) {
        rtcQrBox.replaceChildren();
        const svg = window.KiraQR.renderSvg(shareUrl, { size: 184, label: `QR code for P2P room ${room}` });
        if (svg) rtcQrBox.appendChild(svg);
      }
      window.dispatchEvent(new CustomEvent("kiradrop:p2p-room-changed", { detail: { room, url: shareUrl } }));
    }

    function appendDownloadRow(name, blob) {
      const url = URL.createObjectURL(blob);
      const row = document.createElement("div");
      row.className = "recent-item";

      const meta = document.createElement("div");
      meta.className = "recent-meta";
      const title = document.createElement("div");
      title.className = "recent-addr";
      title.textContent = sanitizeFileName(name);
      const size = document.createElement("div");
      size.className = "recent-time";
      size.textContent = `${fmtSize(blob.size)} · received via WebRTC`;
      meta.appendChild(title);
      meta.appendChild(size);

      const link = document.createElement("a");
      link.href = url;
      link.download = sanitizeFileName(name);
      link.className = "secondary-btn small";
      link.style.textDecoration = "none";
      link.textContent = "Save";

      row.appendChild(meta);
      row.appendChild(link);
      const empty = receivedListEl.querySelector(".empty-state");
      if (empty) empty.remove();
      receivedListEl.prepend(row);
      return url;
    }

    function bindChannel(channel) {
      dc = channel;
      dc.binaryType = "arraybuffer";
      dc.bufferedAmountLowThreshold = MAX_BUFFER / 2;

      dc.onopen = () => {
        closeRelayStream();
        updateSendEnabled();
        setRtcStatus("Connected peer-to-peer! Ready to send files directly.", "ok");
        window.dispatchEvent(new CustomEvent("kiradrop:p2p-connected", { detail: { room: getCleanRoom() } }));
      };
      dc.onclose = () => {
        updateSendEnabled();
        setRtcStatus("Peer connection closed.");
        window.dispatchEvent(new CustomEvent("kiradrop:p2p-disconnected", { detail: { room: getCleanRoom() } }));
      };
      dc.onmessage = (event) => {
        if (typeof event.data === "string") {
          try {
            const msg = JSON.parse(event.data);
            if (msg.kind === "meta") {
              incomingMeta = { name: msg.name, size: Number(msg.size) || 0, type: msg.type || "application/octet-stream" };
              incomingChunks = [];
              incomingBytes = 0;
              setProgress(0);
              setRtcStatus(`Receiving ${sanitizeFileName(incomingMeta.name)}…`);
              if (typeof window.__kiraNotifyReceive === "function") {
                window.__kiraNotifyReceive({ phase: "progress", name: sanitizeFileName(incomingMeta.name), received: 0, total: incomingMeta.size, progress: 0 });
              }
            } else if (msg.kind === "done" && incomingMeta) {
              const safeName = sanitizeFileName(incomingMeta.name);
              const blob = new Blob(incomingChunks, { type: incomingMeta.type });
              const blobUrl = appendDownloadRow(safeName, blob);
              setProgress(100);
              setRtcStatus(`Received ${safeName}!`, "ok");
              if (typeof window.__kiraNotifyReceive === "function") {
                window.__kiraNotifyReceive({ phase: "complete", name: safeName, received: blob.size, total: blob.size, progress: 100, url: blobUrl });
              }
              incomingMeta = null;
              incomingChunks = [];
              incomingBytes = 0;
            }
          } catch (_) {}
          return;
        }
        if (incomingMeta) {
          incomingChunks.push(event.data);
          incomingBytes += event.data.byteLength;
          const pct = incomingMeta.size > 0 ? Math.min(99, (incomingBytes / incomingMeta.size) * 100) : 0;
          if (incomingMeta.size > 0) {
            setProgress(pct);
          }
          if (typeof window.__kiraNotifyReceive === "function") {
            window.__kiraNotifyReceive({ phase: "progress", name: sanitizeFileName(incomingMeta.name), received: incomingBytes, total: incomingMeta.size, progress: pct });
          }
        }
      };
    }

    function resetPeer() {
      closeRelayStream();
      pc = resetPeerBase();
      sendBtn.disabled = true;
      pc.ondatachannel = (ev) => bindChannel(ev.channel);
      pc.onconnectionstatechange = () => {
        if (pc.connectionState === "connected") {
          setRtcStatus("Connected peer-to-peer! Ready to send files directly.", "ok");
        } else if (pc.connectionState === "failed" || pc.connectionState === "disconnected") {
          setRtcStatus("WebRTC link interrupted. Verify both devices are online and retry.", "error");
        }
      };
      return pc;
    }

    async function createOfferCode() {
      const peer = resetPeer();
      bindChannel(peer.createDataChannel("kiradrop-p2p", { ordered: true }));
      const offer = await peer.createOffer();
      await peer.setLocalDescription(offer);
      await waitForIceComplete(peer);
      const code = encodeDesc(peer.localDescription);
      if (localCodeEl) localCodeEl.value = code;
      setRtcStatus("Offer ready — share the room QR or code with your other device.", "ok");
      return code;
    }

    async function acceptOfferCode(rawOffer) {
      const peer = resetPeer();
      const desc = decodeDesc(rawOffer);
      await peer.setRemoteDescription(desc);
      const answer = await peer.createAnswer();
      await peer.setLocalDescription(answer);
      await waitForIceComplete(peer);
      const code = encodeDesc(peer.localDescription);
      if (localCodeEl) localCodeEl.value = code;
      setRtcStatus("Answer ready — opening direct connection…", "ok");
      return code;
    }

    function openLocalChannel(room) {
      if (typeof BroadcastChannel === "undefined") return null;
      try { if (bc) bc.close(); } catch (_) {}
      bc = new BroadcastChannel(`kiradrop-room-${room}`);
      return bc;
    }

    async function postRelaySignal(topic, payloadObj) {
      try {
        const resp = await fetch(`${SIGNAL_RELAY}/${encodeURIComponent(topic)}`, {
          method: "POST",
          headers: { "Content-Type": "text/plain" },
          body: JSON.stringify(payloadObj),
        });
        return resp.ok;
      } catch (_) {
        return false;
      }
    }

    async function fetchRecentRelaySignals(topic) {
      try {
        const resp = await fetch(`${SIGNAL_RELAY}/${encodeURIComponent(topic)}/json?poll=1&since=10m`);
        if (!resp.ok) return [];
        const text = await resp.text();
        return text.trim().split("\n").filter(Boolean).map((line) => {
          try {
            const outer = JSON.parse(line);
            if (!outer.message) return null;
            return JSON.parse(outer.message);
          } catch (_) { return null; }
        }).filter(Boolean);
      } catch (_) {
        return [];
      }
    }

    async function hostRoom(room) {
      const clean = String(room || getCleanRoom()).toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 12);
      if (clean.length < 3) {
        setRtcStatus("Enter a 3–12 character room code.", "error");
        return;
      }
      roomInput.value = clean;
      renderRoomQr();
      setRtcStatus(`Creating P2P room ${clean}…`);
      const offerCode = await createOfferCode();
      const myNonce = Math.random().toString(36).slice(2, 10);

      // 1. Same-browser instant sync (two tabs/windows)
      const localChan = openLocalChannel(clean);
      if (localChan) {
        localChan.onmessage = async (ev) => {
          if (ev.data && ev.data.kind === "answer" && ev.data.sdp && pc && !pc.currentRemoteDescription) {
            await pc.setRemoteDescription(decodeDesc(ev.data.sdp));
            setRtcStatus(`Peer joined room ${clean}! Opening direct link…`, "ok");
          } else if (ev.data && ev.data.kind === "hello") {
            localChan.postMessage({ kind: "offer", sdp: offerCode });
          }
        };
        localChan.postMessage({ kind: "offer", sdp: offerCode });
      }

      // 2. Local LAN device signal endpoint (if reachable with matching protocol)
      const base = getRelayBase();
      if (base) {
        try {
          const resp = await fetch(`${base}/api/kiradrop/signal?room=${encodeURIComponent(clean)}&kind=offer`, { method: "POST", body: offerCode });
          if (resp.ok) {
            setRtcStatus(`Room ${clean} live on LAN! Waiting for peer to scan QR…`, "ok");
            (async () => {
              for (let i = 0; i < 45; i++) {
                if (!pc || pc.currentRemoteDescription) return;
                await new Promise((r) => setTimeout(r, 1500));
                try {
                  const poll = await fetch(`${base}/api/kiradrop/signal?room=${encodeURIComponent(clean)}`);
                  if (!poll.ok) continue;
                  const data = await poll.json();
                  if (data.answer && pc && !pc.currentRemoteDescription) {
                    await pc.setRemoteDescription(decodeDesc(data.answer));
                    setRtcStatus(`Peer joined room ${clean}! Opening P2P…`, "ok");
                    return;
                  }
                } catch (_) {}
              }
            })();
          }
        } catch (_) {}
      }

      // 3. Automatic ephemeral HTTPS signaling (SDP handshake only — files stay 100% P2P!)
      const topic = await relayTopic(clean);
      const posted = await postRelaySignal(topic, { kind: "offer", sdp: offerCode, from: myNonce, ts: Date.now() });
      if (posted) {
        setRtcStatus(`Room ${clean} live! Scan the QR from the other device to connect automatically.`, "ok");
        closeRelayStream();
        try {
          const es = new EventSource(`${SIGNAL_RELAY}/${encodeURIComponent(topic)}/sse`);
          activeRelayEs = es;
          es.onmessage = async (ev) => {
            if (!pc || pc.currentRemoteDescription) { closeRelayStream(); return; }
            try {
              const outer = JSON.parse(ev.data);
              const msg = outer.message ? JSON.parse(outer.message) : null;
              if (msg && msg.kind === "answer" && msg.sdp && msg.from !== myNonce) {
                closeRelayStream();
                await pc.setRemoteDescription(decodeDesc(msg.sdp));
                setRtcStatus(`Peer joined room ${clean}! Opening direct WebRTC channel…`, "ok");
              } else if (msg && msg.kind === "hello" && msg.from !== myNonce) {
                await postRelaySignal(topic, { kind: "offer", sdp: offerCode, from: myNonce, ts: Date.now() });
              }
            } catch (_) {}
          };
        } catch (_) {}
      } else if (!base) {
        setRtcStatus(`Room ${clean} ready on this browser. Expand Advanced for manual offline codes if offline.`, "ok");
      }
    }

    async function joinRoom(room) {
      const clean = String(room || getCleanRoom()).toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 12);
      if (clean.length < 3) {
        setRtcStatus("Enter a 3–12 character room code.", "error");
        return;
      }
      roomInput.value = clean;
      renderRoomQr();
      setRtcStatus(`Joining P2P room ${clean}…`);
      const myNonce = Math.random().toString(36).slice(2, 10);
      let joined = false;

      // 1. Same-browser instant sync fallback
      const localChan = openLocalChannel(clean);
      if (localChan) {
        localChan.onmessage = async (ev) => {
          if (ev.data && ev.data.kind === "offer" && ev.data.sdp && !joined) {
            joined = true;
            const answerCode = await acceptOfferCode(ev.data.sdp);
            localChan.postMessage({ kind: "answer", sdp: answerCode });
            setRtcStatus(`Joined room ${clean}! Connecting…`, "ok");
          }
        };
        localChan.postMessage({ kind: "hello" });
      }

      // 2. Local LAN device signal endpoint (if reachable)
      const base = getRelayBase();
      if (base && !joined) {
        try {
          const poll = await fetch(`${base}/api/kiradrop/signal?room=${encodeURIComponent(clean)}`);
          if (poll.ok) {
            const data = await poll.json();
            if (data.offer && !joined) {
              joined = true;
              const answerCode = await acceptOfferCode(data.offer);
              await fetch(`${base}/api/kiradrop/signal?room=${encodeURIComponent(clean)}&kind=answer`, { method: "POST", body: answerCode });
              setRtcStatus(`Joined room ${clean} on LAN! Connecting directly…`, "ok");
              return;
            }
          }
        } catch (_) {}
      }

      // 3. Automatic ephemeral HTTPS signaling (SDP handshake only — files stay 100% P2P!)
      const topic = await relayTopic(clean);
      if (!joined) {
        const recent = await fetchRecentRelaySignals(topic);
        const latestOffer = recent.reverse().find((m) => m && m.kind === "offer" && m.sdp);
        if (latestOffer && !joined) {
          joined = true;
          const answerCode = await acceptOfferCode(latestOffer.sdp);
          await postRelaySignal(topic, { kind: "answer", sdp: answerCode, from: myNonce, ts: Date.now() });
          setRtcStatus(`Joined room ${clean}! Opening direct WebRTC connection…`, "ok");
          return;
        }
      }

      // Ask host to re-broadcast offer & listen live
      if (!joined) {
        await postRelaySignal(topic, { kind: "hello", from: myNonce, ts: Date.now() });
        setRtcStatus(`Waiting for host in room ${clean}…`, "ok");
        closeRelayStream();
        try {
          const es = new EventSource(`${SIGNAL_RELAY}/${encodeURIComponent(topic)}/sse`);
          activeRelayEs = es;
          es.onmessage = async (ev) => {
            if (joined) { closeRelayStream(); return; }
            try {
              const outer = JSON.parse(ev.data);
              const msg = outer.message ? JSON.parse(outer.message) : null;
              if (msg && msg.kind === "offer" && msg.sdp && msg.from !== myNonce) {
                joined = true;
                closeRelayStream();
                const answerCode = await acceptOfferCode(msg.sdp);
                await postRelaySignal(topic, { kind: "answer", sdp: answerCode, from: myNonce, ts: Date.now() });
                setRtcStatus(`Joined room ${clean}! Opening direct WebRTC connection…`, "ok");
              }
            } catch (_) {}
          };
        } catch (_) {
          if (!joined) setRtcStatus(`No host found in room ${clean} yet. Ask host to tap Host.`, "error");
        }
      }
    }

    // Expose clean API for Smart Connect & QR Router
    window.__kiraWebRtc = {
      hostRoom,
      joinRoom,
      getRoom: getCleanRoom,
      newRoom: () => {
        const code = randomRoomCode();
        roomInput.value = code;
        renderRoomQr();
        return code;
      },
    };

    // Initialize room from URL or auto-generate fresh room code
    const params = new URLSearchParams(window.location.search);
    const urlRoom = (params.get("room") || "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "");
    roomInput.value = urlRoom.length >= 3 ? urlRoom.slice(0, 12) : randomRoomCode();
    renderRoomQr();

    if (urlRoom.length >= 3) {
      setTimeout(() => joinRoom(roomInput.value).catch(() => {}), 160);
    } else {
      setTimeout(() => hostRoom(roomInput.value).catch(() => {}), 220);
    }

    newRoomBtn?.addEventListener("click", () => {
      closeRelayStream();
      roomInput.value = randomRoomCode();
      renderRoomQr();
      hostRoom(roomInput.value).catch(() => {});
    });

    roomInput.addEventListener("input", renderRoomQr);
    window.addEventListener("kiradrop:host-changed", renderRoomQr);
    window.addEventListener("kiradrop:p2p-join", (ev) => {
      const r = (ev.detail && ev.detail.room) ? String(ev.detail.room).toUpperCase().replace(/[^A-Z0-9]/g, "") : "";
      if (r.length >= 3) joinRoom(r);
    });
    window.addEventListener("kiradrop:p2p-host", (ev) => {
      const r = (ev.detail && ev.detail.room) ? String(ev.detail.room).toUpperCase().replace(/[^A-Z0-9]/g, "") : getCleanRoom();
      hostRoom(r || randomRoomCode());
    });

    rtcCopyLinkBtn?.addEventListener("click", async () => {
      const link = rtcShareLink?.textContent;
      if (!link) return;
      try {
        await navigator.clipboard.writeText(link);
        rtcCopyLinkBtn.textContent = "Copied!";
        setTimeout(() => { rtcCopyLinkBtn.textContent = "Copy"; }, 1400);
      } catch (_) {}
    });

    roomHostBtn?.addEventListener("click", () => hostRoom(getCleanRoom()));
    roomJoinBtn?.addEventListener("click", () => joinRoom(getCleanRoom()));

    createBtn?.addEventListener("click", async () => {
      try {
        await createOfferCode();
      } catch (e) {
        setRtcStatus("Could not create offer: " + e.message, "error");
      }
    });

    acceptOfferBtn?.addEventListener("click", async () => {
      try {
        await acceptOfferCode(remoteCodeEl.value);
      } catch (e) {
        setRtcStatus("Invalid Offer code: " + e.message, "error");
      }
    });

    applyAnswerBtn?.addEventListener("click", async () => {
      try {
        if (!pc) throw new Error("Create an offer first");
        await pc.setRemoteDescription(decodeDesc(remoteCodeEl.value));
        setRtcStatus("Answer applied — connecting directly…", "ok");
      } catch (e) {
        setRtcStatus("Invalid Answer code: " + e.message, "error");
      }
    });

    copyCodeBtn?.addEventListener("click", async () => {
      if (!localCodeEl || !localCodeEl.value) return;
      try {
        await navigator.clipboard.writeText(localCodeEl.value);
        setRtcStatus("Copied your session code!", "ok");
      } catch (_) {
        localCodeEl.select();
      }
    });

    [fileInput, mediaInput, folderInput].forEach((inp) => {
      inp?.addEventListener("change", () => { addToQueue(inp.files); inp.value = ""; });
    });
    document.getElementById("rtcTileFiles")?.addEventListener("click", () => fileInput?.click());
    document.getElementById("rtcTileMedia")?.addEventListener("click", () => mediaInput?.click());
    document.getElementById("rtcTileFolder")?.addEventListener("click", () => folderInput?.click());
    dropzoneEl?.addEventListener("click", () => fileInput?.click());
    ["dragenter", "dragover"].forEach((ev) => dropzoneEl?.addEventListener(ev, (e) => { e.preventDefault(); dropzoneEl.classList.add("drag"); }));
    ["dragleave", "drop"].forEach((ev) => dropzoneEl?.addEventListener(ev, (e) => { e.preventDefault(); dropzoneEl.classList.remove("drag"); }));
    dropzoneEl?.addEventListener("drop", (e) => addToQueue(e.dataTransfer?.files));
    window.addEventListener("paste", (e) => {
      if (e.clipboardData && e.clipboardData.files && e.clipboardData.files.length) addToQueue(e.clipboardData.files);
    });
    clearQueueBtn?.addEventListener("click", () => { queuedFiles = []; renderQueue(); });
    noteToggleBtn?.addEventListener("click", () => {
      if (!noteBoxEl) return;
      noteBoxEl.hidden = !noteBoxEl.hidden;
      if (!noteBoxEl.hidden) noteTextEl?.focus();
    });
    noteCancelBtn?.addEventListener("click", () => { if (noteBoxEl) noteBoxEl.hidden = true; });
    noteAddBtn?.addEventListener("click", () => {
      const txt = (noteTextEl?.value || "").trim();
      if (!txt) return;
      const stamp = new Date().toISOString().slice(11, 19).replace(/:/g, "");
      addToQueue([new File([txt], `note-${stamp}.txt`, { type: "text/plain" })]);
      noteTextEl.value = "";
      if (noteBoxEl) noteBoxEl.hidden = true;
    });
    cancelSendBtn?.addEventListener("click", () => { cancelSendFlag = true; });

    sendBtn?.addEventListener("click", async () => {
      if (!dc || dc.readyState !== "open") {
        setRtcStatus("Connect to a peer first — tap Host or scan their QR.", "error");
        return;
      }
      if (queuedFiles.length === 0) {
        setRtcStatus("Add one or more items to the upload queue first.", "error");
        return;
      }
      cancelSendFlag = false;
      sendBtn.disabled = true;
      if (cancelSendBtn) cancelSendBtn.hidden = false;
      try {
        for (let idx = 0; idx < queuedFiles.length; idx++) {
          if (cancelSendFlag) throw new Error("Cancelled");
          const file = queuedFiles[idx];
          const t0 = Date.now();
          dc.send(JSON.stringify({ kind: "meta", name: file.name, size: file.size, type: file.type }));
          let offset = 0;
          while (offset < file.size) {
            if (cancelSendFlag) throw new Error("Cancelled");
            if (dc.bufferedAmount > MAX_BUFFER) {
              await new Promise((resolve) => { dc.onbufferedamountlow = resolve; });
            }
            const slice = await file.slice(offset, offset + CHUNK_SIZE).arrayBuffer();
            dc.send(slice);
            offset += slice.byteLength;
            const pct = Math.round((offset / Math.max(1, file.size)) * 100);
            const mbps = ((offset / 1048576) / Math.max(0.1, (Date.now() - t0) / 1000)).toFixed(1);
            setProgress(pct);
            setRtcStatus(`Sending ${idx + 1}/${queuedFiles.length} · ${sanitizeFileName(file.name)} · ${pct}% (${mbps} MB/s)`);
          }
          dc.send(JSON.stringify({ kind: "done" }));
          setRtcStatus(`Sent ${sanitizeFileName(file.name)}!`, "ok");
        }
        queuedFiles = [];
        renderQueue();
      } catch (e) {
        setRtcStatus(e.message === "Cancelled" ? "Transfer cancelled." : "Send error: " + e.message, "error");
      } finally {
        if (cancelSendBtn) cancelSendBtn.hidden = true;
        updateSendEnabled();
      }
    });
  }

  window.addEventListener("DOMContentLoaded", initWebRtcDrop);
})();

