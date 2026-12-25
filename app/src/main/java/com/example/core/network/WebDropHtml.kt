package com.example.core.network

/**
 * Self-contained responsive HTML/CSS/JS Web Drop portal served directly by kiraDrop.
 * Features auto dark/light theme matching, drag-and-drop highlighting, instant photo thumbnails,
 * safe HTML escaping, batch ZIP download, and live XHR upload progress bars with MB/s speed readout.
 */
object WebDropHtml {
    private fun escapeAttr(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")

    fun build(deviceAlias: String, fingerprintShort: String): String {
        val safeAlias = escapeAttr(deviceAlias)
        val safeFp = escapeAttr(fingerprintShort)
        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width,initial-scale=1.0" />
<title>kiraDrop · $safeAlias</title>
<style>
  :root {
    --bg: #1c1914; --card: #24201a; --surface: #2c261f; --border: #3a3329;
    --text: #f5efe6; --muted: #b8aa97; --accent: #e5c384; --accent-ink: #241b0c;
    --fp-bg: #332a1d; --input-bg: #181511;
  }
  @media (prefers-color-scheme: light) {
    :root {
      --bg: #f6f1e9; --card: #fffdf9; --surface: #f1e9dc; --border: #e0d4c2;
      --text: #221c15; --muted: #6e604f; --accent: #9a6f28; --accent-ink: #ffffff;
      --fp-bg: #efe2c9; --input-bg: #faf5ed;
    }
  }
  * { box-sizing: border-box; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
  body { margin: 0; background: var(--bg); color: var(--text); min-height: 100vh; display: flex; flex-direction: column; align-items: center; padding: 28px 16px; }
  .card { width: 100%; max-width: 560px; background: var(--card); border: 1px solid var(--border); border-radius: 24px; padding: 24px; margin-bottom: 18px; box-shadow: 0 18px 42px rgba(0,0,0,0.18); }
  .brand { display: flex; align-items: center; gap: 10px; }
  .dot { width: 12px; height: 12px; border-radius: 99px; background: var(--accent); box-shadow: 0 0 12px var(--accent); }
  h1 { font-size: 24px; margin: 0; letter-spacing: -0.3px; }
  .sub { color: var(--muted); font-size: 13px; margin-top: 6px; }
  .fp { display: inline-block; margin-top: 10px; font-family: monospace; font-size: 11px; color: var(--accent); background: var(--fp-bg); padding: 4px 10px; border-radius: 999px; }
  .dropzone { margin-top: 18px; border: 1.5px dashed var(--accent); border-radius: 18px; padding: 28px 16px; text-align: center; cursor: pointer; background: var(--surface); transition: 0.2s; }
  .dropzone.drag { transform: scale(1.015); box-shadow: 0 0 0 3px rgba(229,195,132,0.35); }
  .thumbs { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 12px; }
  .thumb { width: 56px; height: 56px; object-fit: cover; border-radius: 12px; border: 1px solid var(--border); }
  .bar-wrap { margin-top: 12px; height: 8px; background: var(--surface); border-radius: 99px; overflow: hidden; display: none; }
  .bar-fill { height: 100%; width: 0%; background: var(--accent); border-radius: 99px; transition: width 0.12s linear; }
  button, .zip-btn { margin-top: 14px; width: 100%; border: 0; border-radius: 999px; padding: 14px; font-size: 15px; font-weight: 600; background: var(--accent); color: var(--accent-ink); cursor: pointer; display: block; text-align: center; text-decoration: none; }
  button:disabled { opacity: 0.5; cursor: not-allowed; }
  .zip-btn { background: var(--surface); color: var(--accent); border: 1px solid var(--border); margin-top: 12px; display: none; }
  .status { margin-top: 12px; font-size: 13px; color: var(--accent); min-height: 20px; }
  .shared-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; }
  .file-row { display: flex; justify-content: space-between; align-items: center; gap: 10px; padding: 12px; border-radius: 14px; background: var(--surface); margin-top: 8px; }
  .file-row span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .file-row a { color: var(--accent); text-decoration: none; font-weight: 600; font-size: 13px; flex-shrink: 0; }
  .pin-input { width: 100%; margin-top: 10px; padding: 11px 14px; border-radius: 14px; border: 1px solid var(--border); background: var(--input-bg); color: var(--text); font-size: 14px; }
  .footer { font-size: 12px; color: var(--muted); text-align: center; }
</style>
</head>
<body>
  <div class="card">
    <div class="brand"><div class="dot"></div><h1>kiraDrop Web Portal</h1></div>
    <div class="sub">Direct Wi-Fi transfer with <strong>$safeAlias</strong> · auto-matches light/dark mode</div>
    <div class="fp">SHA-256 · $safeFp</div>
    <div id="dropzone" class="dropzone" onclick="document.getElementById('picker').click()">
      <div style="font-size:15px;font-weight:600">Select or Drop Files to Send</div>
      <div class="sub">Photos, videos, PDFs, ZIPs, docs — multi-file supported</div>
      <input id="picker" type="file" multiple style="display:none" />
    </div>
    <div id="thumbs" class="thumbs"></div>
    <input id="pin" class="pin-input" type="text" placeholder="Optional 4–6 digit PIN (if enabled on phone)" maxlength="6" />
    <div id="picked" class="sub"></div>
    <div id="barWrap" class="bar-wrap"><div id="barFill" class="bar-fill"></div></div>
    <button id="sendBtn" onclick="uploadFiles()">Send Files to Device</button>
    <div id="status" class="status"></div>
  </div>
  <div class="card">
    <div class="shared-head">
      <div style="font-weight:600;font-size:16px">Files Shared by $safeAlias</div>
      <span id="sharedCount" class="sub" style="margin-top:0"></span>
    </div>
    <div id="sharedList" class="sub">Checking available files…</div>
    <a id="zipAllBtn" class="zip-btn" href="/api/fluxdrop/download-all">Download All as ZIP</a>
  </div>
  <div id="folderCard" class="card" style="display:none">
    <div class="shared-head">
      <div style="font-weight:600;font-size:16px" id="folderTitle">Shared Folder</div>
      <span id="folderCount" class="sub" style="margin-top:0"></span>
    </div>
    <input id="folderSearch" class="pin-input" type="search" placeholder="Search files in shared folder…" oninput="loadSharedFolder()" />
    <div id="folderList" class="sub" style="margin-top:8px"></div>
  </div>
  <div class="footer">kiraDrop · By @Shubhjn4357 · LocalSend v2 Compatible</div>
<script>
const picker = document.getElementById('picker');
const dropzone = document.getElementById('dropzone');
const picked = document.getElementById('picked');
const thumbs = document.getElementById('thumbs');
const barWrap = document.getElementById('barWrap');
const barFill = document.getElementById('barFill');
const statusEl = document.getElementById('status');
const zipAllBtn = document.getElementById('zipAllBtn');
const sharedCount = document.getElementById('sharedCount');
let selectedFiles = [];

function esc(s) {
  return String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;');
}

function showSelection(files) {
  selectedFiles = Array.from(files || []);
  picked.textContent = selectedFiles.length ? selectedFiles.length + ' file(s) ready' : '';
  thumbs.innerHTML = '';
  selectedFiles.slice(0, 8).forEach(f => {
    if (f.type && f.type.startsWith('image/')) {
      const img = document.createElement('img');
      img.className = 'thumb';
      img.src = URL.createObjectURL(f);
      thumbs.appendChild(img);
    }
  });
}

picker.addEventListener('change', () => showSelection(picker.files));
['dragenter','dragover'].forEach(ev => dropzone.addEventListener(ev, e => { e.preventDefault(); dropzone.classList.add('drag'); }));
['dragleave','drop'].forEach(ev => dropzone.addEventListener(ev, e => { e.preventDefault(); dropzone.classList.remove('drag'); }));
dropzone.addEventListener('drop', e => showSelection(e.dataTransfer.files));

function xhrUpload(url, file, onProgress) {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open('POST', url, true);
    xhr.upload.onprogress = e => { if (e.lengthComputable) onProgress(e.loaded, e.total); };
    xhr.onload = () => xhr.status >= 200 && xhr.status < 300 ? resolve() : reject(new Error('HTTP ' + xhr.status));
    xhr.onerror = () => reject(new Error('Network dropped'));
    xhr.send(file);
  });
}

async function uploadFiles() {
  if (!selectedFiles.length) { statusEl.textContent = 'Pick or drop at least one file first.'; return; }
  const btn = document.getElementById('sendBtn'); btn.disabled = true;
  const filesMap = {};
  selectedFiles.forEach((f, idx) => {
    const id = 'web-' + Date.now() + '-' + idx;
    filesMap[id] = { id, fileName: f.name, size: f.size, fileType: f.type || 'application/octet-stream' };
  });
  const pin = document.getElementById('pin').value.trim();
  const q = pin ? '?pin=' + encodeURIComponent(pin) : '';
  statusEl.textContent = 'Waiting for approval on ' + '$safeAlias' + '…';
  try {
    const prep = await fetch('/api/localsend/v2/prepare-upload' + q, {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ info: { alias: 'Web Browser', version: '2.0', deviceModel: navigator.platform || 'Browser', deviceType: 'web', fingerprint: 'web-' + Math.random().toString(36).slice(2) }, files: filesMap })
    });
    if (prep.status === 401) { statusEl.textContent = 'PIN required or incorrect.'; btn.disabled = false; return; }
    if (!prep.ok) { statusEl.textContent = 'Transfer declined (' + prep.status + ').'; btn.disabled = false; return; }
    const data = await prep.json();
    const ids = Object.keys(filesMap);
    barWrap.style.display = 'block';
    for (let i = 0; i < ids.length; i++) {
      const id = ids[i];
      const f = selectedFiles[i];
      const t0 = Date.now();
      const url = '/api/localsend/v2/upload?sessionId=' + encodeURIComponent(data.sessionId) + '&fileId=' + encodeURIComponent(id) + '&token=' + encodeURIComponent(data.files[id]);
      await xhrUpload(url, f, (loaded, total) => {
        const pct = Math.round((loaded / total) * 100);
        const mbps = ((loaded / 1048576) / Math.max(0.1, (Date.now() - t0) / 1000)).toFixed(1);
        barFill.style.width = pct + '%';
        statusEl.textContent = 'Sending ' + (i + 1) + '/' + ids.length + ' · ' + pct + '% (' + mbps + ' MB/s)';
      });
    }
    barFill.style.width = '100%';
    statusEl.textContent = 'All ' + ids.length + ' file(s) transferred!';
    selectedFiles = []; picker.value = ''; picked.textContent = ''; thumbs.innerHTML = '';
  } catch (err) {
    statusEl.textContent = 'Error: ' + err.message;
  }
  btn.disabled = false;
}

async function loadShared() {
  try {
    const res = await fetch('/api/fluxdrop/files');
    const items = await res.json();
    const host = document.getElementById('sharedList');
    if (!items.length) {
      sharedCount.textContent = '';
      zipAllBtn.style.display = 'none';
      host.textContent = 'Queue files on the phone to download them here.';
      return;
    }
    sharedCount.textContent = items.length + ' file(s)';
    zipAllBtn.style.display = items.length > 1 ? 'block' : 'none';
    host.innerHTML = items.map(f => '<div class="file-row"><span>' + esc(f.name) + '</span><a href="/api/fluxdrop/download?id=' + encodeURIComponent(f.id) + '">Download</a></div>').join('');
  } catch (_) {}
}
async function loadSharedFolder() {
  try {
    const q = encodeURIComponent((document.getElementById('folderSearch').value || '').trim());
    const res = await fetch('/api/kiradrop/shared-folder' + (q ? '?q=' + q : ''));
    const data = await res.json();
    const card = document.getElementById('folderCard');
    if (!data.enabled) { card.style.display = 'none'; return; }
    card.style.display = 'block';
    document.getElementById('folderTitle').textContent = data.label || 'Shared Folder';
    const files = data.files || [];
    document.getElementById('folderCount').textContent = files.length + ' file(s)';
    const host = document.getElementById('folderList');
    if (!files.length) { host.textContent = 'No matching files.'; return; }
    host.innerHTML = files.map(f => '<div class="file-row"><span>' + esc(f.name) + '</span><a href="/api/kiradrop/shared-folder/download?name=' + encodeURIComponent(f.name) + '">Download</a></div>').join('');
  } catch (_) {}
}
loadShared(); loadSharedFolder(); setInterval(() => { loadShared(); loadSharedFolder(); }, 5000);
</script>
</body>
</html>
""".trimIndent()
    }
}
