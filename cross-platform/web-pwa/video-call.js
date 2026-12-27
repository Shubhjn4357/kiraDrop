(() => {
  const DEFAULT_RELAY = "https://ntfy.sh";
  const TOPIC_PREFIX = "kiradrop-call-";
  const GEO_STORE_KEY = "kiradrop_geo_channels_v1";
  const ICE_SERVERS = [
    { urls: "stun:stun.l.google.com:19302" },
    { urls: "stun:stun1.l.google.com:19302" },
  ];

  function sanitizeRelay(raw) {
    const clean = String(raw || "").trim().replace(/\/+$/, "");
    return /^https:\/\//i.test(clean) && !clean.includes(" ") ? clean : DEFAULT_RELAY;
  }

  function sanitizeRoom(raw) {
    return String(raw || "").trim().toLowerCase().replace(/^#/, "").replace(/^geo_/, "")
      .replace(/[^a-z0-9_-]/g, "").slice(0, 24);
  }

  function loadIdentity() {
    try {
      const d = JSON.parse(localStorage.getItem(GEO_STORE_KEY) || "{}");
      return {
        relayUrl: sanitizeRelay(d.relayUrl || DEFAULT_RELAY),
        alias: String(d.alias || "Web User").slice(0, 32),
        fp: String(d.fp || ("w" + Math.random().toString(36).slice(2, 10))),
      };
    } catch (_) {
      return { relayUrl: DEFAULT_RELAY, alias: "Web User", fp: "w" + Math.random().toString(36).slice(2, 10) };
    }
  }

  function uuid() {
    return (crypto && crypto.randomUUID)
      ? crypto.randomUUID()
      : ("c-" + Date.now() + "-" + Math.random().toString(36).slice(2, 10));
  }

  function fmtDuration(sec) {
    const m = Math.floor(sec / 60);
    const s = sec % 60;
    return String(m).padStart(2, "0") + ":" + String(s).padStart(2, "0");
  }

  function initVideoCall() {
    const roomInput = document.getElementById("callRoomInput");
    const callMenuWrap = document.getElementById("callMenuWrap");
    const callMenuBtn = document.getElementById("callMenuBtn");
    const callMenuPopover = document.getElementById("callMenuPopover");
    const videoBtn = document.getElementById("callStartVideoBtn");
    const audioBtn = document.getElementById("callStartAudioBtn");
    const listenBtn = document.getElementById("callListenBtn");
    const statusLine = document.getElementById("callStatusLine");

    const incomingBanner = document.getElementById("incomingCallBanner");
    const incomingText = document.getElementById("incomingCallText");
    const acceptVideoBtn = document.getElementById("incomingAcceptVideoBtn");
    const acceptAudioBtn = document.getElementById("incomingAcceptAudioBtn");
    const declineBtn = document.getElementById("incomingDeclineBtn");

    const overlay = document.getElementById("callOverlay");
    const remoteVideo = document.getElementById("callRemoteVideo");
    const localVideo = document.getElementById("callLocalVideo");
    const remotePlaceholder = document.getElementById("callRemotePlaceholder");
    const peerNameEl = document.getElementById("callPeerName");
    const stateLabelEl = document.getElementById("callStateLabel");
    const timerEl = document.getElementById("callTimer");
    const muteBtn = document.getElementById("callMuteBtn");
    const camBtn = document.getElementById("callCamBtn");
    const flipBtn = document.getElementById("callFlipBtn");
    const hangupBtn = document.getElementById("callHangupBtn");

    if (!overlay || !roomInput) return;

    const identity = loadIdentity();
    let ws = null;
    let listenedRoom = "";
    let pc = null;
    let localStream = null;
    let callId = "";
    let callType = "video";
    let peerAlias = "Peer";
    let activeRoom = "";
    let isMuted = false;
    let isCamOff = false;
    let facingMode = "user";
    let pendingOffer = null;
    let pendingIce = [];
    let seenIds = new Set();
    let timerHandle = null;
    let elapsedSec = 0;

    function setLine(text, kind) {
      if (!statusLine) return;
      statusLine.textContent = text || "";
      statusLine.className = "status" + (kind ? " " + kind : "");
    }

    function setOverlayState(label) {
      if (stateLabelEl) stateLabelEl.textContent = label;
    }

    function startTimer() {
      stopTimer();
      elapsedSec = 0;
      if (timerEl) timerEl.textContent = "00:00";
      timerHandle = setInterval(() => {
        elapsedSec++;
        if (timerEl) timerEl.textContent = fmtDuration(elapsedSec);
      }, 1000);
    }

    function stopTimer() {
      if (timerHandle) { clearInterval(timerHandle); timerHandle = null; }
    }

    function updateControlLabels() {
      if (muteBtn) {
        muteBtn.setAttribute("aria-pressed", String(isMuted));
        muteBtn.textContent = isMuted ? "Unmute" : "Mute";
      }
      if (camBtn) {
        camBtn.setAttribute("aria-pressed", String(isCamOff));
        camBtn.textContent = isCamOff ? "Cam On" : "Cam Off";
      }
    }

    function currentRelay() {
      const el = document.getElementById("geoRelayInput");
      return sanitizeRelay((el && el.value) || identity.relayUrl);
    }

    function currentAlias() {
      const el = document.getElementById("geoAliasInput");
      return String((el && el.value) || identity.alias || "Web User").trim().slice(0, 32) || "Web User";
    }

    function activeGeoFallback() {
      const activeChip = document.querySelector(".geo-chip[data-active='true']");
      return activeChip ? sanitizeRoom(activeChip.dataset.geo || "") : "";
    }

    function resolveRoom() {
      const typed = sanitizeRoom(roomInput.value);
      if (typed.length >= 3) return typed;
      const geo = activeGeoFallback();
      if (geo.length >= 3) {
        roomInput.value = geo;
        return geo;
      }
      return "";
    }

    async function sendSignal(room, payload) {
      const msg = Object.assign({
        v: 1,
        id: uuid(),
        callId: callId || uuid(),
        from: currentAlias(),
        fp: identity.fp,
        platform: "web",
        ts: Date.now(),
      }, payload);
      seenIds.add(msg.id);
      const url = `${currentRelay()}/${TOPIC_PREFIX}${room}`;
      const res = await fetch(url, { method: "POST", body: JSON.stringify(msg) });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
    }

    function connectRelay(room) {
      if (ws && listenedRoom === room && ws.readyState <= 1) return Promise.resolve();
      if (ws) { try { ws.close(); } catch (_) {} ws = null; }
      listenedRoom = room;
      const wsBase = currentRelay().replace(/^https:\/\//i, "wss://");
      const wsUrl = `${wsBase}/${TOPIC_PREFIX}${room}/ws`;
      return new Promise((resolve) => {
        try {
          const sock = new WebSocket(wsUrl);
          ws = sock;
          sock.onopen = () => {
            setLine(`Ready for calls in room #${room}`, "ok");
            resolve();
          };
          sock.onmessage = (ev) => handleWsFrame(ev.data);
          sock.onclose = () => {
            if (ws === sock) {
              ws = null;
              setLine(`Call listener disconnected for #${room}.`, "");
            }
          };
          sock.onerror = () => {
            setLine(`Relay error for #${room}. Check HTTPS relay URL.`, "error");
            resolve();
          };
        } catch (e) {
          setLine("Failed to open call relay: " + (e.message || "error"), "error");
          resolve();
        }
      });
    }

    function ensurePc() {
      if (pc) return pc;
      pc = new RTCPeerConnection({ iceServers: ICE_SERVERS });
      pc.onicecandidate = (ev) => {
        if (ev.candidate && activeRoom && callId) {
          sendSignal(activeRoom, {
            kind: "ice",
            callType,
            candidate: ev.candidate.candidate,
            sdpMid: ev.candidate.sdpMid || "",
            sdpMLineIndex: ev.candidate.sdpMLineIndex || 0,
          }).catch(() => {});
        }
      };
      pc.ontrack = (ev) => {
        const stream = ev.streams && ev.streams[0];
        if (stream && remoteVideo) {
          remoteVideo.srcObject = stream;
          const hasVideo = stream.getVideoTracks().length > 0;
          if (remotePlaceholder) remotePlaceholder.hidden = hasVideo;
        }
      };
      pc.onconnectionstatechange = () => {
        const s = pc ? pc.connectionState : "closed";
        if (s === "connected") {
          setOverlayState("Connected · P2P Encrypted");
          startTimer();
        } else if (s === "connecting") {
          setOverlayState("Connecting…");
        } else if (s === "failed") {
          setOverlayState("Connection failed (strict NAT may need TURN)");
        } else if (s === "disconnected") {
          setOverlayState("Reconnecting…");
        }
      };
      return pc;
    }

    async function acquireMedia(withVideo) {
      if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
        throw new Error("Camera/mic requires HTTPS or localhost.");
      }
      const constraints = {
        audio: { echoCancellation: true, noiseSuppression: true },
        video: withVideo ? { facingMode, width: { ideal: 640 }, height: { ideal: 480 } } : false,
      };
      try {
        return await navigator.mediaDevices.getUserMedia(constraints);
      } catch (e) {
        if (withVideo) {
          setLine("Camera unavailable — falling back to audio-only call.", "");
          return await navigator.mediaDevices.getUserMedia({ audio: true, video: false });
        }
        throw e;
      }
    }

    function openOverlay(name, label) {
      overlay.hidden = false;
      if (peerNameEl) peerNameEl.textContent = name || "Peer";
      setOverlayState(label || "Connecting…");
      if (timerEl) timerEl.textContent = "00:00";
      if (remotePlaceholder) remotePlaceholder.hidden = false;
      updateControlLabels();
    }

    function cleanupCall(showMessage) {
      stopTimer();
      pendingOffer = null;
      pendingIce = [];
      if (pc) {
        try { pc.onicecandidate = null; pc.ontrack = null; pc.close(); } catch (_) {}
        pc = null;
      }
      if (localStream) {
        localStream.getTracks().forEach((t) => t.stop());
        localStream = null;
      }
      if (localVideo) localVideo.srcObject = null;
      if (remoteVideo) remoteVideo.srcObject = null;
      if (incomingBanner) incomingBanner.hidden = true;
      overlay.hidden = true;
      callId = "";
      isMuted = false;
      isCamOff = false;
      updateControlLabels();
      if (showMessage) setLine(showMessage, "");
    }

    async function flushIce() {
      if (!pc || !pc.remoteDescription) return;
      const list = pendingIce.slice();
      pendingIce = [];
      for (const c of list) {
        try { await pc.addIceCandidate(new RTCIceCandidate(c)); } catch (_) {}
      }
    }

    async function startOutgoingCall(withVideo) {
      const room = resolveRoom();
      if (!room) {
        setLine("Enter a call room code or join a geohash channel first.", "error");
        roomInput.focus();
        return;
      }
      activeRoom = room;
      callType = withVideo ? "video" : "audio";
      callId = uuid();
      peerAlias = `#${room}`;
      isMuted = false;
      isCamOff = !withVideo;
      openOverlay(peerAlias, "Requesting camera/mic…");
      try {
        await connectRelay(room);
        localStream = await acquireMedia(withVideo);
        if (localVideo) {
          localVideo.srcObject = localStream;
          localVideo.hidden = localStream.getVideoTracks().length === 0;
        }
        const peer = ensurePc();
        localStream.getTracks().forEach((t) => peer.addTrack(t, localStream));
        const offer = await peer.createOffer();
        await peer.setLocalDescription(offer);
        setOverlayState("Ringing…");
        await sendSignal(room, { kind: "offer", callType, sdp: offer.sdp });
      } catch (e) {
        cleanupCall("Call failed: " + (e.message || "Permission denied"));
      }
    }

    async function acceptIncoming(withVideo) {
      if (!pendingOffer) return;
      const offerMsg = pendingOffer;
      pendingOffer = null;
      if (incomingBanner) incomingBanner.hidden = true;
      activeRoom = listenedRoom;
      callId = offerMsg.callId;
      callType = withVideo ? "video" : "audio";
      peerAlias = offerMsg.from || "Peer";
      isMuted = false;
      isCamOff = !withVideo;
      openOverlay(peerAlias, "Connecting…");
      try {
        localStream = await acquireMedia(withVideo);
        if (localVideo) {
          localVideo.srcObject = localStream;
          localVideo.hidden = localStream.getVideoTracks().length === 0;
        }
        const peer = ensurePc();
        localStream.getTracks().forEach((t) => peer.addTrack(t, localStream));
        await peer.setRemoteDescription(new RTCSessionDescription({ type: "offer", sdp: offerMsg.sdp }));
        await flushIce();
        const answer = await peer.createAnswer();
        await peer.setLocalDescription(answer);
        await sendSignal(activeRoom, { kind: "answer", callType, sdp: answer.sdp });
      } catch (e) {
        cleanupCall("Could not answer call: " + (e.message || "error"));
      }
    }

    function declineIncoming() {
      if (pendingOffer) {
        sendSignal(listenedRoom, { callId: pendingOffer.callId, kind: "reject", callType: pendingOffer.callType || "video" }).catch(() => {});
        pendingOffer = null;
      }
      if (incomingBanner) incomingBanner.hidden = true;
    }

    async function hangUp() {
      if (activeRoom && callId) {
        sendSignal(activeRoom, { kind: "hangup", callType }).catch(() => {});
      }
      cleanupCall("Call ended.");
    }

    async function handleWsFrame(raw) {
      try {
        const env = JSON.parse(raw);
        if (env.event !== "message" || !env.message) return;
        const msg = JSON.parse(env.message);
        if (!msg || !msg.kind || !msg.callId) return;
        if (msg.id && seenIds.has(msg.id)) return;
        if (msg.id) seenIds.add(msg.id);
        if (msg.fp && msg.fp === identity.fp) return;

        if (msg.kind === "offer") {
          if (callId && callId !== msg.callId) {
            sendSignal(listenedRoom, { callId: msg.callId, kind: "busy", callType: msg.callType || "video" }).catch(() => {});
            return;
          }
          pendingOffer = msg;
          if (incomingText) {
            incomingText.textContent = `Incoming ${msg.callType === "audio" ? "voice" : "video"} call from ${msg.from || "Peer"} (${msg.platform || "web"})`;
          }
          if (incomingBanner) incomingBanner.hidden = false;
        } else if (msg.kind === "answer" && msg.callId === callId && pc) {
          await pc.setRemoteDescription(new RTCSessionDescription({ type: "answer", sdp: msg.sdp }));
          await flushIce();
        } else if (msg.kind === "ice" && (msg.callId === callId || (pendingOffer && msg.callId === pendingOffer.callId))) {
          const cand = { candidate: msg.candidate, sdpMid: msg.sdpMid || "", sdpMLineIndex: msg.sdpMLineIndex || 0 };
          if (pc && pc.remoteDescription) {
            await pc.addIceCandidate(new RTCIceCandidate(cand)).catch(() => {});
          } else {
            pendingIce.push(cand);
          }
        } else if ((msg.kind === "hangup" || msg.kind === "reject" || msg.kind === "busy") && (msg.callId === callId || (pendingOffer && msg.callId === pendingOffer.callId))) {
          const label = msg.kind === "reject" ? "Call declined." : (msg.kind === "busy" ? "Peer is busy." : "Peer ended the call.");
          cleanupCall(label);
        }
      } catch (_) {}
    }

    async function flipCamera() {
      if (!localStream || !pc) return;
      facingMode = facingMode === "user" ? "environment" : "user";
      try {
        const nextStream = await navigator.mediaDevices.getUserMedia({
          video: { facingMode, width: { ideal: 640 }, height: { ideal: 480 } },
          audio: false,
        });
        const newTrack = nextStream.getVideoTracks()[0];
        if (!newTrack) return;
        const sender = pc.getSenders().find((s) => s.track && s.track.kind === "video");
        if (sender) await sender.replaceTrack(newTrack);
        localStream.getVideoTracks().forEach((t) => { t.stop(); localStream.removeTrack(t); });
        localStream.addTrack(newTrack);
        if (localVideo) localVideo.srcObject = localStream;
      } catch (_) {}
    }

    function setCallMenuOpen(open) {
      if (!callMenuPopover || !callMenuBtn) return;
      callMenuPopover.hidden = !open;
      callMenuBtn.setAttribute("aria-expanded", open ? "true" : "false");
    }

    callMenuBtn?.addEventListener("click", (e) => {
      e.stopPropagation();
      const isOpen = callMenuPopover ? !callMenuPopover.hidden : false;
      setCallMenuOpen(!isOpen);
    });
    document.addEventListener("click", (e) => {
      if (callMenuWrap && !callMenuWrap.contains(e.target)) {
        setCallMenuOpen(false);
      }
    });
    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape") setCallMenuOpen(false);
    });

    listenBtn?.addEventListener("click", () => {
      const room = resolveRoom();
      if (!room) { setLine("Enter a room code (3+ chars) first.", "error"); return; }
      connectRelay(room);
    });
    videoBtn?.addEventListener("click", () => {
      setCallMenuOpen(false);
      startOutgoingCall(true);
    });
    audioBtn?.addEventListener("click", () => {
      setCallMenuOpen(false);
      startOutgoingCall(false);
    });
    acceptVideoBtn?.addEventListener("click", () => acceptIncoming(true));
    acceptAudioBtn?.addEventListener("click", () => acceptIncoming(false));
    declineBtn?.addEventListener("click", declineIncoming);
    hangupBtn?.addEventListener("click", hangUp);
    muteBtn?.addEventListener("click", () => {
      if (!localStream) return;
      isMuted = !isMuted;
      localStream.getAudioTracks().forEach((t) => { t.enabled = !isMuted; });
      updateControlLabels();
    });
    camBtn?.addEventListener("click", () => {
      if (!localStream) return;
      isCamOff = !isCamOff;
      localStream.getVideoTracks().forEach((t) => { t.enabled = !isCamOff; });
      updateControlLabels();
    });
    flipBtn?.addEventListener("click", flipCamera);
    window.addEventListener("beforeunload", () => {
      if (activeRoom && callId) {
        try {
          navigator.sendBeacon(`${currentRelay()}/${TOPIC_PREFIX}${activeRoom}`, JSON.stringify({
            v: 1, id: uuid(), callId, kind: "hangup", callType, fp: identity.fp, platform: "web", ts: Date.now(),
          }));
        } catch (_) {}
      }
      if (ws) { try { ws.close(); } catch (_) {} }
    });
  }

  window.addEventListener("DOMContentLoaded", initVideoCall);
})();
