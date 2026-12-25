# Deploying kiraDrop Web Companion

`cross-platform/web-pwa/` is a zero-build static PWA that runs on **Vercel**, **Cloudflare Pages**, or **Netlify**.

## 1. Vercel
- **Dashboard:** Import your GitHub repo → set **Root Directory** to `cross-platform/web-pwa` → Framework Preset **Other** → **Deploy**.
- **CLI:**
  ```bash
  cd cross-platform/web-pwa
  npx vercel --prod
  ```

## 2. Cloudflare Pages
- **Dashboard:** Workers & Pages → **Create** → **Pages** → Connect GitHub repo → leave build command empty → set **Build output directory** to `cross-platform/web-pwa` → **Save and Deploy**.
- **CLI:**
  ```bash
  cd cross-platform/web-pwa
  npx wrangler pages deploy . --project-name=kiradrop-web
  ```

## 3. Netlify
- **Dashboard:** Add new site → Import from Git → set **Base directory** to `cross-platform/web-pwa` and **Publish directory** to `.` → **Deploy**.
- **CLI:**
  ```bash
  cd cross-platform/web-pwa
  npx netlify deploy --prod --dir=.
  ```

## Quick link format
Share or bookmark your hosted URL with pre-filled device info:
```
https://your-domain.example/?host=192.168.1.42&port=53317
https://your-domain.example/?host=192.168.1.42&port=53317&tls=1
```

## Important LAN / HTTPS note
Static hosts always serve over `https://`. That's great for installing the PWA and remembering device IPs, and clicking **Open Device Portal** navigates directly to your phone's local portal (`http://` or `https://`). However, browsers block background `fetch()` calls from an `https://` page to an `http://` LAN IP (mixed content), and files always transfer directly over your local Wi-Fi—never through Vercel, Cloudflare, or Netlify.
