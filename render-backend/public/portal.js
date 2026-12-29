(() => {
  "use strict";

  const $ = (id) => document.getElementById(id);
  let webConfig = null;
  let currentUser = null;
  let idToken = "";
  let activeSnippet = "curl-chat";
  let pendingKeyPayload = null;
  let toastTimer = null;
  let activeVoiceUrl = null;
  let isSigningIn = false;

  function escapeHtml(str) {
    return String(str ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function showToast(msg, isErr = false) {
    const el = $("toast");
    if (!el) return;
    el.textContent = msg;
    el.className = isErr ? "toast err" : "toast";
    el.classList.remove("hidden");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.add("hidden"), 4000);
  }

  function showAuthNotice(msg) {
    const el = $("authNotice");
    if (!el) return;
    if (!msg) {
      el.textContent = "";
      el.classList.add("hidden");
      return;
    }
    el.textContent = msg;
    el.classList.remove("hidden");
  }

  async function copyText(text, label = "Copied!") {
    try {
      await navigator.clipboard.writeText(text);
      showToast(label);
    } catch {
      const ta = document.createElement("textarea");
      ta.value = text;
      ta.style.position = "fixed";
      ta.style.opacity = "0";
      document.body.appendChild(ta);
      ta.select();
      try {
        document.execCommand("copy");
        showToast(label);
      } catch {
        showToast("Copy failed — please copy manually.", true);
      }
      ta.remove();
    }
  }

  function getBaseUrl() {
    return (webConfig && webConfig.baseUrl) || `${window.location.origin}/v1`;
  }

  function applyEndpointsFallback() {
    const base = getBaseUrl();
    if ($("epBaseUrl")) $("epBaseUrl").textContent = base;
    if ($("epChatUrl")) $("epChatUrl").textContent = (webConfig && webConfig.chatEndpoint) || `${base}/chat/completions`;
    if ($("epImageUrl")) $("epImageUrl").textContent = (webConfig && webConfig.imageEndpoint) || `${base}/images/generations`;
    if ($("epVoiceUrl")) $("epVoiceUrl").textContent = (webConfig && webConfig.voiceEndpoint) || `${base}/audio/speech`;
    renderSnippet();
  }

  function renderSnippet() {
    const base = getBaseUrl();
    const snippets = {
      "curl-chat": `curl ${base}/chat/completions \\\n  -H "Authorization: Bearer YOUR_AAH_KEY" \\\n  -H "Content-Type: application/json" \\\n  -d '{\n    "model": "ai-api-hub",\n    "messages": [{"role": "user", "content": "Hello Ai Api Hub!"}]\n  }'`,
      "curl-img": `curl ${base}/images/generations \\\n  -H "Authorization: Bearer YOUR_AAH_KEY" \\\n  -H "Content-Type: application/json" \\\n  -d '{\n    "model": "ai-api-hub-image",\n    "prompt": "futuristic neon city at sunset, ultra detailed",\n    "size": "1024x1024"\n  }'`,
      "curl-voice": `curl ${base}/audio/speech \\\n  -H "Authorization: Bearer YOUR_AAH_KEY" \\\n  -H "Content-Type: application/json" \\\n  -d '{\n    "model": "ai-api-hub-voice",\n    "voice": "aditi",\n    "input": "Namaste! Welcome to Ai Api Hub."\n  }' \\\n  --output speech.mp3`,
      python: `from openai import OpenAI\n\nclient = OpenAI(\n    api_key="YOUR_AAH_KEY",\n    base_url="${base}"\n)\n\nreply = client.chat.completions.create(\n    model="ai-api-hub",\n    messages=[{"role": "user", "content": "Write a haiku about coding"}]\n)\nprint(reply.choices[0].message.content)`,
      node: `const res = await fetch("${base}/chat/completions", {\n  method: "POST",\n  headers: {\n    "Authorization": "Bearer YOUR_AAH_KEY",\n    "Content-Type": "application/json"\n  },\n  body: JSON.stringify({\n    model: "ai-api-hub",\n    messages: [{ role: "user", content: "Explain APIs in 2 lines" }]\n  })\n});\nconst data = await res.json();\nconsole.log(data.choices[0].message.content);`,
    };
    const pre = $("snippetPre");
    if (pre) pre.textContent = snippets[activeSnippet] || snippets["curl-chat"];
  }

  async function pingServer() {
    const pill = $("liveStatusBtn");
    const text = $("liveStatusText");
    const stat = $("statPing");
    const sub = $("statPingSub");
    if (!pill || !text) return;
    const t0 = performance.now();
    try {
      const resp = await fetch("/health", { cache: "no-store" });
      const ms = Math.max(1, Math.round(performance.now() - t0));
      if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
      pill.classList.remove("offline");
      text.textContent = `Online • ${ms}ms`;
      if (stat) stat.textContent = `${ms} ms`;
      if (sub) sub.textContent = "All systems operational";
    } catch {
      pill.classList.add("offline");
      text.textContent = "Offline";
      if (stat) stat.textContent = "Offline";
      if (sub) sub.textContent = "Tap pill to retry";
    }
  }

  async function syncVoicesDropdown() {
    const select = $("voicePreviewSelect");
    if (!select) return;
    try {
      const resp = await fetch("/api/tts/voices", { cache: "no-store" });
      if (!resp.ok) return;
      const data = await resp.json();
      const voices = Array.isArray(data.voices) ? data.voices : [];
      if (voices.length === 0) return;
      const currentVal = select.value || "aditi";
      select.innerHTML = voices
        .map((v) => `<option value="${escapeHtml(v.id)}">${escapeHtml(v.label || v.name || v.id)}</option>`)
        .join("");
      if (voices.some((v) => v.id === currentVal)) {
        select.value = currentVal;
      }
      if ($("statVoices")) $("statVoices").textContent = String(voices.length);
    } catch {
      // Keep default options already rendered in HTML
    }
  }

  async function loadWebConfig() {
    const resp = await fetch("/api/web-config", { cache: "no-store" });
    if (!resp.ok) throw new Error(`Failed to load config (HTTP ${resp.status})`);
    webConfig = await resp.json();

    applyEndpointsFallback();

    const modelCount = Array.isArray(webConfig.models) ? webConfig.models.length : 3;
    if ($("statModels")) $("statModels").textContent = String(modelCount);
    if ($("statVoices")) $("statVoices").textContent = String(webConfig.onlineVoicesCount ?? 8);
    if ($("statVersion")) $("statVersion").textContent = `v${webConfig.appVersion || "1"}`;

    const supportUrl = webConfig.supportBotUrl || "https://t.me/STHelpDeskBot";
    ["navSupportLink", "heroSupportLink", "cardSupportLink", "footerSupport"].forEach((id) => {
      const el = $(id);
      if (el) el.href = supportUrl;
    });
    if (webConfig.telegramGroupUrl) {
      if ($("tgGroupLink")) $("tgGroupLink").href = webConfig.telegramGroupUrl;
      if ($("footerGroup")) $("footerGroup").href = webConfig.telegramGroupUrl;
    }
    if (webConfig.telegramChannelUrl) {
      if ($("tgChannelLink")) $("tgChannelLink").href = webConfig.telegramChannelUrl;
      if ($("footerChannel")) $("footerChannel").href = webConfig.telegramChannelUrl;
    }
    if (webConfig.telegramGroupBonus !== undefined && $("tgGroupBonus")) {
      $("tgGroupBonus").textContent = webConfig.telegramGroupBonus;
    }
    if (webConfig.telegramChannelBonus !== undefined && $("tgChannelBonus")) {
      $("tgChannelBonus").textContent = webConfig.telegramChannelBonus;
    }

    const offerEl = $("offerBannerText");
    if (offerEl) {
      if (webConfig.offerActive) {
        offerEl.textContent = `${webConfig.offerLabel || "Free Unlimited Offer"} — Active Now`;
      } else {
        offerEl.textContent = "Chat, Watermark-Free Images & Neural Voice API";
      }
    }
  }

  async function previewVoice() {
    const btn = $("voicePreviewBtn");
    const select = $("voicePreviewSelect");
    const input = $("voicePreviewInput");
    const audio = $("voicePreviewAudio");
    if (!btn || !audio) return;
    const text = (input?.value || "").trim();
    const voice = select?.value || "aditi";
    if (!text) {
      showToast("Enter some text to preview.", true);
      return;
    }
    btn.disabled = true;
    const prevLabel = btn.textContent;
    btn.textContent = "Generating…";
    try {
      const resp = await fetch("/api/tts", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ voice, text: text.slice(0, 200) }),
      });
      if (!resp.ok) {
        const errData = await resp.json().catch(() => ({}));
        throw new Error(errData.error || "Voice preview unavailable right now.");
      }
      const ctype = String(resp.headers.get("content-type") || "").toLowerCase();
      if (!ctype.includes("audio")) {
        throw new Error("Unexpected voice response format.");
      }
      const blob = await resp.blob();
      if (!blob || blob.size < 200) throw new Error("Voice sample came back empty.");
      if (activeVoiceUrl) URL.revokeObjectURL(activeVoiceUrl);
      activeVoiceUrl = URL.createObjectURL(blob);
      audio.src = activeVoiceUrl;
      await audio.play();
      showToast("Playing voice sample…");
    } catch (err) {
      showToast(err.message || "Could not play voice preview.", true);
    } finally {
      btn.disabled = false;
      btn.textContent = prevLabel;
    }
  }

  async function apiFetch(url, options = {}) {
    if (!currentUser) throw new Error("Please sign in first.");
    idToken = await currentUser.getIdToken();
    const resp = await fetch(url, {
      ...options,
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${idToken}`,
        ...(options.headers || {}),
      },
    });
    const data = await resp.json().catch(() => ({}));
    if (!resp.ok) {
      throw new Error(data.error || `Request failed (HTTP ${resp.status})`);
    }
    return data;
  }

  function formatExpiry(iso) {
    if (!iso) return "Never";
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return iso;
    return d.toISOString().slice(0, 10);
  }

  async function refreshDashboard() {
    if (!currentUser) return;
    const refreshBtn = $("refreshDashBtn");
    if (refreshBtn) {
      refreshBtn.disabled = true;
      refreshBtn.textContent = "Loading…";
    }
    try {
      const [keysRes, rewardsRes] = await Promise.allSettled([
        apiFetch("/api/user/api-keys"),
        apiFetch("/api/user/rewards"),
      ]);

      if (keysRes.status === "fulfilled") {
        const keysData = keysRes.value;
        if ($("kpiTodayReqs")) $("kpiTodayReqs").textContent = keysData.todayTotalRequests ?? 0;
        if ($("kpiMonthReqs")) $("kpiMonthReqs").textContent = keysData.monthTotalRequests ?? 0;
        const list = Array.isArray(keysData.keys) ? keysData.keys : [];
        if ($("kpiActiveKeys")) $("kpiActiveKeys").textContent = list.filter((k) => k.enabled && !k.isExpired).length;
        if ($("kpiMaxKeys")) $("kpiMaxKeys").textContent = keysData.maxKeysPerUser ?? 10;

        const tbody = $("keysTbody");
        if (tbody) {
          if (list.length === 0) {
            tbody.innerHTML = `<tr><td colspan="7" style="color:var(--faint);">No API keys yet. Create your first key above.</td></tr>`;
          } else {
            tbody.innerHTML = list
              .map((k) => {
                const limitStr = Number(k.monthlyLimit) === 0 ? "Unlimited" : String(k.monthlyLimit);
                const expired = Boolean(k.isExpired);
                const statusHtml = !k.enabled
                  ? `<span class="badge err">Disabled</span>`
                  : expired
                    ? `<span class="badge warn">Expired</span>`
                    : `<span class="badge">Active</span>`;
                return `<tr>
                  <td><strong>${escapeHtml(k.label)}</strong></td>
                  <td><code>${escapeHtml(k.keyMasked || "aah-****")}</code></td>
                  <td>${escapeHtml(k.usedToday ?? 0)}</td>
                  <td>${escapeHtml(k.usedThisMonth ?? 0)} / ${escapeHtml(limitStr)}</td>
                  <td>${escapeHtml(formatExpiry(k.expiresAt))}</td>
                  <td>${statusHtml}</td>
                  <td><button class="btn btn-danger btn-sm revoke-key-btn" data-id="${escapeHtml(k.id)}" type="button">Revoke</button></td>
                </tr>`;
              })
              .join("");
            tbody.querySelectorAll(".revoke-key-btn").forEach((btn) => {
              btn.addEventListener("click", async () => {
                const id = btn.getAttribute("data-id");
                if (!id) return;
                if (!window.confirm("Revoke and permanently delete this API key?")) return;
                btn.disabled = true;
                try {
                  await apiFetch(`/api/user/api-keys/${encodeURIComponent(id)}`, { method: "DELETE" });
                  showToast("API key revoked.");
                  await refreshDashboard();
                } catch (err) {
                  btn.disabled = false;
                  showToast(err.message, true);
                }
              });
            });
          }
        }
      } else {
        const tbody = $("keysTbody");
        if (tbody) {
          tbody.innerHTML = `<tr><td colspan="7" style="color:#fca5a5;">${escapeHtml(keysRes.reason?.message || "Could not load API keys.")}</td></tr>`;
        }
        showToast(keysRes.reason?.message || "Could not load API keys.", true);
      }

      if (rewardsRes.status === "fulfilled") {
        const rewardsData = rewardsRes.value;
        if (rewardsData.offerActive) {
          if ($("kpiTokens")) $("kpiTokens").textContent = "∞";
          if ($("kpiOfferNote")) {
            $("kpiOfferNote").textContent = `${rewardsData.offerLabel || "Free Unlimited"} (+${rewardsData.tokenBalance || 0} wallet)`;
          }
        } else {
          if ($("kpiTokens")) $("kpiTokens").textContent = String(rewardsData.tokenBalance ?? 0);
          if ($("kpiOfferNote")) $("kpiOfferNote").textContent = `Today left: ${rewardsData.remainingToday ?? 0}`;
        }

        if ($("myInviteCode")) $("myInviteCode").textContent = rewardsData.inviteCode || "------";
        const gBtn = $("claimTgGroupBtn");
        const cBtn = $("claimTgChannelBtn");
        if (gBtn) {
          gBtn.disabled = Boolean(rewardsData.claimedTelegramGroup);
          gBtn.textContent = rewardsData.claimedTelegramGroup ? "Claimed" : "Claim";
        }
        if (cBtn) {
          cBtn.disabled = Boolean(rewardsData.claimedTelegramChannel);
          cBtn.textContent = rewardsData.claimedTelegramChannel ? "Claimed" : "Claim";
        }

        const invForm = $("inviteForm");
        const invHint = $("inviteAppliedHint");
        if (rewardsData.referredByCode) {
          if (invForm) invForm.classList.add("hidden");
          if (invHint) {
            invHint.textContent = `Invited by ${rewardsData.referredByCode}`;
            invHint.classList.remove("hidden");
          }
        } else {
          if (invForm) invForm.classList.remove("hidden");
          if (invHint) invHint.classList.add("hidden");
        }
      } else {
        showToast(rewardsRes.reason?.message || "Could not load rewards.", true);
      }
    } finally {
      if (refreshBtn) {
        refreshBtn.disabled = false;
        refreshBtn.textContent = "Refresh";
      }
    }
  }

  function updateAuthUi(user) {
    currentUser = user;
    const signedIn = Boolean(user);
    $("navSignInBtn")?.classList.toggle("hidden", signedIn);
    $("heroSignInBtn")?.classList.toggle("hidden", signedIn);
    $("navUserWrap")?.classList.toggle("hidden", !signedIn);
    $("dashboardSection")?.classList.toggle("hidden", !signedIn);

    if (user) {
      showAuthNotice("");
      if ($("navUserName")) $("navUserName").textContent = user.displayName || user.email || "Developer";
      const avatar = $("navUserAvatar");
      if (avatar) {
        if (user.photoURL) {
          avatar.src = user.photoURL;
          avatar.classList.remove("hidden");
        } else {
          avatar.classList.add("hidden");
        }
      }
      refreshDashboard();
    }
  }

  function setSignInBusy(busy) {
    isSigningIn = busy;
    const navBtn = $("navSignInBtn");
    const heroBtn = $("heroSignInBtn");
    if (navBtn) {
      navBtn.disabled = busy;
      navBtn.textContent = busy ? "Signing in…" : "Sign in";
    }
    if (heroBtn) {
      heroBtn.disabled = busy;
      heroBtn.lastChild.textContent = busy ? " Signing in…" : " Continue with Google";
    }
  }

  function initFirebase() {
    const cfg = webConfig && webConfig.firebase;
    if (!cfg || !cfg.apiKey) {
      showAuthNotice("Web Google Sign-In is temporarily unavailable — server config is missing the API key.");
      if ($("navSignInBtn")) $("navSignInBtn").disabled = true;
      if ($("heroSignInBtn")) $("heroSignInBtn").disabled = true;
      return;
    }
    if (!window.firebase || typeof window.firebase.initializeApp !== "function") {
      showAuthNotice("Google Sign-In library failed to load. Please disable ad blockers or refresh the page.");
      if ($("navSignInBtn")) $("navSignInBtn").disabled = true;
      if ($("heroSignInBtn")) $("heroSignInBtn").disabled = true;
      return;
    }

    if (!window.firebase.apps.length) {
      const fbConfig = {
        apiKey: cfg.apiKey,
        authDomain: cfg.authDomain,
        projectId: cfg.projectId,
        storageBucket: cfg.storageBucket,
        messagingSenderId: cfg.messagingSenderId,
      };
      if (cfg.appId) fbConfig.appId = cfg.appId;
      window.firebase.initializeApp(fbConfig);
    }

    const auth = window.firebase.auth();
    auth.onAuthStateChanged((user) => {
      updateAuthUi(user);
    });

    // Finish mobile redirect sign-in if returning from Google
    auth.getRedirectResult()
      .then((res) => {
        if (res && res.user) {
          showToast("Signed in with Google!");
        }
      })
      .catch((err) => {
        const code = err && err.code ? String(err.code) : "";
        if (code === "auth/unauthorized-domain") {
          showAuthNotice(`Domain "${window.location.hostname}" is not authorized in Firebase Console → Authentication → Settings → Authorized domains.`);
        } else if (code && code !== "auth/no-current-user") {
          showAuthNotice(err.message || "Google Sign-In failed. Please try again.");
        }
      });

    const handleSignIn = async () => {
      if (isSigningIn) return;
      showAuthNotice("");
      setSignInBusy(true);
      const provider = new window.firebase.auth.GoogleAuthProvider();
      provider.setCustomParameters({ prompt: "select_account" });
      try {
        await auth.signInWithPopup(provider);
        showToast("Signed in with Google!");
      } catch (err) {
        const code = err && err.code ? String(err.code) : "";
        if (code === "auth/popup-blocked" || code === "auth/operation-not-supported-in-this-environment") {
          showToast("Opening Google Sign-In redirect…");
          await auth.signInWithRedirect(provider);
          return;
        }
        if (code === "auth/unauthorized-domain") {
          showAuthNotice(`Domain "${window.location.hostname}" is not yet authorized in Firebase Console → Authentication → Settings → Authorized domains.`);
        } else if (code === "auth/operation-not-allowed") {
          showAuthNotice("Google Sign-In provider is disabled in Firebase Authentication.");
        } else if (code === "auth/network-request-failed") {
          showAuthNotice("Network error during sign-in. Check your internet and retry.");
        } else if (code !== "auth/popup-closed-by-user" && code !== "auth/cancelled-popup-request") {
          showAuthNotice(err.message || "Google Sign-In failed.");
          showToast(err.message || "Google Sign-In failed.", true);
        }
      } finally {
        setSignInBusy(false);
      }
    };

    $("navSignInBtn")?.addEventListener("click", handleSignIn);
    $("heroSignInBtn")?.addEventListener("click", handleSignIn);
    $("navSignOutBtn")?.addEventListener("click", async () => {
      try {
        await auth.signOut();
        showToast("Signed out.");
      } catch {
        showToast("Could not sign out.", true);
      }
    });
  }

  function closeConfirmModal() {
    pendingKeyPayload = null;
    $("confirmKeyModal")?.classList.add("hidden");
  }

  function wireEvents() {
    $("liveStatusBtn")?.addEventListener("click", pingServer);
    $("refreshDashBtn")?.addEventListener("click", refreshDashboard);
    $("voicePreviewBtn")?.addEventListener("click", previewVoice);

    document.querySelectorAll(".copy-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        const target = $(btn.getAttribute("data-target"));
        if (target) copyText(target.textContent.trim(), "Endpoint copied!");
      });
    });

    document.querySelectorAll("[data-snippet]").forEach((btn) => {
      btn.addEventListener("click", () => {
        activeSnippet = btn.getAttribute("data-snippet");
        document.querySelectorAll("[data-snippet]").forEach((b) => b.classList.toggle("active", b === btn));
        renderSnippet();
      });
    });

    $("copySnippetBtn")?.addEventListener("click", () => {
      const text = $("snippetPre")?.textContent || "";
      if (text) copyText(text, "Snippet copied!");
    });

    $("createKeyForm")?.addEventListener("submit", (e) => {
      e.preventDefault();
      if (!currentUser) {
        showToast("Sign in with Google first.", true);
        return;
      }
      const label = $("keyLabelInput").value.trim() || "Web API Key";
      const expiryDays = Number($("keyExpirySelect").value) || 365;
      const monthlyRaw = Number($("keyMonthlyInput").value);
      const monthlyLimit = Number.isFinite(monthlyRaw) && monthlyRaw >= 0 ? Math.round(monthlyRaw) : 10000;
      pendingKeyPayload = { label, expiryDays, monthlyLimit };
      $("cfLabel").textContent = label;
      $("cfExpiry").textContent = `${expiryDays} days`;
      $("cfMonthly").textContent = monthlyLimit === 0 ? "Unlimited" : `${monthlyLimit} requests / month`;
      $("confirmKeyModal")?.classList.remove("hidden");
    });

    $("cancelConfirmKeyBtn")?.addEventListener("click", closeConfirmModal);
    $("confirmKeyModal")?.addEventListener("click", (e) => {
      if (e.target === $("confirmKeyModal")) closeConfirmModal();
    });
    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape") closeConfirmModal();
    });

    $("confirmCreateKeyBtn")?.addEventListener("click", async () => {
      if (!pendingKeyPayload) return;
      const payload = pendingKeyPayload;
      closeConfirmModal();
      try {
        const res = await apiFetch("/api/user/api-keys", {
          method: "POST",
          body: JSON.stringify(payload),
        });
        $("revealedKeyText").textContent = res.apiKey || "";
        $("revealedKeyBox")?.classList.remove("hidden");
        $("keyLabelInput").value = "";
        showToast("API key generated! Copy it now.");
        await refreshDashboard();
      } catch (err) {
        showToast(err.message, true);
      }
    });

    $("copyNewKeyBtn")?.addEventListener("click", () => {
      copyText($("revealedKeyText").textContent.trim(), "API key copied!");
    });
    $("dismissNewKeyBtn")?.addEventListener("click", () => {
      $("revealedKeyBox")?.classList.add("hidden");
    });

    $("copyInviteBtn")?.addEventListener("click", () => {
      const code = $("myInviteCode")?.textContent.trim() || "";
      if (code && code !== "------") copyText(code, "Invite code copied!");
    });

    $("redeemForm")?.addEventListener("submit", async (e) => {
      e.preventDefault();
      const input = $("redeemCodeInput");
      const code = (input?.value || "").trim();
      if (!code) return;
      try {
        const res = await apiFetch("/api/user/redeem", {
          method: "POST",
          body: JSON.stringify({ code }),
        });
        if (input) input.value = "";
        showToast(res.message || "Redeem code applied!");
        await refreshDashboard();
      } catch (err) {
        showToast(err.message, true);
      }
    });

    $("inviteForm")?.addEventListener("submit", async (e) => {
      e.preventDefault();
      const input = $("inviteCodeInput");
      const code = (input?.value || "").trim();
      if (!code) return;
      try {
        const res = await apiFetch("/api/user/invite/claim", {
          method: "POST",
          body: JSON.stringify({ code }),
        });
        if (input) input.value = "";
        showToast(res.message || "Invite bonus applied!");
        await refreshDashboard();
      } catch (err) {
        showToast(err.message, true);
      }
    });

    $("claimTgGroupBtn")?.addEventListener("click", async () => {
      try {
        const res = await apiFetch("/api/user/rewards/telegram", {
          method: "POST",
          body: JSON.stringify({ target: "group" }),
        });
        showToast(res.message || "Telegram Group bonus claimed!");
        await refreshDashboard();
      } catch (err) {
        showToast(err.message, true);
      }
    });

    $("claimTgChannelBtn")?.addEventListener("click", async () => {
      try {
        const res = await apiFetch("/api/user/rewards/telegram", {
          method: "POST",
          body: JSON.stringify({ target: "channel" }),
        });
        showToast(res.message || "Telegram Channel bonus claimed!");
        await refreshDashboard();
      } catch (err) {
        showToast(err.message, true);
      }
    });
  }

  async function boot() {
    applyEndpointsFallback();
    wireEvents();
    pingServer();
    syncVoicesDropdown();
    try {
      await loadWebConfig();
      initFirebase();
    } catch (err) {
      showAuthNotice(err.message || "Could not load portal configuration. Tap refresh or try again shortly.");
      showToast(err.message || "Could not load portal config.", true);
    }
  }

  boot();
})();
