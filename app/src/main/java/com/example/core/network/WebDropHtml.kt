package com.example.core.network

/**
 * Self-contained responsive HTML/CSS/JS Web Drop portal served directly by kiraDrop.
 * Replaces native browser file input chrome with a custom Material 3 upload composer
 * (Files, Media, Folder, Text Note tiles, drag-and-drop zone, clipboard paste,
 * editable queue with thumbnails & remove buttons, batch ZIP download, and live progress/cancel).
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
    --fp-bg: #332a1d; --input-bg: #181511; --danger: #f28b82;
  }
  @media (prefers-color-scheme: light) {
    :root {
      --bg: #f6f1e9; --card: #fffdf9; --surface: #f1e9dc; --border: #e0d4c2;
      --text: #221c15; --muted: #6e604f; --accent: #9a6f28; --accent-ink: #ffffff;
      --fp-bg: #efe2c9; --input-bg: #faf5ed; --danger: #b3261e;
    }
  }
  * { box-sizing: border-box; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
  body { margin: 0; background: var(--bg); color: var(--text); min-height: 100vh; display: flex; flex-direction: column; align-items: center; padding: 24px 14px; }
  .card { width: 100%; max-width: 580px; background: var(--card); border: 1px solid var(--border); border-radius: 24px; padding: 22px; margin-bottom: 16px; box-shadow: 0 18px 42px rgba(0,0,0,0.18); }
  .brand { display: flex; align-items: center; gap: 10px; }
  .dot { width: 11px; height: 11px; border-radius: 99px; background: var(--accent); box-shadow: 0 0 12px var(--accent); }
  h1 { font-size: 22px; margin: 0; letter-spacing: -0.3px; }
  .sub { color: var(--muted); font-size: 13px; margin-top: 6px; }
  .fp { display: inline-block; margin-top: 10px; font-family: ui-monospace, monospace; font-size: 11px; color: var(--accent); background: var(--fp-bg); padding: 4px 10px; border-radius: 999px; }
  .dropzone { margin-top: 16px; border: 1.5px dashed var(--accent); border-radius: 18px; padding: 22px 14px; text-align: center; cursor: pointer; background: var(--surface); transition: 0.18s; }
  .dropzone.drag { transform: scale(1.012); box-shadow: 0 0 0 3px rgba(229,195,132,0.35); }
  .tile-row { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; margin-top: 12px; }
  .tile { border: 1px solid var(--border); background: var(--surface); color: var(--text); border-radius: 14px; padding: 11px 6px; display: flex; flex-direction: column; align-items: center; gap: 5px; font-size: 12px; font-weight: 600; cursor: pointer; margin: 0; width: 100%; }
  .tile:hover { border-color: var(--accent); color: var(--accent); }
  .tile svg { width: 18px; height: 18px; stroke: currentColor; fill: none; stroke-width: 1.9; stroke-linecap: round; stroke-linejoin: round; }
  .queue-head { display: flex; justify-content: space-between; align-items: center; margin-top: 12px; font-size: 12.5px; color: var(--muted); }
  .queue-list { display: flex; flex-direction: column; gap: 7px; margin-top: 8px; max-height: 220px; overflow-y: auto; }
  .q-item { display: flex; align-items: center; gap: 10px; background: var(--surface); border: 1px solid var(--border); border-radius: 13px; padding: 8px 10px; }
  .q-thumb { width: 38px; height: 38px; border-radius: 9px; object-fit: cover; background: var(--fp-bg); display: flex; align-items: center; justify-content: center; font-size: 12px; font-weight: 700; color: var(--accent); flex-shrink: 0; }
  .q-meta { min-width: 0; flex: 1; }
  .q-name { font-size: 13px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .q-size { font-size: 11px; color: var(--muted); }
  .q-del { width: 30px; height: 30px; border-radius: 99px; border: 0; background: transparent; color: var(--muted); cursor: pointer; font-size: 18px; padding: 0; margin: 0; flex-shrink: 0; }
  .q-del:hover { color: var(--danger); background: var(--fp-bg); }
  .note-box { margin-top: 10px; display: none; flex-direction: column; gap: 8px; background: var(--surface); border: 1px solid var(--border); border-radius: 14px; padding: 10px; }
  .note-box textarea { width: 100%; min-height: 68px; border-radius: 10px; border: 1px solid var(--border); background: var(--input-bg); color: var(--text); padding: 8px 10px; font-size: 13px; resize: vertical; }
  .bar-wrap { margin-top: 12px; height: 8px; background: var(--surface); border-radius: 99px; overflow: hidden; display: none; }
  .bar-fill { height: 100%; width: 0%; background: var(--accent); border-radius: 99px; transition: width 0.12s linear; }
  .btn-row { display: flex; gap: 8px; margin-top: 12px; }
  .primary-btn { flex: 1; border: 0; border-radius: 999px; padding: 13px; font-size: 14.5px; font-weight: 700; background: var(--accent); color: var(--accent-ink); cursor: pointer; }
  .primary-btn:disabled { opacity: 0.5; cursor: not-allowed; }
  .sec-btn { border: 1px solid var(--border); background: var(--surface); color: var(--text); border-radius: 999px; padding: 8px 14px; font-size: 12.5px; font-weight: 600; cursor: pointer; text-decoration: none; }
  .zip-btn { background: var(--surface); color: var(--accent); border: 1px solid var(--border); margin-top: 12px; display: none; border-radius: 999px; padding: 12px; text-align: center; text-decoration: none; font-weight: 600; font-size: 14px; }
  .status { margin-top: 10px; font-size: 13px; color: var(--accent); min-height: 18px; }
  .shared-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; }
  .file-row { display: flex; justify-content: space-between; align-items: center; gap: 10px; padding: 11px 12px; border-radius: 14px; background: var(--surface); margin-top: 8px; }
  .file-row span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .file-row a { color: var(--accent); text-decoration: none; font-weight: 600; font-size: 13px; flex-shrink: 0; }
  .pin-input { width: 100%; margin-top: 10px; padding: 11px 14px; border-radius: 14px; border: 1px solid var(--border); background: var(--input-bg); color: var(--text); font-size: 14px; }
  .footer { font-size: 12px; color: var(--muted); text-align: center; }
</style>
</head>
<body>
  <div class="card">
    <div class="brand"><div class="dot"></div><h1>kiraDrop Web Portal</h1></div>
    <div class="sub">Direct Wi-Fi transfer with <strong>$safeAlias</strong> · paste, drop, or choose below</div>
    <div class="fp">SHA-256 · $safeFp</div>

    <div id="dropzone" class="dropzone" onclick="document.getElementById('pickFiles').click()">
      <div style="font-size:15px;font-weight:700">Drop Files, Media, or Folders Here</div>
      <div class="sub" style="margin-top:4px">Or tap a custom upload option below · Ctrl/Cmd+V paste supported</div>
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
      <textarea id="noteText" placeholder="Type a note, URL, or snippet to send as a text file…"></textarea>
      <div style="display:flex;gap:8px;justify-content:flex-end;">
        <button type="button" class="sec-btn" onclick="toggleNote(false)">Cancel</button>
        <button type="button" class="sec-btn" style="color:var(--accent);border-color:var(--accent);" onclick="addNoteToQueue()">Add to Queue</button>
      </div>
    </div>

    <div id="queueWrap" style="display:none">
      <div class="queue-head">
        <span id="queueSummary"></span>
        <button type="button" class="sec-btn" style="padding:4px 10px;font-size:11.5px;" onclick="clearQueue()">Clear all</button>
      </div>
      <div id="queueList" class="queue-list"></div>
    </div>

    <input id="pin" class="pin-input" type="text" placeholder="Optional 4–6 digit PIN (if enabled on phone)" maxlength="6" />
    <div id="barWrap" class="bar-wrap"><div id="barFill" class="bar-fill"></div></div>
    <div class="btn-row">
      <button id="sendBtn" class="primary-btn" onclick="uploadFiles()" disabled>Send Queue to Device</button>
      <button id="cancelBtn" class="sec-btn" onclick="cancelUpload()" style="display:none">Cancel</button>
    </div>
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
const dropzone = document.getElementById('dropzone');
const queueWrap = document.getElementById('queueWrap');
const queueList = document.getElementById('queueList');
const queueSummary = document.getElementById('queueSummary');
const sendBtn = document.getElementById('sendBtn');
const cancelBtn = document.getElementById('cancelBtn');
const barWrap = document.getElementById('barWrap');
const barFill = document.getElementById('barFill');
const statusEl = document.getElementById('status');
const zipAllBtn = document.getElementById('zipAllBtn');
const sharedCount = document.getElementById('sharedCount');
let selectedFiles = [];
let activeXhr = null;
let uploadCancelled = false;

function esc(s) { return String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;').replace(/'/g,'&#39;'); }
function fmtSize(n) { return n >= 1048576 ? (n / 1048576).toFixed(1) + ' MB' : (n >= 1024 ? (n / 1024).toFixed(1) + ' KB' : n + ' B'); }
function addFiles(files) {
  const incoming = Array.from(files || []);
  if (!incoming.length) return;
  incoming.forEach(f => {
    const exists = selectedFiles.some(x => x.name === f.name && x.size === f.size && x.lastModified === f.lastModified);
    if (!exists) selectedFiles.push(f);
  });
  renderQueue();
}
function removeAt(idx) { selectedFiles.splice(idx, 1); renderQueue(); }
function clearQueue() { selectedFiles = []; renderQueue(); }
function toggleNote(force) {
  const b = document.getElementById('noteBox');
  const open = typeof force === 'boolean' ? force : b.style.display !== 'flex';
  b.style.display = open ? 'flex' : 'none';
  if (open) document.getElementById('noteText').focus();
}
function addNoteToQueue() {
  const el = document.getElementById('noteText');
  const txt = (el.value || '').trim();
  if (!txt) return;
  const stamp = new Date().toISOString().slice(11, 19).replace(/:/g, '');
  addFiles([new File([txt], 'note-' + stamp + '.txt', { type: 'text/plain' })]);
  el.value = '';
  toggleNote(false);
}
function renderQueue() {
  const total = selectedFiles.reduce((a, f) => a + (f.size || 0), 0);
  sendBtn.disabled = selectedFiles.length === 0;
  queueWrap.style.display = selectedFiles.length ? 'block' : 'none';
  queueSummary.textContent = selectedFiles.length + ' item(s) · ' + fmtSize(total);
  queueList.innerHTML = '';
  selectedFiles.forEach((f, idx) => {
    const row = document.createElement('div');
    row.className = 'q-item';
    if (f.type && f.type.startsWith('image/')) {
      const img = document.createElement('img');
      img.className = 'q-thumb';
      img.src = URL.createObjectURL(f);
      row.appendChild(img);
    } else {
      const badge = document.createElement('div');
      badge.className = 'q-thumb';
      badge.textContent = (f.name.split('.').pop() || 'FILE').slice(0, 4).toUpperCase();
      row.appendChild(badge);
    }
    const meta = document.createElement('div');
    meta.className = 'q-meta';
    meta.innerHTML = '<div class="q-name">' + esc(f.webkitRelativePath || f.name) + '</div><div class="q-size">' + fmtSize(f.size) + '</div>';
    const del = document.createElement('button');
    del.type = 'button'; del.className = 'q-del'; del.textContent = '×'; del.title = 'Remove';
    del.onclick = () => removeAt(idx);
    row.appendChild(meta); row.appendChild(del);
    queueList.appendChild(row);
  });
}

['pickFiles', 'pickMedia', 'pickFolder'].forEach(id => {
  const el = document.getElementById(id);
  el.addEventListener('change', () => { addFiles(el.files); el.value = ''; });
});
['dragenter','dragover'].forEach(ev => dropzone.addEventListener(ev, e => { e.preventDefault(); dropzone.classList.add('drag'); }));
['dragleave','drop'].forEach(ev => dropzone.addEventListener(ev, e => { e.preventDefault(); dropzone.classList.remove('drag'); }));
dropzone.addEventListener('drop', e => addFiles(e.dataTransfer.files));
window.addEventListener('paste', e => {
  if (e.clipboardData && e.clipboardData.files && e.clipboardData.files.length) addFiles(e.clipboardData.files);
});

function cancelUpload() {
  uploadCancelled = true;
  if (activeXhr) { try { activeXhr.abort(); } catch (_) {} }
}
function xhrUpload(url, file, onProgress) {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    activeXhr = xhr;
    xhr.open('POST', url, true);
    xhr.upload.onprogress = e => { if (e.lengthComputable) onProgress(e.loaded, e.total); };
    xhr.onload = () => { activeXhr = null; xhr.status >= 200 && xhr.status < 300 ? resolve() : reject(new Error('HTTP ' + xhr.status)); };
    xhr.onerror = () => { activeXhr = null; reject(new Error('Network dropped')); };
    xhr.onabort = () => { activeXhr = null; reject(new Error('Cancelled')); };
    xhr.send(file);
  });
}
async function uploadFiles() {
  if (!selectedFiles.length) return;
  uploadCancelled = false;
  sendBtn.disabled = true; cancelBtn.style.display = 'inline-block';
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
    if (prep.status === 401) { statusEl.textContent = 'PIN required or incorrect.'; return; }
    if (!prep.ok) { statusEl.textContent = 'Transfer declined (' + prep.status + ').'; return; }
    const data = await prep.json();
    const ids = Object.keys(filesMap);
    barWrap.style.display = 'block';
    for (let i = 0; i < ids.length; i++) {
      if (uploadCancelled) throw new Error('Cancelled');
      const id = ids[i], f = selectedFiles[i], t0 = Date.now();
      const url = '/api/localsend/v2/upload?sessionId=' + encodeURIComponent(data.sessionId) + '&fileId=' + encodeURIComponent(id) + '&token=' + encodeURIComponent(data.files[id]);
      await xhrUpload(url, f, (loaded, total) => {
        const pct = Math.round((loaded / Math.max(1, total)) * 100);
        const mbps = ((loaded / 1048576) / Math.max(0.1, (Date.now() - t0) / 1000)).toFixed(1);
        barFill.style.width = pct + '%';
        statusEl.textContent = 'Sending ' + (i + 1) + '/' + ids.length + ' · ' + pct + '% (' + mbps + ' MB/s)';
      });
    }
    barFill.style.width = '100%';
    statusEl.textContent = 'All ' + ids.length + ' item(s) transferred!';
    selectedFiles = []; renderQueue();
  } catch (err) {
    statusEl.textContent = err.message === 'Cancelled' ? 'Upload cancelled.' : 'Error: ' + err.message;
  } finally {
    cancelBtn.style.display = 'none';
    sendBtn.disabled = selectedFiles.length === 0;
  }
}

async function loadShared() {
  try {
    const res = await fetch('/api/fluxdrop/files');
    const items = await res.json();
    const host = document.getElementById('sharedList');
    if (!items.length) {
      sharedCount.textContent = ''; zipAllBtn.style.display = 'none';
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
