package com.example.core.network

/**
 * Self-contained responsive HTML/CSS/JS Web Drop portal served directly by FluxDrop.
 * Enables iOS, macOS, Windows, Linux, and Chromebooks to share or download files over LAN
 * using only a web browser — zero client installation required.
 */
object WebDropHtml {
    fun build(deviceAlias: String, fingerprintShort: String): String = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width,initial-scale=1.0" />
<title>kiraDrop · $deviceAlias</title>
<style>
  :root { color-scheme: dark; }
  * { box-sizing: border-box; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
  body { margin: 0; background: #1c1914; color: #f5efe6; min-height: 100vh; display: flex; flex-direction: column; align-items: center; padding: 28px 16px; }
  .card { width: 100%; max-width: 560px; background: #24201a; border: 1px solid #3a3329; border-radius: 22px; padding: 24px; margin-bottom: 18px; box-shadow: 0 20px 50px rgba(0,0,0,0.45); }
  .brand { display: flex; align-items: center; gap: 10px; }
  .dot { width: 12px; height: 12px; border-radius: 99px; background: #e5c384; box-shadow: 0 0 12px #e5c384; }
  h1 { font-size: 24px; margin: 0; letter-spacing: -0.3px; }
  .sub { color: #b8aa97; font-size: 13px; margin-top: 6px; }
  .fp { display: inline-block; margin-top: 10px; font-family: monospace; font-size: 11px; color: #e5c384; background: #332a1d; padding: 4px 10px; border-radius: 999px; }
  .dropzone { margin-top: 18px; border: 1.5px dashed #e5c38477; border-radius: 16px; padding: 28px 16px; text-align: center; cursor: pointer; background: #2c261f; transition: 0.2s; }
  .dropzone:hover { border-color: #e5c384; background: #362e24; }
  button { margin-top: 14px; width: 100%; border: 0; border-radius: 14px; padding: 14px; font-size: 15px; font-weight: 600; background: #e5c384; color: #241b0c; cursor: pointer; }
  button:disabled { opacity: 0.5; cursor: not-allowed; }
  .status { margin-top: 12px; font-size: 13px; color: #e5c384; min-height: 20px; }
  .file-row { display: flex; justify-content: space-between; align-items: center; gap: 10px; padding: 12px; border-radius: 12px; background: #2c261f; margin-top: 8px; }
  .file-row a { color: #e5c384; text-decoration: none; font-weight: 600; font-size: 13px; }
  .pin-input { width: 100%; margin-top: 10px; padding: 11px 14px; border-radius: 12px; border: 1px solid #3a3329; background: #181511; color: #f5efe6; font-size: 14px; }
  .footer { font-size: 12px; color: #8c7e6d; text-align: center; }
</style>
</head>
<body>
  <div class="card">
    <div class="brand"><div class="dot"></div><h1>kiraDrop Web Portal</h1></div>
    <div class="sub">Connected directly over local Wi-Fi to <strong>$deviceAlias</strong></div>
    <div class="fp">SHA-256 · $fingerprintShort</div>
    <div class="dropzone" onclick="document.getElementById('picker').click()">
      <div style="font-size:15px;font-weight:600">Select or Drop Files to Send</div>
      <div style="font-size:12px;color:#94a3b8;margin-top:6px">Photos, videos, PDFs, ZIPs, docs — multi-file supported</div>
      <input id="picker" type="file" multiple style="display:none" />
    </div>
    <input id="pin" class="pin-input" type="text" placeholder="Optional 6-digit PIN (if enabled on phone)" maxlength="6" />
    <div id="picked" class="sub"></div>
    <button id="sendBtn" onclick="uploadFiles()">Beam Files to Device</button>
    <div id="status" class="status"></div>
  </div>
  <div class="card">
    <div style="font-weight:600;font-size:16px">Files Shared by $deviceAlias</div>
    <div id="sharedList" class="sub">Checking available files…</div>
  </div>
  <div class="footer">kiraDrop · By @Shubhjn4357 · LocalSend v2 Compatible</div>
<script>
const picker = document.getElementById('picker');
const picked = document.getElementById('picked');
const statusEl = document.getElementById('status');
picker.addEventListener('change', () => {
  picked.textContent = picker.files.length ? picker.files.length + ' file(s) ready' : '';
});
async function uploadFiles() {
  if (!picker.files.length) { statusEl.textContent = 'Pick at least one file first.'; return; }
  const btn = document.getElementById('sendBtn'); btn.disabled = true;
  const filesMap = {};
  const list = Array.from(picker.files);
  list.forEach((f, idx) => {
    const id = 'web-' + Date.now() + '-' + idx;
    filesMap[id] = { id, fileName: f.name, size: f.size, fileType: f.type || 'application/octet-stream' };
  });
  const pin = document.getElementById('pin').value.trim();
  const q = pin ? '?pin=' + encodeURIComponent(pin) : '';
  statusEl.textContent = 'Waiting for approval on ' + '$deviceAlias' + '…';
  try {
    const prep = await fetch('/api/localsend/v2/prepare-upload' + q, {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ info: { alias: 'Web Browser', version: '2.0', deviceModel: navigator.platform || 'Browser', deviceType: 'web', fingerprint: 'web-' + Math.random().toString(36).slice(2) }, files: filesMap })
    });
    if (prep.status === 401) { statusEl.textContent = 'PIN required or incorrect.'; btn.disabled = false; return; }
    if (!prep.ok) { statusEl.textContent = 'Transfer declined or rejected (' + prep.status + ').'; btn.disabled = false; return; }
    const data = await prep.json();
    const ids = Object.keys(filesMap);
    for (let i = 0; i < ids.length; i++) {
      const id = ids[i];
      statusEl.textContent = 'Sending ' + (i + 1) + '/' + ids.length + ': ' + list[i].name;
      await fetch('/api/localsend/v2/upload?sessionId=' + encodeURIComponent(data.sessionId) + '&fileId=' + encodeURIComponent(id) + '&token=' + encodeURIComponent(data.files[id]), {
        method: 'POST', body: list[i]
      });
    }
    statusEl.textContent = 'All ' + ids.length + ' file(s) transferred successfully!';
    picker.value = ''; picked.textContent = '';
  } catch (err) {
    statusEl.textContent = 'Connection error: ' + err.message;
  }
  btn.disabled = false;
}
async function loadShared() {
  try {
    const res = await fetch('/api/fluxdrop/files');
    const items = await res.json();
    const host = document.getElementById('sharedList');
    if (!items.length) { host.textContent = 'Queue files on the phone to download them here.'; return; }
    host.innerHTML = items.map(f => '<div class="file-row"><span>' + f.name + '</span><a href="/api/fluxdrop/download?id=' + encodeURIComponent(f.id) + '">Download</a></div>').join('');
  } catch (_) {}
}
loadShared(); setInterval(loadShared, 5000);
</script>
</body>
</html>
""".trimIndent()
}
