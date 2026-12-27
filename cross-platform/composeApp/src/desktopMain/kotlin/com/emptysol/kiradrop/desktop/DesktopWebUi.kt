package com.emptysol.kiradrop.desktop

/**
 * Guest Web Portal served on HTTP GET / for remote phones/browsers that scan
 * the QR code without installing the native app. Desktop itself runs purely
 * inside its native Compose Multiplatform window and never auto-opens a browser.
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
  :root { --bg:#1C1914; --surface:#231F18; --surface-high:#2D271E; --outline:#3A3224; --text:#EDE7DC; --muted:#ABA294; --accent:#E5C384; --on-accent:#3A2D11; --ok:#81C995; }
  * { box-sizing:border-box; }
  body { margin:0; font-family:system-ui,-apple-system,sans-serif; background:var(--bg); color:var(--text); padding:20px; }
  .wrap { max-width:680px; margin:0 auto; display:flex; flex-direction:column; gap:14px; }
  .card { background:var(--surface); border:1px solid var(--outline); border-radius:20px; padding:18px; }
  h1,h2 { margin:0 0 8px; }
  .sub { font-size:13px; color:var(--muted); }
  .btn { border:0; border-radius:999px; background:var(--accent); color:var(--on-accent); font-weight:700; padding:12px 20px; cursor:pointer; }
  .btn-sec { border:1px solid var(--outline); background:var(--surface-high); color:var(--text); border-radius:999px; padding:8px 14px; text-decoration:none; font-size:12.5px; }
  .row { display:flex; justify-content:space-between; align-items:center; gap:10px; padding:10px 12px; background:var(--surface-high); border-radius:12px; margin-top:8px; }
  .drop { border:1.5px dashed var(--accent); background:var(--surface-high); border-radius:16px; padding:22px; text-align:center; cursor:pointer; }
</style>
</head>
<body>
<div class="wrap">
  <div class="card" style="display:flex;justify-content:space-between;align-items:center;">
    <div><h1>$safeAlias</h1><div class="sub">kiraDrop Guest Web Drop · $safeFp · $baseUrl</div></div>
    <span style="color:var(--ok);font-size:12.5px;font-weight:700;">● Online</span>
  </div>
  <div class="card">
    <h2>Send Files to $safeAlias</h2>
    <p class="sub">Saved into <code>$safeShare</code></p>
    <div class="drop" onclick="document.getElementById('picker').click()">Tap or drop files to upload directly over Wi-Fi</div>
    <input id="picker" type="file" multiple hidden />
    <div id="status" class="sub" style="margin-top:10px;color:var(--accent);"></div>
  </div>
  <div class="card">
    <div style="display:flex;justify-content:space-between;align-items:center;">
      <h2 style="margin:0;">Shared Files</h2>
      <button type="button" class="btn-sec" onclick="loadFiles()">Refresh</button>
    </div>
    <div id="files" class="sub" style="margin-top:10px;">Loading…</div>
  </div>
</div>
<script>
const st = document.getElementById('status');
function esc(s){return String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');}
async function loadFiles(){
  const r = await fetch('/api/fluxdrop/files'); const items = await r.json();
  const el = document.getElementById('files');
  if (!items.length){ el.textContent = 'No shared files yet.'; return; }
  el.innerHTML = items.map(f => '<div class="row"><span>'+esc(f.name)+'</span><a class="btn-sec" href="/api/fluxdrop/download?name='+encodeURIComponent(f.name)+'">Download</a></div>').join('');
}
document.getElementById('picker').addEventListener('change', async e => {
  const files = Array.from(e.target.files || []);
  if (!files.length) return;
  const map = {};
  files.forEach((f,i)=>{ const id='web-'+Date.now()+'-'+i; map[id]={id,fileName:f.name,size:f.size,fileType:f.type||'application/octet-stream'}; });
  const prep = await fetch('/api/localsend/v2/prepare-upload',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({info:{alias:'Guest Browser',deviceType:'web'},files:map})});
  if (!prep.ok){ st.textContent = 'Declined or HTTP '+prep.status; return; }
  const data = await prep.json();
  const ids = Object.keys(map);
  for (let i=0;i<ids.length;i++){
    const id = ids[i], f = files[i];
    st.textContent = 'Uploading '+(i+1)+'/'+ids.length+': '+f.name+'…';
    await fetch('/api/localsend/v2/upload?sessionId='+encodeURIComponent(data.sessionId)+'&fileId='+encodeURIComponent(id)+'&token='+encodeURIComponent(data.files[id]),{method:'POST',body:f});
  }
  st.textContent = 'Uploaded '+files.length+' file(s)!';
  e.target.value = '';
  loadFiles();
});
loadFiles();
</script>
</body>
</html>
        """.trimIndent()
    }
}
