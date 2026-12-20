(() => {
  "use strict";

  // Auth uses a 30-day HttpOnly cookie set by the server (never localStorage/sessionStorage).
  let isAuthenticated = false;
  let cachedProviders = [];
  let toastTimer = null;

  const $ = (id) => document.getElementById(id);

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
      "X-Requested-With": "RojKitAdmin",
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
        headers: { "X-Requested-With": "RojKitAdmin" },
      });
    } catch {
      // ignore network errors during sign-out
    }
    showLogin(msg);
  }

  async function loadAll() {
    try {
      await Promise.all([loadOverview(), loadProviders(), loadImgGen(), loadNotifications(), loadUsers(), loadDevices(), loadReportsAndLogs()]);
    } catch (err) {
      showToast(err.message || "Failed to load admin data", "err");
    }
  }

  async function loadOverview() {
    const data = await apiFetch("/api/admin/overview");
    const s = data.stats || {};
    const cfg = data.settings || {};
    const info = data.serverInfo || {};

    const storageTag = info.persistentStorage ? "Cloud Synced" : "Temporary Disk";
    $("headerSub").textContent =
      `Active: ${s.enabledProviders}/${s.totalProviders} providers • Storage: ${storageTag} • Firebase Auth: ${info.firebaseProjectConfigured ? "Connected" : "Missing"} • Limit: ${cfg.dailyLimit}/day`;
    $("serverBadge").textContent = `UTC ${info.utcDateKey || ""}`;

    const banner = $("storageBanner");
    const bannerText = $("storageBannerText");
    if (banner && bannerText) {
      if (info.persistentStorage) {
        banner.className = "storage-banner ok";
        bannerText.textContent = "Permanent storage connected (Upstash Redis). Providers & API keys stay safe across GitHub pushes and Render restarts.";
      } else {
        banner.className = "storage-banner warn";
        const errHint = info.lastRemoteError ? ` (Redis error: ${info.lastRemoteError})` : "";
        bannerText.textContent =
          `Render Free disk resets on every GitHub push / redeploy${errHint}. Click "Backup w/ Keys" to save a JSON backup (or add free UPSTASH_REDIS_REST_URL & UPSTASH_REDIS_REST_TOKEN in Render env for permanent auto-save).`;
      }
    }

    const grid = $("statsGrid");
    grid.replaceChildren();
    const cards = [
      ["Messages Today", s.messagesToday ?? 0],
      ["Active Users Today", s.activeToday ?? 0],
      ["Total Users", s.totalUsers ?? 0],
      ["Bound Devices", s.boundDevices ?? 0],
      ["Live Notifications", s.notificationsCount ?? 0],
      ["Enabled Providers", `${s.enabledProviders ?? 0} / ${s.totalProviders ?? 0}`],
      ["Image Providers", `${s.imgGenReadyProviders ?? 0} / ${s.imgGenProviders ?? 0}`],
      ["AI Images Made", s.imgGenSucceeded ?? 0],
      ["Open Reports", s.openReports ?? 0],
      ["Total Succeeded", s.totalSucceeded ?? 0],
    ];
    for (const [label, value] of cards) {
      const card = makeEl("div", "stat-card");
      card.append(makeEl("div", "stat-label", label), makeEl("div", "stat-value", value));
      grid.appendChild(card);
    }

    $("dailyLimitInput").value = cfg.dailyLimit ?? 25;
    $("maxCharsInput").value = cfg.maxPromptChars ?? 4000;
    $("maintenanceInput").checked = Boolean(cfg.maintenanceMode);
    if ($("oneAccountPerDeviceInput")) {
      $("oneAccountPerDeviceInput").checked = cfg.enforceOneAccountPerDevice !== false;
    }
    if ($("announcementEnabledInput")) {
      $("announcementEnabledInput").checked = Boolean(cfg.announcementEnabled);
    }
    if ($("announcementTextInput")) {
      $("announcementTextInput").value = cfg.announcementText || "";
    }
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
      titleRow.appendChild(makeEl("span", "", p.name));
      titleRow.appendChild(makeEl("span", "badge", `Priority ${p.priority}`));
      if (p.model) titleRow.appendChild(makeEl("span", "badge", p.model));
      if (p.hasApiKey) {
        const coolNote = p.coolingKeyCount > 0 ? ` • ${p.coolingKeyCount} cooling` : "";
        titleRow.appendChild(makeEl("span", "badge badge-ok", `Keys: ${p.apiKeyMasked} (${p.apiKeySource})${coolNote}`));
      } else {
        titleRow.appendChild(makeEl("span", "badge", "Keyless"));
      }
      if (!p.enabled) {
        titleRow.appendChild(makeEl("span", "badge badge-warn", "Disabled"));
      } else if (p.lastStatus === "ok") {
        titleRow.appendChild(makeEl("span", "badge badge-ok", `OK ${p.lastLatencyMs ?? "?"}ms`));
      } else if (p.lastError) {
        titleRow.appendChild(makeEl("span", "badge badge-err", p.lastError));
      }

      const urlLine = makeEl("div", "provider-url", `${p.type === "pollinations_plain" ? "GET" : "POST"} ${p.baseUrl}`);
      const statsLine = makeEl(
        "div",
        "provider-url",
        `Success: ${p.successCount} • Failed: ${p.failureCount} • Last check: ${formatDate(p.lastCheckedAt)}`
      );

      meta.append(titleRow, urlLine, statsLine);

      const actions = makeEl("div", "provider-actions");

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

      actions.append(toggleBtn, testBtn, editBtn, deleteBtn);
      item.append(meta, actions);
      list.appendChild(item);
    }
  }

  async function loadProviders() {
    const data = await apiFetch("/api/admin/providers");
    cachedProviders = Array.isArray(data.providers) ? data.providers : [];
    renderProviders();
  }

  async function loadImgGen() {
    const list = $("imgProviderList");
    if (!list) return;
    const data = await apiFetch("/api/admin/img-providers");
    const cfg = data.imgGenSettings || {};
    const stats = data.imgGenStats || {};
    const providers = Array.isArray(data.providers) ? data.providers : [];

    if ($("imgLimitInput")) $("imgLimitInput").value = cfg.limitPerAccount ?? 10;
    if ($("imgQuotaModeInput")) $("imgQuotaModeInput").value = cfg.quotaMode === "lifetime" ? "lifetime" : "daily";
    if ($("imgMaxPromptInput")) $("imgMaxPromptInput").value = cfg.maxPromptChars ?? 500;
    if ($("imgEnabledInput")) $("imgEnabledInput").checked = cfg.enabled !== false;
    if ($("imgStatusBadge")) {
      $("imgStatusBadge").textContent = `${cfg.limitPerAccount ?? 10} / ${cfg.quotaMode === "lifetime" ? "account" : "day"}`;
    }
    if ($("imgStatsSummary")) {
      $("imgStatsSummary").textContent =
        `Generated: ${stats.totalSucceeded ?? 0} succeeded • ${stats.totalFailed ?? 0} failed`;
    }

    list.replaceChildren();
    if (providers.length === 0) {
      list.appendChild(makeEl("p", "muted", "No AI image providers configured yet. Add one above (e.g. Pollinations Flux Keyless)."));
      return;
    }

    for (const p of providers) {
      const item = makeEl("div", "provider-item");
      const meta = makeEl("div", "provider-meta");

      const titleRow = makeEl("div", "provider-title");
      titleRow.appendChild(makeEl("span", "", p.name));
      titleRow.appendChild(makeEl("span", "badge", `Priority ${p.priority}`));
      titleRow.appendChild(makeEl("span", "badge", p.protocol));
      if (p.model) titleRow.appendChild(makeEl("span", "badge", p.model));
      if (p.hasApiKey) {
        const coolNote = p.coolingKeyCount > 0 ? ` • ${p.coolingKeyCount} cooling` : "";
        titleRow.appendChild(makeEl("span", "badge badge-ok", `Keys: ${p.apiKeyMasked}${coolNote}`));
      } else if (p.protocol === "pollinations_get" || p.protocol === "simple_post_prompt") {
        titleRow.appendChild(makeEl("span", "badge badge-ok", "Keyless"));
      }
      if (!p.enabled) {
        titleRow.appendChild(makeEl("span", "badge badge-warn", "Disabled"));
      } else if (p.lastStatus === "ok") {
        titleRow.appendChild(makeEl("span", "badge badge-ok", `OK ${p.lastLatencyMs ?? "?"}ms`));
      } else if (p.lastError) {
        titleRow.appendChild(makeEl("span", "badge badge-err", p.lastError));
      }

      meta.append(
        titleRow,
        makeEl("div", "provider-url", `${p.protocol === "pollinations_get" ? "GET" : "POST"} ${p.baseUrl}`),
        makeEl("div", "provider-url", `Success: ${p.successCount} • Failed: ${p.failureCount} • Last check: ${formatDate(p.lastCheckedAt)}`)
      );

      const actions = makeEl("div", "provider-actions");
      const toggleBtn = makeEl("button", p.enabled ? "btn btn-outline btn-sm" : "btn btn-success btn-sm", p.enabled ? "Disable" : "Enable");
      toggleBtn.type = "button";
      toggleBtn.addEventListener("click", async () => {
        try {
          await apiFetch(`/api/admin/img-providers/${encodeURIComponent(p.id)}`, {
            method: "PATCH",
            body: JSON.stringify({ enabled: !p.enabled }),
          });
          showToast(`${p.name} ${!p.enabled ? "enabled" : "disabled"}.`, "ok");
          await Promise.all([loadImgGen(), loadOverview()]);
        } catch (err) {
          showToast(err.message, "err");
        }
      });

      const addKeyBtn = makeEl("button", "btn btn-outline btn-sm", "+ Add Key");
      addKeyBtn.type = "button";
      addKeyBtn.addEventListener("click", async () => {
        const extra = window.prompt(`Paste additional API key(s) for ${p.name} (comma or newline separated):`);
        if (!extra || !extra.trim()) return;
        try {
          await apiFetch(`/api/admin/img-providers/${encodeURIComponent(p.id)}`, {
            method: "PATCH",
            body: JSON.stringify({ appendApiKeys: extra.trim() }),
          });
          showToast("Keys appended & cooldowns cleared.", "ok");
          await Promise.all([loadImgGen(), loadOverview()]);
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
          const result = await apiFetch(`/api/admin/img-providers/${encodeURIComponent(p.id)}/test`, {
            method: "POST",
          });
          if (result.ok) {
            showToast(`${p.name} OK in ${result.latencyMs}ms (${Math.round((result.bytes || 0) / 1024)} KB)`, "ok");
          } else {
            showToast(`${p.name} failed: ${result.error}`, "err");
          }
          await loadImgGen();
        } catch (err) {
          showToast(err.message, "err");
        } finally {
          testBtn.disabled = false;
          testBtn.textContent = "Test";
        }
      });

      const delBtn = makeEl("button", "btn btn-danger btn-sm", "Delete");
      delBtn.type = "button";
      delBtn.addEventListener("click", async () => {
        if (!window.confirm(`Delete image provider "${p.name}"?`)) return;
        try {
          await apiFetch(`/api/admin/img-providers/${encodeURIComponent(p.id)}`, { method: "DELETE" });
          showToast(`Deleted ${p.name}.`, "ok");
          await Promise.all([loadImgGen(), loadOverview()]);
        } catch (err) {
          showToast(err.message, "err");
        }
      });

      actions.append(toggleBtn, testBtn, addKeyBtn, delBtn);
      item.append(meta, actions);
      list.appendChild(item);
    }
  }

  function openEditModal(p) {
    try {
      $("editProvId").value = p.id || "";
      $("editProvName").value = p.name || "";
      $("editProvType").value = p.type === "pollinations_plain" ? "pollinations_plain" : "openai";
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
      $("editProvEnabled").checked = Boolean(p.enabled);
      $("editProvKeyHint").textContent = p.hasApiKey
        ? `Saved (${p.keyCount || 1}): ${Array.isArray(p.apiKeysMasked) ? p.apiKeysMasked.join(", ") : p.apiKeyMasked} (source: ${p.apiKeySource})`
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

  async function loadUsers() {
    const q = $("userSearchInput").value.trim();
    const data = await apiFetch(`/api/admin/users?q=${encodeURIComponent(q)}`);
    const tbody = $("usersTbody");
    tbody.replaceChildren();
    const users = Array.isArray(data.users) ? data.users : [];
    if (users.length === 0) {
      const tr = makeEl("tr");
      const td = makeEl("td", "muted", "No chat users yet.");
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

      const todayCell = makeEl("td", "", `${u.usedToday} / ${u.dailyLimit}`);
      const bgCell = makeEl("td", "", `${u.imgUsed ?? 0} / ${u.imgLimit ?? 10} (${u.imgQuotaMode === "lifetime" ? "all" : "day"})`);
      const totalCell = makeEl("td", "", String(u.totalMessages));
      const statusCell = makeEl("td");
      statusCell.appendChild(makeEl("span", u.banned ? "badge badge-err" : "badge badge-ok", u.banned ? "Banned" : "Active"));
      const lastCell = makeEl("td", "muted", formatDate(u.lastSeenAt));

      const actionsCell = makeEl("td");
      const wrap = makeEl("div", "provider-actions");

      const resetBtn = makeEl("button", "btn btn-outline btn-sm", "Reset Chat");
      resetBtn.type = "button";
      resetBtn.addEventListener("click", async () => {
        try {
          await apiFetch(`/api/admin/users/${encodeURIComponent(u.uid)}/reset`, { method: "POST" });
          showToast("User daily chat quota reset.", "ok");
          await loadUsers();
          await loadOverview();
        } catch (err) {
          showToast(err.message, "err");
        }
      });

      const resetImgBtn = makeEl("button", "btn btn-outline btn-sm", "Reset IMG");
      resetImgBtn.type = "button";
      resetImgBtn.addEventListener("click", async () => {
        try {
          await apiFetch(`/api/admin/users/${encodeURIComponent(u.uid)}/reset-img`, { method: "POST" });
          showToast("User AI Image Gen quota reset.", "ok");
          await loadUsers();
          await loadOverview();
        } catch (err) {
          showToast(err.message, "err");
        }
      });

      wrap.append(resetBtn, resetImgBtn);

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
      tr.append(userCell, todayCell, bgCell, totalCell, statusCell, lastCell, actionsCell);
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
          "X-Requested-With": "RojKitAdmin",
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
      a.download = `rojkit-ai-${suffix}-${new Date().toISOString().slice(0, 10)}.json`;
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
      if (!parsed || (!Array.isArray(parsed.providers) && !parsed.settings)) {
        throw new Error("Invalid backup file format.");
      }
      const ok = window.confirm(
        `Found ${Array.isArray(parsed.providers) ? parsed.providers.length : 0} provider(s) in backup.\n\nRestore & merge these providers/settings into your current setup?`
      );
      if (!ok) return;
      const res = await apiFetch("/api/admin/import", {
        method: "POST",
        body: JSON.stringify({ ...parsed, mode: "merge" }),
      });
      showToast(`Restored ${res.importedProviders} provider(s). Total: ${res.totalProviders}.`, "ok");
      await loadAll();
    } catch (err) {
      showToast(`Restore failed: ${err.message}`, "err");
    }
  });

  document.querySelectorAll(".tab-btn").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.querySelectorAll(".tab-btn").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      const target = btn.getAttribute("data-tab");
      ["overview", "providers", "imggen", "notifications", "users", "reports"].forEach((name) => {
        const sec = $(`tab-${name}`);
        if (sec) sec.classList.toggle("hidden", name !== target);
      });
    });
  });

  // --- AI Image Generator Presets & Forms ---
  const IMG_PRESETS = {
    traxdinosaur: {
      name: "TraxDinosaur Image AI",
      protocol: "simple_post_prompt",
      baseUrl: "https://apiimagestrax.vercel.app/api/genimage",
      model: "",
      priority: 50,
      needsKey: false,
    },
    pollinations: {
      name: "Pollinations Flux",
      protocol: "pollinations_get",
      baseUrl: "https://image.pollinations.ai/prompt",
      model: "flux",
      priority: 90,
      needsKey: false,
    },
    hf_flux: {
      name: "Hugging Face FLUX.1-schnell",
      protocol: "hf_inference",
      baseUrl: "https://router.huggingface.co/hf-inference/models/black-forest-labs/FLUX.1-schnell",
      model: "black-forest-labs/FLUX.1-schnell",
      priority: 10,
      needsKey: true,
    },
    together: {
      name: "Together AI FLUX Schnell",
      protocol: "openai_images",
      baseUrl: "https://api.together.xyz/v1/images/generations",
      model: "black-forest-labs/FLUX.1-schnell-Free",
      priority: 5,
      needsKey: true,
    },
    siliconflow: {
      name: "SiliconFlow FLUX",
      protocol: "openai_images",
      baseUrl: "https://api.siliconflow.cn/v1/images/generations",
      model: "black-forest-labs/FLUX.1-schnell",
      priority: 12,
      needsKey: true,
    },
    openai: {
      name: "OpenAI Images",
      protocol: "openai_images",
      baseUrl: "https://api.openai.com/v1/images/generations",
      model: "gpt-image-1",
      priority: 20,
      needsKey: true,
    },
    fireworks: {
      name: "Fireworks AI FLUX",
      protocol: "openai_images",
      baseUrl: "https://api.fireworks.ai/inference/v1/images/generations",
      model: "accounts/fireworks/models/flux-1-schnell-fp8",
      priority: 15,
      needsKey: true,
    },
  };

  document.querySelectorAll(".img-preset-btn").forEach((btn) => {
    btn.addEventListener("click", () => {
      const preset = IMG_PRESETS[btn.getAttribute("data-preset")];
      if (!preset) return;
      $("imgProvName").value = preset.name;
      $("imgProvProtocol").value = preset.protocol;
      $("imgProvUrl").value = preset.baseUrl;
      $("imgProvModel").value = preset.model;
      $("imgProvPriority").value = String(preset.priority);
      $("imgProvKeys").focus();
      showToast(
        preset.needsKey
          ? `Preset loaded for ${preset.name}. Paste API key(s) and click Add.`
          : `Preset loaded for ${preset.name} (keyless ready!). Click Add.`,
        "ok"
      );
    });
  });

  $("imgSettingsForm")?.addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      await apiFetch("/api/admin/img-settings", {
        method: "PATCH",
        body: JSON.stringify({
          enabled: $("imgEnabledInput").checked,
          limitPerAccount: Number($("imgLimitInput").value),
          quotaMode: $("imgQuotaModeInput").value,
          maxPromptChars: Number($("imgMaxPromptInput").value),
        }),
      });
      showToast("AI Image Generator settings saved.", "ok");
      await Promise.all([loadImgGen(), loadOverview(), loadUsers()]);
    } catch (err) {
      showToast(err.message, "err");
    }
  });

  $("addImgProviderForm")?.addEventListener("submit", async (e) => {
    e.preventDefault();
    showInlineError("addImgProviderError", "");
    const name = $("imgProvName").value.trim();
    const protocol = $("imgProvProtocol").value;
    const baseUrl = $("imgProvUrl").value.trim();
    const model = $("imgProvModel").value.trim();
    const apiKeys = $("imgProvKeys").value.trim();
    if (!name) return showInlineError("addImgProviderError", "Provider name is required.");
    if (!/^https:\/\/\S+/i.test(baseUrl)) return showInlineError("addImgProviderError", "Endpoint URL must start with https://");
    if (protocol !== "pollinations_get" && protocol !== "simple_post_prompt" && !apiKeys) {
      return showInlineError("addImgProviderError", "Please paste at least one API key for this provider.");
    }
    const btn = $("addImgProvSubmitBtn");
    if (btn) {
      btn.disabled = true;
      btn.textContent = "Adding...";
    }
    try {
      await apiFetch("/api/admin/img-providers", {
        method: "POST",
        body: JSON.stringify({
          name,
          protocol,
          baseUrl,
          model,
          priority: Number($("imgProvPriority").value || 10),
          apiKeys,
          enabled: true,
        }),
      });
      $("addImgProviderForm").reset();
      $("imgProvPriority").value = "10";
      showToast("AI image provider added!", "ok");
      await Promise.all([loadImgGen(), loadOverview()]);
    } catch (err) {
      showInlineError("addImgProviderError", err.message);
      showToast(err.message, "err");
    } finally {
      if (btn) {
        btn.disabled = false;
        btn.textContent = "Add Image Provider";
      }
    }
  });

  $("settingsForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      const payload = {
        maintenanceMode: $("maintenanceInput").checked,
        enforceOneAccountPerDevice: $("oneAccountPerDeviceInput") ? $("oneAccountPerDeviceInput").checked : true,
        systemPrompt: $("systemPromptInput").value,
        busyMessage: $("busyMessageInput").value,
        dailyLimitMessage: $("limitMessageInput").value,
      };
      const dailyRaw = $("dailyLimitInput").value.trim();
      const maxRaw = $("maxCharsInput").value.trim();
      if (dailyRaw !== "") payload.dailyLimit = Number(dailyRaw);
      if (maxRaw !== "") payload.maxPromptChars = Number(maxRaw);
      await apiFetch("/api/admin/settings", {
        method: "PATCH",
        body: JSON.stringify(payload),
      });
      showToast("Global settings saved.", "ok");
      await loadOverview();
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
    if (timeoutRaw !== "" && (!Number.isFinite(Number(timeoutRaw)) || Number(timeoutRaw) < 5000 || Number(timeoutRaw) > 60000)) {
      showInlineError("editModalError", "Timeout must be between 5000 and 60000 ms.");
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
        headers: { Accept: "application/json", "X-Requested-With": "RojKitAdmin" },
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
