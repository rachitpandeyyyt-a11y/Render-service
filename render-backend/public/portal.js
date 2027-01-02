(() => {
  "use strict";
  const $ = (id) => document.getElementById(id);
  let lastAudioUrl = "";

  function formatMb(bytes) {
    if (!bytes || bytes <= 0) return "";
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }

  async function pingServer() {
    const pill = $("statusPill");
    const txt = $("statusText");
    if (!pill || !txt) return;
    const t0 = performance.now();
    try {
      const res = await fetch("/ping", { cache: "no-store" });
      if (!res.ok) throw new Error("offline");
      const ms = Math.round(performance.now() - t0);
      pill.classList.remove("offline");
      txt.textContent = `Online • ${ms}ms`;
    } catch {
      pill.classList.add("offline");
      txt.textContent = "Server sleeping…";
    }
  }

  async function loadConfig() {
    const params = new URLSearchParams(window.location.search);
    if (params.get("status") === "soon") {
      $("soonNotice")?.classList.remove("hidden");
    }
    try {
      const res = await fetch("/api/web-config", { cache: "no-store" });
      if (!res.ok) throw new Error("config failed");
      const cfg = await res.json();
      const ver = String(cfg.appVersion || "2.0").trim() || "2.0";

      const offerPill = $("offerPill");
      if (offerPill) {
        const label = cfg.offerActive && cfg.offerLabel
          ? cfg.offerLabel
          : "Official Android App";
        offerPill.textContent = `${label} • v${ver}`;
      }

      const btnText = $("downloadBtnText");
      if (btnText) btnText.textContent = `Download Android APK (v${ver})`;

      const supportUrl = cfg.supportBotUrl || "https://t.me/STHelpDeskBot";
      ["supportTop", "soonSupport", "footerSupport"].forEach((id) => {
        const el = $(id);
        if (el) el.href = supportUrl;
      });
      if (cfg.telegramChannelUrl) {
        ["telegramChannelBtn", "footerChannel"].forEach((id) => {
          const el = $(id);
          if (el) el.href = cfg.telegramChannelUrl;
        });
      }
      if (cfg.telegramGroupUrl && $("footerGroup")) {
        $("footerGroup").href = cfg.telegramGroupUrl;
      }

      if (cfg.apkAvailable) {
        const size = formatMb(cfg.apkSizeBytes);
        $("apkMeta").textContent = `Android 7.0+ • v${ver}${size ? ` • ${size}` : ""} • Ready to download`;
        $("downloadApkBtn").href = "/download/apk";
      } else {
        $("apkMeta").textContent = `Android 7.0+ • v${ver} • Upload pending`;
        $("soonNotice")?.classList.remove("hidden");
      }
    } catch {
      if ($("apkMeta")) {
        $("apkMeta").textContent = "Android 7.0+ • v2.0 • Tap Download APK";
      }
    }
  }

  async function loadVoices() {
    const sel = $("voiceSelect");
    if (!sel) return;
    try {
      const res = await fetch("/api/tts/voices", { cache: "no-store" });
      if (!res.ok) return;
      const data = await res.json();
      const list = Array.isArray(data.voices) ? data.voices : [];
      if (!list.length) return;
      sel.innerHTML = "";
      list.slice(0, 12).forEach((v) => {
        const opt = document.createElement("option");
        opt.value = v.id;
        opt.textContent = v.label || v.id;
        sel.appendChild(opt);
      });
    } catch {
      // Keep default options
    }
  }

  async function playVoiceSample() {
    const btn = $("voicePlayBtn");
    const status = $("voiceStatus");
    const audio = $("voiceAudio");
    const voice = $("voiceSelect")?.value || "Aditi";
    const text = ($("voiceSampleText")?.value || "").trim().slice(0, 200);
    if (!text) {
      status.textContent = "Enter a short sentence first.";
      status.classList.add("err");
      return;
    }
    btn.disabled = true;
    btn.textContent = "Generating…";
    status.classList.remove("err");
    status.textContent = "Preparing HD audio…";
    try {
      const res = await fetch("/api/tts", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ voice, text, rate: 1.0 }),
      });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        throw new Error(err.error || "Voice server busy right now.");
      }
      const blob = await res.blob();
      if (lastAudioUrl) URL.revokeObjectURL(lastAudioUrl);
      lastAudioUrl = URL.createObjectURL(blob);
      audio.src = lastAudioUrl;
      audio.classList.remove("hidden");
      await audio.play().catch(() => {});
      status.textContent = `Playing ${voice} HD sample`;
    } catch (e) {
      status.classList.add("err");
      status.textContent = e.message || "Could not load voice sample.";
    } finally {
      btn.disabled = false;
      btn.textContent = "Play Sample";
    }
  }

  $("voicePlayBtn")?.addEventListener("click", playVoiceSample);
  $("statusPill")?.addEventListener("click", pingServer);

  Promise.allSettled([pingServer(), loadConfig(), loadVoices()]);
})();
