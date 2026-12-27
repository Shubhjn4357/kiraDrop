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

    if (!statusEl || !roomInput) return;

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
      if (/^https?:\/\//i.test(r.host)) return r.host.replace(/\/+$/, "");
      return `${r.tls ? "https" : "http"}://${r.host}:${r.port}`;
    }

    function getCleanRoom() {
      return (roomInput.value || "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 12);
    }

    function renderRoomQr() {
      const room = getCleanRoom();
      if (!room) return;
      const base = window.location.origin + window.location.pathname;
      const p = new URLSearchParams();
      p.set("mode", "p2p");
      p.set("room", room);
      const relay = getRelayParams();
      if (relay) {
        p.set("host", relay.host);
        p.set("port", relay.port);
        if (relay.tls) p.set("tls", "1");
      }
      const shareUrl = `${base}?${p.toString()}`;
      if (rtcShareLink) rtcShareLink.textContent = shareUrl;
      if (rtcQrBox && window.KiraQR) {
        rtcQrBox.replaceChildren();
        const svg = window.KiraQR.renderSvg(shareUrl, { label: `QR code for P2P room ${room}` });
        if (svg) rtcQrBox.appendChild(svg);
      }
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
      size.textContent = `${(blob.size / 1024).toFixed(1)} KB · received via WebRTC`;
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
        updateSendEnabled();
        setRtcStatus("Connected peer-to-peer! Ready to send files.", "ok");
      };
      dc.onclose = () => {
        updateSendEnabled();
        setRtcStatus("Peer connection closed.");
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
      try { if (dc) dc.close(); } catch (_) {}
      try { if (pc) pc.close(); } catch (_) {}
      dc = null;
      sendBtn.disabled = true;
      pc = new RTCPeerConnection({ iceServers: [] });
      pc.ondatachannel = (ev) => bindChannel(ev.channel);
      pc.onconnectionstatechange = () => {
        if (pc.connectionState === "failed" || pc.connectionState === "disconnected") {
          setRtcStatus("WebRTC link interrupted. Verify both browsers are on the same Wi-Fi.", "error");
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
      setRtcStatus("Offer ready — share it with the other browser.", "ok");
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
      setRtcStatus("Answer ready — send it back to the host browser.", "ok");
      return code;
    }

    function openLocalChannel(room) {
      if (typeof BroadcastChannel === "undefined") return null;
      try { if (bc) bc.close(); } catch (_) {}
      bc = new BroadcastChannel(`kiradrop-room-${room}`);
      return bc;
    }

    async function hostRoom(room) {
      roomInput.value = room;
      renderRoomQr();
      const offerCode = await createOfferCode();

      // Same-browser instant sync (e.g. two tabs/windows)
      const localChan = openLocalChannel(room);
      if (localChan) {
        localChan.onmessage = async (ev) => {
          if (ev.data && ev.data.kind === "answer" && ev.data.sdp && pc && !pc.currentRemoteDescription) {
            await pc.setRemoteDescription(decodeDesc(ev.data.sdp));
            setRtcStatus(`Peer joined room ${room}! Opening P2P…`, "ok");
          } else if (ev.data && ev.data.kind === "hello") {
            localChan.postMessage({ kind: "offer", sdp: offerCode });
          }
        };
        localChan.postMessage({ kind: "offer", sdp: offerCode });
      }

      const base = getRelayBase();
      if (!base) {
        setRtcStatus(`Room ${room} ready. Share the QR or enter your phone IP on Connect Phone tab for cross-device Wi-Fi relay.`, "ok");
        return;
      }
      try {
        const postUrl = `${base}/api/kiradrop/signal?room=${encodeURIComponent(room)}&kind=offer`;
        const resp = await fetch(postUrl, { method: "POST", body: offerCode });
        if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
        setRtcStatus(`Room ${room} live! Waiting for peer to scan QR or open link…`, "ok");

        for (let i = 0; i < 45; i++) {
          if (pc && pc.currentRemoteDescription) return;
          await new Promise((r) => setTimeout(r, 1500));
          const poll = await fetch(`${base}/api/kiradrop/signal?room=${encodeURIComponent(room)}`);
          if (!poll.ok) continue;
          const data = await poll.json();
          if (data.answer && pc && !pc.currentRemoteDescription) {
            await pc.setRemoteDescription(decodeDesc(data.answer));
            setRtcStatus(`Peer joined room ${room}! Opening P2P…`, "ok");
            return;
          }
        }
        setRtcStatus("Timed out waiting for peer. Tap Host to retry.", "error");
      } catch (_) {
        setRtcStatus("Relay blocked (use HTTPS on phone, or expand Advanced for manual codes).", "error");
      }
    }

    async function joinRoom(room) {
      roomInput.value = room;
      renderRoomQr();

      // Same-browser instant sync fallback
      const localChan = openLocalChannel(room);
      let joinedLocal = false;
      if (localChan) {
        localChan.onmessage = async (ev) => {
          if (ev.data && ev.data.kind === "offer" && ev.data.sdp && !joinedLocal) {
            joinedLocal = true;
            const answerCode = await acceptOfferCode(ev.data.sdp);
            localChan.postMessage({ kind: "answer", sdp: answerCode });
            setRtcStatus(`Joined room ${room}! Connecting…`, "ok");
          }
        };
        localChan.postMessage({ kind: "hello" });
      }

      const base = getRelayBase();
      if (!base) {
        setRtcStatus(`Waiting for room ${room}. For cross-device Wi-Fi, open the host's QR link.`, "ok");
        return;
      }
      try {
        const poll = await fetch(`${base}/api/kiradrop/signal?room=${encodeURIComponent(room)}`);
        if (!poll.ok) throw new Error(`HTTP ${poll.status}`);
        const data = await poll.json();
        if (!data.offer) {
          if (!joinedLocal) setRtcStatus(`No host found in room ${room} yet. Ask host to tap Host.`, "error");
          return;
        }
        joinedLocal = true;
        const answerCode = await acceptOfferCode(data.offer);
        const postUrl = `${base}/api/kiradrop/signal?room=${encodeURIComponent(room)}&kind=answer`;
        await fetch(postUrl, { method: "POST", body: answerCode });
        setRtcStatus(`Joined room ${room}! Connecting directly on LAN…`, "ok");
      } catch (_) {
        if (!joinedLocal) {
          setRtcStatus("Relay blocked (use HTTPS on phone, or expand Advanced for manual codes).", "error");
        }
      }
    }

    // Initialize room from URL or auto-generate fresh room code
    const params = new URLSearchParams(window.location.search);
    const urlRoom = (params.get("room") || "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "");
    roomInput.value = urlRoom.length >= 3 ? urlRoom.slice(0, 12) : randomRoomCode();
    renderRoomQr();

    if (urlRoom.length >= 3) {
      setTimeout(() => joinRoom(roomInput.value), 120);
    }

    newRoomBtn?.addEventListener("click", () => {
      roomInput.value = randomRoomCode();
      renderRoomQr();
      setRtcStatus("Generated a new room code and QR.");
    });

    roomInput.addEventListener("input", renderRoomQr);
    window.addEventListener("kiradrop:host-changed", renderRoomQr);
    window.addEventListener("kiradrop:p2p-join", (ev) => {
      const r = (ev.detail && ev.detail.room) ? String(ev.detail.room).toUpperCase().replace(/[^A-Z0-9]/g, "") : "";
      if (r.length >= 3) joinRoom(r);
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

    roomHostBtn?.addEventListener("click", async () => {
      const room = getCleanRoom();
      if (room.length < 3) {
        setRtcStatus("Enter a 3–12 character room code.", "error");
        return;
      }
      await hostRoom(room);
    });

    roomJoinBtn?.addEventListener("click", async () => {
      const room = getCleanRoom();
      if (room.length < 3) {
        setRtcStatus("Enter a 3–12 character room code.", "error");
        return;
      }
      await joinRoom(room);
    });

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
        setRtcStatus("Answer applied — connecting directly on LAN…", "ok");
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
        setRtcStatus("Connect to a peer browser first.", "error");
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
