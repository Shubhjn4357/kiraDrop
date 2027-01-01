/*
 * kiraDrop Direct Download & GitHub Actions Build Tracker
 * Tracks GitHub Releases (direct anonymous download URLs) and
 * GitHub Actions workflows separately:
 *   1. Android: build.yml
 *   2. Other Platforms (Linux, Windows, macOS, Web PWA): build-other-platforms.yml
 */
(function () {
  "use strict";

  const REPO = "Shubhjn4357/kiradrop";
  const ANDROID_WORKFLOW = "build.yml";
  const OTHER_WORKFLOW = "build-other-platforms.yml";
  const API_BASE = `https://api.github.com/repos/${REPO}`;

  function safeHttps(url) {
    try {
      const u = new URL(url);
      return u.protocol === "https:" ? u.toString() : "";
    } catch (_) {
      return "";
    }
  }

  function formatBytes(bytes) {
    if (!bytes || bytes <= 0) return "—";
    const units = ["B", "KB", "MB", "GB"];
    let val = bytes;
    let i = 0;
    while (val >= 1024 && i < units.length - 1) {
      val /= 1024;
      i++;
    }
    return `${val.toFixed(val >= 10 || i === 0 ? 1 : 2)} ${units[i]}`;
  }

  function timeAgo(iso) {
    if (!iso) return "—";
    const diffMs = Date.now() - new Date(iso).getTime();
    if (!Number.isFinite(diffMs) || diffMs < 0) return "just now";
    const sec = Math.floor(diffMs / 1000);
    if (sec < 60) return `${sec}s ago`;
    const min = Math.floor(sec / 60);
    if (min < 60) return `${min}m ago`;
    const hr = Math.floor(min / 60);
    if (hr < 24) return `${hr}h ago`;
    const day = Math.floor(hr / 24);
    if (day < 30) return `${day}d ago`;
    return new Date(iso).toLocaleDateString();
  }

  function detectDevice() {
    const ua = (navigator.userAgent || "").toLowerCase();
    if (/android/.test(ua)) return "android";
    if (/windows/.test(ua)) return "windows";
    if (/macintosh|mac os x/.test(ua)) return "macos";
    if (/linux|x11|cros/.test(ua)) return "linux";
    return "web";
  }

  function clearEl(el) {
    while (el.firstChild) el.removeChild(el.firstChild);
  }

  function el(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined && text !== null) node.textContent = String(text);
    return node;
  }

  async function fetchJson(url) {
    const res = await fetch(url, {
      headers: { Accept: "application/vnd.github+json" },
      cache: "no-store",
    });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    return res.json();
  }

  function findBestAsset(releases, matcher, excludeSha) {
    for (const rel of releases) {
      if (!rel || rel.draft || !Array.isArray(rel.assets)) continue;
      for (const asset of rel.assets) {
        const name = (asset.name || "").toLowerCase();
        if (excludeSha && name.endsWith(".sha256")) continue;
        if (matcher(name)) {
          return {
            asset,
            tag: rel.tag_name || "latest",
            publishedAt: rel.published_at || rel.created_at || "",
            releaseUrl: safeHttps(rel.html_url) || `https://github.com/${REPO}/releases`,
            checksumAsset: findChecksumFor(rel.assets, asset.name || ""),
          };
        }
      }
    }
    return null;
  }

  function findChecksumFor(assets, fileName) {
    const lower = fileName.toLowerCase();
    const base = lower.replace(/\.(apk|zip|tar\.gz|jar|aab|exe|dmg|appimage|deb)$/, "");
    return assets.find((a) => {
      const n = (a.name || "").toLowerCase();
      return n.endsWith(".sha256") && (n.includes(base) || n.startsWith(lower));
    }) || null;
  }

  function triggerDirectDownload(url) {
    const safe = safeHttps(url);
    if (!safe) return;
    const a = document.createElement("a");
    a.href = safe;
    a.setAttribute("download", "");
    a.rel = "noopener noreferrer";
    document.body.appendChild(a);
    a.click();
    a.remove();
  }

  function renderCategoryCard(id, info, fallbackMeta) {
    const card = document.getElementById(id);
    if (!card) return;

    const verEl = card.querySelector("[data-role='version']");
    const sizeEl = card.querySelector("[data-role='size']");
    const fileEl = card.querySelector("[data-role='file']");
    const btnEl = card.querySelector("[data-role='download']");
    const shaEl = card.querySelector("[data-role='sha']");
    const timeEl = card.querySelector("[data-role='time']");

    if (info && info.asset) {
      const dlUrl = safeHttps(info.asset.browser_download_url);
      if (verEl) verEl.textContent = info.tag;
      if (sizeEl) sizeEl.textContent = formatBytes(info.asset.size);
      if (fileEl) fileEl.textContent = info.asset.name || fallbackMeta.fileLabel;
      if (timeEl) timeEl.textContent = timeAgo(info.publishedAt);
      if (btnEl) {
        btnEl.disabled = !dlUrl;
        btnEl.classList.remove("disabled");
        btnEl.textContent = fallbackMeta.buttonLabel;
        btnEl.onclick = () => triggerDirectDownload(dlUrl);
      }
      if (shaEl) {
        const shaUrl = info.checksumAsset ? safeHttps(info.checksumAsset.browser_download_url) : "";
        if (shaUrl) {
          shaEl.hidden = false;
          shaEl.onclick = () => triggerDirectDownload(shaUrl);
        } else {
          shaEl.hidden = true;
        }
      }
    } else {
      if (verEl) verEl.textContent = "Awaiting release";
      if (sizeEl) sizeEl.textContent = "—";
      if (fileEl) fileEl.textContent = fallbackMeta.emptyLabel;
      if (timeEl) timeEl.textContent = "—";
      if (btnEl) {
        const releasesUrl = `https://github.com/${REPO}/releases/latest`;
        btnEl.disabled = false;
        btnEl.classList.remove("disabled");
        btnEl.textContent = "Open Latest Release";
        btnEl.onclick = () => window.open(releasesUrl, "_blank", "noopener,noreferrer");
      }
      if (shaEl) shaEl.hidden = true;
    }
    card.classList.remove("is-loading");
  }

  function setCardsLoading(loading) {
    ["cardAndroid", "cardAndroidTv", "cardWindows", "cardMacos", "cardLinux"].forEach((id) => {
      const c = document.getElementById(id);
      if (c) c.classList.toggle("is-loading", loading);
    });
  }

  function renderTrackerSkeleton(containerId, title) {
    const root = document.getElementById(containerId);
    if (!root) return;
    clearEl(root);
    root.appendChild(el("div", "tracker-title", title));
    const skel = el("div", "skel-row");
    const b1 = el("span", "skel-bar"); b1.style.width = "50%";
    const b2 = el("span", "skel-bar"); b2.style.width = "88%"; b2.style.height = "34px"; b2.style.borderRadius = "12px";
    const b3 = el("span", "skel-bar"); b3.style.width = "72%"; b3.style.height = "34px"; b3.style.borderRadius = "12px";
    skel.appendChild(b1); skel.appendChild(b2); skel.appendChild(b3);
    root.appendChild(skel);
  }

  function renderWorkflowTracker(containerId, title, workflowFile, runsData, artifacts) {
    const root = document.getElementById(containerId);
    if (!root) return;
    clearEl(root);

    const header = el("div", "tracker-head");
    const left = el("div", "tracker-title-wrap");
    const dot = el("span", "status-dot");
    const latest = runsData && Array.isArray(runsData.workflow_runs) ? runsData.workflow_runs[0] : null;
    const isOk = latest && latest.conclusion === "success";
    const isRunning = latest && (latest.status === "in_progress" || latest.status === "queued");
    dot.classList.add(isOk ? "ok" : isRunning ? "running" : "warn");
    left.appendChild(dot);
    left.appendChild(el("div", "tracker-title", title));
    header.appendChild(left);

    const badge = el(
      "span",
      `status-chip ${isOk ? "ok" : isRunning ? "running" : "warn"}`,
      latest ? (isRunning ? "Building…" : (latest.conclusion || latest.status || "unknown").toUpperCase()) : "UNAVAILABLE"
    );
    header.appendChild(badge);
    root.appendChild(header);

    root.appendChild(el("div", "tracker-sub", `Workflow: ${workflowFile}`));

    if (!latest) {
      root.appendChild(el("p", "tracker-empty", "Could not fetch workflow status right now. Try refreshing in a moment."));
      return;
    }

    const meta = el("div", "tracker-meta");
    meta.appendChild(el("span", "", `Run #${latest.run_number}`));
    meta.appendChild(el("span", "", latest.head_branch || "main"));
    meta.appendChild(el("span", "", (latest.head_sha || "").slice(0, 7)));
    meta.appendChild(el("span", "", timeAgo(latest.updated_at || latest.created_at)));
    root.appendChild(meta);

    if (latest.display_title) {
      root.appendChild(el("div", "tracker-commit", latest.display_title));
    }

    const artList = el("div", "artifact-list");
    const visibleArtifacts = Array.isArray(artifacts)
      ? artifacts.filter((a) => !(a.name || "").toLowerCase().includes("web"))
      : [];
    if (visibleArtifacts.length > 0) {
      visibleArtifacts.slice(0, 6).forEach((art) => {
        const row = el("div", "artifact-row");
        const nameWrap = el("div", "artifact-name-wrap");
        nameWrap.appendChild(el("span", "artifact-name", art.name || "artifact"));
        nameWrap.appendChild(el("span", "artifact-size", formatBytes(art.size_in_bytes)));
        row.appendChild(nameWrap);
        row.appendChild(el("span", `artifact-pill ${art.expired ? "expired" : ""}`, art.expired ? "Expired" : "Built"));
        artList.appendChild(row);
      });
    } else {
      artList.appendChild(el("div", "tracker-empty", "No native build artifacts listed on the latest run."));
    }
    root.appendChild(artList);
  }

  function applyDetectedOs(detected, picks) {
    const heroBtn = document.getElementById("heroPrimaryDownload");
    const heroHint = document.getElementById("heroDetectedHint");
    const cardMap = {
      android: "cardAndroid",
      windows: "cardWindows",
      macos: "cardMacos",
      linux: "cardLinux",
    };

    Object.values(cardMap).forEach((cid) => {
      const c = document.getElementById(cid);
      if (c) c.classList.remove("recommended");
    });

    const effectiveOs = cardMap[detected] ? detected : "android";
    const targetCard = document.getElementById(cardMap[effectiveOs]);
    if (targetCard) targetCard.classList.add("recommended");

    const labelMap = {
      android: "Download for Android (.apk)",
      windows: "Download for Windows (.exe)",
      macos: "Download for macOS (.dmg)",
      linux: "Download for Linux (.deb)",
    };

    const pick = picks[effectiveOs];
    if (heroBtn) {
      if (pick && pick.asset) {
        const url = safeHttps(pick.asset.browser_download_url);
        heroBtn.textContent = `${labelMap[effectiveOs]} · ${pick.tag}`;
        heroBtn.onclick = () => triggerDirectDownload(url);
      } else {
        heroBtn.textContent = "Browse Device Downloads";
        heroBtn.onclick = () => {
          document.getElementById("devices")?.scrollIntoView({ behavior: "smooth" });
        };
      }
    }
    if (heroHint) {
      heroHint.textContent = pick && pick.asset
        ? `Detected ${effectiveOs.toUpperCase()} · Direct download (${formatBytes(pick.asset.size)}) · No GitHub visit needed`
        : `Choose your native device below to download the latest build`;
    }
  }

  async function loadAll() {
    const statusBar = document.getElementById("liveSyncStatus");
    const refreshBtn = document.getElementById("refreshBuildsBtn");
    if (statusBar) statusBar.textContent = "Checking latest releases & GitHub Actions…";
    if (refreshBtn) refreshBtn.disabled = true;
    setCardsLoading(true);
    renderTrackerSkeleton("trackerAndroid", "Android Build Action");
    renderTrackerSkeleton("trackerOther", "Desktop Platforms Build Action");

    const [relResult, androidRunsResult, otherRunsResult] = await Promise.allSettled([
      fetchJson(`${API_BASE}/releases?per_page=10`),
      fetchJson(`${API_BASE}/actions/workflows/${ANDROID_WORKFLOW}/runs?per_page=5`),
      fetchJson(`${API_BASE}/actions/workflows/${OTHER_WORKFLOW}/runs?per_page=5`),
    ]);

    const releases = relResult.status === "fulfilled" && Array.isArray(relResult.value) ? relResult.value : [];

    const androidPick = findBestAsset(releases, (n) => n.endsWith(".apk") && !n.includes("debug"), true)
      || findBestAsset(releases, (n) => n.endsWith(".apk"), true);
    const androidTvPick = findBestAsset(releases, (n) => n.endsWith(".apk") && n.includes("tv"), true) || androidPick;
    const windowsPick =
      findBestAsset(releases, (n) => n.includes("windows") && n.endsWith(".exe"), true) ||
      findBestAsset(releases, (n) => n.includes("windows") && n.endsWith(".msi"), true) ||
      findBestAsset(releases, (n) => n.includes("windows") && (n.endsWith(".zip") || n.endsWith(".jar")), true);
    const macosPick =
      findBestAsset(releases, (n) => (n.includes("macos") || n.includes("darwin") || n.includes("mac")) && n.endsWith(".dmg"), true) ||
      findBestAsset(releases, (n) => (n.includes("macos") || n.includes("darwin") || n.includes("mac")) && n.endsWith(".pkg"), true) ||
      findBestAsset(releases, (n) => (n.includes("macos") || n.includes("darwin") || n.includes("mac")) && (n.endsWith(".tar.gz") || n.endsWith(".zip") || n.endsWith(".jar")), true);
    const linuxPick =
      findBestAsset(releases, (n) => n.includes("linux") && n.endsWith(".deb"), true) ||
      findBestAsset(releases, (n) => n.includes("linux") && n.endsWith(".rpm"), true) ||
      findBestAsset(releases, (n) => n.includes("linux") && n.endsWith(".appimage"), true) ||
      findBestAsset(releases, (n) => n.includes("linux") && (n.endsWith(".tar.gz") || n.endsWith(".zip") || n.endsWith(".jar")), true);

    renderCategoryCard("cardAndroid", androidPick, {
      buttonLabel: "Direct Download APK",
      fileLabel: "arm64-v8a Release APK",
      emptyLabel: "Android APK will appear after next release",
    });
    renderCategoryCard("cardAndroidTv", androidTvPick, {
      buttonLabel: "Direct Download TV APK",
      fileLabel: "Universal / TV APK (arm64-v8a)",
      emptyLabel: "Android TV APK will appear after next release",
    });
    renderCategoryCard("cardWindows", windowsPick, {
      buttonLabel: "Download Installer (.exe)",
      fileLabel: "Windows x64 Standalone Installer",
      emptyLabel: "Windows .exe installer will appear after next release",
    });
    renderCategoryCard("cardMacos", macosPick, {
      buttonLabel: "Download Installer (.dmg)",
      fileLabel: "macOS arm64 DMG / PKG Installer",
      emptyLabel: "macOS .dmg/.pkg installer will appear after next release",
    });
    renderCategoryCard("cardLinux", linuxPick, {
      buttonLabel: "Download Installer (.deb)",
      fileLabel: "Linux x64 DEB / RPM Installer",
      emptyLabel: "Linux .deb/.rpm installer will appear after next release",
    });

    const detected = detectDevice();
    applyDetectedOs(detected, {
      android: androidPick,
      windows: windowsPick,
      macos: macosPick,
      linux: linuxPick,
    });

    // Separate artifact fetches for latest Android Action run & Other Platforms Action run
    const androidRuns = androidRunsResult.status === "fulfilled" ? androidRunsResult.value : null;
    const otherRuns = otherRunsResult.status === "fulfilled" ? otherRunsResult.value : null;

    const latestAndroidRun = androidRuns?.workflow_runs?.[0];
    const latestOtherRun = otherRuns?.workflow_runs?.[0];

    const [androidArtRes, otherArtRes] = await Promise.allSettled([
      latestAndroidRun ? fetchJson(`${API_BASE}/actions/runs/${latestAndroidRun.id}/artifacts`) : Promise.resolve({ artifacts: [] }),
      latestOtherRun ? fetchJson(`${API_BASE}/actions/runs/${latestOtherRun.id}/artifacts`) : Promise.resolve({ artifacts: [] }),
    ]);

    renderWorkflowTracker(
      "trackerAndroid",
      "Android Build Action",
      ANDROID_WORKFLOW,
      androidRuns,
      androidArtRes.status === "fulfilled" ? androidArtRes.value.artifacts : []
    );

    renderWorkflowTracker(
      "trackerOther",
      "Other Platforms Build Action",
      OTHER_WORKFLOW,
      otherRuns,
      otherArtRes.status === "fulfilled" ? otherArtRes.value.artifacts : []
    );

    const anyOk = relResult.status === "fulfilled" || androidRunsResult.status === "fulfilled" || otherRunsResult.status === "fulfilled";
    if (statusBar) {
      statusBar.textContent = anyOk
        ? `Synced live with GitHub Actions · ${new Date().toLocaleTimeString()}`
        : "GitHub API rate limit or offline — showing cached layout";
    }
    if (refreshBtn) refreshBtn.disabled = false;
  }

  document.addEventListener("DOMContentLoaded", () => {
    const heroBtn = document.getElementById("heroPrimaryDownload");
    if (heroBtn) {
      heroBtn.onclick = () => {
        document.getElementById("devices")?.scrollIntoView({ behavior: "smooth" });
      };
    }
    const refreshBtn = document.getElementById("refreshBuildsBtn");
    if (refreshBtn) refreshBtn.addEventListener("click", loadAll);
    loadAll();
  });
})();
