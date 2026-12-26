package com.emptysol.kiradrop.desktop

/**
 * Responsive Android-matching Web UI served by kiraDrop Desktop (Linux, Windows, macOS).
 * Features Espresso Dark / Ivory Light Material 3 palette, adaptive Bottom Bar (<840px) vs
 * Left Navigation Rail (>=840px), auto QR code (/qr.js), Custom Upload Composer (Files, Media,
 * Folder, Text Note tiles, queue list, thumbnails, remove/clear, paste, cancel), Online Geohash
 * Channels chat integrated into the Mesh tab, and GitHub Releases auto-update popup.
 */
object DesktopWebUi {
    private fun esc(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")

    fun build(alias: String, localIp: String, port: Int, fingerprintShort: String, sharePath: String): String {
        val safeAlias = esc(alias)
        val safeIp = esc(localIp)
        val safeFp = esc(fingerprintShort)
        val safeShare = esc(sharePath)
        val baseUrl = "http://$safeIp:$port"
        return """
<!DOCTYPE html>
<html lang="en" data-theme="dark">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width,initial-scale=1.0,viewport-fit=cover" />
<title>kiraDrop · $safeAlias</title>
<link rel="icon" type="image/svg+xml" href="/icon.svg" />
<style>
  :root, [data-theme="dark"] {
    --bg: #1C1914; --surface: #231F18; --surface-high: #2D271E; --control-muted: #362E20;
    --control: #4A3F2B; --outline: #5C503C; --outline-variant: #3A3224;
    --text: #EDE7DC; --muted: #ABA294; --accent: #E5C384; --on-accent: #3A2D11;
    --accent-container: #4A3F2B; --on-accent-container: #F6E2BA;
    --ok: #81C995; --danger: #F28B82; --nav-bg: #181511;
  }
  [data-theme="light"] {
    --bg: #FCF8F0; --surface: #F4EFE4; --surface-high: #EBE4D6; --control-muted: #E7DEC9;
    --control: #E2D7C3; --outline: #C5B79E; --outline-variant: #D9CDB8;
    --text: #201C16; --muted: #5C5346; --accent: #7B5A18; --on-accent: #FFFFFF;
    --accent-container: #F3DFAF; --on-accent-container: #281B00;
    --ok: #1B7A46; --danger: #B3261E; --nav-bg: #F4EFE4;
  }
  * { box-sizing: border-box; }
  body { margin: 0; min-height: 100vh; font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; background: var(--bg); color: var(--text); line-height: 1.4; }
  .shell { display: flex; min-height: 100vh; flex-direction: column; }
  .nav-rail { display: none; }
  .main { flex: 1; padding: 16px 16px 88px; display: flex; flex-direction: column; align-items: center; }
  .wrap { width: 100%; max-width: 640px; display: flex; flex-direction: column; gap: 14px; }
  .bottom-nav { position: fixed; left: 0; right: 0; bottom: 0; background: var(--nav-bg); border-top: 1px solid var(--outline-variant); display: grid; grid-template-columns: repeat(4, 1fr); padding: 8px 6px; z-index: 30; }
  .nav-btn { border: 0; background: transparent; color: var(--muted); display: flex; flex-direction: column; align-items: center; gap: 4px; padding: 4px; cursor: pointer; font-size: 11.5px; font-weight: 600; min-height: 48px; }
  .nav-pill { width: 56px; height: 30px; border-radius: 999px; display: flex; align-items: center; justify-content: center; }
  .nav-btn svg { width: 20px; height: 20px; stroke: currentColor; fill: none; stroke-width: 1.9; stroke-linecap: round; stroke-linejoin: round; }
  .nav-btn[aria-selected="true"] { color: var(--text); }
  .nav-btn[aria-selected="true"] .nav-pill { background: var(--accent-container); color: var(--on-accent-container); }
  @media (min-width: 840px) {
    .shell { flex-direction: row; }
    .bottom-nav { display: none; }
    .nav-rail { display: flex; flex-direction: column; align-items: center; gap: 10px; width: 88px; padding: 20px 8px; background: var(--nav-bg); border-right: 1px solid var(--outline-variant); position: sticky; top: 0; height: 100vh; flex-shrink: 0; }
    .main { padding: 28px 32px 48px; }
    .wrap { max-width: 980px; }
    .two-col { display: grid !important; grid-template-columns: 1.05fr 0.95fr; gap: 16px; align-items: start; }
  }
  .topbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
  .topbar h1 { margin: 0; font-size: 22px; }
  .topbar p { margin: 2px 0 0; font-size: 12.5px; color: var(--muted); }
  .pill { font-size: 11.5px; font-weight: 600; color: var(--ok); background: var(--surface); border: 1px solid rgba(129,201,149,0.35); padding: 6px 11px; border-radius: 999px; white-space: nowrap; }
  .panel { display: flex; flex-direction: column; gap: 14px; }
  .panel[hidden] { display: none !important; }
  .two-col { display: flex; flex-direction: column; gap: 14px; }
  .card { background: var(--surface); border: 1px solid var(--outline-variant); border-radius: 22px; padding: 18px; }
  .card h2 { margin: 0 0 10px; font-size: 15px; }
  .sub { font-size: 12.5px; color: var(--muted); }
  .qr-box { width: 192px; height: 192px; background: #fff; border-radius: 18px; padding: 6px; margin: 12px auto; display: flex; align-items: center; justify-content: center; }
  .qr-box svg { width: 100%; height: 100%; display: block; }
  .link-bar { display: flex; align-items: center; gap: 8px; background: var(--bg); border: 1px solid var(--outline-variant); border-radius: 14px; padding: 8px 10px; }
  .link-text { flex: 1; min-width: 0; font-family: ui-monospace, Menlo, monospace; font-size: 12px; color: var(--accent); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .btn { border: 0; border-radius: 999px; background: var(--accent); color: var(--on-accent); font-weight: 700; font-size: 14px; padding: 12px 18px; cursor: pointer; min-height: 46px; width: 100%; }
  .btn:disabled { opacity: 0.5; cursor: not-allowed; }
  .btn-sec { border: 1px solid var(--outline-variant); background: var(--surface-high); color: var(--text); font-weight: 600; font-size: 12.5px; border-radius: 999px; padding: 7px 14px; cursor: pointer; text-decoration: none; white-space: nowrap; }
  .dropzone { border: 1.5px dashed var(--accent); background: var(--surface-high); border-radius: 18px; padding: 22px 16px; text-align: center; cursor: pointer; }
  .dropzone.drag { box-shadow: 0 0 0 3px rgba(229,195,132,0.35); }
  .tile-row { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; margin-top: 12px; }
  .tile { border: 1px solid var(--outline-variant); background: var(--surface-high); color: var(--text); border-radius: 14px; padding: 10px 6px; display: flex; flex-direction: column; align-items: center; gap: 4px; font-size: 12px; font-weight: 600; cursor: pointer; }
  .tile:hover { border-color: var(--accent); color: var(--accent); }
  .tile svg { width: 18px; height: 18px; stroke: currentColor; fill: none; stroke-width: 1.9; stroke-linecap: round; stroke-linejoin: round; }
  .q-list { display: flex; flex-direction: column; gap: 7px; margin-top: 8px; max-height: 220px; overflow-y: auto; }
  .q-item { display: flex; align-items: center; gap: 10px; background: var(--surface-high); border: 1px solid var(--outline-variant); border-radius: 12px; padding: 8px 10px; }
  .q-thumb { width: 36px; height: 36px; border-radius: 8px; object-fit: cover; background: var(--control-muted); color: var(--accent); display: flex; align-items: center; justify-content: center; font-size: 10px; font-weight: 700; flex-shrink: 0; }
  .q-meta { flex: 1; min-width: 0; }
  .q-name { font-size: 13px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .q-size { font-size: 11px; color: var(--muted); }
  .q-del { border: 0; background: transparent; color: var(--muted); cursor: pointer; font-size: 18px; padding: 2px 6px; border-radius: 99px; }
  .q-del:hover { color: var(--danger); background: var(--control-muted); }
  .note-box { margin-top: 10px; display: none; flex-direction: column; gap: 8px; background: var(--surface-high); border: 1px solid var(--outline-variant); border-radius: 14px; padding: 10px; }
  .note-box textarea { width: 100%; min-height: 64px; background: var(--bg); color: var(--text); border: 1px solid var(--outline-variant); border-radius: 10px; padding: 8px; font-size: 13px; }
  .bar-wrap { margin-top: 12px; height: 8px; background: var(--surface-high); border-radius: 99px; overflow: hidden; display: none; }
  .bar-fill { height: 100%; width: 0%; background: var(--accent); transition: width 0.12s linear; }
  .file-row { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 11px 12px; border-radius: 14px; background: var(--surface-high); margin-top: 8px; }
  .file-row span { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 13.5px; }
  .setting-row { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 12px 0; border-bottom: 1px solid var(--outline-variant); }
  .setting-row:last-child { border-bottom: 0; }
  .seg { display: inline-flex; background: var(--bg); border: 1px solid var(--outline-variant); border-radius: 999px; padding: 3px; }
  .seg button { border: 0; background: transparent; color: var(--muted); font-weight: 700; font-size: 12px; padding: 5px 11px; border-radius: 999px; cursor: pointer; }
  .seg button[aria-pressed="true"] { background: var(--accent); color: var(--on-accent); }
  .status { margin-top: 10px; font-size: 12.5px; color: var(--accent); min-height: 18px; }
  .footer { text-align: center; font-size: 11.5px; color: var(--muted); margin-top: 6px; }
  .switch { position: relative; display: inline-block; width: 46px; height: 26px; flex-shrink: 0; }
  .switch input { opacity: 0; width: 0; height: 0; }
  .slider { position: absolute; inset: 0; cursor: pointer; background: var(--bg); border: 1px solid var(--outline); border-radius: 999px; transition: 0.18s; }
  .slider::before { content: ""; position: absolute; width: 18px; height: 18px; left: 3px; top: 3px; background: var(--muted); border-radius: 50%; transition: 0.18s; }
  .switch input:checked + .slider { background: var(--accent-container); border-color: var(--accent); }
  .switch input:checked + .slider::before { transform: translateX(20px); background: var(--accent); }
  .input { width: 100%; background: var(--bg); border: 1px solid var(--outline-variant); color: var(--text); border-radius: 12px; padding: 8px 10px; font-size: 12.5px; font-family: ui-monospace, Menlo, monospace; }
  @keyframes sheetUp { from { transform: translateY(28px); opacity: 0.7; } to { transform: translateY(0); opacity: 1; } }
  .modal-backdrop { position: fixed; inset: 0; background: rgba(12,10,8,0.72); backdrop-filter: blur(4px); display: flex; align-items: flex-end; justify-content: center; padding: 0; z-index: 60; }
  .modal-backdrop[hidden] { display: none; }
  .modal { width: 100%; max-width: 520px; background: var(--surface); border-top: 1px solid var(--outline-variant); border-radius: 28px 28px 0 0; padding: 14px 20px 24px; display: flex; flex-direction: column; gap: 12px; animation: sheetUp 0.22s cubic-bezier(0.22, 1, 0.36, 1) both; max-height: 88vh; overflow-y: auto; }
  .modal::before { content: ""; display: block; width: 38px; height: 4px; border-radius: 99px; background: var(--muted); opacity: 0.4; margin: 0 auto 4px; }
  .notes { max-height: 150px; overflow: auto; background: var(--bg); border: 1px solid var(--outline-variant); border-radius: 12px; padding: 10px; font-size: 12.5px; color: var(--muted); white-space: pre-wrap; }
  .btn-row { display: flex; gap: 8px; flex-wrap: wrap; }
  .chips { display: flex; gap: 7px; flex-wrap: wrap; margin: 8px 0; }
  .chip { display: inline-flex; align-items: center; gap: 6px; padding: 6px 12px; border-radius: 999px; border: 1px solid var(--outline-variant); background: var(--surface-high); color: var(--text); font-size: 12.5px; font-weight: 600; cursor: pointer; }
  .chip[data-active="true"] { background: var(--accent-container); border-color: var(--accent); color: var(--on-accent-container); }
  .dot-live { width: 7px; height: 7px; border-radius: 99px; background: var(--ok); }
  .dot-wait { width: 7px; height: 7px; border-radius: 99px; background: var(--accent); }
  .dot-off { width: 7px; height: 7px; border-radius: 99px; background: var(--danger); }
  .chat-feed { background: var(--bg); border: 1px solid var(--outline-variant); border-radius: 16px; padding: 12px; min-height: 200px; max-height: 300px; overflow-y: auto; display: flex; flex-direction: column; gap: 8px; }
  .msg { max-width: 82%; padding: 8px 12px; border-radius: 14px; font-size: 13px; background: var(--surface-high); border: 1px solid var(--outline-variant); align-self: flex-start; }
  .msg.out { background: var(--accent-container); border-color: rgba(229,195,132,0.45); color: var(--on-accent-container); align-self: flex-end; }
  .msg-meta { font-size: 10.5px; color: var(--muted); margin-bottom: 2px; }
  .chat-composer { display: flex; gap: 8px; margin-top: 10px; }
</style>
</head>
<body>
<div class="shell">
  <nav class="nav-rail" aria-label="Main navigation">
    <img src="/icon.svg" alt="kiraDrop" style="width:44px;height:44px;border-radius:14px;margin-bottom:10px;border:1px solid var(--outline-variant);" />
    <button type="button" class="nav-btn" data-tab="receive" aria-selected="true"><span class="nav-pill"><svg viewBox="0 0 24 24"><path d="M5 12.55a11 11 0 0 1 14.08 0"/><path d="M8.53 16.11a6 6 0 0 1 6.95 0"/><circle cx="12" cy="20" r="1" fill="currentColor"/></svg></span><span>Receive</span></button>
    <button type="button" class="nav-btn" data-tab="send" aria-selected="false"><span class="nav-pill"><svg viewBox="0 0 24 24"><path d="m22 2-7 20-4-9-9-4Z"/><path d="M22 2 11 13"/></svg></span><span>Send</span></button>
    <button type="button" class="nav-btn" data-tab="mesh" aria-selected="false"><span class="nav-pill"><svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="3"/><circle cx="5" cy="6" r="2"/><circle cx="19" cy="6" r="2"/><circle cx="5" cy="18" r="2"/><circle cx="19" cy="18" r="2"/><path d="m7 7.5 3 2.5M17 7.5l-3 2.5M7 16.5l3-2.5M17 16.5l-3-2.5"/></svg></span><span>Mesh</span></button>
    <button type="button" class="nav-btn" data-tab="settings" aria-selected="false"><span class="nav-pill"><svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="3"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3M4.93 4.93l2.12 2.12M16.95 16.95l2.12 2.12M19.07 4.93l-2.12 2.12M7.05 16.95l-2.12 2.12"/></svg></span><span>Settings</span></button>
  </nav>

  <main class="main">
    <div class="wrap">
      <header class="topbar">
        <div><h1>$safeAlias</h1><p>kiraDrop Desktop · SHA-256 $safeFp</p></div>
        <span class="pill">● Online · :$port</span>
      </header>

      <section id="panel-receive" class="panel">
        <div class="two-col">
          <div class="card" style="text-align:center;">
            <h2>Scan QR to Connect</h2>
            <p class="sub">Open on your phone or another laptop on the same Wi-Fi.</p>
            <div id="qrBox" class="qr-box"></div>
            <div class="link-bar">
              <span id="serverLink" class="link-text">$baseUrl</span>
              <button type="button" class="btn-sec" id="copyBtn">Copy</button>
            </div>
          </div>
          <div class="card">
            <div style="display:flex;justify-content:space-between;align-items:center;">
              <h2 style="margin:0;">Shared &amp; Received Files</h2>
              <button type="button" class="btn-sec" onclick="loadFiles()">Refresh</button>
            </div>
            <div id="fileList" class="sub" style="margin-top:10px;">Loading files…</div>
          </div>
        </div>
      </section>

      <section id="panel-send" class="panel" hidden>
        <div class="card">
          <h2>Custom Upload to $safeAlias</h2>
          <p class="sub">Files are saved straight into <code>$safeShare</code> · drop, paste (Ctrl/Cmd+V), or choose below.</p>
          <div id="dropzone" class="dropzone" onclick="document.getElementById('pickFiles').click()">
            <div style="font-weight:700;">Drop Files, Media, or Folders Here</div>
            <div class="sub" style="margin-top:4px;">Or use the quick upload tiles below</div>
          </div>
          <input id="pickFiles" type="file" multiple hidden />
          <input id="pickMedia" type="file" multiple accept="image/*,video/*,audio/*" hidden />
          <input id="pickFolder" type="file" webkitdirectory multiple hidden />
          <div class="tile-row">
            <button type="button" class="tile" onclick="document.getElementById('pickFiles').click()"><svg viewBox="0 0 24 24"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8Z"/><path d="M14 2v6h6"/></svg><span>Files</span></button>
            <button type="button" class="tile" onclick="document.getElementById('pickMedia').click()"><svg viewBox="0 0 24 24"><rect x="3" y="3" width="18" height="18" rx="3"/><circle cx="9" cy="9" r="2"/><path d="m21 15-4-4-6 6-2-2-6 6"/></svg><span>Media</span></button>
            <button type="button" class="tile" onclick="document.getElementById('pickFolder').click()"><svg viewBox="0 0 24 24"><path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z"/></svg><span>Folder</span></button>
            <button type="button" class="tile" onclick="toggleNote()"><svg viewBox="0 0 24 24"><path d="M4 6h16M4 12h10M4 18h7"/></svg><span>Text</span></button>
          </div>
          <div id="noteBox" class="note-box">
            <textarea id="noteText" placeholder="Type a note, URL, or snippet to send as .txt…"></textarea>
            <div style="display:flex;gap:8px;justify-content:flex-end;">
              <button type="button" class="btn-sec" onclick="toggleNote(false)">Cancel</button>
              <button type="button" class="btn-sec" style="color:var(--accent);border-color:var(--accent);" onclick="addNote()">Add to Queue</button>
            </div>
          </div>
          <div id="queueWrap" hidden>
            <div style="display:flex;justify-content:space-between;align-items:center;margin-top:12px;">
              <span id="picked" class="sub"></span>
              <button type="button" class="btn-sec" style="padding:4px 10px;font-size:11.5px;" onclick="clearQueue()">Clear all</button>
            </div>
            <div id="queueList" class="q-list"></div>
          </div>
          <div id="barWrap" class="bar-wrap"><div id="barFill" class="bar-fill"></div></div>
          <div class="btn-row" style="margin-top:12px;">
            <button type="button" class="btn" id="uploadBtn" style="flex:1;" onclick="uploadFiles()" disabled>Send Queue</button>
            <button type="button" class="btn-sec" id="cancelUploadBtn" hidden onclick="cancelUpload()">Cancel</button>
          </div>
          <div id="status" class="status"></div>
        </div>
      </section>

      <section id="panel-mesh" class="panel" hidden>
        <div class="two-col">
          <div class="card">
            <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;">
              <h2 style="margin:0;">Online Geohash Channels</h2>
              <button type="button" class="btn-sec" id="geoOpenModalBtn">+ Join</button>
            </div>
            <p class="sub" style="margin:6px 0 0;">Connect with people in your area over public HTTPS relays (same wire format as Android &amp; Web).</p>
            <div id="geoChips" class="chips"></div>
            <div id="geoFeed" class="chat-feed">
              <div class="sub" style="text-align:center;margin:auto;">Tap <strong>+ Join</strong> to enter a geohash channel (e.g. <code>tdr1y</code> or <code>9q8yy</code>).</div>
            </div>
            <div class="chat-composer">
              <input id="geoMsgInput" class="input" type="text" placeholder="Message active geohash channel…" />
              <button type="button" class="btn-sec" id="geoSendBtn" style="background:var(--accent);color:var(--on-accent);border-color:var(--accent);">Send</button>
            </div>
            <div id="geoStatus" class="status"></div>
          </div>
          <div class="card">
            <h2>Local LAN Discovery &amp; Relay</h2>
            <p class="sub">This desktop node announces itself on LocalSend v2 multicast (<code>224.0.0.167:$port</code>) and relays WebRTC QR rooms at <code>/api/kiradrop/signal</code>.</p>
            <div class="setting-row"><span>Device Address</span><code>$baseUrl</code></div>
            <div class="setting-row"><span>LocalSend v2 Info</span><code>/api/localsend/v2/info</code></div>
            <div class="setting-row"><span>Shared Folder</span><code style="font-size:11.5px;">$safeShare</code></div>
          </div>
        </div>
      </section>

      <section id="panel-settings" class="panel" hidden>
        <div class="card" style="max-width:640px;">
          <h2>Settings</h2>
          <div class="setting-row">
            <div><strong>Theme</strong><div class="sub">Matches Android kiraDrop</div></div>
            <div class="seg">
              <button type="button" id="tDark" aria-pressed="true" onclick="setTheme('dark')">Dark</button>
              <button type="button" id="tLight" aria-pressed="false" onclick="setTheme('light')">Light</button>
            </div>
          </div>
          <div class="setting-row"><span>Save Directory</span><code style="font-size:11.5px;">$safeShare</code></div>
          <div class="setting-row"><span>Port</span><code>$port</code></div>
        </div>
        <div class="card" style="max-width:640px;">
          <h2>Updates</h2>
          <div class="setting-row">
            <div><strong>Auto-check updates</strong><div class="sub">Checks GitHub Releases silently on launch</div></div>
            <label class="switch" aria-label="Auto-check updates"><input type="checkbox" id="updAutoCheck" checked><span class="slider"></span></label>
          </div>
          <div class="setting-row">
            <div><strong>Auto-update from GitHub</strong><div class="sub">Automatically download matching release package</div></div>
            <label class="switch" aria-label="Auto-update from GitHub"><input type="checkbox" id="updAutoDownload" checked><span class="slider"></span></label>
          </div>
          <div class="setting-row">
            <div><strong>Source repository</strong><div class="sub">@Shubhjn4357 · <a id="updRepoLink" href="https://github.com/${DesktopUpdater.DEFAULT_REPO}" target="_blank" rel="noopener" style="color:var(--accent);text-decoration:none;">${DesktopUpdater.DEFAULT_REPO}</a></div></div>
            <span class="pill" style="color:var(--accent);border-color:rgba(229,195,132,0.35);">GitHub</span>
          </div>
          <div class="setting-row">
            <div><strong>Software update</strong><div class="sub" id="updStatusLine">Current version v${DesktopUpdater.APP_VERSION}</div></div>
            <div style="display:flex;gap:6px;">
              <button type="button" class="btn-sec" id="updDirectBtn" hidden style="background:var(--accent);color:var(--on-accent);border-color:var(--accent);">Update</button>
              <button type="button" class="btn-sec" id="updCheckBtn">Check now</button>
            </div>
          </div>
        </div>
      </section>

      <div class="footer">kiraDrop · LocalSend v2 Compatible · 100% Offline LAN · By @Shubhjn4357</div>
    </div>
  </main>

  <nav class="bottom-nav" aria-label="Main navigation">
    <button type="button" class="nav-btn" data-tab="receive" aria-selected="true"><span class="nav-pill"><svg viewBox="0 0 24 24"><path d="M5 12.55a11 11 0 0 1 14.08 0"/><path d="M8.53 16.11a6 6 0 0 1 6.95 0"/><circle cx="12" cy="20" r="1" fill="currentColor"/></svg></span><span>Receive</span></button>
    <button type="button" class="nav-btn" data-tab="send" aria-selected="false"><span class="nav-pill"><svg viewBox="0 0 24 24"><path d="m22 2-7 20-4-9-9-4Z"/><path d="M22 2 11 13"/></svg></span><span>Send</span></button>
    <button type="button" class="nav-btn" data-tab="mesh" aria-selected="false"><span class="nav-pill"><svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="3"/><circle cx="5" cy="6" r="2"/><circle cx="19" cy="6" r="2"/><circle cx="5" cy="18" r="2"/><circle cx="19" cy="18" r="2"/><path d="m7 7.5 3 2.5M17 7.5l-3 2.5M7 16.5l3-2.5M17 16.5l-3-2.5"/></svg></span><span>Mesh</span></button>
    <button type="button" class="nav-btn" data-tab="settings" aria-selected="false"><span class="nav-pill"><svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="3"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3M4.93 4.93l2.12 2.12M16.95 16.95l2.12 2.12M19.07 4.93l-2.12 2.12M7.05 16.95l-2.12 2.12"/></svg></span><span>Settings</span></button>
  </nav>

  <div id="geoModal" class="modal-backdrop" hidden role="dialog" aria-modal="true" aria-labelledby="geoModalTitle">
    <div class="modal">
      <div style="display:flex;justify-content:space-between;align-items:center;">
        <h2 id="geoModalTitle" style="margin:0;font-size:17px;">Join Online Geohash</h2>
        <button type="button" class="btn-sec" id="geoCloseModalBtn">Cancel</button>
      </div>
      <p class="sub" style="margin:0;">Enter a 3–8 character area geohash. Messages route via the public HTTPS relay below (unencrypted).</p>
      <input id="geoHashInput" class="input" type="text" maxlength="8" placeholder="e.g. tdr1y or 9q8yy" />
      <input id="geoRelayInput" class="input" type="text" value="https://ntfy.sh" placeholder="https://ntfy.sh" />
      <button type="button" class="btn" id="geoJoinConfirmBtn">Join Channel</button>
    </div>
  </div>

  <div id="updateModal" class="modal-backdrop" hidden role="dialog" aria-modal="true" aria-labelledby="updModalTitle">
    <div class="modal">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;">
        <h2 id="updModalTitle" style="margin:0;font-size:17px;">Update Available</h2>
        <button type="button" class="btn-sec" id="updCloseBtn">Later</button>
      </div>
      <div id="updModalSub" class="sub"></div>
      <div id="updModalNotes" class="notes" hidden></div>
      <div id="updModalStatus" class="status" style="margin-top:0;"></div>
      <div class="btn-row"><button type="button" class="btn" id="updDownloadBtn" style="flex:1;">Download Update</button></div>
      <div class="btn-row">
        <a class="btn-sec" id="updReleaseLink" href="#" target="_blank" rel="noopener noreferrer" style="flex:1;text-align:center;">Release Page</a>
        <button type="button" class="btn-sec" id="updSkipBtn" style="flex:1;">Skip Version</button>
      </div>
    </div>
  </div>
</div>

<script src="/qr.js"></script>
<script>
const navBtns = Array.from(document.querySelectorAll('[data-tab]'));
navBtns.forEach(b => b.addEventListener('click', () => {
  const t = b.dataset.tab;
  ['receive','send','mesh','settings'].forEach(k => document.getElementById('panel-' + k).hidden = k !== t);
  navBtns.forEach(x => x.setAttribute('aria-selected', String(x.dataset.tab === t)));
}));
function setTheme(m) {
  document.documentElement.setAttribute('data-theme', m);
  document.getElementById('tDark').setAttribute('aria-pressed', String(m === 'dark'));
  document.getElementById('tLight').setAttribute('aria-pressed', String(m === 'light'));
  try { localStorage.setItem('kd_desktop_theme', m); } catch(_) {}
}
const st = (() => { try { return localStorage.getItem('kd_desktop_theme'); } catch(_) { return null; } })();
setTheme(st || (matchMedia('(prefers-color-scheme: light)').matches ? 'light' : 'dark'));

const url = '$baseUrl';
if (window.KiraQR) {
  const svg = window.KiraQR.renderSvg(url, { label: 'Scan to open ' + url });
  if (svg) document.getElementById('qrBox').appendChild(svg);
}
document.getElementById('copyBtn').addEventListener('click', async () => {
  try { await navigator.clipboard.writeText(url); document.getElementById('copyBtn').textContent = 'Copied!'; setTimeout(() => document.getElementById('copyBtn').textContent = 'Copy', 1400); } catch(_) {}
});

function esc(s) { return String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;'); }
function fmtSize(n) { return n >= 1048576 ? (n / 1048576).toFixed(1) + ' MB' : (n >= 1024 ? (n / 1024).toFixed(1) + ' KB' : n + ' B'); }
async function loadFiles() {
  try {
    const r = await fetch('/api/fluxdrop/files');
    const items = await r.json();
    const box = document.getElementById('fileList');
    if (!items.length) { box.textContent = 'No files yet. Drop files in the Send tab or place them in $safeShare.'; return; }
    box.innerHTML = items.map(f => '<div class="file-row"><span>' + esc(f.name) + ' <small style="color:var(--muted)">(' + fmtSize(f.size) + ')</small></span><a class="btn-sec" href="/api/fluxdrop/download?name=' + encodeURIComponent(f.name) + '">Download</a></div>').join('');
  } catch(_) {}
}

// Custom Upload Composer
let pickedFiles = [], activeXhr = null, cancelled = false;
const dropzone = document.getElementById('dropzone');
const queueWrap = document.getElementById('queueWrap');
const queueList = document.getElementById('queueList');
const uploadBtn = document.getElementById('uploadBtn');
const cancelUploadBtn = document.getElementById('cancelUploadBtn');

function addFiles(files) {
  Array.from(files || []).forEach(f => {
    if (!pickedFiles.some(x => x.name === f.name && x.size === f.size && x.lastModified === f.lastModified)) pickedFiles.push(f);
  });
  renderQueue();
}
function clearQueue() { pickedFiles = []; renderQueue(); }
function toggleNote(force) {
  const b = document.getElementById('noteBox');
  const open = typeof force === 'boolean' ? force : b.style.display !== 'flex';
  b.style.display = open ? 'flex' : 'none';
  if (open) document.getElementById('noteText').focus();
}
function addNote() {
  const el = document.getElementById('noteText'); const t = (el.value || '').trim();
  if (!t) return;
  addFiles([new File([t], 'note-' + new Date().toISOString().slice(11,19).replace(/:/g,'') + '.txt', { type: 'text/plain' })]);
  el.value = ''; toggleNote(false);
}
function renderQueue() {
  const total = pickedFiles.reduce((a, f) => a + (f.size || 0), 0);
  queueWrap.hidden = pickedFiles.length === 0;
  uploadBtn.disabled = pickedFiles.length === 0;
  document.getElementById('picked').textContent = pickedFiles.length + ' item(s) · ' + fmtSize(total);
  queueList.innerHTML = '';
  pickedFiles.forEach((f, idx) => {
    const row = document.createElement('div'); row.className = 'q-item';
    if (f.type && f.type.startsWith('image/')) { const img = document.createElement('img'); img.className = 'q-thumb'; img.src = URL.createObjectURL(f); row.appendChild(img); }
    else { const b = document.createElement('div'); b.className = 'q-thumb'; b.textContent = (f.name.split('.').pop() || 'FILE').slice(0,4).toUpperCase(); row.appendChild(b); }
    const m = document.createElement('div'); m.className = 'q-meta';
    m.innerHTML = '<div class="q-name">' + esc(f.webkitRelativePath || f.name) + '</div><div class="q-size">' + fmtSize(f.size) + '</div>';
    const d = document.createElement('button'); d.type = 'button'; d.className = 'q-del'; d.textContent = '×'; d.onclick = () => { pickedFiles.splice(idx,1); renderQueue(); };
    row.appendChild(m); row.appendChild(d); queueList.appendChild(row);
  });
}
['pickFiles','pickMedia','pickFolder'].forEach(id => { const el = document.getElementById(id); el.addEventListener('change', () => { addFiles(el.files); el.value = ''; }); });
['dragenter','dragover'].forEach(ev => dropzone.addEventListener(ev, e => { e.preventDefault(); dropzone.classList.add('drag'); }));
['dragleave','drop'].forEach(ev => dropzone.addEventListener(ev, e => { e.preventDefault(); dropzone.classList.remove('drag'); }));
dropzone.addEventListener('drop', e => addFiles(e.dataTransfer.files));
window.addEventListener('paste', e => { if (e.clipboardData && e.clipboardData.files && e.clipboardData.files.length) addFiles(e.clipboardData.files); });
function cancelUpload() { cancelled = true; if (activeXhr) { try { activeXhr.abort(); } catch(_) {} } }
function xhrSend(url, file, onProg) {
  return new Promise((res, rej) => {
    const x = new XMLHttpRequest(); activeXhr = x;
    x.open('POST', url, true);
    x.upload.onprogress = e => { if (e.lengthComputable) onProg(e.loaded, e.total); };
    x.onload = () => { activeXhr = null; x.status >= 200 && x.status < 300 ? res() : rej(new Error('HTTP ' + x.status)); };
    x.onerror = () => { activeXhr = null; rej(new Error('Network error')); };
    x.onabort = () => { activeXhr = null; rej(new Error('Cancelled')); };
    x.send(file);
  });
}
async function uploadFiles() {
  const statusEl = document.getElementById('status');
  if (!pickedFiles.length) return;
  cancelled = false; uploadBtn.disabled = true; cancelUploadBtn.hidden = false;
  const barWrap = document.getElementById('barWrap'), barFill = document.getElementById('barFill');
  const filesMap = {};
  pickedFiles.forEach((f, i) => { const id = 'd-' + Date.now() + '-' + i; filesMap[id] = { id, fileName: f.name, size: f.size, fileType: f.type || 'application/octet-stream' }; });
  try {
    const prep = await fetch('/api/localsend/v2/prepare-upload', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ info: { alias: 'Web Browser', deviceType: 'web' }, files: filesMap })
    });
    if (!prep.ok) throw new Error('HTTP ' + prep.status);
    const data = await prep.json();
    const ids = Object.keys(filesMap);
    barWrap.style.display = 'block';
    for (let i = 0; i < ids.length; i++) {
      if (cancelled) throw new Error('Cancelled');
      const id = ids[i], f = pickedFiles[i], t0 = Date.now();
      await xhrSend('/api/localsend/v2/upload?sessionId=' + encodeURIComponent(data.sessionId) + '&fileId=' + encodeURIComponent(id) + '&token=' + encodeURIComponent(data.files[id]), f, (l, t) => {
        const pct = Math.round((l / Math.max(1, t)) * 100);
        const mbps = ((l / 1048576) / Math.max(0.1, (Date.now() - t0) / 1000)).toFixed(1);
        barFill.style.width = pct + '%';
        statusEl.textContent = 'Uploading ' + (i + 1) + '/' + ids.length + ' · ' + pct + '% (' + mbps + ' MB/s)';
      });
    }
    statusEl.textContent = 'Saved ' + ids.length + ' item(s) to $safeShare!';
    pickedFiles = []; renderQueue(); loadFiles();
  } catch (e) { statusEl.textContent = e.message === 'Cancelled' ? 'Upload cancelled.' : 'Upload failed: ' + e.message; }
  cancelUploadBtn.hidden = true; uploadBtn.disabled = pickedFiles.length === 0;
}

// Online Geohash Channels
let activeGeo = '', geoState = { relayUrl: 'https://ntfy.sh', channels: [] };
const geoModal = document.getElementById('geoModal');
function renderGeo(st) {
  geoState = st || geoState;
  const chips = document.getElementById('geoChips');
  const feed = document.getElementById('geoFeed');
  if (geoState.relayUrl && !document.getElementById('geoRelayInput').value) document.getElementById('geoRelayInput').value = geoState.relayUrl;
  if (!geoState.channels.length) {
    activeGeo = ''; chips.innerHTML = '';
    feed.innerHTML = '<div class="sub" style="text-align:center;margin:auto;">Tap <strong>+ Join</strong> to enter a geohash channel (e.g. <code>tdr1y</code> or <code>9q8yy</code>).</div>';
    return;
  }
  if (!geoState.channels.some(c => c.geohash === activeGeo)) activeGeo = geoState.channels[0].geohash;
  chips.innerHTML = geoState.channels.map(c => {
    const dot = c.status === 'CONNECTED' ? 'dot-live' : (c.status === 'CONNECTING' ? 'dot-wait' : 'dot-off');
    return '<span class="chip" data-active="' + (c.geohash === activeGeo) + '" onclick="selectGeo(\'' + esc(c.geohash) + '\')"><span class="' + dot + '"></span>#' + esc(c.geohash) + ' <button type="button" class="q-del" style="font-size:14px;padding:0 2px;" onclick="event.stopPropagation();leaveGeo(\'' + esc(c.geohash) + '\')">×</button></span>';
  }).join('');
  const cur = geoState.channels.find(c => c.geohash === activeGeo);
  if (!cur || !cur.messages.length) { feed.innerHTML = '<div class="sub" style="text-align:center;margin:auto;">Connected to online #' + esc(activeGeo) + '. Say hi to nearby users!</div>'; return; }
  feed.innerHTML = cur.messages.map(m => '<div class="msg' + (m.outgoing ? ' out' : '') + '"><div class="msg-meta">' + esc(m.from) + ' · ' + esc(m.platform) + '</div><div>' + esc(m.text) + '</div></div>').join('');
  feed.scrollTop = feed.scrollHeight;
}
function selectGeo(h) { activeGeo = h; renderGeo(geoState); }
async function refreshGeo() { try { const r = await fetch('/api/kiradrop/geo/state'); renderGeo(await r.json()); } catch(_) {} }
async function leaveGeo(h) {
  const r = await fetch('/api/kiradrop/geo/leave', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ geohash: h }) });
  const d = await r.json(); if (d.state) renderGeo(d.state);
}
document.getElementById('geoOpenModalBtn').addEventListener('click', () => { geoModal.hidden = false; document.getElementById('geoHashInput').focus(); });
document.getElementById('geoCloseModalBtn').addEventListener('click', () => { geoModal.hidden = true; });
document.getElementById('geoJoinConfirmBtn').addEventListener('click', async () => {
  const geohash = document.getElementById('geoHashInput').value.trim();
  const relayUrl = document.getElementById('geoRelayInput').value.trim();
  const r = await fetch('/api/kiradrop/geo/join', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ geohash, relayUrl }) });
  const d = await r.json();
  if (d.ok) { activeGeo = d.geohash; renderGeo(d.state); geoModal.hidden = true; document.getElementById('geoHashInput').value = ''; document.getElementById('geoStatus').textContent = 'Joined #' + d.geohash; }
  else document.getElementById('geoStatus').textContent = d.error || 'Could not join channel.';
});
document.getElementById('geoSendBtn').addEventListener('click', async () => {
  const inp = document.getElementById('geoMsgInput'); const text = inp.value.trim();
  if (!activeGeo || !text) return;
  const r = await fetch('/api/kiradrop/geo/send', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ geohash: activeGeo, text }) });
  const d = await r.json();
  if (d.ok) { inp.value = ''; renderGeo(d.state); document.getElementById('geoStatus').textContent = ''; }
  else document.getElementById('geoStatus').textContent = d.error || 'Send failed.';
});
document.getElementById('geoMsgInput').addEventListener('keydown', e => { if (e.key === 'Enter') document.getElementById('geoSendBtn').click(); });

loadFiles(); refreshGeo();
setInterval(loadFiles, 5000);
setInterval(refreshGeo, 2500);

// Auto-update UI
let lastUpdateInfo = null;
const updAutoCheckEl = document.getElementById('updAutoCheck');
const updAutoDownloadEl = document.getElementById('updAutoDownload');
const updRepoLink = document.getElementById('updRepoLink');
const updStatusLine = document.getElementById('updStatusLine');
const updCheckBtn = document.getElementById('updCheckBtn');
const updDirectBtn = document.getElementById('updDirectBtn');
const updModal = document.getElementById('updateModal');
function applyUpdatePrefs(p) {
  if (!p) return;
  updAutoCheckEl.checked = !!p.autoCheckUpdates;
  updAutoDownloadEl.checked = !!p.autoUpdateEnabled;
  if (p.repoSlug && updRepoLink) {
    updRepoLink.textContent = p.repoSlug;
    updRepoLink.href = 'https://github.com/' + p.repoSlug;
  }
}
async function saveUpdatePrefs(patch) {
  try {
    const r = await fetch('/api/kiradrop/update/settings', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(patch) });
    applyUpdatePrefs(await r.json());
    updStatusLine.textContent = 'Update settings saved · v${DesktopUpdater.APP_VERSION}';
  } catch (e) { updStatusLine.textContent = 'Could not save settings.'; }
}
function openUpdateModal(info) {
  lastUpdateInfo = info;
  document.getElementById('updModalTitle').textContent = info.isUpdateAvailable ? 'Update Available: v' + info.latestVersion : 'Up to date (v' + info.currentVersion + ')';
  document.getElementById('updModalSub').textContent = info.isUpdateAvailable
    ? 'Installed v' + info.currentVersion + ' → Latest v' + info.latestVersion + (info.assetName ? ' · ' + info.assetName + (info.assetSizeBytes ? ' (' + fmtSize(info.assetSizeBytes) + ')' : '') : '')
    : 'You are running the latest kiraDrop Desktop release.';
  const notes = document.getElementById('updModalNotes');
  if (info.releaseNotes) { notes.textContent = info.releaseNotes; notes.hidden = false; } else notes.hidden = true;
  document.getElementById('updModalStatus').textContent = info.downloadedMessage || '';
  document.getElementById('updDownloadBtn').hidden = !(info.isUpdateAvailable && info.assetUrl);
  document.getElementById('updSkipBtn').hidden = !info.isUpdateAvailable;
  const rel = document.getElementById('updReleaseLink');
  if (info.htmlUrl && info.htmlUrl.startsWith('https://')) { rel.href = info.htmlUrl; rel.hidden = false; } else rel.hidden = true;
  updModal.hidden = false;
}
async function checkUpdates(manual) {
  if (manual) { updCheckBtn.disabled = true; updStatusLine.textContent = 'Checking GitHub Releases…'; }
  try {
    const r = await fetch('/api/kiradrop/update/check' + (manual ? '?force=1' : ''));
    const d = await r.json();
    applyUpdatePrefs(d.prefs);
    if (!d.ok) { if (manual) updStatusLine.textContent = d.error || 'Could not reach GitHub Releases.'; return; }
    if (d.isUpdateAvailable) {
      lastUpdateInfo = d;
      updDirectBtn.hidden = false;
      updStatusLine.textContent = 'Update v' + d.latestVersion + ' available!' + (d.downloadedPath ? ' · Downloaded' : '');
      if (manual || !d.skipped) openUpdateModal(d);
    } else { updDirectBtn.hidden = true; updStatusLine.textContent = 'Up to date · v' + d.currentVersion; if (manual) openUpdateModal(d); }
  } catch (e) { if (manual) updStatusLine.textContent = 'Offline or unable to reach GitHub.'; }
  finally { updCheckBtn.disabled = false; }
}
updAutoCheckEl.addEventListener('change', () => saveUpdatePrefs({ autoCheckUpdates: updAutoCheckEl.checked }));
updAutoDownloadEl.addEventListener('change', () => saveUpdatePrefs({ autoUpdateEnabled: updAutoDownloadEl.checked }));
updDirectBtn.addEventListener('click', () => { if (lastUpdateInfo) openUpdateModal(lastUpdateInfo); else checkUpdates(true); });
updCheckBtn.addEventListener('click', () => checkUpdates(true));
document.getElementById('updCloseBtn').addEventListener('click', () => { updModal.hidden = true; });
updModal.addEventListener('click', e => { if (e.target === updModal) updModal.hidden = true; });
document.getElementById('updDownloadBtn').addEventListener('click', async () => {
  const b = document.getElementById('updDownloadBtn'); b.disabled = true;
  document.getElementById('updModalStatus').textContent = 'Downloading & verifying SHA-256…';
  try {
    const r = await fetch('/api/kiradrop/update/download', { method: 'POST' });
    const d = await r.json();
    document.getElementById('updModalStatus').textContent = d.ok ? d.message : (d.error || 'Download failed.');
    if (d.ok) updStatusLine.textContent = 'Update downloaded to ~/Downloads/kiraDrop/updates/';
  } catch (e) { document.getElementById('updModalStatus').textContent = 'Download failed: ' + e.message; }
  b.disabled = false;
});
document.getElementById('updSkipBtn').addEventListener('click', async () => {
  if (lastUpdateInfo && lastUpdateInfo.latestVersion) {
    try { await fetch('/api/kiradrop/update/skip', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ version: lastUpdateInfo.latestVersion }) }); } catch(_) {}
  }
  updModal.hidden = true;
});
fetch('/api/kiradrop/update/settings').then(r => r.json()).then(p => { applyUpdatePrefs(p); if (p.autoCheckUpdates) setTimeout(() => checkUpdates(false), 3800); }).catch(() => {});
</script>
</body>
</html>
        """.trimIndent()
    }
}
