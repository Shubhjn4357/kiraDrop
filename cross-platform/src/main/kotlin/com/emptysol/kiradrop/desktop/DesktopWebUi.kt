package com.emptysol.kiradrop.desktop

/**
 * Responsive Android-matching Web UI served by kiraDrop Desktop (Linux, Windows, macOS).
 * Matches Espresso Dark / Ivory Light Material 3 palette, adaptive Bottom Bar (<840px) vs
 * Left Navigation Rail (>=840px), auto QR code (/qr.js), drag-and-drop upload, live shared folder
 * downloads, and WebRTC signaling room support.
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
    .wrap { max-width: 960px; }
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
  .dropzone { border: 1.5px dashed var(--accent); background: var(--surface-high); border-radius: 18px; padding: 26px 16px; text-align: center; cursor: pointer; }
  .dropzone.drag { box-shadow: 0 0 0 3px rgba(229,195,132,0.35); }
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
  .modal-backdrop { position: fixed; inset: 0; background: rgba(12,10,8,0.82); display: flex; align-items: center; justify-content: center; padding: 18px; z-index: 60; }
  .modal-backdrop[hidden] { display: none; }
  .modal { width: 100%; max-width: 420px; background: var(--surface); border: 1px solid var(--outline-variant); border-radius: 22px; padding: 20px; display: flex; flex-direction: column; gap: 12px; }
  .notes { max-height: 150px; overflow: auto; background: var(--bg); border: 1px solid var(--outline-variant); border-radius: 12px; padding: 10px; font-size: 12.5px; color: var(--muted); white-space: pre-wrap; }
  .btn-row { display: flex; gap: 8px; flex-wrap: wrap; }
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
          <h2>Send Files to $safeAlias</h2>
          <p class="sub">Files are saved straight into <code>$safeShare</code> on this computer.</p>
          <div id="dropzone" class="dropzone" onclick="document.getElementById('picker').click()">
            <div style="font-weight:700;">Select or Drop Files Here</div>
            <div class="sub" style="margin-top:4px;">Photos, videos, PDFs, ZIPs, apps — multi-file supported</div>
            <input id="picker" type="file" multiple style="display:none" />
          </div>
          <div id="picked" class="sub" style="margin-top:8px;"></div>
          <div id="barWrap" class="bar-wrap"><div id="barFill" class="bar-fill"></div></div>
          <button type="button" class="btn" id="uploadBtn" style="margin-top:12px;" onclick="uploadFiles()">Send Files</button>
          <div id="status" class="status"></div>
        </div>
      </section>

      <section id="panel-mesh" class="panel" hidden>
        <div class="card">
          <h2>Local LAN Discovery &amp; Relay</h2>
          <p class="sub">This desktop node announces itself on LocalSend v2 multicast (<code>224.0.0.167:$port</code>) and relays WebRTC QR rooms at <code>/api/kiradrop/signal</code>.</p>
          <div class="setting-row"><span>Device Address</span><code>$baseUrl</code></div>
          <div class="setting-row"><span>LocalSend v2 Info</span><code>/api/localsend/v2/info</code></div>
          <div class="setting-row"><span>Shared Folder</span><code style="font-size:11.5px;">$safeShare</code></div>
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
          <div class="setting-row" style="flex-direction:column;align-items:stretch;">
            <div><strong>GitHub repository</strong><div class="sub">owner/repo used for releases</div></div>
            <div style="display:flex;gap:8px;margin-top:8px;">
              <input id="updRepoInput" class="input" type="text" value="${DesktopUpdater.DEFAULT_REPO}" placeholder="owner/repo" />
              <button type="button" class="btn-sec" id="updSaveRepoBtn">Save</button>
            </div>
          </div>
          <div class="setting-row">
            <div><strong>Check for updates</strong><div class="sub" id="updStatusLine">Current version v${DesktopUpdater.APP_VERSION}</div></div>
            <button type="button" class="btn-sec" id="updCheckBtn">Check now</button>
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
  <div id="updateModal" class="modal-backdrop" hidden role="dialog" aria-modal="true" aria-labelledby="updModalTitle">
    <div class="modal">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;">
        <h2 id="updModalTitle" style="margin:0;font-size:17px;">Update Available</h2>
        <button type="button" class="btn-sec" id="updCloseBtn">Later</button>
      </div>
      <div id="updModalSub" class="sub"></div>
      <div id="updModalNotes" class="notes" hidden></div>
      <div id="updModalStatus" class="status" style="margin-top:0;"></div>
      <div class="btn-row">
        <button type="button" class="btn" id="updDownloadBtn" style="flex:1;">Download Update</button>
      </div>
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
let pickedFiles = [];
const picker = document.getElementById('picker');
const dropzone = document.getElementById('dropzone');
function setPicked(files) { pickedFiles = Array.from(files || []); document.getElementById('picked').textContent = pickedFiles.length ? pickedFiles.length + ' file(s) ready' : ''; }
picker.addEventListener('change', () => setPicked(picker.files));
['dragenter','dragover'].forEach(ev => dropzone.addEventListener(ev, e => { e.preventDefault(); dropzone.classList.add('drag'); }));
['dragleave','drop'].forEach(ev => dropzone.addEventListener(ev, e => { e.preventDefault(); dropzone.classList.remove('drag'); }));
dropzone.addEventListener('drop', e => setPicked(e.dataTransfer.files));

function xhrSend(url, file, onProg) {
  return new Promise((res, rej) => {
    const x = new XMLHttpRequest();
    x.open('POST', url, true);
    x.upload.onprogress = e => { if (e.lengthComputable) onProg(e.loaded, e.total); };
    x.onload = () => x.status >= 200 && x.status < 300 ? res() : rej(new Error('HTTP ' + x.status));
    x.onerror = () => rej(new Error('Network error'));
    x.send(file);
  });
}
async function uploadFiles() {
  const statusEl = document.getElementById('status');
  if (!pickedFiles.length) { statusEl.textContent = 'Select at least one file first.'; return; }
  const btn = document.getElementById('uploadBtn'); btn.disabled = true;
  const barWrap = document.getElementById('barWrap'); const barFill = document.getElementById('barFill');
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
      const id = ids[i], f = pickedFiles[i];
      await xhrSend('/api/localsend/v2/upload?sessionId=' + encodeURIComponent(data.sessionId) + '&fileId=' + encodeURIComponent(id) + '&token=' + encodeURIComponent(data.files[id]), f, (l, t) => {
        const pct = Math.round((l / Math.max(1, t)) * 100);
        barFill.style.width = pct + '%';
        statusEl.textContent = 'Uploading ' + (i + 1) + '/' + ids.length + ' · ' + pct + '%';
      });
    }
    statusEl.textContent = 'Saved ' + ids.length + ' file(s) to $safeShare!';
    pickedFiles = []; picker.value = ''; document.getElementById('picked').textContent = '';
    loadFiles();
  } catch (e) { statusEl.textContent = 'Upload failed: ' + e.message; }
  btn.disabled = false;
}
loadFiles();
setInterval(loadFiles, 5000);

let lastUpdateInfo = null;
const updAutoCheckEl = document.getElementById('updAutoCheck');
const updAutoDownloadEl = document.getElementById('updAutoDownload');
const updRepoInput = document.getElementById('updRepoInput');
const updStatusLine = document.getElementById('updStatusLine');
const updCheckBtn = document.getElementById('updCheckBtn');
const updModal = document.getElementById('updateModal');
const updModalTitle = document.getElementById('updModalTitle');
const updModalSub = document.getElementById('updModalSub');
const updModalNotes = document.getElementById('updModalNotes');
const updModalStatus = document.getElementById('updModalStatus');
const updDownloadBtn = document.getElementById('updDownloadBtn');
const updReleaseLink = document.getElementById('updReleaseLink');
const updSkipBtn = document.getElementById('updSkipBtn');

function applyUpdatePrefs(p) {
  if (!p) return;
  updAutoCheckEl.checked = !!p.autoCheckUpdates;
  updAutoDownloadEl.checked = !!p.autoUpdateEnabled;
  if (p.repoSlug) updRepoInput.value = p.repoSlug;
}
async function saveUpdatePrefs(patch) {
  try {
    const r = await fetch('/api/kiradrop/update/settings', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(patch)
    });
    const saved = await r.json();
    applyUpdatePrefs(saved);
    updStatusLine.textContent = 'Update settings saved · v${DesktopUpdater.APP_VERSION}';
  } catch (e) { updStatusLine.textContent = 'Could not save settings.'; }
}
function openUpdateModal(info) {
  lastUpdateInfo = info;
  updModalTitle.textContent = info.isUpdateAvailable ? 'Update Available: v' + info.latestVersion : 'Up to date (v' + info.currentVersion + ')';
  updModalSub.textContent = info.isUpdateAvailable
    ? 'Installed v' + info.currentVersion + ' → Latest v' + info.latestVersion + (info.assetName ? ' · ' + info.assetName + (info.assetSizeBytes ? ' (' + fmtSize(info.assetSizeBytes) + ')' : '') : '')
    : 'You are running the latest kiraDrop Desktop release.';
  if (info.releaseNotes) { updModalNotes.textContent = info.releaseNotes; updModalNotes.hidden = false; } else { updModalNotes.hidden = true; }
  updModalStatus.textContent = info.downloadedMessage || '';
  updDownloadBtn.hidden = !(info.isUpdateAvailable && info.assetUrl);
  updSkipBtn.hidden = !info.isUpdateAvailable;
  if (info.htmlUrl && info.htmlUrl.startsWith('https://')) { updReleaseLink.href = info.htmlUrl; updReleaseLink.hidden = false; } else { updReleaseLink.hidden = true; }
  updModal.hidden = false;
}
async function checkUpdates(manual) {
  if (manual) { updCheckBtn.disabled = true; updStatusLine.textContent = 'Checking GitHub Releases…'; }
  try {
    const r = await fetch('/api/kiradrop/update/check' + (manual ? '?force=1' : ''));
    const d = await r.json();
    applyUpdatePrefs(d.prefs);
    if (!d.ok) {
      if (manual) updStatusLine.textContent = d.error || 'Could not reach GitHub Releases.';
      return;
    }
    if (d.isUpdateAvailable) {
      updStatusLine.textContent = 'Update v' + d.latestVersion + ' available!' + (d.downloadedPath ? ' · Downloaded' : '');
      if (manual || !d.skipped) openUpdateModal(d);
    } else {
      updStatusLine.textContent = 'Up to date · v' + d.currentVersion;
      if (manual) openUpdateModal(d);
    }
  } catch (e) {
    if (manual) updStatusLine.textContent = 'Offline or unable to reach GitHub.';
  } finally {
    updCheckBtn.disabled = false;
  }
}
updAutoCheckEl.addEventListener('change', () => saveUpdatePrefs({ autoCheckUpdates: updAutoCheckEl.checked }));
updAutoDownloadEl.addEventListener('change', () => saveUpdatePrefs({ autoUpdateEnabled: updAutoDownloadEl.checked }));
document.getElementById('updSaveRepoBtn').addEventListener('click', () => saveUpdatePrefs({ repoSlug: updRepoInput.value.trim() }));
updCheckBtn.addEventListener('click', () => checkUpdates(true));
document.getElementById('updCloseBtn').addEventListener('click', () => { updModal.hidden = true; });
updModal.addEventListener('click', e => { if (e.target === updModal) updModal.hidden = true; });
updDownloadBtn.addEventListener('click', async () => {
  updDownloadBtn.disabled = true;
  updModalStatus.textContent = 'Downloading & verifying SHA-256…';
  try {
    const r = await fetch('/api/kiradrop/update/download', { method: 'POST' });
    const d = await r.json();
    updModalStatus.textContent = d.ok ? d.message : (d.error || 'Download failed.');
    if (d.ok) updStatusLine.textContent = 'Update downloaded to ~/Downloads/kiraDrop/updates/';
  } catch (e) { updModalStatus.textContent = 'Download failed: ' + e.message; }
  updDownloadBtn.disabled = false;
});
updSkipBtn.addEventListener('click', async () => {
  if (!lastUpdateInfo || !lastUpdateInfo.latestVersion) return;
  try {
    await fetch('/api/kiradrop/update/skip', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ version: lastUpdateInfo.latestVersion })
    });
  } catch (_) {}
  updModal.hidden = true;
});
fetch('/api/kiradrop/update/settings').then(r => r.json()).then(p => {
  applyUpdatePrefs(p);
  if (p.autoCheckUpdates) setTimeout(() => checkUpdates(false), 3800);
}).catch(() => {});
</script>
</body>
</html>
        """.trimIndent()
    }
}
