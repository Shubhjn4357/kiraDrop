(() => {
  const CHUNK_SIZE = 16 * 1024;
  const MAX_BUFFER = 512 * 1024;

  let pc = null;
  let dc = null;
  let incomingMeta = null;
  let incomingChunks = [];
  let incomingBytes = 0;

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
    const sendBtn = document.getElementById("rtcSendBtn");
    const progressEl = document.getElementById("rtcProgress");
    const receivedListEl = document.getElementById("rtcReceivedList");
    const roomInput = document.getElementById("rtcRoomInput");
    const roomHostBtn = document.getElementById("rtcRoomHostBtn");
    const roomJoinBtn = document.getElementById("rtcRoomJoinBtn");

    if (!statusEl || !createBtn) return;

    function setRtcStatus(text, kind) {
      statusEl.textContent = text;
      statusEl.className = "status" + (kind ? " " + kind : "");
    }

    function setProgress(pct) {
      if (!progressEl) return;
      progressEl.hidden = pct <= 0 && pct !== 100;
      progressEl.value = Math.max(0, Math.min(100, Math.round(pct)));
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
      link.className = "secondary-btn";
      link.style.textDecoration = "none";
      link.textContent = "Save";

      row.appendChild(meta);
      row.appendChild(link);
      const empty = receivedListEl.querySelector(".empty-state");
      if (empty) empty.remove();
      receivedListEl.prepend(row);
    }

    function bindChannel(channel) {
      dc = channel;
      dc.binaryType = "arraybuffer";
      dc.bufferedAmountLowThreshold = MAX_BUFFER / 2;

      dc.onopen = () => {
        sendBtn.disabled = false;
        setRtcStatus("Connected peer-to-peer on LAN! Ready to drop files.", "ok");
      };
      dc.onclose = () => {
        sendBtn.disabled = true;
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
            } else if (msg.kind === "done" && incomingMeta) {
              const blob = new Blob(incomingChunks, { type: incomingMeta.type });
              appendDownloadRow(incomingMeta.name, blob);
              setProgress(100);
              setRtcStatus(`Received ${sanitizeFileName(incomingMeta.name)}!`, "ok");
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
          if (incomingMeta.size > 0) {
            setProgress((incomingBytes / incomingMeta.size) * 100);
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
          setRtcStatus("LAN WebRTC link interrupted. Verify both browsers are on the same Wi-Fi.", "error");
        }
      };
      return pc;
    }

    function getRelayBase() {
      const hostVal = (document.getElementById("hostInput")?.value || "").trim();
      const portVal = (document.getElementById("portInput")?.value || "53317").trim();
      const isHttps = document.getElementById("protoHttps")?.getAttribute("aria-pressed") === "true";
      if (!hostVal) return "";
      if (/^https?:\/\//i.test(hostVal)) return hostVal.replace(/\/+$/, "");
      return `${isHttps ? "https" : "http"}://${hostVal}:${portVal}`;
    }

    async function createOfferCode() {
      const peer = resetPeer();
      bindChannel(peer.createDataChannel("kiradrop-p2p", { ordered: true }));
      const offer = await peer.createOffer();
      await peer.setLocalDescription(offer);
      await waitForIceComplete(peer);
      const code = encodeDesc(peer.localDescription);
      localCodeEl.value = code;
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
      localCodeEl.value = code;
      setRtcStatus("Answer ready — send it back to the host browser.", "ok");
      return code;
    }

    createBtn.addEventListener("click", async () => {
      try {
        await createOfferCode();
      } catch (e) {
        setRtcStatus("Could not create offer: " + e.message, "error");
      }
    });

    acceptOfferBtn.addEventListener("click", async () => {
      try {
        await acceptOfferCode(remoteCodeEl.value);
      } catch (e) {
        setRtcStatus("Invalid Offer code: " + e.message, "error");
      }
    });

    applyAnswerBtn.addEventListener("click", async () => {
      try {
        if (!pc) throw new Error("Create an offer first");
        await pc.setRemoteDescription(decodeDesc(remoteCodeEl.value));
        setRtcStatus("Answer applied — connecting directly on LAN…", "ok");
      } catch (e) {
        setRtcStatus("Invalid Answer code: " + e.message, "error");
      }
    });

    copyCodeBtn.addEventListener("click", async () => {
      if (!localCodeEl.value) return;
      try {
        await navigator.clipboard.writeText(localCodeEl.value);
        setRtcStatus("Copied your session code!", "ok");
      } catch (_) {
        localCodeEl.select();
      }
    });

    roomHostBtn.addEventListener("click", async () => {
      const base = getRelayBase();
      const room = (roomInput.value || "").trim().toUpperCase();
      if (!base || !/^[A-Z0-9]{3,12}$/.test(room)) {
        setRtcStatus("Enter a device IP in Portal tab and a 3–12 char room code.", "error");
        return;
      }
      try {
        const offerCode = await createOfferCode();
        const postUrl = `${base}/api/kiradrop/signal?room=${encodeURIComponent(room)}&kind=offer`;
        const resp = await fetch(postUrl, { method: "POST", body: offerCode });
        if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
        setRtcStatus(`Hosted room ${room}. Waiting for peer answer…`, "ok");

        for (let i = 0; i < 45; i++) {
          await new Promise((r) => setTimeout(r, 1500));
          const poll = await fetch(`${base}/api/kiradrop/signal?room=${encodeURIComponent(room)}`);
          if (!poll.ok) continue;
          const data = await poll.json();
          if (data.answer) {
            await pc.setRemoteDescription(decodeDesc(data.answer));
            setRtcStatus(`Peer joined room ${room}! Opening P2P channel…`, "ok");
            return;
          }
        }
        setRtcStatus("Timed out waiting for peer answer.", "error");
      } catch (e) {
        setRtcStatus("LAN room relay blocked (use HTTPS or manual Offer/Answer codes).", "error");
      }
    });

    roomJoinBtn.addEventListener("click", async () => {
      const base = getRelayBase();
      const room = (roomInput.value || "").trim().toUpperCase();
      if (!base || !/^[A-Z0-9]{3,12}$/.test(room)) {
        setRtcStatus("Enter a device IP in Portal tab and a 3–12 char room code.", "error");
        return;
      }
      try {
        const poll = await fetch(`${base}/api/kiradrop/signal?room=${encodeURIComponent(room)}`);
        if (!poll.ok) throw new Error(`HTTP ${poll.status}`);
        const data = await poll.json();
        if (!data.offer) {
          setRtcStatus(`No offer posted in room ${room} yet.`, "error");
          return;
        }
        const answerCode = await acceptOfferCode(data.offer);
        const postUrl = `${base}/api/kiradrop/signal?room=${encodeURIComponent(room)}&kind=answer`;
        await fetch(postUrl, { method: "POST", body: answerCode });
        setRtcStatus(`Joined room ${room}! Connecting directly on LAN…`, "ok");
      } catch (e) {
        setRtcStatus("LAN room relay blocked (use HTTPS or manual Offer/Answer codes).", "error");
      }
    });

    sendBtn.addEventListener("click", async () => {
      const files = Array.from(fileInput.files || []);
      if (!dc || dc.readyState !== "open") {
        setRtcStatus("Connect to a peer browser first.", "error");
        return;
      }
      if (files.length === 0) {
        setRtcStatus("Pick one or more files to send.", "error");
        return;
      }
      for (const file of files) {
        dc.send(JSON.stringify({ kind: "meta", name: file.name, size: file.size, type: file.type }));
        let offset = 0;
        while (offset < file.size) {
          if (dc.bufferedAmount > MAX_BUFFER) {
            await new Promise((resolve) => { dc.onbufferedamountlow = resolve; });
          }
          const slice = await file.slice(offset, offset + CHUNK_SIZE).arrayBuffer();
          dc.send(slice);
          offset += slice.byteLength;
          setProgress((offset / Math.max(1, file.size)) * 100);
        }
        dc.send(JSON.stringify({ kind: "done" }));
        setRtcStatus(`Sent ${sanitizeFileName(file.name)}!`, "ok");
      }
      fileInput.value = "";
    });
  }

  window.addEventListener("DOMContentLoaded", initWebRtcDrop);
})();
