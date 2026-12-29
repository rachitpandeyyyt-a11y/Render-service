(() => {
  "use strict";

  // Auth uses a 30-day HttpOnly cookie set by the server (never localStorage/sessionStorage).
  let isAuthenticated = false;
  let cachedProviders = [];
  let cachedImgProviders = [];
  let autoSmartRoutingEnabled = true;
  let probePollTimer = null;
  let toastTimer = null;

  const $ = (id) => document.getElementById(id);

  function fileToBase64(file) {
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => {
        const bytes = new Uint8Array(reader.result);
        let binary = "";
        const chunk = 0x8000;
        for (let i = 0; i < bytes.length; i += chunk) {
          binary += String.fromCharCode.apply(null, bytes.subarray(i, i + chunk));
        }
        resolve(btoa(binary));
      };
      reader.onerror = () => reject(new Error("Could not read selected file."));
      reader.readAsArrayBuffer(file);
    });
  }

  function showToast(msg, kind = "") {
    const el = $("toast");
    el.textContent = String(msg || "");
    el.className = "toast" + (kind ? ` ${kind}` : "");
    el.classList.remove("hidden");
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.add("hidden"), 3200);
  }

  function formatDate(iso) {
    if (!iso) return "—";
    try {
      return new Date(iso).toLocaleString();
    } catch {
      return String(iso);
    }
  }

  function makeEl(tag, className, text) {
    const el = document.createElement(tag);
    if (className) el.className = className;
    if (text !== undefined && text !== null) el.textContent = String(text);
    return el;
  }

  async function apiFetch(url, options = {}) {
    const headers = {
      Accept: "application/json",
      "X-Requested-With": "BuildxAdmin",
      ...(options.body ? { "Content-Type": "application/json" } : {}),
      ...(options.headers || {}),
    };
    const res = await fetch(url, { ...options, headers, credentials: "same-origin" });
    const data = await res.json().catch(() => ({}));
    if (res.status === 401 && isAuthenticated) {
      showLogin("Session expired. Please sign in again.");
      throw new Error(data.error || "Unauthorized");
    }
    if (!res.ok) {
      throw new Error(data.error || `Request failed (HTTP ${res.status})`);
    }
    return data;
  }

  function showApp() {
    isAuthenticated = true;
    $("loginView").classList.add("hidden");
    $("appView").classList.remove("hidden");
    loadAll();
  }

  function showLogin(msg) {
    isAuthenticated = false;
    cachedProviders = [];
    cachedImgProviders = [];
    $("adminPasswordInput").value = "";
    $("appView").classList.add("hidden");
    $("loginView").classList.remove("hidden");
    if (msg) showToast(msg, "err");
  }

  async function logout(msg) {
    try {
      await fetch("/api/admin/logout", {
        method: "POST",
        credentials: "same-origin",
        headers: { "X-Requested-With": "BuildxAdmin" },
      });
    } catch {
      // ignore network errors during sign-out
    }
    showLogin(msg);
  }

  async function loadAll() {
    try {
      await Promise.all([
        loadOverview(),
        loadApiKeys(),
        loadRedeemCodes(),
        loadImgProviders(),
        loadProviders(),
        loadNotifications(),
        loadUsers(),
        loadDevices(),
        loadReportsAndLogs(),
      ]);
    } catch (err) {
      showToast(err.message || "Failed to load admin data", "err");
    }
  }

  async function loadOverview() {
    const data = await apiFetch("/api/admin/overview");
    const s = data.stats || {};
    const cfg = data.settings || {};
    const offer = data.offer || {};
    const info = data.serverInfo || {};

    const storageTag = info.persistentStorage ? "Cloud Synced" : "Temporary Disk";
    $("headerSub").textContent =
      `Models: ai-api-hub & ai-api-hub-image • Offer: ${offer.offerActive ? "FREE UNLIMITED" : "OFF"} • Storage: ${storageTag} • Active: ${s.enabledProviders}/${s.totalProviders}`;
    $("serverBadge").textContent = `UTC ${info.utcDateKey || ""}`;

    const banner = $("storageBanner");
    const bannerText = $("storageBannerText");
    if (banner && bannerText) {
      if (info.persistentStorage) {
        banner.className = "storage-banner ok";
        bannerText.textContent = "Permanent storage connected (Upstash Redis). Settings, redeem codes, offers, and API keys stay safe across redeploys.";
      } else {
        banner.className = "storage-banner warn";
        const errHint = info.lastRemoteError ? ` (Redis error: ${info.lastRemoteError})` : "";
        bannerText.textContent =
          `Render Free disk resets on every GitHub push / redeploy${errHint}. Click "Export Config" for backup or add Upstash Redis env vars.`;
      }
    }

    const grid = $("statsGrid");
    grid.replaceChildren();
    const cards = [
      ["Offer Status", offer.offerActive ? "UNLIMITED" : "OFF"],
      ["Today's API Reqs", s.todayApiRequests ?? 0],
      ["User API Keys", s.userApiKeysCount ?? 0],
      ["Redeem Codes", s.redeemCodesCount ?? 0],
      ["Total Referrals", s.totalReferrals ?? 0],
      ["Tokens Used Today", s.messagesToday ?? 0],
      ["Active Users Today", s.activeToday ?? 0],
      ["Total Users", s.totalUsers ?? 0],
      ["Enabled Providers", `${s.enabledProviders ?? 0} / ${s.totalProviders ?? 0}`],
    ];
    for (const [label, value] of cards) {
      const card = makeEl("div", "stat-card");
      card.append(makeEl("div", "stat-label", label), makeEl("div", "stat-value", value));
      grid.appendChild(card);
    }

    if ($("offerStatusBadge")) {
      $("offerStatusBadge").className = offer.offerActive ? "badge badge-ok" : "badge badge-warn";
      $("offerStatusBadge").textContent = offer.offerActive ? "LIVE: Free Unlimited" : "Offer Inactive";
    }
    if ($("offerEnabledInput")) $("offerEnabledInput").checked = cfg.offerEnabled !== false;
    if ($("offerLabelInput")) $("offerLabelInput").value = cfg.offerLabel || "Free Unlimited until Jan 1";
    if ($("offerEndsAtInput")) $("offerEndsAtInput").value = cfg.offerEndsAt || "2027-01-01T23:59:59.000Z";

    $("dailyLimitInput").value = cfg.dailyLimit ?? 500;
    $("maxCharsInput").value = cfg.maxPromptChars ?? 4000;
    if ($("apiKeyMonthlyLimitInput")) $("apiKeyMonthlyLimitInput").value = cfg.apiKeyMonthlyLimit ?? 10000;
    if ($("apiKeyDailyLimitInput")) $("apiKeyDailyLimitInput").value = cfg.apiKeyDailyLimit ?? 1000;
    if ($("maxApiKeysInput")) $("maxApiKeysInput").value = cfg.maxApiKeysPerUser ?? 10;
    if ($("inviteBonusInput")) $("inviteBonusInput").value = cfg.inviteBonusTokens ?? 500;
    if ($("tgGroupUrlInput")) $("tgGroupUrlInput").value = cfg.telegramGroupUrl || "https://t.me/+nD1tEjd_cio1NTI1";
    if ($("tgGroupBonusInput")) $("tgGroupBonusInput").value = cfg.telegramGroupBonus ?? 150;
    if ($("tgChannelUrlInput")) $("tgChannelUrlInput").value = cfg.telegramChannelUrl || "https://t.me/AIAPIHUB_Official";
    if ($("tgChannelBonusInput")) $("tgChannelBonusInput").value = cfg.telegramChannelBonus ?? 150;
    if ($("supportBotUrlInput")) $("supportBotUrlInput").value = cfg.supportBotUrl || "https://t.me/STHelpDeskBot";
    if ($("apkDownloadUrlInput")) $("apkDownloadUrlInput").value = cfg.apkDownloadUrl || "";
    if ($("appVersionInput")) $("appVersionInput").value = cfg.appVersion || "2.1.0";
    if ($("maxAppsInput")) $("maxAppsInput").value = cfg.maxAppsPerUser ?? s.maxAppsPerUser ?? 5;
    $("maintenanceInput").checked = Boolean(cfg.maintenanceMode);
    if ($("oneAccountPerDeviceInput")) $("oneAccountPerDeviceInput").checked = cfg.enforceOneAccountPerDevice !== false;
    if ($("autoSmartRoutingInput")) $("autoSmartRoutingInput").checked = cfg.autoSmartRouting !== false;
    if ($("announcementEnabledInput")) $("announcementEnabledInput").checked = Boolean(cfg.announcementEnabled);
    if ($("announcementTextInput")) $("announcementTextInput").value = cfg.announcementText || "";
    $("systemPromptInput").value = cfg.systemPrompt || "";
    $("busyMessageInput").value = cfg.busyMessage || "";
    $("limitMessageInput").value = cfg.dailyLimitMessage || "";
  }

  function renderProviders() {
    const list = $("providerList");
    list.replaceChildren();
    if (cachedProviders.length === 0) {
      list.appendChild(makeEl("p", "muted", "No providers configured yet. Add one above."));
      return;
    }

    for (const p of cachedProviders) {
      const item = makeEl("div", "provider-item");
      const meta = makeEl("div", "provider-meta");

      const titleRow = makeEl("div", "provider-title");
      if (p.needsApiKey) {
        titleRow.appendChild(makeEl("span", "badge badge-warn", "Needs API Token"));
      } else if (p.pinned && p.enabled && !p.coolingDownUntil) {
        titleRow.appendChild(makeEl("span", "badge badge-ok", "★ #1 Pinned"));
      } else if (autoSmartRoutingEnabled && p.autoRank) {
        titleRow.appendChild(makeEl("span", "badge badge-ok", `#${p.autoRank} Auto`));
      }
      titleRow.appendChild(makeEl("span", "", p.name));
      titleRow.appendChild(makeEl("span", "badge", `P${p.priority}${autoSmartRoutingEnabled && !p.pinned ? " (ignored)" : ""}`));
      if (p.model) titleRow.appendChild(makeEl("span", "badge", p.model));
      if (p.hasApiKey) {
        const coolNote = p.coolingKeyCount > 0 ? ` • ${p.coolingKeyCount} cooling` : "";
        titleRow.appendChild(makeEl("span", "badge badge-ok", `Keys: ${p.apiKeyMasked} (${p.apiKeySource})${coolNote}`));
      } else if (p.envKeyName) {
        titleRow.appendChild(makeEl("span", "badge badge-warn", `Token missing (${p.envKeyName} or Edit)`));
      } else {
        titleRow.appendChild(makeEl("span", "badge", "Keyless"));
      }
      if (!p.enabled) {
        titleRow.appendChild(makeEl("span", "badge badge-warn", "Disabled"));
      } else if (p.needsApiKey) {
        // Already badged above as Needs API Token
      } else if (p.coolingDownUntil) {
        titleRow.appendChild(makeEl("span", "badge badge-err", "Cooldown"));
      } else if (p.pinned && p.avgLatencyMs) {
        titleRow.appendChild(makeEl("span", "badge badge-ok", `Primary ${p.avgLatencyMs}ms`));
      } else if (p.smartLabel === "Fast" || p.smartLabel === "Healthy") {
        const lat = p.avgLatencyMs ?? p.lastLatencyMs ?? "?";
        titleRow.appendChild(makeEl("span", "badge badge-ok", `${p.smartLabel} ${lat}ms`));
      } else if (p.smartLabel === "Slow") {
        const lat = p.avgLatencyMs ?? p.lastLatencyMs ?? "?";
        titleRow.appendChild(makeEl("span", "badge badge-warn", `Slow ${lat}ms`));
      } else if (p.smartLabel === "Retrying" && p.lastError) {
        titleRow.appendChild(makeEl("span", "badge badge-err", `Retrying: ${p.lastError}`));
      } else if (p.smartLabel === "Untested") {
        titleRow.appendChild(makeEl("span", "badge", "Untested"));
      } else if (p.lastError) {
        titleRow.appendChild(makeEl("span", "badge badge-err", p.lastError));
      }

      const displayUrl =
        p.type === "cloudflare" && p.model && String(p.baseUrl || "").toLowerCase().endsWith("/ai/run")
          ? `${p.baseUrl}/${String(p.model).replace(/^\/+/, "")}`
          : p.baseUrl;
      const urlLine = makeEl("div", "provider-url", `${p.type === "pollinations_plain" ? "GET" : "POST"} ${displayUrl}`);
      const ratePart = p.successRate !== null && p.successRate !== undefined ? ` • Rate: ${p.successRate}%` : "";
      const avgPart = p.avgLatencyMs ? ` • Avg: ${p.avgLatencyMs}ms` : "";
      const statsLine = makeEl(
        "div",
        "provider-url",
        `Success: ${p.successCount} • Failed: ${p.failureCount}${ratePart}${avgPart} • Last check: ${formatDate(p.lastCheckedAt)}`
      );

      meta.append(titleRow, urlLine, statsLine);

      const actions = makeEl("div", "provider-actions");

      const pinBtn = makeEl("button", p.pinned ? "btn btn-success btn-sm" : "btn btn-outline btn-sm", p.pinned ? "Unpin" : "Pin #1");
      pinBtn.type = "button";
      pinBtn.addEventListener("click", async () => {
        try {
          await apiFetch(`/api/admin/providers/${encodeURIComponent(p.id)}`, {
            method: "PATCH",
            body: JSON.stringify({ pinned: !p.pinned }),
          });
          showToast(
            !p.pinned ? `${p.name} pinned as #1 Primary (checked first!).` : `${p.name} unpinned (back to auto-ranking).`,
            "ok"
          );
          await loadProviders();
        } catch (err) {
          showToast(err.message, "err");
        }
      });

      const toggleBtn = makeEl("button", p.enabled ? "btn btn-outline btn-sm" : "btn btn-success btn-sm", p.enabled ? "Disable" : "Enable");
      toggleBtn.type = "button";
      toggleBtn.addEventListener("click", async () => {
        try {
          await apiFetch(`/api/admin/providers/${encodeURIComponent(p.id)}`, {
            method: "PATCH",
            body: JSON.stringify({ enabled: !p.enabled }),
          });
          showToast(`${p.name} ${!p.enabled ? "enabled" : "disabled"}.`, "ok");
          await loadProviders();
          await loadOverview();
        } catch (err) {
          showToast(err.message, "err");
        }
      });

      const testBtn = makeEl("button", "btn btn-outline btn-sm", "Test");
      testBtn.type = "button";
      testBtn.addEventListener("click", async () => {
        testBtn.disabled = true;
        testBtn.textContent = "Testing...";
        try {
          const result = await apiFetch(`/api/admin/providers/${encodeURIComponent(p.id)}/test`, {
            method: "POST",
          });
          if (result.ok) {
            showToast(`${p.name} OK in ${result.latencyMs}ms`, "ok");
          } else {
            showToast(`${p.name} failed: ${result.error}`, "err");
          }
          await loadProviders();
        } catch (err) {
          showToast(err.message, "err");
        } finally {
          testBtn.disabled = false;
          testBtn.textContent = "Test";
        }
      });

      const editBtn = makeEl("button", "btn btn-outline btn-sm", "Edit");
      editBtn.type = "button";
      editBtn.addEventListener("click", () => openEditModal(p));

      const deleteBtn = makeEl("button", "btn btn-danger btn-sm", "Delete");
      deleteBtn.type = "button";
      deleteBtn.addEventListener("click", async () => {
        if (!window.confirm(`Delete provider "${p.name}"?`)) return;
        try {
          await apiFetch(`/api/admin/providers/${encodeURIComponent(p.id)}`, { method: "DELETE" });
          showToast(`Deleted ${p.name}.`, "ok");
          await loadProviders();
          await loadOverview();
        } catch (err) {
          showToast(err.message, "err");
        }
      });

      actions.append(pinBtn, toggleBtn, testBtn, editBtn, deleteBtn);
      item.append(meta, actions);
      list.appendChild(item);
    }
  }

  function updateProbeBanner(probeStatus) {
    const banner = $("probeStatusBanner");
    const rankBtn = $("autoRankAllBtn");
    if (!banner) return;
    if (probeStatus && probeStatus.running) {
      banner.className = "storage-banner warn";
      banner.textContent = `Auto-ranking in progress: tested ${probeStatus.done}/${probeStatus.total} (OK: ${probeStatus.succeeded}, Failed: ${probeStatus.failed})...`;
      banner.classList.remove("hidden");
      if (rankBtn) {
        rankBtn.disabled = true;
        rankBtn.textContent = `Ranking ${probeStatus.done}/${probeStatus.total}...`;
      }
      scheduleProbePoll();
    } else if (probeStatus && probeStatus.finishedAt && probeStatus.total > 0) {
      banner.className = "storage-banner ok";
      banner.textContent = `Last auto-rank finished (${formatDate(probeStatus.finishedAt)}): ${probeStatus.succeeded} working, ${probeStatus.failed} failed out of ${probeStatus.total}. Fastest providers are automatically placed at #1.`;
      banner.classList.remove("hidden");
      if (rankBtn) {
        rankBtn.disabled = false;
        rankBtn.textContent = "Test & Auto-Rank All";
      }
      stopProbePoll();
    } else {
      banner.classList.add("hidden");
      if (rankBtn) {
        rankBtn.disabled = false;
        rankBtn.textContent = "Test & Auto-Rank All";
      }
      stopProbePoll();
    }
  }

  function scheduleProbePoll() {
    if (probePollTimer) return;
    probePollTimer = setTimeout(async () => {
      probePollTimer = null;
      if (!isAuthenticated) return;
      try {
        await loadProviders();
      } catch {
        // ignore transient poll errors
      }
    }, 2000);
  }

  function stopProbePoll() {
    if (probePollTimer) {
      clearTimeout(probePollTimer);
      probePollTimer = null;
    }
  }

  async function loadProviders() {
    const data = await apiFetch("/api/admin/providers");
    autoSmartRoutingEnabled = data.autoSmartRouting !== false;
    cachedProviders = Array.isArray(data.providers) ? data.providers : [];
    const hint = $("providerOrderHint");
    if (hint) {
      hint.textContent = autoSmartRoutingEnabled
        ? "Auto Smart-Routing is ON — Pinned (#1) providers are ALWAYS tried first, then remaining providers are auto-ranked by live speed & reliability."
        : "Auto Smart-Routing is OFF — providers run in manual Priority order (lower number first).";
    }
    updateProbeBanner(data.probeStatus || null);
    renderProviders();
  }

  function openEditModal(p) {
    try {
      $("editProvId").value = p.id || "";
      $("editProvName").value = p.name || "";
      $("editProvType").value =
        p.type === "pollinations_plain"
          ? "pollinations_plain"
          : p.type === "cloudflare"
            ? "cloudflare"
            : "openai";
      $("editProvPriority").value = p.priority ?? 5;
      $("editProvUrl").value = p.baseUrl || "";
      $("editProvModel").value = p.model || "";
      $("editProvTimeout").value = p.timeoutMs || 22000;
      $("editProvMaxTokens").value = p.maxTokens || 800;
      $("editProvTemp").value = typeof p.temperature === "number" ? p.temperature : "";
      $("editProvKey").value = "";
      $("editProvKey").disabled = false;
      const appendEl = $("editAppendKeys");
      if (appendEl) {
        appendEl.checked = true;
        appendEl.disabled = false;
      }
      const clearEl = $("editClearKey");
      if (clearEl) clearEl.checked = false;
      if ($("editProvPinned")) $("editProvPinned").checked = Boolean(p.pinned);
      $("editProvEnabled").checked = Boolean(p.enabled);
      $("editProvKeyHint").textContent = p.hasApiKey
        ? `Saved (${p.keyCount || 1}): ${Array.isArray(p.apiKeysMasked) ? p.apiKeysMasked.join(", ") : p.apiKeyMasked} (source: ${p.apiKeySource})`
        : p.envKeyName
          ? `API Token required — paste your token above (or set ${p.envKeyName} in Render env).`
          : "No API keys currently set (keyless).";
      const errEl = $("editModalError");
      if (errEl) {
        errEl.textContent = "";
        errEl.classList.add("hidden");
      }
      $("editModal").classList.remove("hidden");
    } catch (err) {
      showToast(`Could not open editor: ${err.message}`, "err");
    }
  }

  function closeEditModal() {
    $("editModal")?.classList.add("hidden");
  }

  function renderImgProviders() {
    const list = $("imgProviderList");
    if (!list) return;
    list.replaceChildren();
    if (cachedImgProviders.length === 0) {
      list.appendChild(makeEl("p", "muted", "No image providers configured yet. Add one above."));
      return;
    }
    for (const p of cachedImgProviders) {
      const item = makeEl("div", "provider-item");
      const meta = makeEl("div", "provider-meta");
      const titleRow = makeEl("div", "provider-title");
      titleRow.appendChild(makeEl("span", "", p.name));
      titleRow.appendChild(
        makeEl("span", p.enabled ? "badge badge-ok" : "badge badge-warn", p.enabled ? "Enabled" : "Disabled")
      );
      titleRow.appendChild(makeEl("span", "badge", `P${p.priority ?? 0} • ${p.protocol}`));
      if (p.protocol === "pollinations_get") {
        titleRow.appendChild(makeEl("span", "badge badge-warn", "Fallback Only"));
      } else {
        titleRow.appendChild(makeEl("span", "badge badge-ok", "Watermark-Free"));
      }
      if (p.lastStatus === "ok") {
        titleRow.appendChild(makeEl("span", "badge badge-ok", `OK ${p.lastLatencyMs ? `${p.lastLatencyMs}ms` : ""}`));
      } else if (p.lastStatus && p.lastStatus !== "unknown") {
        titleRow.appendChild(makeEl("span", "badge badge-err", p.lastStatus));
      }

      const urlLine = makeEl(
        "div",
        "provider-url",
        `${p.baseUrl}${p.model ? ` • Model: ${p.model}` : ""}`
      );
      const statsLine = makeEl(
        "div",
        "provider-url",
        `Keys: ${p.keyCount ? p.apiKeyMasked : "Keyless / Env"} • OK: ${p.successCount || 0} / Fail: ${p.failureCount || 0}${p.lastError ? ` • Err: ${p.lastError}` : ""}`
      );
      meta.append(titleRow, urlLine, statsLine);

      const actions = makeEl("div", "provider-actions");
      const testBtn = makeEl("button", "btn btn-outline btn-sm", "Test");
      testBtn.type = "button";
      testBtn.addEventListener("click", async () => {
        testBtn.disabled = true;
        testBtn.textContent = "Testing...";
        try {
          const res = await apiFetch(`/api/admin/img-providers/${encodeURIComponent(p.id)}/test`, { method: "POST" });
          if (res.ok) {
            showToast(`${p.name} OK! ${res.latencyMs}ms • ${Math.round((res.bytes || 0) / 1024)} KB`, "ok");
          } else {
            showToast(`${p.name} failed: ${res.error || "Unknown error"}`, "err");
          }
          await loadImgProviders();
        } catch (err) {
          showToast(err.message, "err");
        } finally {
          testBtn.disabled = false;
          testBtn.textContent = "Test";
        }
      });

      const toggleBtn = makeEl(
        "button",
        p.enabled ? "btn btn-outline btn-sm" : "btn btn-success btn-sm",
        p.enabled ? "Disable" : "Enable"
      );
      toggleBtn.type = "button";
      toggleBtn.addEventListener("click", async () => {
        try {
          await apiFetch(`/api/admin/img-providers/${encodeURIComponent(p.id)}`, {
            method: "PATCH",
            body: JSON.stringify({ enabled: !p.enabled }),
          });
          showToast(`${p.name} ${!p.enabled ? "enabled" : "disabled"}.`, "ok");
          await loadImgProviders();
        } catch (err) {
          showToast(err.message, "err");
        }
      });

      const prioBtn = makeEl("button", "btn btn-outline btn-sm", "Priority");
      prioBtn.type = "button";
      prioBtn.addEventListener("click", async () => {
        const next = window.prompt(`New priority for "${p.name}" (smaller runs first):`, String(p.priority ?? 20));
        if (next === null) return;
        const val = Number(next);
        if (!Number.isFinite(val)) return showToast("Enter a valid number.", "err");
        try {
          await apiFetch(`/api/admin/img-providers/${encodeURIComponent(p.id)}`, {
            method: "PATCH",
            body: JSON.stringify({ priority: val }),
          });
          showToast(`Updated priority to ${val}.`, "ok");
          await loadImgProviders();
        } catch (err) {
          showToast(err.message, "err");
        }
      });

      const deleteBtn = makeEl("button", "btn btn-danger btn-sm", "Delete");
      deleteBtn.type = "button";
      deleteBtn.addEventListener("click", async () => {
        if (!window.confirm(`Delete image provider "${p.name}"?`)) return;
        try {
          await apiFetch(`/api/admin/img-providers/${encodeURIComponent(p.id)}`, { method: "DELETE" });
          showToast(`Deleted ${p.name}.`, "ok");
          await loadImgProviders();
        } catch (err) {
          showToast(err.message, "err");
        }
      });

      actions.append(testBtn, toggleBtn, prioBtn, deleteBtn);
      item.append(meta, actions);
      list.appendChild(item);
    }
  }

  async function loadImgProviders() {
    if (!$("imgProviderList")) return;
    const data = await apiFetch("/api/admin/img-providers");
    cachedImgProviders = Array.isArray(data.providers) ? data.providers : [];
    const cfg = data.imgGenSettings || {};
    const st = data.imgGenStats || {};
    if ($("imgGenEnabledInput")) $("imgGenEnabledInput").checked = cfg.enabled !== false;
    if ($("imgLimitInput")) $("imgLimitInput").value = cfg.limitPerAccount ?? 5;
    if ($("imgQuotaModeSelect")) $("imgQuotaModeSelect").value = cfg.quotaMode === "lifetime" ? "lifetime" : "daily";
    if ($("imgMaxPromptInput")) $("imgMaxPromptInput").value = cfg.maxPromptChars ?? 500;
    if ($("imgCropPctInput")) $("imgCropPctInput").value = cfg.watermarkCropPercent ?? 8;
    if ($("imgCropAllInput")) $("imgCropAllInput").checked = Boolean(cfg.cropAllImages);
    if ($("imgStatsBadge")) {
      $("imgStatsBadge").textContent = `${st.totalSucceeded || 0} OK / ${st.totalFailed || 0} Fail`;
    }
    renderImgProviders();
  }

  async function loadUsers() {
    const q = $("userSearchInput").value.trim();
    const data = await apiFetch(`/api/admin/users?q=${encodeURIComponent(q)}`);
    const tbody = $("usersTbody");
    tbody.replaceChildren();
    const users = Array.isArray(data.users) ? data.users : [];
    if (users.length === 0) {
      const tr = makeEl("tr");
      const td = makeEl("td", "muted", "No users yet.");
      td.colSpan = 7;
      tr.appendChild(td);
      tbody.appendChild(tr);
      return;
    }

    for (const u of users) {
      const tr = makeEl("tr");

      const userCell = makeEl("td");
      userCell.appendChild(makeEl("div", "", u.name || u.email || u.uid));
      if (u.email) userCell.appendChild(makeEl("div", "muted", u.email));
      userCell.appendChild(makeEl("div", "muted", u.uid));
      if (u.deviceId) {
        userCell.appendChild(makeEl("span", "badge", `Device: ${u.deviceId.slice(0, 10)}…`));
      }

      const appCell = makeEl("td");
      const apps = Array.isArray(u.builtApps) && u.builtApps.length > 0
        ? u.builtApps
        : (u.builtApp && u.builtApp.appName ? [u.builtApp] : []);
      const userMax = u.maxAppsPerUser || data.maxAppsPerUser || 5;
      appCell.appendChild(makeEl("span", apps.length > 0 ? "badge badge-ok" : "badge", `${apps.length} / ${userMax} Built`));
      for (const appItem of apps.slice(0, 5)) {
        appCell.appendChild(makeEl("div", "", `${appItem.appName || "App"} (${appItem.packageName || ""})`));
      }

      const todayCell = makeEl("td", "", `${u.usedToday} / ${u.dailyLimit} tok\nWallet: ${u.tokenBalance || 0}`);
      const totalCell = makeEl("td", "", `${u.totalMessages} msg • ${u.referralCount || 0} ref`);
      const statusCell = makeEl("td");
      statusCell.appendChild(makeEl("span", u.banned ? "badge badge-err" : "badge badge-ok", u.banned ? "Banned" : "Active"));
      const lastCell = makeEl("td", "muted", formatDate(u.lastSeenAt));

      const actionsCell = makeEl("td");
      const wrap = makeEl("div", "provider-actions");

      const addTokBtn = makeEl("button", "btn btn-success btn-sm", "+ Tokens");
      addTokBtn.type = "button";
      addTokBtn.addEventListener("click", async () => {
        const raw = window.prompt(`Add bonus tokens to ${u.email || u.uid} (current wallet: ${u.tokenBalance || 0}):`, "500");
        if (raw === null) return;
        const amount = Number(raw.trim());
        if (!Number.isFinite(amount)) return showToast("Enter a valid number.", "err");
        try {
          await apiFetch(`/api/admin/users/${encodeURIComponent(u.uid)}/tokens`, {
            method: "POST",
            body: JSON.stringify({ mode: "add", amount }),
          });
          showToast(`Updated wallet by ${amount} tokens.`, "ok");
          await loadUsers();
        } catch (err) {
          showToast(err.message, "err");
        }
      });
      wrap.appendChild(addTokBtn);

      const resetBtn = makeEl("button", "btn btn-outline btn-sm", "Reset Daily");
      resetBtn.type = "button";
      resetBtn.addEventListener("click", async () => {
        try {
          await apiFetch(`/api/admin/users/${encodeURIComponent(u.uid)}/reset`, { method: "POST" });
          showToast("User daily token quota reset.", "ok");
          await loadUsers();
          await loadOverview();
        } catch (err) {
          showToast(err.message, "err");
        }
      });
      wrap.appendChild(resetBtn);

      if ((u.appsBuiltCount || 0) > 0 || apps.length > 0) {
        const resetAppBtn = makeEl("button", "btn btn-outline btn-sm", "Reset Projects");
        resetAppBtn.type = "button";
        resetAppBtn.addEventListener("click", async () => {
          if (!window.confirm(`Clear all ${apps.length} project slots for ${u.email || u.uid}?`)) return;
          try {
            await apiFetch(`/api/admin/users/${encodeURIComponent(u.uid)}/reset-app`, { method: "POST" });
            showToast("User project slots reset.", "ok");
            await Promise.all([loadUsers(), loadOverview()]);
          } catch (err) {
            showToast(err.message, "err");
          }
        });
        wrap.appendChild(resetAppBtn);
      }

      if (u.deviceId) {
        const unbindBtn = makeEl("button", "btn btn-outline btn-sm", "Unbind Device");
        unbindBtn.type = "button";
        unbindBtn.addEventListener("click", async () => {
          if (!window.confirm(`Unbind device ${u.deviceId.slice(0, 12)}… from ${u.email || u.uid}?`)) return;
          try {
            await apiFetch(`/api/admin/devices/${encodeURIComponent(u.deviceId)}`, { method: "DELETE" });
            showToast("Device unbound — user can sign in with a new Gmail.", "ok");
            await Promise.all([loadUsers(), loadDevices(), loadOverview()]);
          } catch (err) {
            showToast(err.message, "err");
          }
        });
        wrap.appendChild(unbindBtn);
      }

      const banBtn = makeEl("button", u.banned ? "btn btn-success btn-sm" : "btn btn-danger btn-sm", u.banned ? "Unban" : "Ban");
      banBtn.type = "button";
      banBtn.addEventListener("click", async () => {
        try {
          await apiFetch(`/api/admin/users/${encodeURIComponent(u.uid)}/ban`, {
            method: "POST",
            body: JSON.stringify({ banned: !u.banned }),
          });
          showToast(u.banned ? "User unbanned." : "User banned.", "ok");
          await loadUsers();
          await loadOverview();
        } catch (err) {
          showToast(err.message, "err");
        }
      });

      wrap.appendChild(banBtn);
      actionsCell.appendChild(wrap);
      tr.append(userCell, appCell, todayCell, totalCell, statusCell, lastCell, actionsCell);
      tbody.appendChild(tr);
    }
  }

  async function loadNotifications() {
    const tbody = $("notificationsTbody");
    if (!tbody) return;
    const data = await apiFetch("/api/admin/notifications");
    if ($("announcementEnabledInput")) {
      $("announcementEnabledInput").checked = Boolean(data.announcementEnabled);
    }
    if ($("announcementTextInput")) {
      $("announcementTextInput").value = data.announcementText || "";
    }
    tbody.replaceChildren();
    const list = Array.isArray(data.notifications) ? data.notifications : [];
    if (list.length === 0) {
      const tr = makeEl("tr");
      const td = makeEl("td", "muted", "No live notifications sent yet.");
      td.colSpan = 5;
      tr.appendChild(td);
      tbody.appendChild(tr);
      return;
    }
    for (const n of list) {
      const tr = makeEl("tr");
      tr.appendChild(makeEl("td", "muted", formatDate(n.createdAt)));
      const typeTd = makeEl("td");
      const badgeCls = n.type === "alert" ? "badge badge-err" : n.type === "promo" ? "badge badge-warn" : n.type === "update" ? "badge badge-ok" : "badge";
      typeTd.appendChild(makeEl("span", badgeCls, String(n.type || "info").toUpperCase()));
      tr.appendChild(typeTd);
      tr.appendChild(makeEl("td", "", n.title || ""));
      const msgTd = makeEl("td");
      msgTd.appendChild(makeEl("div", "snippet", n.message || ""));
      tr.appendChild(msgTd);
      const actTd = makeEl("td");
      const delBtn = makeEl("button", "btn btn-danger btn-sm", "Delete");
      delBtn.type = "button";
      delBtn.addEventListener("click", async () => {
        try {
          await apiFetch(`/api/admin/notifications/${encodeURIComponent(n.id)}`, { method: "DELETE" });
          showToast("Notification deleted.", "ok");
          await Promise.all([loadNotifications(), loadOverview()]);
        } catch (err) {
          showToast(err.message, "err");
        }
      });
      actTd.appendChild(delBtn);
      tr.appendChild(actTd);
      tbody.appendChild(tr);
    }
  }

  async function loadDevices() {
    const tbody = $("devicesTbody");
    if (!tbody) return;
    const q = $("deviceSearchInput") ? $("deviceSearchInput").value.trim() : "";
    const data = await apiFetch(`/api/admin/devices?q=${encodeURIComponent(q)}`);
    tbody.replaceChildren();
    const list = Array.isArray(data.devices) ? data.devices : [];
    if (list.length === 0) {
      const tr = makeEl("tr");
      const td = makeEl("td", "muted", "No devices locked yet.");
      td.colSpan = 5;
      tr.appendChild(td);
      tbody.appendChild(tr);
      return;
    }
    for (const d of list) {
      const tr = makeEl("tr");
      tr.appendChild(makeEl("td", "muted", `${d.deviceId.slice(0, 14)}…`));
      const accTd = makeEl("td");
      accTd.appendChild(makeEl("div", "", d.name || d.email || d.uid));
      if (d.email) accTd.appendChild(makeEl("div", "muted", d.email));
      if (d.banned) accTd.appendChild(makeEl("span", "badge badge-err", "Banned"));
      tr.appendChild(accTd);
      tr.appendChild(makeEl("td", "muted", formatDate(d.boundAt)));
      tr.appendChild(makeEl("td", "muted", formatDate(d.lastSeenAt)));
      const actTd = makeEl("td");
      const unbindBtn = makeEl("button", "btn btn-danger btn-sm", "Unbind");
      unbindBtn.type = "button";
      unbindBtn.addEventListener("click", async () => {
        if (!window.confirm(`Unbind this device from ${d.email || d.uid}? They will be allowed to sign in with a different Gmail account.`)) return;
        try {
          await apiFetch(`/api/admin/devices/${encodeURIComponent(d.deviceId)}`, { method: "DELETE" });
          showToast("Device unbound.", "ok");
          await Promise.all([loadDevices(), loadUsers(), loadOverview()]);
        } catch (err) {
          showToast(err.message, "err");
        }
      });
      actTd.appendChild(unbindBtn);
      tr.appendChild(actTd);
      tbody.appendChild(tr);
    }
  }

  async function loadReportsAndLogs() {
    const [repData, logData] = await Promise.all([
      apiFetch("/api/admin/reports"),
      apiFetch("/api/admin/logs"),
    ]);

    const repBody = $("reportsTbody");
    repBody.replaceChildren();
    const reports = Array.isArray(repData.reports) ? repData.reports : [];
    if (reports.length === 0) {
      const tr = makeEl("tr");
      const td = makeEl("td", "muted", "No reported replies.");
      td.colSpan = 5;
      tr.appendChild(td);
      repBody.appendChild(tr);
    } else {
      for (const r of reports) {
        const tr = makeEl("tr");
        tr.appendChild(makeEl("td", "muted", formatDate(r.createdAt)));
        tr.appendChild(makeEl("td", "", r.reason));
        const snipTd = makeEl("td");
        snipTd.appendChild(makeEl("div", "snippet", r.messageSnippet));
        tr.appendChild(snipTd);
        tr.appendChild(makeEl("td", "muted", r.note || "—"));
        const actTd = makeEl("td");
        const delBtn = makeEl("button", "btn btn-danger btn-sm", "Resolve");
        delBtn.type = "button";
        delBtn.addEventListener("click", async () => {
          try {
            await apiFetch(`/api/admin/reports/${encodeURIComponent(r.id)}`, { method: "DELETE" });
            showToast("Report removed.", "ok");
            await loadReportsAndLogs();
            await loadOverview();
          } catch (err) {
            showToast(err.message, "err");
          }
        });
        actTd.appendChild(delBtn);
        tr.appendChild(actTd);
        repBody.appendChild(tr);
      }
    }

    const logBody = $("logsTbody");
    logBody.replaceChildren();
    const logs = Array.isArray(logData.logs) ? logData.logs : [];
    if (logs.length === 0) {
      const tr = makeEl("tr");
      const td = makeEl("td", "muted", "No requests logged yet.");
      td.colSpan = 6;
      tr.appendChild(td);
      logBody.appendChild(tr);
    } else {
      for (const l of logs) {
        const tr = makeEl("tr");
        tr.appendChild(makeEl("td", "muted", formatDate(l.at)));
        const statusTd = makeEl("td");
        statusTd.appendChild(makeEl("span", l.status === "ok" ? "badge badge-ok" : "badge badge-err", l.status));
        tr.appendChild(statusTd);
        tr.appendChild(makeEl("td", "", l.provider || "—"));
        tr.appendChild(makeEl("td", "", String(l.promptLength ?? 0)));
        tr.appendChild(makeEl("td", "", `${l.latencyMs ?? 0}ms`));
        tr.appendChild(makeEl("td", "muted", l.error || "—"));
        logBody.appendChild(tr);
      }
    }
  }

  // --- Wire Events ---
  $("loginForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const btn = $("loginBtn");
    const errEl = $("loginError");
    errEl.classList.add("hidden");
    btn.disabled = true;
    btn.textContent = "Signing in...";
    try {
      const res = await fetch("/api/admin/login", {
        method: "POST",
        credentials: "same-origin",
        headers: {
          "Content-Type": "application/json",
          Accept: "application/json",
          "X-Requested-With": "BuildxAdmin",
        },
        body: JSON.stringify({ password: $("adminPasswordInput").value }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok || !data.ok) {
        throw new Error(data.error || "Sign-in failed.");
      }
      $("adminPasswordInput").value = "";
      showApp();
    } catch (err) {
      errEl.textContent = err.message || "Sign-in failed.";
      errEl.classList.remove("hidden");
    } finally {
      btn.disabled = false;
      btn.textContent = "Sign In";
    }
  });

  $("logoutBtn").addEventListener("click", () => logout("Signed out."));
  $("refreshAllBtn").addEventListener("click", loadAll);

  async function downloadBackup(includeKeys) {
    try {
      if (
        includeKeys &&
        !window.confirm(
          "This JSON file will include your RAW API keys so you can restore everything after a Render push.\n\nKeep this file private and NEVER upload it to GitHub!\n\nContinue?"
        )
      ) {
        return;
      }
      const data = await apiFetch(includeKeys ? "/api/admin/export?includeKeys=1" : "/api/admin/export");
      const blob = new Blob([JSON.stringify(data, null, 2)], { type: "application/json" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      const suffix = includeKeys ? "full-backup" : "config";
      a.download = `buildx-ai-${suffix}-${new Date().toISOString().slice(0, 10)}.json`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
      showToast(
        includeKeys ? "Full backup downloaded (keep it private!)." : "Config exported (raw API keys excluded).",
        "ok"
      );
    } catch (err) {
      showToast(err.message, "err");
    }
  }

  $("exportBtn").addEventListener("click", () => downloadBackup(false));
  $("exportFullBtn")?.addEventListener("click", () => downloadBackup(true));

  $("importBackupBtn")?.addEventListener("click", () => {
    const input = $("importFileInput");
    if (input) {
      input.value = "";
      input.click();
    }
  });

  $("importFileInput")?.addEventListener("change", async (e) => {
    const file = e.target.files && e.target.files[0];
    if (!file) return;
    try {
      const text = await file.text();
      const parsed = JSON.parse(text);
      const isArray = Array.isArray(parsed);
      if (!parsed || (!isArray && !Array.isArray(parsed.providers) && !parsed.settings)) {
        throw new Error("Invalid backup file format.");
      }
      const provCount = isArray ? parsed.length : Array.isArray(parsed.providers) ? parsed.providers.length : 0;
      const ok = window.confirm(
        `Found ${provCount} provider(s) in backup.\n\nRestore & merge these providers/settings into your current setup? The server will automatically detect which ones work & rank them by speed.`
      );
      if (!ok) return;
      const payload = isArray ? { providers: parsed, mode: "merge" } : { ...parsed, mode: "merge" };
      const res = await apiFetch("/api/admin/import", {
        method: "POST",
        body: JSON.stringify(payload),
      });
      const skipNote = res.skippedProviders > 0 ? ` (${res.skippedProviders} skipped)` : "";
      const probeNote = res.autoProbeStarted ? " Auto-ranking started!" : "";
      showToast(`Restored ${res.importedProviders} provider(s)${skipNote}. Total: ${res.totalProviders}.${probeNote}`, "ok");
      await loadAll();
    } catch (err) {
      showToast(`Restore failed: ${err.message}`, "err");
    }
  });

  $("autoRankAllBtn")?.addEventListener("click", async () => {
    try {
      const res = await apiFetch("/api/admin/providers/auto-rank", { method: "POST" });
      showToast(res.started ? "Auto-ranking all enabled providers in background..." : "Auto-ranking is already running.", "ok");
      updateProbeBanner(res.probeStatus || null);
    } catch (err) {
      showToast(err.message, "err");
    }
  });

  $("resetStatsBtn")?.addEventListener("click", async () => {
    if (!window.confirm("Reset all learned latency/failure stats & cooldowns? Providers will re-learn automatically.")) return;
    try {
      await apiFetch("/api/admin/providers/reset-stats", { method: "POST" });
      showToast("Smart stats & cooldowns reset.", "ok");
      await loadProviders();
    } catch (err) {
      showToast(err.message, "err");
    }
  });

  document.querySelectorAll(".tab-btn").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.querySelectorAll(".tab-btn").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      const target = btn.getAttribute("data-tab");
      ["overview", "apikeys", "redeem", "imgproviders", "providers", "notifications", "users", "reports"].forEach((name) => {
        const sec = $(`tab-${name}`);
        if (sec) sec.classList.toggle("hidden", name !== target);
      });
    });
  });

  async function loadApiKeys() {
    const tbody = $("apiKeysTbody");
    const hint = $("apiBaseUrlHint");
    if (!tbody) return;
    try {
      const data = await apiFetch("/api/admin/api-keys");
      if (hint) {
        hint.textContent = `Base: ${data.baseUrl}  |  Chat: ${data.chatEndpoint}  |  Image: ${data.imageEndpoint}  |  Today Total: ${data.todayTotalRequests || 0} reqs`;
      }
      tbody.replaceChildren();
      const keys = Array.isArray(data.keys) ? data.keys : [];
      if (keys.length === 0) {
        const tr = document.createElement("tr");
        const td = makeEl("td", "muted", "No user API keys created yet.");
        td.colSpan = 8;
        tr.appendChild(td);
        tbody.appendChild(tr);
        return;
      }
      for (const k of keys) {
        const tr = document.createElement("tr");
        tr.appendChild(makeEl("td", "", k.label || "API Key"));
        const keyTd = makeEl("td", "", k.keyMasked || "aah-...");
        keyTd.style.fontFamily = "monospace";
        tr.appendChild(keyTd);
        tr.appendChild(makeEl("td", "muted", k.ownerEmail || k.ownerUid || "—"));
        tr.appendChild(makeEl("td", "", String(k.usedToday || 0)));
        const mLim = Number(k.monthlyLimit) === 0 ? "Unlimited" : String(k.monthlyLimit);
        tr.appendChild(makeEl("td", "", `${k.usedThisMonth || 0} / ${mLim}`));
        tr.appendChild(makeEl("td", "muted", k.expiresAt ? k.expiresAt.slice(0, 10) : "—"));
        const stTd = document.createElement("td");
        const badgeText = k.isExpired ? "Expired" : (k.enabled ? "Active" : "Disabled");
        const badgeCls = k.isExpired ? "badge badge-err" : (k.enabled ? "badge badge-ok" : "badge badge-warn");
        stTd.appendChild(makeEl("span", badgeCls, badgeText));
        tr.appendChild(stTd);
        const actTd = document.createElement("td");
        const actions = makeEl("div", "actions");
        const toggleBtn = makeEl("button", "btn btn-outline btn-sm", k.enabled ? "Disable" : "Enable");
        toggleBtn.type = "button";
        toggleBtn.addEventListener("click", async () => {
          try {
            await apiFetch(`/api/admin/api-keys/${encodeURIComponent(k.id)}`, {
              method: "PATCH",
              body: JSON.stringify({ enabled: !k.enabled }),
            });
            showToast(k.enabled ? "API key disabled." : "API key enabled.", "ok");
            await Promise.all([loadApiKeys(), loadOverview()]);
          } catch (err) {
            showToast(err.message, "err");
          }
        });
        const delBtn = makeEl("button", "btn btn-danger btn-sm", "Revoke");
        delBtn.type = "button";
        delBtn.addEventListener("click", async () => {
          if (!window.confirm(`Revoke API key "${k.label}" (${k.keyMasked})?`)) return;
          try {
            await apiFetch(`/api/admin/api-keys/${encodeURIComponent(k.id)}`, { method: "DELETE" });
            showToast("API key revoked.", "ok");
            await Promise.all([loadApiKeys(), loadOverview()]);
          } catch (err) {
            showToast(err.message, "err");
          }
        });
        actions.append(toggleBtn, delBtn);
        actTd.appendChild(actions);
        tr.appendChild(actTd);
        tbody.appendChild(tr);
      }
    } catch (err) {
      if (hint) hint.textContent = `Could not load API keys: ${err.message}`;
    }
  }

  $("refreshApiKeysBtn")?.addEventListener("click", loadApiKeys);

  $("refreshImgProvidersBtn")?.addEventListener("click", loadImgProviders);

  $("imgSettingsForm")?.addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      await apiFetch("/api/admin/img-settings", {
        method: "PATCH",
        body: JSON.stringify({
          enabled: $("imgGenEnabledInput").checked,
          limitPerAccount: Number($("imgLimitInput").value || 5),
          quotaMode: $("imgQuotaModeSelect").value,
          maxPromptChars: Number($("imgMaxPromptInput").value || 500),
          watermarkCropPercent: Number($("imgCropPctInput")?.value ?? 8),
          cropAllImages: Boolean($("imgCropAllInput")?.checked),
        }),
      });
      showToast("Image generation settings saved.", "ok");
      await loadImgProviders();
    } catch (err) {
      showToast(err.message, "err");
    }
  });

  $("addImgProviderForm")?.addEventListener("submit", async (e) => {
    e.preventDefault();
    showInlineError("addImgProvError", "");
    try {
      await apiFetch("/api/admin/img-providers", {
        method: "POST",
        body: JSON.stringify({
          name: $("imgProvNameInput").value.trim(),
          protocol: $("imgProvProtocolSelect").value,
          baseUrl: $("imgProvUrlInput").value.trim(),
          model: $("imgProvModelInput").value.trim(),
          priority: Number($("imgProvPriorityInput").value || 15),
          apiKeys: $("imgProvKeysInput").value.trim(),
          enabled: true,
        }),
      });
      $("addImgProviderForm").reset();
      $("imgProvPriorityInput").value = "15";
      showToast("Image provider added!", "ok");
      await loadImgProviders();
    } catch (err) {
      showInlineError("addImgProvError", err.message);
      showToast(err.message, "err");
    }
  });

  async function loadRedeemCodes() {
    const tbody = $("redeemCodesTbody");
    if (!tbody) return;
    try {
      const data = await apiFetch("/api/admin/redeem-codes");
      tbody.replaceChildren();
      const codes = Array.isArray(data.codes) ? data.codes : [];
      if (codes.length === 0) {
        const tr = document.createElement("tr");
        const td = makeEl("td", "muted", "No redeem codes yet. Create one above.");
        td.colSpan = 6;
        tr.appendChild(td);
        tbody.appendChild(tr);
        return;
      }
      for (const c of codes) {
        const tr = document.createElement("tr");
        const codeTd = makeEl("td", "", c.code);
        codeTd.style.fontFamily = "monospace";
        codeTd.style.fontWeight = "700";
        tr.appendChild(codeTd);
        tr.appendChild(makeEl("td", "", `+${c.tokens}`));
        tr.appendChild(makeEl("td", "", `${c.usedCount || 0} / ${c.maxUses > 0 ? c.maxUses : "∞"}`));
        tr.appendChild(makeEl("td", "muted", c.expiresAt ? String(c.expiresAt).slice(0, 10) : "Never"));
        const stTd = document.createElement("td");
        stTd.appendChild(makeEl("span", `badge ${c.enabled !== false ? "badge-ok" : "badge-warn"}`, c.enabled !== false ? "Active" : "Paused"));
        tr.appendChild(stTd);
        const actTd = document.createElement("td");
        const wrap = makeEl("div", "provider-actions");
        const toggleBtn = makeEl("button", "btn btn-outline btn-sm", c.enabled !== false ? "Pause" : "Enable");
        toggleBtn.type = "button";
        toggleBtn.addEventListener("click", async () => {
          try {
            await apiFetch(`/api/admin/redeem-codes/${encodeURIComponent(c.id)}`, {
              method: "PATCH",
              body: JSON.stringify({ enabled: c.enabled === false }),
            });
            showToast("Redeem code updated.", "ok");
            await loadRedeemCodes();
          } catch (err) {
            showToast(err.message, "err");
          }
        });
        const delBtn = makeEl("button", "btn btn-danger btn-sm", "Delete");
        delBtn.type = "button";
        delBtn.addEventListener("click", async () => {
          if (!window.confirm(`Delete redeem code ${c.code}?`)) return;
          try {
            await apiFetch(`/api/admin/redeem-codes/${encodeURIComponent(c.id)}`, { method: "DELETE" });
            showToast("Redeem code deleted.", "ok");
            await Promise.all([loadRedeemCodes(), loadOverview()]);
          } catch (err) {
            showToast(err.message, "err");
          }
        });
        wrap.append(toggleBtn, delBtn);
        actTd.appendChild(wrap);
        tr.appendChild(actTd);
        tbody.appendChild(tr);
      }
    } catch (err) {
      showToast(err.message || "Failed to load redeem codes", "err");
    }
  }

  $("refreshRedeemBtn")?.addEventListener("click", loadRedeemCodes);
  $("createRedeemForm")?.addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      const payload = {
        code: $("redeemCodeInput").value.trim(),
        tokens: Number($("redeemTokensInput").value),
        maxUses: Number($("redeemMaxUsesInput").value || 0),
        expiresAt: $("redeemExpiresInput").value.trim(),
      };
      const res = await apiFetch("/api/admin/redeem-codes", {
        method: "POST",
        body: JSON.stringify(payload),
      });
      $("redeemCodeInput").value = "";
      showToast(`Created code ${res.code?.code} (+${res.code?.tokens} tokens)!`, "ok");
      await Promise.all([loadRedeemCodes(), loadOverview()]);
    } catch (err) {
      showToast(err.message, "err");
    }
  });

  $("saveOfferQuickBtn")?.addEventListener("click", async () => {
    try {
      await apiFetch("/api/admin/settings", {
        method: "PATCH",
        body: JSON.stringify({
          offerEnabled: $("offerEnabledInput").checked,
          offerLabel: $("offerLabelInput").value.trim(),
          offerEndsAt: $("offerEndsAtInput").value.trim(),
        }),
      });
      showToast("Free Unlimited Offer updated!", "ok");
      await loadOverview();
    } catch (err) {
      showToast(err.message, "err");
    }
  });

  $("settingsForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      const payload = {
        maintenanceMode: $("maintenanceInput").checked,
        enforceOneAccountPerDevice: $("oneAccountPerDeviceInput") ? $("oneAccountPerDeviceInput").checked : true,
        autoSmartRouting: $("autoSmartRoutingInput") ? $("autoSmartRoutingInput").checked : true,
        systemPrompt: $("systemPromptInput").value,
        busyMessage: $("busyMessageInput").value,
        dailyLimitMessage: $("limitMessageInput").value,
      };
      const dailyRaw = $("dailyLimitInput").value.trim();
      const maxRaw = $("maxCharsInput").value.trim();
      const maxAppsRaw = $("maxAppsInput") ? $("maxAppsInput").value.trim() : "";
      const apiDailyRaw = $("apiKeyDailyLimitInput") ? $("apiKeyDailyLimitInput").value.trim() : "";
      const apiMonthlyRaw = $("apiKeyMonthlyLimitInput") ? $("apiKeyMonthlyLimitInput").value.trim() : "";
      const maxApiKeysRaw = $("maxApiKeysInput") ? $("maxApiKeysInput").value.trim() : "";
      const inviteBonusRaw = $("inviteBonusInput") ? $("inviteBonusInput").value.trim() : "";
      if (dailyRaw !== "") payload.dailyLimit = Number(dailyRaw);
      if (maxRaw !== "") payload.maxPromptChars = Number(maxRaw);
      if (maxAppsRaw !== "") payload.maxAppsPerUser = Number(maxAppsRaw);
      if (apiDailyRaw !== "") payload.apiKeyDailyLimit = Number(apiDailyRaw);
      if (apiMonthlyRaw !== "") payload.apiKeyMonthlyLimit = Number(apiMonthlyRaw);
      if (maxApiKeysRaw !== "") payload.maxApiKeysPerUser = Number(maxApiKeysRaw);
      if (inviteBonusRaw !== "") payload.inviteBonusTokens = Number(inviteBonusRaw);
      if ($("tgGroupUrlInput")) payload.telegramGroupUrl = $("tgGroupUrlInput").value.trim();
      if ($("tgGroupBonusInput")) payload.telegramGroupBonus = Number($("tgGroupBonusInput").value || 0);
      if ($("tgChannelUrlInput")) payload.telegramChannelUrl = $("tgChannelUrlInput").value.trim();
      if ($("tgChannelBonusInput")) payload.telegramChannelBonus = Number($("tgChannelBonusInput").value || 0);
      if ($("supportBotUrlInput")) payload.supportBotUrl = $("supportBotUrlInput").value.trim();
      if ($("apkDownloadUrlInput")) payload.apkDownloadUrl = $("apkDownloadUrlInput").value.trim();
      if ($("appVersionInput")) payload.appVersion = $("appVersionInput").value.trim();
      await apiFetch("/api/admin/settings", {
        method: "PATCH",
        body: JSON.stringify(payload),
      });
      showToast("All settings saved.", "ok");
      await Promise.all([loadOverview(), loadProviders()]);
    } catch (err) {
      showToast(err.message, "err");
    }
  });

  $("announcementForm")?.addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      await apiFetch("/api/admin/settings", {
        method: "PATCH",
        body: JSON.stringify({
          announcementEnabled: $("announcementEnabledInput").checked,
          announcementText: $("announcementTextInput").value.trim(),
        }),
      });
      showToast("Home announcement banner saved.", "ok");
      await loadOverview();
    } catch (err) {
      showToast(err.message, "err");
    }
  });

  $("sendNotificationForm")?.addEventListener("submit", async (e) => {
    e.preventDefault();
    showInlineError("notifFormError", "");
    const title = $("notifTitleInput").value.trim();
    const message = $("notifMessageInput").value.trim();
    const type = $("notifTypeInput").value;
    if (!title || !message) {
      showInlineError("notifFormError", "Both title and message are required.");
      return;
    }
    const btn = $("sendNotifBtn");
    if (btn) {
      btn.disabled = true;
      btn.textContent = "Sending...";
    }
    try {
      await apiFetch("/api/admin/notifications", {
        method: "POST",
        body: JSON.stringify({ title, message, type }),
      });
      $("sendNotificationForm").reset();
      showToast("Live notification sent to all users!", "ok");
      await Promise.all([loadNotifications(), loadOverview()]);
    } catch (err) {
      showInlineError("notifFormError", err.message);
      showToast(err.message, "err");
    } finally {
      if (btn) {
        btn.disabled = false;
        btn.textContent = "Send Live Notification";
      }
    }
  });

  $("clearNotifsBtn")?.addEventListener("click", async () => {
    if (!window.confirm("Delete all sent live notifications?")) return;
    try {
      await apiFetch("/api/admin/notifications", { method: "DELETE" });
      showToast("All notifications cleared.", "ok");
      await Promise.all([loadNotifications(), loadOverview()]);
    } catch (err) {
      showToast(err.message, "err");
    }
  });

  function showInlineError(id, msg) {
    const el = $(id);
    if (el) {
      el.textContent = String(msg || "");
      el.classList.toggle("hidden", !msg);
    }
  }

  $("addProviderForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    showInlineError("addProviderError", "");
    const name = $("newProvName").value.trim();
    const baseUrl = $("newProvUrl").value.trim();
    const tempRaw = $("newProvTemp").value.trim();
    const prioRaw = $("newProvPriority").value.trim();
    if (!name) {
      showInlineError("addProviderError", "Provider name is required.");
      return;
    }
    if (!/^https:\/\/\S+/i.test(baseUrl)) {
      showInlineError("addProviderError", "Base URL must start with https://");
      return;
    }
    if (tempRaw !== "" && (!Number.isFinite(Number(tempRaw)) || Number(tempRaw) < 0 || Number(tempRaw) > 2)) {
      showInlineError("addProviderError", "Temperature must be between 0 and 2, or leave blank for auto.");
      return;
    }
    const submitBtn = $("addProvSubmitBtn");
    if (submitBtn) {
      submitBtn.disabled = true;
      submitBtn.textContent = "Adding...";
    }
    try {
      await apiFetch("/api/admin/providers", {
        method: "POST",
        body: JSON.stringify({
          name,
          type: $("newProvType").value,
          baseUrl,
          model: $("newProvModel").value.trim(),
          apiKeys: $("newProvKey").value,
          priority: prioRaw === "" ? 5 : Number(prioRaw),
          temperature: tempRaw === "" ? null : Number(tempRaw),
          enabled: true,
        }),
      });
      $("addProviderForm").reset();
      $("newProvPriority").value = "5";
      showToast("Provider added.", "ok");
      await loadProviders();
      await loadOverview();
    } catch (err) {
      showInlineError("addProviderError", err.message);
      showToast(err.message, "err");
    } finally {
      if (submitBtn) {
        submitBtn.disabled = false;
        submitBtn.textContent = "Add Provider";
      }
    }
  });

  $("editClearKey")?.addEventListener("change", () => {
    const clear = $("editClearKey").checked;
    if ($("editProvKey")) $("editProvKey").disabled = clear;
    if ($("editAppendKeys")) $("editAppendKeys").disabled = clear;
  });

  $("editProvKey")?.addEventListener("input", () => {
    if ($("editProvKey").value.trim() && $("editClearKey")?.checked) {
      $("editClearKey").checked = false;
      $("editProvKey").disabled = false;
      if ($("editAppendKeys")) $("editAppendKeys").disabled = false;
    }
  });

  $("editProviderForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    showInlineError("editModalError", "");
    const id = $("editProvId").value;
    const name = $("editProvName").value.trim();
    const baseUrl = $("editProvUrl").value.trim();
    const prioRaw = $("editProvPriority").value.trim();
    const timeoutRaw = $("editProvTimeout").value.trim();
    const maxTokensRaw = $("editProvMaxTokens").value.trim();
    const tempRaw = $("editProvTemp").value.trim();
    const rawKeys = $("editProvKey").value.trim();
    const appendMode = $("editAppendKeys") ? $("editAppendKeys").checked : true;
    const clearKey = $("editClearKey") ? $("editClearKey").checked : false;

    if (!id) {
      showInlineError("editModalError", "Missing provider ID. Close and reopen Edit.");
      return;
    }
    if (!name) {
      showInlineError("editModalError", "Provider name cannot be empty.");
      return;
    }
    if (!/^https:\/\/\S+/i.test(baseUrl)) {
      showInlineError("editModalError", "Base URL must start with https://");
      return;
    }
    if (tempRaw !== "" && (!Number.isFinite(Number(tempRaw)) || Number(tempRaw) < 0 || Number(tempRaw) > 2)) {
      showInlineError("editModalError", "Temperature must be between 0 and 2, or leave blank for auto.");
      return;
    }
    if (timeoutRaw !== "" && (!Number.isFinite(Number(timeoutRaw)) || Number(timeoutRaw) < 5000 || Number(timeoutRaw) > 95000)) {
      showInlineError("editModalError", "Timeout must be between 5000 and 95000 ms.");
      return;
    }
    if (maxTokensRaw !== "" && (!Number.isFinite(Number(maxTokensRaw)) || Number(maxTokensRaw) < 64 || Number(maxTokensRaw) > 4096)) {
      showInlineError("editModalError", "Max Tokens must be between 64 and 4096.");
      return;
    }

    const saveBtn = $("saveEditBtn");
    if (saveBtn) {
      saveBtn.disabled = true;
      saveBtn.textContent = "Saving...";
    }
    try {
      const payload = {
        name,
        type: $("editProvType").value,
        baseUrl,
        model: $("editProvModel").value.trim(),
        temperature: tempRaw === "" ? null : Number(tempRaw),
        clearApiKey: clearKey,
        pinned: $("editProvPinned") ? $("editProvPinned").checked : undefined,
        enabled: $("editProvEnabled").checked,
      };
      if (prioRaw !== "" && Number.isFinite(Number(prioRaw))) {
        payload.priority = Number(prioRaw);
      }
      if (timeoutRaw !== "" && Number.isFinite(Number(timeoutRaw))) {
        payload.timeoutMs = Number(timeoutRaw);
      }
      if (maxTokensRaw !== "" && Number.isFinite(Number(maxTokensRaw))) {
        payload.maxTokens = Number(maxTokensRaw);
      }
      if (rawKeys && !clearKey) {
        if (appendMode) payload.appendApiKeys = rawKeys;
        else payload.apiKeys = rawKeys;
      }
      await apiFetch(`/api/admin/providers/${encodeURIComponent(id)}`, {
        method: "PATCH",
        body: JSON.stringify(payload),
      });
      closeEditModal();
      showToast("Provider updated.", "ok");
      await loadProviders();
      await loadOverview();
    } catch (err) {
      showInlineError("editModalError", err.message);
      showToast(err.message, "err");
    } finally {
      if (saveBtn) {
        saveBtn.disabled = false;
        saveBtn.textContent = "Save Changes";
      }
    }
  });

  $("closeEditModalBtn").addEventListener("click", closeEditModal);
  $("cancelEditBtn").addEventListener("click", closeEditModal);
  $("editModal").addEventListener("click", (e) => {
    if (e.target === $("editModal")) closeEditModal();
  });
  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape" && !$("editModal").classList.contains("hidden")) {
      closeEditModal();
    }
  });

  $("userSearchBtn").addEventListener("click", loadUsers);
  $("userSearchInput").addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      e.preventDefault();
      loadUsers();
    }
  });

  $("deviceSearchBtn")?.addEventListener("click", loadDevices);
  $("deviceSearchInput")?.addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      e.preventDefault();
      loadDevices();
    }
  });

  $("clearLogsBtn").addEventListener("click", async () => {
    if (!window.confirm("Clear all recent request logs?")) return;
    try {
      await apiFetch("/api/admin/logs", { method: "DELETE" });
      showToast("Logs cleared.", "ok");
      await loadReportsAndLogs();
    } catch (err) {
      showToast(err.message, "err");
    }
  });
  // Auto-restore 30-day HttpOnly cookie session on page load (no password re-entry needed!)
  (async function checkSession() {
    try {
      const res = await fetch("/api/admin/me", {
        credentials: "same-origin",
        headers: { Accept: "application/json", "X-Requested-With": "BuildxAdmin" },
      });
      if (res.ok) {
        showApp();
      } else if (res.status === 503) {
        const data = await res.json().catch(() => ({}));
        showInlineError("loginError", data.error || "Server configuration incomplete.");
      }
    } catch {
      // stay on login form
    }
  })();
})();
