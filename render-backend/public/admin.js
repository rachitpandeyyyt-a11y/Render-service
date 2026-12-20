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
      await Promise.all([loadOverview(), loadProviders(), loadUsers(), loadReportsAndLogs()]);
    } catch (err) {
      showToast(err.message || "Failed to load admin data", "err");
    }
  }

  async function loadOverview() {
    const data = await apiFetch("/api/admin/overview");
    const s = data.stats || {};
    const cfg = data.settings || {};
    const info = data.serverInfo || {};

    $("headerSub").textContent =
      `Active: ${s.enabledProviders}/${s.totalProviders} providers • Firebase Auth: ${info.firebaseProjectConfigured ? "Connected" : "Missing"} • Limit: ${cfg.dailyLimit}/day`;
    $("serverBadge").textContent = `UTC ${info.utcDateKey || ""}`;

    const grid = $("statsGrid");
    grid.replaceChildren();
    const cards = [
      ["Messages Today", s.messagesToday ?? 0],
      ["Active Users Today", s.activeToday ?? 0],
      ["Total Users", s.totalUsers ?? 0],
      ["Enabled Providers", `${s.enabledProviders ?? 0} / ${s.totalProviders ?? 0}`],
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

  function openEditModal(p) {
    $("editProvId").value = p.id;
    $("editProvName").value = p.name;
    $("editProvType").value = p.type;
    $("editProvPriority").value = p.priority;
    $("editProvUrl").value = p.baseUrl;
    $("editProvModel").value = p.model || "";
    $("editProvTimeout").value = p.timeoutMs || 22000;
    $("editProvMaxTokens").value = p.maxTokens || 800;
    $("editProvTemp").value = typeof p.temperature === "number" ? p.temperature : "";
    $("editProvKey").value = "";
    $("editAppendKeys").checked = true;
    $("editClearKey").checked = false;
    $("editProvEnabled").checked = Boolean(p.enabled);
    $("editProvKeyHint").textContent = p.hasApiKey
      ? `Saved (${p.keyCount}): ${Array.isArray(p.apiKeysMasked) ? p.apiKeysMasked.join(", ") : p.apiKeyMasked} (source: ${p.apiKeySource})`
      : "No API keys currently set (keyless).";
    $("editModal").classList.remove("hidden");
  }

  function closeEditModal() {
    $("editModal").classList.add("hidden");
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
      td.colSpan = 6;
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

      const todayCell = makeEl("td", "", `${u.usedToday} / ${u.dailyLimit}`);
      const totalCell = makeEl("td", "", String(u.totalMessages));
      const statusCell = makeEl("td");
      statusCell.appendChild(makeEl("span", u.banned ? "badge badge-err" : "badge badge-ok", u.banned ? "Banned" : "Active"));
      const lastCell = makeEl("td", "muted", formatDate(u.lastSeenAt));

      const actionsCell = makeEl("td");
      const wrap = makeEl("div", "provider-actions");

      const resetBtn = makeEl("button", "btn btn-outline btn-sm", "Reset Quota");
      resetBtn.type = "button";
      resetBtn.addEventListener("click", async () => {
        try {
          await apiFetch(`/api/admin/users/${encodeURIComponent(u.uid)}/reset`, { method: "POST" });
          showToast("User daily quota reset.", "ok");
          await loadUsers();
          await loadOverview();
        } catch (err) {
          showToast(err.message, "err");
        }
      });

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

      wrap.append(resetBtn, banBtn);
      actionsCell.appendChild(wrap);
      tr.append(userCell, todayCell, totalCell, statusCell, lastCell, actionsCell);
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

  $("exportBtn").addEventListener("click", async () => {
    try {
      const data = await apiFetch("/api/admin/export");
      const blob = new Blob([JSON.stringify(data, null, 2)], { type: "application/json" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = `rojkit-ai-config-${new Date().toISOString().slice(0, 10)}.json`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
      showToast("Config exported (raw API keys excluded).", "ok");
    } catch (err) {
      showToast(err.message, "err");
    }
  });

  document.querySelectorAll(".tab-btn").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.querySelectorAll(".tab-btn").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      const target = btn.getAttribute("data-tab");
      ["overview", "providers", "users", "reports"].forEach((name) => {
        $(`tab-${name}`).classList.toggle("hidden", name !== target);
      });
    });
  });

  $("settingsForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      await apiFetch("/api/admin/settings", {
        method: "PATCH",
        body: JSON.stringify({
          dailyLimit: Number($("dailyLimitInput").value),
          maxPromptChars: Number($("maxCharsInput").value),
          maintenanceMode: $("maintenanceInput").checked,
          systemPrompt: $("systemPromptInput").value,
          busyMessage: $("busyMessageInput").value,
          dailyLimitMessage: $("limitMessageInput").value,
        }),
      });
      showToast("Global settings saved.", "ok");
      await loadOverview();
    } catch (err) {
      showToast(err.message, "err");
    }
  });

  $("addProviderForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      await apiFetch("/api/admin/providers", {
        method: "POST",
        body: JSON.stringify({
          name: $("newProvName").value,
          type: $("newProvType").value,
          baseUrl: $("newProvUrl").value,
          model: $("newProvModel").value,
          apiKeys: $("newProvKey").value,
          priority: Number($("newProvPriority").value),
          temperature: $("newProvTemp").value.trim() === "" ? null : Number($("newProvTemp").value),
          enabled: true,
        }),
      });
      $("addProviderForm").reset();
      $("newProvPriority").value = "5";
      showToast("Provider added.", "ok");
      await loadProviders();
      await loadOverview();
    } catch (err) {
      showToast(err.message, "err");
    }
  });

  $("editProviderForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const id = $("editProvId").value;
    const rawKeys = $("editProvKey").value.trim();
    const appendMode = $("editAppendKeys").checked;
    try {
      const payload = {
        name: $("editProvName").value,
        type: $("editProvType").value,
        baseUrl: $("editProvUrl").value,
        model: $("editProvModel").value,
        priority: Number($("editProvPriority").value),
        timeoutMs: Number($("editProvTimeout").value),
        maxTokens: Number($("editProvMaxTokens").value),
        temperature: $("editProvTemp").value.trim() === "" ? null : Number($("editProvTemp").value),
        clearApiKey: $("editClearKey").checked,
        enabled: $("editProvEnabled").checked,
      };
      if (rawKeys && !$("editClearKey").checked) {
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
      showToast(err.message, "err");
    }
  });

  $("closeEditModalBtn").addEventListener("click", closeEditModal);
  $("cancelEditBtn").addEventListener("click", closeEditModal);
  $("editModal").addEventListener("click", (e) => {
    if (e.target === $("editModal")) closeEditModal();
  });

  $("userSearchBtn").addEventListener("click", loadUsers);
  $("userSearchInput").addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      e.preventDefault();
      loadUsers();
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
      }
    } catch {
      // stay on login form
    }
  })();
})();
