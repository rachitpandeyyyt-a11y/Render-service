(() => {
  "use strict";
  const $ = (id) => document.getElementById(id);

  function formatMb(bytes) {
    if (!bytes || bytes <= 0) return "";
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }

  async function init() {
    const params = new URLSearchParams(window.location.search);
    if (params.get("status") === "soon") {
      $("soonNotice").classList.remove("hidden");
    }
    try {
      const resp = await fetch("/api/web-config", { cache: "no-store" });
      if (!resp.ok) throw new Error("Config unavailable");
      const cfg = await resp.json();
      const ver = cfg.appVersion || "2.1.0";
      $("versionBadge").textContent = `Official Android APK • v${ver}`;

      const supportUrl = cfg.supportBotUrl || "https://t.me/STHelpDeskBot";
      ["supportTop", "soonSupport", "footerSupport"].forEach((id) => {
        const el = $(id);
        if (el) el.href = supportUrl;
      });
      if (cfg.telegramChannelUrl) {
        $("footerChannel").href = cfg.telegramChannelUrl;
      }

      if (cfg.apkAvailable) {
        const sizeLabel = formatMb(cfg.apkSizeBytes);
        $("apkMeta").textContent = `Android 7.0+ • v${ver}${sizeLabel ? ` • ${sizeLabel}` : ""} • Ready to download`;
        $("downloadApkBtn").href = "/download/apk";
      } else {
        $("apkMeta").textContent = `Android 7.0+ • v${ver} • Upload pending`;
        $("soonNotice").classList.remove("hidden");
      }
    } catch {
      $("apkMeta").textContent = "Android 7.0+ • Ready when server is online";
    }
  }

  init();
})();
