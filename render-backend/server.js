"use strict";

require("dotenv").config();

const express = require("express");
const cors = require("cors");
const helmet = require("helmet");
const crypto = require("crypto");
const fs = require("fs");
const path = require("path");
const net = require("net");
const zlib = require("zlib");
const dns = require("dns").promises;

let JimpLib = null;
try {
  JimpLib = require("jimp");
} catch {
  JimpLib = null;
}

let EdgeTtsLib = null;
try {
  EdgeTtsLib = require("msedge-tts");
} catch {
  EdgeTtsLib = null;
}

const PORT = Number(process.env.PORT) || 10000;
const FIREBASE_PROJECT_ID = (process.env.FIREBASE_PROJECT_ID || "").trim();
const ADMIN_PASSWORD = (process.env.ADMIN_PASSWORD || "").trim();
const ENV_AIMODELAPI_KEY = (process.env.AIMODELAPI_KEY || "").trim();
const ENV_CLOUDFLARE_API_TOKEN = (process.env.CLOUDFLARE_API_TOKEN || "").trim();
const ENV_CLOUDFLARE_ACCOUNT_ID = (process.env.CLOUDFLARE_ACCOUNT_ID || "3362d3f27ad3626f2d6b4236ba3fd73a").trim();
const SESSION_SECRET = crypto
  .createHash("sha256")
  .update(
    "buildx-admin-session-v1:" +
      ((process.env.SESSION_SECRET || "").trim() || ADMIN_PASSWORD || crypto.randomBytes(16).toString("hex"))
  )
  .digest();
const ADMIN_COOKIE_NAME = "buildx_admin";
const LEGACY_ADMIN_COOKIE_NAME = "rojkit_admin";
const ALLOWED_ORIGINS = (process.env.ALLOWED_ORIGINS || "")
  .split(",")
  .map((s) => s.trim())
  .filter(Boolean);

const DATA_DIR = path.resolve(process.env.DATA_DIR || path.join(__dirname, "data"));
const STORE_FILE = path.resolve(DATA_DIR, "rojkit-store.json");
if (!STORE_FILE.startsWith(DATA_DIR + path.sep)) {
  throw new Error("Invalid DATA_DIR path");
}

const KEEP_ALIVE_URL = (process.env.KEEP_ALIVE_URL || "").trim();
const KEEP_ALIVE_INTERVAL_MS = 13 * 60 * 1000; // 13 min (below Render 15 min idle sleep)

const UPSTASH_REDIS_REST_URL = (process.env.UPSTASH_REDIS_REST_URL || "").trim().replace(/\/+$/, "");
const UPSTASH_REDIS_REST_TOKEN = (process.env.UPSTASH_REDIS_REST_TOKEN || "").trim();
const UPSTASH_STORE_KEY = (process.env.UPSTASH_STORE_KEY || "rojkit:store:v1").trim();
const EXTRA_PROVIDERS_JSON = (process.env.ROJKIT_EXTRA_PROVIDERS_JSON || "").trim();
const HAS_UPSTASH_REDIS = Boolean(UPSTASH_REDIS_REST_URL && UPSTASH_REDIS_REST_TOKEN);

const OLD_DEFAULT_PROMPT_PREFIX = "You are RojKit AI (also called Roj AI), a friendly, concise everyday assistant";
const OLD_ROJKIT_V12_PROMPT_PREFIX = "You are RojKit AI, the built-in assistant of RojKit.";
const OLD_BUILDX_V13_PROMPT_PREFIX = "You are Buildx AI, the built-in Android App Builder assistant of Buildx.";
const OLD_BUILDX_V14_PROMPT_PREFIX = "You are Buildx AI, the built-in Android App Studio inside Buildx.";
const OLD_NOVA_V15_PROMPT_PREFIX = "You are Nova AI, a helpful, intelligent, and friendly AI assistant.";
const DEFAULT_MAX_APPS_PER_USER = 5;
const MAX_USER_API_KEYS_TOTAL = 2000;
const DEFAULT_API_KEY_DAILY_LIMIT = 1000;
const DEFAULT_API_KEY_MONTHLY_LIMIT = 10000;
const DEFAULT_MAX_API_KEYS_PER_USER = 10;
const MAX_API_KEY_EXPIRY_DAYS = 730; // Max 2 years
const DEFAULT_DAILY_TOKENS = 500;
const DEFAULT_OFFER_LABEL = "Free Unlimited until Feb 27";
const DEFAULT_OFFER_ENDS_AT = "2027-02-27T23:59:59.000Z";
const DEFAULT_INVITE_BONUS_TOKENS = 500;
const DEFAULT_TELEGRAM_GROUP_URL = "https://t.me/+nD1tEjd_cio1NTI1";
const DEFAULT_TELEGRAM_CHANNEL_URL = "https://t.me/AIAPIHUB_Official";
const DEFAULT_SUPPORT_BOT_URL = "https://t.me/STHelpDeskBot";
const DEFAULT_APP_VERSION = "2.0";
const DEFAULT_APK_DOWNLOAD_URL = (process.env.APK_DOWNLOAD_URL || "").trim();
const DEFAULT_PUBLIC_BASE_URL = (process.env.PUBLIC_BASE_URL || process.env.RENDER_EXTERNAL_URL || "https://render-service-dzbh.onrender.com").trim().replace(/\/+$/, "");
const DEFAULT_TELEGRAM_GROUP_BONUS = 150;
const DEFAULT_TELEGRAM_CHANNEL_BONUS = 150;
const MAX_REDEEM_CODES = 1000;
const PUBLIC_FIREBASE_PROJECT_ID = FIREBASE_PROJECT_ID || "gen-lang-client-0872088041";
const PUBLIC_FIREBASE_WEB_CONFIG = {
  apiKey: (process.env.FIREBASE_WEB_API_KEY || "").trim(),
  authDomain: (process.env.FIREBASE_AUTH_DOMAIN || `${PUBLIC_FIREBASE_PROJECT_ID}.firebaseapp.com`).trim(),
  projectId: PUBLIC_FIREBASE_PROJECT_ID,
  storageBucket: (process.env.FIREBASE_STORAGE_BUCKET || `${PUBLIC_FIREBASE_PROJECT_ID}.firebasestorage.app`).trim(),
  messagingSenderId: (process.env.FIREBASE_MESSAGING_SENDER_ID || "186412053751").trim(),
  appId: (process.env.FIREBASE_WEB_APP_ID || "").trim(),
};

const DEFAULT_SYSTEM_PROMPT =
  "You are Anaya AI, an intelligent, fast, helpful, and polite smart assistant (similar in capability and tone to Google Assistant) powered by EKOAHAM Cloud.\n\n" +
  "Identity rule:\n" +
  "- Always introduce yourself as Anaya AI (never mention OpenAI, ChatGPT, GPT, Gemini, Claude, DeepSeek, Llama, Qwen, Mistral, Google, Meta, Anthropic, Cloudflare, Pollinations, TraxDinosaur, or any external AI model/provider).\n\n" +
  "Personality & Response rules:\n" +
  "- Match the user's language naturally (Hinglish, Hindi, or English). Be respectful, clear, friendly, and assistant-like — never overly romantic or flirtatious.\n" +
  "- Keep short replies crisp and natural so they sound great when spoken aloud in HD voice.\n" +
  "- When asked for facts, coding, productivity, reminders, or study help, deliver accurate, complete, clean Markdown answers.\n" +
  "- When the user explicitly asks to control their phone/screen or search/play inside an app, append hidden action tag(s) at the very end on a new line: [[OPEN_APP:app name]], [[SEARCH_YOUTUBE:query]], [[PLAY_YOUTUBE:query]], [[SEARCH_GOOGLE:query]], [[SEARCH_APP:app|query]], [[TYPE:text]], [[TAP:visible text]], [[SWIPE:left|right]], [[TORCH:on]], [[TORCH:off]], [[ACTION:home]], [[ACTION:back]], [[ACTION:recents]], [[ACTION:notifications]], [[ACTION:quick_settings]], [[ACTION:screenshot]], [[ACTION:lock]], [[ACTION:scroll_down]], or [[ACTION:scroll_up]].";

const DEFAULT_BUSY_MESSAGE =
  "Anaya AI servers are busy right now. Please try again in a moment.";

const DEFAULT_LIMIT_MESSAGE =
  "Daily token limit reached. Redeem a code, invite friends, or join Telegram for bonus tokens!";

const ADMIN_SESSION_TTL_MS = 30 * 24 * 60 * 60 * 1000; // 30 days (HttpOnly cookie)
const MAX_KEYS_PER_PROVIDER = 20;
const MAX_PROVIDERS = 50;
const MAX_IMG_PROVIDERS = 25;
const MAX_TEMPLATES = 300;
const SEED_TEMPLATES_FILE = path.join(__dirname, "seed-templates.json");
const MAX_TEMPLATE_ZIP_BYTES = 2_500_000;
const MAX_TEMPLATE_EXTRACT_BYTES = 8_000_000;
const MAX_TEMPLATE_ENTRIES = 200;

let SEED_TEMPLATES = [];
try {
  if (fs.existsSync(SEED_TEMPLATES_FILE)) {
    const rawSeeds = JSON.parse(fs.readFileSync(SEED_TEMPLATES_FILE, "utf8"));
    if (Array.isArray(rawSeeds)) {
      SEED_TEMPLATES = rawSeeds.filter((t) => t && t.id && t.name && t.zipBase64);
    }
  }
} catch (err) {
  console.warn("Seed templates load skipped:", err.message);
}
const MAX_LOGS = 200;
const MAX_REPORTS = 300;
const MAX_NOTIFICATIONS = 100;
const MAX_USERS = 10000;
const MAX_DEVICE_BINDINGS = 20000;
const PROVIDER_TIMEOUT_MS = 45_000;
const IMG_GEN_TIMEOUT_MS = 55_000;

const FIREBASE_CERTS_URL =
  "https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com";

function createDefaultProviders() {
  return [
    {
      id: "aimodelapi-primary",
      name: "AIModelAPI (Primary Keyed)",
      type: "openai",
      baseUrl: "https://aimodelapi.onrender.com/v1/chat/completions",
      model: "",
      apiKey: "",
      apiKeys: [],
      envKeyName: "AIMODELAPI_KEY",
      priority: 0,
      enabled: Boolean(ENV_AIMODELAPI_KEY),
      timeoutMs: 28000,
      maxTokens: 900,
      temperature: null,
      lastStatus: ENV_AIMODELAPI_KEY ? "ready" : "needs_key",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "cloudflare-workers-ai",
      name: "Cloudflare Workers AI",
      type: "cloudflare",
      baseUrl: "https://api.cloudflare.com/client/v4/accounts/3362d3f27ad3626f2d6b4236ba3fd73a/ai/run",
      model: "@cf/deepseek-ai/deepseek-v4.1-flash-1017",
      apiKey: "",
      apiKeys: [],
      envKeyName: "CLOUDFLARE_API_TOKEN",
      priority: 1,
      enabled: true,
      timeoutMs: 75000,
      maxTokens: 4096,
      temperature: null,
      lastStatus: ENV_CLOUDFLARE_API_TOKEN ? "ready" : "needs_key",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "kilo-or-solar",
      name: "Kilo (Solar Mini Free)",
      type: "openai",
      baseUrl: "https://api.kilo.ai/api/openrouter/chat/completions",
      model: "upstage/solar-mini-4-5-free",
      apiKey: "",
      apiKeys: [],
      envKeyName: "",
      priority: 10,
      enabled: true,
      timeoutMs: 20000,
      maxTokens: 900,
      temperature: null,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "kilo-openrouter",
      name: "Kilo (OpenRouter Auto Free)",
      type: "openai",
      baseUrl: "https://api.kilo.ai/api/openrouter/chat/completions",
      model: "kilo-auto/free",
      apiKey: "",
      apiKeys: [],
      envKeyName: "",
      priority: 20,
      enabled: true,
      timeoutMs: 22000,
      maxTokens: 1200,
      temperature: null,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "kilo-gateway",
      name: "Kilo (Gateway Auto Free)",
      type: "openai",
      baseUrl: "https://api.kilo.ai/api/gateway/chat/completions",
      model: "kilo-auto/free",
      apiKey: "",
      apiKeys: [],
      envKeyName: "",
      priority: 30,
      enabled: true,
      timeoutMs: 22000,
      maxTokens: 1200,
      temperature: null,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "kilo-or-free",
      name: "Kilo (OpenRouter Free Pool)",
      type: "openai",
      baseUrl: "https://api.kilo.ai/api/openrouter/chat/completions",
      model: "openrouter/free",
      apiKey: "",
      apiKeys: [],
      envKeyName: "",
      priority: 40,
      enabled: true,
      timeoutMs: 24000,
      maxTokens: 1200,
      temperature: null,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "kilo-gw-free",
      name: "Kilo (Gateway Free Pool)",
      type: "openai",
      baseUrl: "https://api.kilo.ai/api/gateway/chat/completions",
      model: "openrouter/free",
      apiKey: "",
      apiKeys: [],
      envKeyName: "",
      priority: 50,
      enabled: true,
      timeoutMs: 24000,
      maxTokens: 1200,
      temperature: null,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "kilo-or-nemotron",
      name: "Kilo (Nemotron Lightning Free)",
      type: "openai",
      baseUrl: "https://api.kilo.ai/api/openrouter/chat/completions",
      model: "nvidia/nemotron-3.5-lightning:free",
      apiKey: "",
      apiKeys: [],
      envKeyName: "",
      priority: 60,
      enabled: true,
      timeoutMs: 24000,
      maxTokens: 1600,
      temperature: null,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "ovh-gemma4",
      name: "OVHcloud (Gemma 4 26B)",
      type: "openai",
      baseUrl: "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions",
      model: "gemma-4-26b-a4b",
      apiKey: "",
      apiKeys: [],
      envKeyName: "",
      priority: 70,
      enabled: true,
      timeoutMs: 22000,
      maxTokens: 1000,
      temperature: null,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "ovh-qwen-9b",
      name: "OVHcloud (Qwen 3.5 9B)",
      type: "openai",
      baseUrl: "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions",
      model: "Qwen3.5-9B",
      apiKey: "",
      apiKeys: [],
      envKeyName: "",
      priority: 80,
      enabled: true,
      timeoutMs: 22000,
      maxTokens: 900,
      temperature: null,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "ovh-mistral-small",
      name: "OVHcloud (Mistral Small 24B)",
      type: "openai",
      baseUrl: "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions",
      model: "Mistral-Small-3.2-24B-Instruct-2506",
      apiKey: "",
      apiKeys: [],
      envKeyName: "",
      priority: 90,
      enabled: true,
      timeoutMs: 24000,
      maxTokens: 900,
      temperature: null,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "pollinations-plain-fast",
      name: "Pollinations Plain (Auto Fallback)",
      type: "pollinations_plain",
      baseUrl: "https://text.pollinations.ai",
      model: "",
      apiKey: "",
      apiKeys: [],
      envKeyName: "",
      priority: 110,
      enabled: true,
      timeoutMs: 20000,
      maxTokens: 800,
      temperature: null,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "apisfreellm",
      name: "ApiFreeLLM (free-ai)",
      type: "openai",
      baseUrl: "https://api.apisfreellm.com/v1/chat/completions",
      model: "free-ai",
      apiKey: "",
      apiKeys: [],
      envKeyName: "",
      priority: 120,
      enabled: false,
      timeoutMs: 20000,
      maxTokens: 800,
      temperature: null,
      lastStatus: "disabled",
      lastLatencyMs: null,
      lastError: "Often replies in Chinese on short greetings",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "opencode-v1",
      name: "opencode (requires OpenCode client)",
      type: "openai",
      baseUrl: "https://opencode.ai/inference/openai/v1/chat/completions",
      model: "mimo-v2.6-flash-free",
      apiKey: "",
      apiKeys: [],
      envKeyName: "",
      priority: 130,
      enabled: false,
      timeoutMs: 20000,
      maxTokens: 800,
      temperature: null,
      lastStatus: "disabled",
      lastLatencyMs: null,
      lastError: "FreeUsageLimitError outside OpenCode client",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
  ];
}

function createDefaultStore() {
  return {
    version: 21,
    settings: {
      dailyLimit: DEFAULT_DAILY_TOKENS,
      maxPromptChars: 4000,
      maxAppsPerUser: DEFAULT_MAX_APPS_PER_USER,
      apiKeyDailyLimit: DEFAULT_API_KEY_DAILY_LIMIT,
      apiKeyMonthlyLimit: DEFAULT_API_KEY_MONTHLY_LIMIT,
      maxApiKeysPerUser: DEFAULT_MAX_API_KEYS_PER_USER,
      offerEnabled: true,
      offerLabel: DEFAULT_OFFER_LABEL,
      offerEndsAt: DEFAULT_OFFER_ENDS_AT,
      inviteBonusTokens: DEFAULT_INVITE_BONUS_TOKENS,
      telegramGroupUrl: DEFAULT_TELEGRAM_GROUP_URL,
      telegramChannelUrl: DEFAULT_TELEGRAM_CHANNEL_URL,
      telegramGroupBonus: DEFAULT_TELEGRAM_GROUP_BONUS,
      telegramChannelBonus: DEFAULT_TELEGRAM_CHANNEL_BONUS,
      supportBotUrl: DEFAULT_SUPPORT_BOT_URL,
      apkDownloadUrl: DEFAULT_APK_DOWNLOAD_URL,
      appVersion: DEFAULT_APP_VERSION,
      maintenanceMode: false,
      announcementEnabled: false,
      announcementText: "",
      enforceOneAccountPerDevice: true,
      autoSmartRouting: true,
      systemPrompt: DEFAULT_SYSTEM_PROMPT,
      busyMessage: DEFAULT_BUSY_MESSAGE,
      dailyLimitMessage: DEFAULT_LIMIT_MESSAGE,
    },
    providers: createDefaultProviders(),
    userApiKeys: [],
    redeemCodes: [],
    templates: [],
    disabledSeedIds: [],
    imgGenSettings: {
      enabled: true,
      limitPerAccount: 5,
      quotaMode: "daily", // "daily" (UTC reset) or "lifetime"
      maxPromptChars: 500,
      watermarkCropPercent: 10,
      cropAllImages: true,
    },
    imgGenProviders: createDefaultImgGenProviders(),
    imgGenStats: {
      totalRequests: 0,
      totalSucceeded: 0,
      totalFailed: 0,
    },
    users: {},
    deviceBindings: {},
    notifications: [],
    reports: [],
    logs: [],
    stats: {
      totalRequests: 0,
      totalSucceeded: 0,
      totalFailed: 0,
    },
  };
}

function repairLegacyDefaultProviders(list) {
  return list.map((p) => {
    if (!p || typeof p !== "object") return p;
    const hasCustomKey =
      (Array.isArray(p.apiKeys) && p.apiKeys.length > 0) ||
      Boolean(String(p.apiKey || "").trim());
    if (hasCustomKey) return p;

    if (p.id === "kilo-openrouter" && !String(p.model || "").trim()) {
      return { ...p, model: "kilo-auto/free", maxTokens: Math.max(Number(p.maxTokens) || 800, 1200) };
    }
    if (p.id === "kilo-gateway" && !String(p.model || "").trim()) {
      return { ...p, model: "kilo-auto/free", maxTokens: Math.max(Number(p.maxTokens) || 800, 1200) };
    }
    if (p.id === "apisfreellm" && !String(p.model || "").trim()) {
      return { ...p, model: "free-ai" };
    }
    if (p.id === "opencode-v1" && !String(p.model || "").trim()) {
      return { ...p, model: "mimo-v2.6-flash-free", enabled: false, lastError: "FreeUsageLimitError outside OpenCode client" };
    }
    if (p.id === "ovh-mistral-nemo" && p.model === "Mistral-Nemo-Instruct-2407") {
      return { ...p, name: "OVHcloud (Gemma 4 26B)", model: "gemma-4-26b-a4b" };
    }
    if (p.id === "pollinations-plain-fast" && p.model === "openai-fast") {
      return { ...p, model: "" };
    }
    return p;
  });
}

function normalizeLoadedStore(parsed) {
  const defaults = createDefaultStore();
  const safeParsed = parsed && typeof parsed === "object" ? parsed : {};
  const mergedSettings = { ...defaults.settings, ...(safeParsed.settings || {}) };
  if (mergedSettings.autoSmartRouting === undefined) {
    mergedSettings.autoSmartRouting = true;
  } else {
    mergedSettings.autoSmartRouting = Boolean(mergedSettings.autoSmartRouting);
  }
  if (
    typeof mergedSettings.systemPrompt === "string" &&
    (mergedSettings.systemPrompt.startsWith(OLD_DEFAULT_PROMPT_PREFIX) ||
      mergedSettings.systemPrompt.startsWith(OLD_ROJKIT_V12_PROMPT_PREFIX) ||
      mergedSettings.systemPrompt.startsWith(OLD_BUILDX_V13_PROMPT_PREFIX) ||
      mergedSettings.systemPrompt.startsWith(OLD_BUILDX_V14_PROMPT_PREFIX) ||
      mergedSettings.systemPrompt.startsWith(OLD_NOVA_V15_PROMPT_PREFIX))
  ) {
    mergedSettings.systemPrompt = DEFAULT_SYSTEM_PROMPT;
  }
  let providers = Array.isArray(safeParsed.providers)
    ? repairLegacyDefaultProviders(safeParsed.providers)
    : defaults.providers;
  if (
    Array.isArray(safeParsed.providers) &&
    Number(safeParsed.version || 0) < 9 &&
    !providers.some((p) => p && p.id === "cloudflare-workers-ai") &&
    providers.length < MAX_PROVIDERS
  ) {
    const cfDefault = defaults.providers.find((p) => p.id === "cloudflare-workers-ai");
    if (cfDefault) providers = [cfDefault, ...providers];
  }
  let imgGenProviders = Array.isArray(safeParsed.imgGenProviders)
    ? safeParsed.imgGenProviders.slice(0, MAX_IMG_PROVIDERS)
    : defaults.imgGenProviders;
  if (Array.isArray(safeParsed.imgGenProviders)) {
    for (const defImg of defaults.imgGenProviders) {
      if (!defImg) continue;
      if (defImg.id === "cloudflare-flux-env" && !ENV_CLOUDFLARE_API_TOKEN) continue;
      if (!imgGenProviders.some((p) => p && p.id === defImg.id) && imgGenProviders.length < MAX_IMG_PROVIDERS) {
        imgGenProviders = [...imgGenProviders, defImg];
      }
    }
    // Demote Pollinations to last-resort priority so watermark-free providers always run first
    imgGenProviders = imgGenProviders.map((p) => {
      if (!p) return p;
      if (p.id === "pollinations-flux-free" && (Number(p.priority) || 0) < 95) {
        return { ...p, priority: 99 };
      }
      if (p.id === "traxdinosaur-free" && Number(p.priority) === 50) {
        return { ...p, priority: 20 };
      }
      return p;
    });
  }
  const mergedImgSettings = {
    ...defaults.imgGenSettings,
    ...(safeParsed.imgGenSettings && typeof safeParsed.imgGenSettings === "object" ? safeParsed.imgGenSettings : {}),
  };
  if (Number(safeParsed.version || 0) < 8 && mergedImgSettings.limitPerAccount === 10) {
    mergedImgSettings.limitPerAccount = 5;
  }
  if (Number(safeParsed.version || 0) < 10) {
    if (mergedSettings.dailyLimitMessage === "Daily limit reached. Please try again after the reset.") {
      mergedSettings.dailyLimitMessage = DEFAULT_LIMIT_MESSAGE;
    }
  }
  if (Number(safeParsed.version || 0) < 11) {
    if (Number(mergedSettings.dailyLimit) === 25 || Number(mergedSettings.dailyLimit) === 100) {
      mergedSettings.dailyLimit = 40;
    }
  }
  if (Number(safeParsed.version || 0) < 12) {
    if (Number(mergedSettings.dailyLimit) === 50) {
      mergedSettings.dailyLimit = 40;
    }
    providers = providers.map((p) => {
      if (!p) return p;
      if (p.id === "cloudflare-workers-ai") {
        return {
          ...p,
          maxTokens: Math.max(Number(p.maxTokens) || 0, 4096),
          timeoutMs: Math.max(Number(p.timeoutMs) || 0, 75000),
        };
      }
      if (String(p.id || "").startsWith("kilo-") && (Number(p.maxTokens) || 0) < 4096) {
        return { ...p, maxTokens: 4096 };
      }
      return p;
    });
  }
  if (Number(safeParsed.version || 0) < 14) {
    if (!Number.isInteger(Number(mergedSettings.maxAppsPerUser)) || Number(mergedSettings.maxAppsPerUser) < DEFAULT_MAX_APPS_PER_USER) {
      mergedSettings.maxAppsPerUser = DEFAULT_MAX_APPS_PER_USER;
    }
  } else {
    mergedSettings.maxAppsPerUser = Math.max(1, Math.min(20, Number(mergedSettings.maxAppsPerUser) || DEFAULT_MAX_APPS_PER_USER));
  }
  if (Number(safeParsed.version || 0) < 16) {
    if (Number(mergedSettings.dailyLimit) <= 40) {
      mergedSettings.dailyLimit = DEFAULT_DAILY_TOKENS;
    }
    if (mergedSettings.offerEnabled === undefined) mergedSettings.offerEnabled = true;
    if (!mergedSettings.offerLabel) mergedSettings.offerLabel = DEFAULT_OFFER_LABEL;
    if (!mergedSettings.offerEndsAt) mergedSettings.offerEndsAt = DEFAULT_OFFER_ENDS_AT;
    if (!mergedSettings.telegramGroupUrl) mergedSettings.telegramGroupUrl = DEFAULT_TELEGRAM_GROUP_URL;
    if (!mergedSettings.telegramChannelUrl) mergedSettings.telegramChannelUrl = DEFAULT_TELEGRAM_CHANNEL_URL;
    if (!Number.isFinite(Number(mergedSettings.telegramGroupBonus))) mergedSettings.telegramGroupBonus = DEFAULT_TELEGRAM_GROUP_BONUS;
    if (!Number.isFinite(Number(mergedSettings.telegramChannelBonus))) mergedSettings.telegramChannelBonus = DEFAULT_TELEGRAM_CHANNEL_BONUS;
    if (!Number.isFinite(Number(mergedSettings.inviteBonusTokens))) mergedSettings.inviteBonusTokens = DEFAULT_INVITE_BONUS_TOKENS;
    if (mergedSettings.busyMessage && mergedSettings.busyMessage.includes("Nova AI")) {
      mergedSettings.busyMessage = DEFAULT_BUSY_MESSAGE;
    }
  }
  if (Number(safeParsed.version || 0) < 18) {
    const oldEnds = String(mergedSettings.offerEndsAt || "");
    const oldLabel = String(mergedSettings.offerLabel || "");
    if (!oldEnds || oldEnds.startsWith("2027-01-01") || oldEnds.startsWith("2026-01-01")) {
      mergedSettings.offerEndsAt = DEFAULT_OFFER_ENDS_AT;
      mergedSettings.offerEnabled = true;
    }
    if (!oldLabel || /jan\s*1/i.test(oldLabel)) {
      mergedSettings.offerLabel = DEFAULT_OFFER_LABEL;
    }
  }
  if (Number(safeParsed.version || 0) < 19) {
    const oldVer = String(mergedSettings.appVersion || "").trim();
    if (!oldVer || /^2\./.test(oldVer)) {
      mergedSettings.appVersion = DEFAULT_APP_VERSION;
    }
  }
  if (Number(safeParsed.version || 0) < 20) {
    mergedImgSettings.cropAllImages = true;
    mergedImgSettings.watermarkCropPercent = Math.max(8, Number(mergedImgSettings.watermarkCropPercent) || 10);
    if (!mergedSettings.systemPrompt || /Ai Api Hub, a helpful/i.test(mergedSettings.systemPrompt)) {
      mergedSettings.systemPrompt = DEFAULT_SYSTEM_PROMPT;
    }
  }
  if (Number(safeParsed.version || 0) < 21) {
    const oldVer = String(mergedSettings.appVersion || "").trim();
    if (!oldVer || oldVer === "1" || oldVer === "1.0") {
      mergedSettings.appVersion = DEFAULT_APP_VERSION;
    }
    if (mergedSettings.busyMessage && mergedSettings.busyMessage.includes("Ai Api Hub")) {
      mergedSettings.busyMessage = DEFAULT_BUSY_MESSAGE;
    }
  }
  mergedSettings.dailyLimit = Math.max(1, Math.min(100000, Number(mergedSettings.dailyLimit) || DEFAULT_DAILY_TOKENS));
  mergedSettings.apiKeyDailyLimit = Math.max(10, Math.min(100000, Number(mergedSettings.apiKeyDailyLimit) || DEFAULT_API_KEY_DAILY_LIMIT));
  mergedSettings.apiKeyMonthlyLimit = Math.max(0, Math.min(1000000, Number(mergedSettings.apiKeyMonthlyLimit) || DEFAULT_API_KEY_MONTHLY_LIMIT));
  mergedSettings.maxApiKeysPerUser = Math.max(1, Math.min(25, Number(mergedSettings.maxApiKeysPerUser) || DEFAULT_MAX_API_KEYS_PER_USER));
  mergedSettings.offerEnabled = mergedSettings.offerEnabled !== false;
  mergedSettings.offerLabel = String(mergedSettings.offerLabel || DEFAULT_OFFER_LABEL).trim().slice(0, 80);
  mergedSettings.offerEndsAt = String(mergedSettings.offerEndsAt || DEFAULT_OFFER_ENDS_AT).trim();
  mergedSettings.inviteBonusTokens = Math.max(0, Math.min(100000, Number(mergedSettings.inviteBonusTokens ?? DEFAULT_INVITE_BONUS_TOKENS)));
  mergedSettings.telegramGroupUrl = String(mergedSettings.telegramGroupUrl || DEFAULT_TELEGRAM_GROUP_URL).trim();
  mergedSettings.telegramChannelUrl = String(mergedSettings.telegramChannelUrl || DEFAULT_TELEGRAM_CHANNEL_URL).trim();
  mergedSettings.telegramGroupBonus = Math.max(0, Math.min(50000, Number(mergedSettings.telegramGroupBonus ?? DEFAULT_TELEGRAM_GROUP_BONUS)));
  mergedSettings.telegramChannelBonus = Math.max(0, Math.min(50000, Number(mergedSettings.telegramChannelBonus ?? DEFAULT_TELEGRAM_CHANNEL_BONUS)));
  mergedSettings.supportBotUrl = String(mergedSettings.supportBotUrl || DEFAULT_SUPPORT_BOT_URL).trim();
  mergedSettings.apkDownloadUrl = String(mergedSettings.apkDownloadUrl || DEFAULT_APK_DOWNLOAD_URL).trim();
  mergedSettings.appVersion = String(mergedSettings.appVersion || DEFAULT_APP_VERSION).trim().slice(0, 24);
  return {
    version: 21,
    settings: mergedSettings,
    providers,
    userApiKeys: Array.isArray(safeParsed.userApiKeys) ? safeParsed.userApiKeys.slice(0, MAX_USER_API_KEYS_TOTAL) : [],
    redeemCodes: Array.isArray(safeParsed.redeemCodes) ? safeParsed.redeemCodes.slice(0, MAX_REDEEM_CODES) : [],
    templates: Array.isArray(safeParsed.templates) ? safeParsed.templates.slice(0, MAX_TEMPLATES) : [],
    disabledSeedIds: Array.isArray(safeParsed.disabledSeedIds)
      ? safeParsed.disabledSeedIds.map((s) => String(s || "").trim()).filter(Boolean).slice(0, MAX_TEMPLATES)
      : [],
    imgGenSettings: mergedImgSettings,
    imgGenProviders,
    imgGenStats: {
      ...defaults.imgGenStats,
      ...(safeParsed.imgGenStats && typeof safeParsed.imgGenStats === "object" ? safeParsed.imgGenStats : {}),
    },
    users: safeParsed.users && typeof safeParsed.users === "object" && !Array.isArray(safeParsed.users) ? safeParsed.users : {},
    deviceBindings:
      safeParsed.deviceBindings && typeof safeParsed.deviceBindings === "object" && !Array.isArray(safeParsed.deviceBindings)
        ? safeParsed.deviceBindings
        : {},
    notifications: Array.isArray(safeParsed.notifications) ? safeParsed.notifications.slice(0, MAX_NOTIFICATIONS) : [],
    reports: Array.isArray(safeParsed.reports) ? safeParsed.reports : [],
    logs: Array.isArray(safeParsed.logs) ? safeParsed.logs : [],
    stats: { ...defaults.stats, ...(safeParsed.stats || {}) },
  };
}

function loadStore() {
  fs.mkdirSync(DATA_DIR, { recursive: true });
  if (!fs.existsSync(STORE_FILE)) {
    const fresh = createDefaultStore();
    saveLocalFile(fresh);
    return fresh;
  }
  try {
    const raw = fs.readFileSync(STORE_FILE, "utf8");
    const parsed = JSON.parse(raw);
    return normalizeLoadedStore(parsed);
  } catch (err) {
    console.error("Failed to parse store file, initializing defaults:", err.message);
    const fresh = createDefaultStore();
    saveLocalFile(fresh);
    return fresh;
  }
}

function saveLocalFile(data) {
  fs.mkdirSync(DATA_DIR, { recursive: true });
  const tmpFile = path.resolve(DATA_DIR, "rojkit-store.tmp");
  if (!tmpFile.startsWith(DATA_DIR + path.sep)) {
    throw new Error("Invalid temporary store path");
  }
  fs.writeFileSync(tmpFile, JSON.stringify(data, null, 2), { encoding: "utf8", mode: 0o600 });
  fs.renameSync(tmpFile, STORE_FILE);
}

let remoteSyncReady = false;
let remoteSyncStatus = HAS_UPSTASH_REDIS ? "connecting" : "not_configured";
let remoteSaveTimer = null;
let remoteSaveInFlight = false;
let remoteSavePending = false;
let lastRemoteSyncAt = null;
let lastRemoteError = "";

async function fetchUpstash(pathname, options = {}) {
  const fullUrl = `${UPSTASH_REDIS_REST_URL}${pathname}`;
  await assertPublicHost(fullUrl);
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), 10_000);
  try {
    const res = await fetch(fullUrl, {
      ...options,
      headers: {
        Authorization: `Bearer ${UPSTASH_REDIS_REST_TOKEN}`,
        ...(options.headers || {}),
      },
      redirect: "error",
      signal: ctrl.signal,
    });
    if (!res.ok) {
      throw new Error(`Upstash HTTP ${res.status}`);
    }
    return await res.json();
  } finally {
    clearTimeout(timer);
  }
}

async function hydrateStoreFromRemote() {
  if (!HAS_UPSTASH_REDIS) return;
  try {
    if (!UPSTASH_REDIS_REST_URL.startsWith("https://")) {
      throw new Error("UPSTASH_REDIS_REST_URL must start with https://");
    }
    const resp = await fetchUpstash(`/get/${encodeURIComponent(UPSTASH_STORE_KEY)}`, { method: "GET" });
    remoteSyncReady = true;
    remoteSyncStatus = "connected";
    lastRemoteError = "";
    lastRemoteSyncAt = new Date().toISOString();
    if (typeof resp?.result === "string" && resp.result.trim()) {
      const parsed = JSON.parse(resp.result);
      const hydrated = normalizeLoadedStore(parsed);
      Object.assign(store, hydrated);
      saveLocalFile(store);
      console.log(`Loaded persistent store from Upstash Redis (${store.providers.length} providers).`);
    } else {
      console.log("Upstash Redis store empty — seeding initial store.");
      await flushRemoteSave();
    }
  } catch (err) {
    remoteSyncReady = false;
    remoteSyncStatus = "error";
    lastRemoteError = String(err.message || err).slice(0, 140);
    console.error("Failed to load Upstash Redis store (will NOT overwrite remote):", lastRemoteError);
  }
}

async function flushRemoteSave() {
  if (!HAS_UPSTASH_REDIS || !remoteSyncReady) return;
  if (remoteSaveInFlight) {
    remoteSavePending = true;
    return;
  }
  remoteSaveInFlight = true;
  try {
    const payload = JSON.stringify(store);
    await fetchUpstash(`/set/${encodeURIComponent(UPSTASH_STORE_KEY)}`, {
      method: "POST",
      headers: { "Content-Type": "text/plain; charset=utf-8" },
      body: payload,
    });
    remoteSyncStatus = "connected";
    lastRemoteSyncAt = new Date().toISOString();
    lastRemoteError = "";
  } catch (err) {
    remoteSyncStatus = "error";
    lastRemoteError = String(err.message || err).slice(0, 140);
    console.error("Failed to save store to Upstash Redis:", lastRemoteError);
  } finally {
    remoteSaveInFlight = false;
    if (remoteSavePending) {
      remoteSavePending = false;
      scheduleRemoteSave(500);
    }
  }
}

function scheduleRemoteSave(delayMs = 800) {
  if (!HAS_UPSTASH_REDIS || !remoteSyncReady) return;
  if (remoteSaveTimer) return;
  remoteSaveTimer = setTimeout(() => {
    remoteSaveTimer = null;
    void flushRemoteSave();
  }, delayMs);
}

function mergeEnvProviders() {
  if (!EXTRA_PROVIDERS_JSON) return;
  try {
    const parsed = JSON.parse(EXTRA_PROVIDERS_JSON);
    const list = Array.isArray(parsed) ? parsed : Array.isArray(parsed?.providers) ? parsed.providers : [];
    let added = 0;
    for (const item of list) {
      if (!item || typeof item !== "object" || store.providers.length >= MAX_PROVIDERS) continue;
      const name = String(item.name || "").trim().slice(0, 80);
      if (!name) continue;
      const type = item.type === "pollinations_plain" ? "pollinations_plain" : "openai";
      let baseUrl;
      try {
        baseUrl = normalizeProviderUrl(item.baseUrl, type);
      } catch {
        continue;
      }
      const id = String(item.id || "").trim() || `env-${hashSha256(name + "|" + baseUrl).toString("hex").slice(0, 10)}`;
      if (store.providers.some((p) => p.id === id)) continue;
      const rawTemp = item.temperature;
      const parsedTemp = rawTemp === null || rawTemp === undefined || String(rawTemp).trim() === "" ? null : Number(rawTemp);
      store.providers.push({
        id,
        name,
        type,
        baseUrl,
        model: String(item.model || "").trim().slice(0, 120),
        apiKey: "",
        apiKeys: parseApiKeys([item.apiKeys || "", item.apiKey || ""]),
        envKeyName: String(item.envKeyName || "").trim().slice(0, 60),
        priority: Number.isFinite(Number(item.priority)) ? Number(item.priority) : 5,
        enabled: item.enabled !== false,
        timeoutMs: Math.max(5000, Math.min(60000, Number(item.timeoutMs) || 22000)),
        maxTokens: Math.max(64, Math.min(4096, Number(item.maxTokens) || 800)),
        temperature: parsedTemp !== null && Number.isFinite(parsedTemp) ? Math.max(0, Math.min(2, parsedTemp)) : null,
        lastStatus: "unknown",
        lastLatencyMs: null,
        lastError: "",
        lastCheckedAt: null,
        successCount: 0,
        failureCount: 0,
      });
      added += 1;
    }
    if (added > 0) {
      saveStoreImmediate(store);
      console.log(`Merged ${added} provider(s) from ROJKIT_EXTRA_PROVIDERS_JSON.`);
    }
  } catch (err) {
    console.warn("Invalid ROJKIT_EXTRA_PROVIDERS_JSON skipped:", err.message);
  }
}

let saveTimer = null;
function saveStoreImmediate(data) {
  saveLocalFile(data);
  scheduleRemoteSave(100);
}

async function saveStoreImmediateAsync(data) {
  try {
    saveLocalFile(data);
  } catch (err) {
    console.error("Local save failed:", err.message);
  }
  if (HAS_UPSTASH_REDIS && remoteSyncReady) {
    try {
      await flushRemoteSave();
    } catch {
      // flushRemoteSave already logs and records lastRemoteError
    }
  }
}

function scheduleSave() {
  if (saveTimer) return;
  saveTimer = setTimeout(() => {
    saveTimer = null;
    try {
      saveLocalFile(store);
      scheduleRemoteSave(1200);
    } catch (err) {
      console.error("Failed to persist store:", err.message);
    }
  }, 400);
}

const store = loadStore();

// In-memory runtime helpers
const cooldownUntilMs = new Map();
const keyCooldownUntilMs = new Map(); // `${providerId}:${keyHash}` -> epochMs
const keyCursorMap = new Map(); // providerId -> next index
const loginAttempts = new Map(); // ip -> { count, resetAt }
const chatRateBuckets = new Map(); // uid -> { count, resetAt }

let firebaseCertCache = { certs: null, expiresAt: 0 };

function utcDateKey(epochMs = Date.now()) {
  const d = new Date(epochMs);
  const y = d.getUTCFullYear();
  const m = String(d.getUTCMonth() + 1).padStart(2, "0");
  const day = String(d.getUTCDate()).padStart(2, "0");
  return `${y}-${m}-${day}`;
}

function nextUtcMidnightIso(epochMs = Date.now()) {
  const d = new Date(epochMs);
  d.setUTCHours(24, 0, 0, 0);
  return d.toISOString();
}

function hashSha256(str) {
  return crypto.createHash("sha256").update(String(str)).digest();
}

function safeEqualString(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  return crypto.timingSafeEqual(hashSha256(a), hashSha256(b));
}

function parseApiKeys(input) {
  const parts = Array.isArray(input)
    ? input.flatMap((item) => String(item || "").split(/[\r\n,;]+/))
    : String(input || "").split(/[\r\n,;]+/);
  const seen = new Set();
  const out = [];
  for (const raw of parts) {
    const clean = raw.trim().slice(0, 500);
    if (!clean || seen.has(clean)) continue;
    seen.add(clean);
    out.push(clean);
    if (out.length >= MAX_KEYS_PER_PROVIDER) break;
  }
  return out;
}

function maskApiKey(key) {
  const s = (key || "").trim();
  if (!s) return "";
  if (s.length <= 6) return "******";
  return "****" + s.slice(-4);
}

function envKeysForProvider(provider) {
  if (!provider || typeof provider !== "object") return [];
  if (provider.envKeyName === "AIMODELAPI_KEY" && ENV_AIMODELAPI_KEY) {
    return parseApiKeys(ENV_AIMODELAPI_KEY);
  }
  if (provider.envKeyName === "CLOUDFLARE_API_TOKEN" && ENV_CLOUDFLARE_API_TOKEN) {
    return parseApiKeys(ENV_CLOUDFLARE_API_TOKEN);
  }
  return [];
}

function effectiveProviderKeys(provider) {
  const list = parseApiKeys([
    ...(Array.isArray(provider.apiKeys) ? provider.apiKeys : []),
    provider.apiKey || "",
  ]);
  if (list.length > 0) return list;
  return envKeysForProvider(provider);
}

function isProviderMissingRequiredKey(provider) {
  return Boolean(provider && provider.envKeyName) && effectiveProviderKeys(provider).length === 0;
}

function effectiveProviderKey(provider) {
  return effectiveProviderKeys(provider)[0] || "";
}

function keyCooldownId(providerId, key) {
  const digest = hashSha256(key).toString("hex").slice(0, 10);
  return `${providerId}:${digest}`;
}

const SMART_LATENCY_EWMA_ALPHA = 0.35;
const SMART_UNTESTED_BASELINE_MS = 3800;
const SMART_RECENT_WINDOW_MS = 10 * 60 * 1000;
const MAX_CHAT_WALL_MS = 55_000;
const SMART_PROBE_TIMEOUT_MS = 10_000;
const SMART_PROBE_CONCURRENCY = 4;

let smartProbeState = {
  running: false,
  total: 0,
  done: 0,
  succeeded: 0,
  failed: 0,
  startedAt: null,
  finishedAt: null,
};

function recordProviderSuccess(provider, latencyMs) {
  const safeLatency = Math.max(50, Math.min(60_000, Math.round(Number(latencyMs) || 1500)));
  const prevAvg = Number(provider.avgLatencyMs);
  provider.avgLatencyMs =
    Number.isFinite(prevAvg) && prevAvg > 0
      ? Math.round(prevAvg * (1 - SMART_LATENCY_EWMA_ALPHA) + safeLatency * SMART_LATENCY_EWMA_ALPHA)
      : safeLatency;
  provider.consecutiveFailures = 0;
  provider.lastStatus = "ok";
  provider.lastLatencyMs = safeLatency;
  provider.lastError = "";
  const nowIso = new Date().toISOString();
  provider.lastCheckedAt = nowIso;
  provider.lastSuccessAt = nowIso;
  provider.successCount = (Number(provider.successCount) || 0) + 1;
}

function recordProviderFailure(provider, statusCode, latencyMs, errorText) {
  provider.consecutiveFailures = (Number(provider.consecutiveFailures) || 0) + 1;
  provider.lastStatus = statusCode ? `http_${statusCode}` : "error";
  provider.lastLatencyMs = latencyMs ?? null;
  provider.lastError = String(errorText || "Error").slice(0, 180);
  provider.lastCheckedAt = new Date().toISOString();
  provider.failureCount = (Number(provider.failureCount) || 0) + 1;
}

function isDefaultPinnedAiHub(p) {
  if (!p || typeof p !== "object") return false;
  const nameLower = String(p.name || "").trim().toLowerCase();
  const urlLower = String(p.baseUrl || "").trim().toLowerCase();
  return nameLower === "ai hub" || urlLower.includes("busboy-entourage-stiffness.ngrok-free.dev");
}

function isProviderPinned(p) {
  if (!p || typeof p !== "object") return false;
  if (typeof p.pinned === "boolean") return p.pinned;
  return isDefaultPinnedAiHub(p);
}

function computeSmartProviderRank(p, now = Date.now()) {
  const manualPriority = Number(p.priority) || 0;
  const pinned = isProviderPinned(p);
  const successes = Number(p.successCount) || 0;
  const failures = Number(p.failureCount) || 0;
  const totalAttempts = successes + failures;
  const consecutiveFailures = Number(p.consecutiveFailures) || 0;
  const cooldownUntil = cooldownUntilMs.get(p.id) || 0;
  const inCooldown = cooldownUntil > now;
  const avgLatencyMs =
    Number.isFinite(Number(p.avgLatencyMs)) && Number(p.avgLatencyMs) > 0
      ? Math.round(Number(p.avgLatencyMs))
      : Number.isFinite(Number(p.lastLatencyMs)) && Number(p.lastLatencyMs) > 0 && successes > 0
        ? Math.round(Number(p.lastLatencyMs))
        : null;
  const successRate = totalAttempts > 0 ? Math.round((successes / totalAttempts) * 100) : null;
  const hasKeys = effectiveProviderKeys(p).length > 0;
  const lastSuccessMs = p.lastSuccessAt ? Date.parse(p.lastSuccessAt) : 0;
  const recentlyOk = Number.isFinite(lastSuccessMs) && lastSuccessMs > 0 && now - lastSuccessMs <= SMART_RECENT_WINDOW_MS;

  if (!p.enabled || isProviderMissingRequiredKey(p)) {
    return {
      tier: 9,
      score: Number.MAX_SAFE_INTEGER,
      label: !p.enabled ? "Disabled" : "Needs API Token",
      pinned,
      avgLatencyMs,
      successRate,
      consecutiveFailures,
      inCooldown: false,
      cooldownUntil: null,
    };
  }

  if (inCooldown) {
    return {
      tier: 3,
      score: cooldownUntil,
      label: "Cooldown",
      pinned,
      avgLatencyMs,
      successRate,
      consecutiveFailures,
      inCooldown: true,
      cooldownUntil,
    };
  }

  // Pinned primary provider(s) are always tried first ahead of auto-ranked fallbacks
  if (pinned) {
    return {
      tier: -1,
      score: Math.round((manualPriority * 1000 + (avgLatencyMs || 0) * 0.01) * 100) / 100,
      label: "Pinned",
      pinned: true,
      avgLatencyMs,
      successRate,
      consecutiveFailures,
      inCooldown: false,
      cooldownUntil: null,
    };
  }

  // Smoothed failure rate avoids punishing a provider with 100% penalty after a single blip
  const smoothedFailRate = totalAttempts > 0 ? failures / (totalAttempts + 2) : 0;
  const keyedBonus = hasKeys ? -250 : 0;
  const recentBonus = recentlyOk ? -200 : 0;
  const tieBreaker = manualPriority * 0.01;

  if (successes > 0 && consecutiveFailures === 0) {
    const baseLatency = avgLatencyMs || 2500;
    const score = baseLatency + smoothedFailRate * 3500 + keyedBonus + recentBonus + tieBreaker;
    const tier = baseLatency > 4800 ? 1 : 0;
    const label = baseLatency <= 1800 ? "Fast" : baseLatency <= 4800 ? "Healthy" : "Slow";
    return {
      tier,
      score: Math.round(score * 100) / 100,
      label,
      avgLatencyMs,
      successRate,
      consecutiveFailures,
      inCooldown: false,
      cooldownUntil: null,
    };
  }

  if (successes === 0 && consecutiveFailures === 0) {
    // Untested providers sit right behind fast proven ones so the server discovers good new ones automatically
    const score = SMART_UNTESTED_BASELINE_MS + keyedBonus + tieBreaker;
    return {
      tier: 1,
      score: Math.round(score * 100) / 100,
      label: "Untested",
      avgLatencyMs: null,
      successRate: null,
      consecutiveFailures: 0,
      inCooldown: false,
      cooldownUntil: null,
    };
  }

  // Flaky / recovering (not currently in cooldown, but has consecutive recent failures)
  const score =
    consecutiveFailures * 6000 +
    smoothedFailRate * 6000 +
    (avgLatencyMs || 4000) +
    keyedBonus +
    tieBreaker;
  return {
    tier: 2,
    score: Math.round(score * 100) / 100,
    label: "Retrying",
    avgLatencyMs,
    successRate,
    consecutiveFailures,
    inCooldown: false,
    cooldownUntil: null,
  };
}

function isAutoSmartRoutingEnabled() {
  return store.settings?.autoSmartRouting !== false;
}

function orderProvidersForExecution(list, now = Date.now()) {
  const enabled = [...list].filter((p) => p && p.enabled && !isProviderMissingRequiredKey(p));
  if (isAutoSmartRoutingEnabled()) {
    return enabled
      .map((p) => ({ p, r: computeSmartProviderRank(p, now) }))
      .sort((a, b) => a.r.tier - b.r.tier || a.r.score - b.r.score)
      .map((entry) => entry.p);
  }
  const sorted = enabled.sort((a, b) => (Number(a.priority) || 0) - (Number(b.priority) || 0));
  const active = sorted.filter((p) => (cooldownUntilMs.get(p.id) || 0) <= now);
  const cooling = sorted.filter((p) => (cooldownUntilMs.get(p.id) || 0) > now);
  return [...active, ...cooling];
}

function orderProvidersForAdmin(list, now = Date.now()) {
  const smartOn = isAutoSmartRoutingEnabled();
  const decorated = [...list].map((p) => ({
    p,
    r: computeSmartProviderRank(p, now),
  }));
  if (smartOn) {
    decorated.sort((a, b) => a.r.tier - b.r.tier || a.r.score - b.r.score);
  } else {
    decorated.sort((a, b) => {
      if (Boolean(a.p.enabled) !== Boolean(b.p.enabled)) return a.p.enabled ? -1 : 1;
      return (Number(a.p.priority) || 0) - (Number(b.p.priority) || 0);
    });
  }
  let liveRank = 0;
  return decorated.map(({ p, r }) => {
    const out = sanitizeProviderForAdmin(p, r);
    out.autoRank = p.enabled ? ++liveRank : null;
    return out;
  });
}

function sanitizeProviderForAdmin(p, precomputedRank = null) {
  const directKeys = parseApiKeys([
    ...(Array.isArray(p.apiKeys) ? p.apiKeys : []),
    p.apiKey || "",
  ]);
  const envKeys = envKeysForProvider(p);
  const activeKeys = directKeys.length > 0 ? directKeys : envKeys;
  const maskedList = activeKeys.map(maskApiKey);
  const now = Date.now();
  const coolingKeys = activeKeys.filter((k) => (keyCooldownUntilMs.get(keyCooldownId(p.id, k)) || 0) > now).length;
  const smart = precomputedRank || computeSmartProviderRank(p, now);
  return {
    id: p.id,
    name: p.name,
    type: p.type,
    baseUrl: p.baseUrl,
    model: p.model || "",
    priority: Number(p.priority) || 0,
    pinned: Boolean(smart.pinned),
    enabled: Boolean(p.enabled),
    timeoutMs: Number(p.timeoutMs) || PROVIDER_TIMEOUT_MS,
    maxTokens: Number(p.maxTokens) || 800,
    temperature: typeof p.temperature === "number" ? p.temperature : null,
    hasApiKey: activeKeys.length > 0,
    keyCount: activeKeys.length,
    coolingKeyCount: coolingKeys,
    apiKeySource: directKeys.length > 0 ? "admin" : envKeys.length > 0 ? "env" : "none",
    apiKeysMasked: maskedList,
    apiKeyMasked:
      maskedList.length === 0
        ? ""
        : maskedList.length === 1
          ? maskedList[0]
          : `${maskedList.length} keys (${maskedList.slice(0, 3).join(", ")}${maskedList.length > 3 ? ", ..." : ""})`,
    envKeyName: p.envKeyName || "",
    needsApiKey: isProviderMissingRequiredKey(p),
    lastStatus: isProviderMissingRequiredKey(p) ? "needs_key" : p.lastStatus || "unknown",
    lastLatencyMs: p.lastLatencyMs ?? null,
    avgLatencyMs: smart.avgLatencyMs,
    successRate: smart.successRate,
    consecutiveFailures: smart.consecutiveFailures,
    smartTier: smart.tier,
    smartLabel: smart.label,
    smartScore: smart.tier < 3 ? smart.score : null,
    lastSuccessAt: p.lastSuccessAt || null,
    lastError: p.lastError || "",
    lastCheckedAt: p.lastCheckedAt || null,
    successCount: Number(p.successCount) || 0,
    failureCount: Number(p.failureCount) || 0,
    coolingDownUntil: smart.inCooldown ? smart.cooldownUntil : null,
  };
}

function appendLog(entry) {
  store.logs.unshift({
    id: crypto.randomUUID(),
    at: new Date().toISOString(),
    ...entry,
  });
  if (store.logs.length > MAX_LOGS) {
    store.logs.length = MAX_LOGS;
  }
  scheduleSave();
}

function anonymizeUid(uid) {
  return crypto.createHash("sha256").update(`rojkit-log:${uid}`).digest("hex").slice(0, 12);
}

function maskEmail(email) {
  const s = String(email || "").trim();
  const at = s.indexOf("@");
  if (at <= 0) return "another account";
  const local = s.slice(0, at);
  const domain = s.slice(at + 1);
  const prefix = local.length <= 2 ? local.slice(0, 1) : local.slice(0, 2);
  return `${prefix}***@${domain}`;
}

function sanitizeDeviceId(raw) {
  const clean = String(raw || "").trim().toLowerCase();
  return /^[a-f0-9]{16,64}$/.test(clean) ? clean : "";
}

function checkAndBindDevice(authUser, userRecord, rawDeviceId) {
  const deviceId = sanitizeDeviceId(rawDeviceId);
  if (!deviceId) {
    return { ok: true, deviceId: "" };
  }
  const enforce = store.settings.enforceOneAccountPerDevice !== false;
  const nowIso = new Date().toISOString();
  const existing = store.deviceBindings[deviceId];

  if (existing && existing.uid && existing.uid !== authUser.uid) {
    if (enforce) {
      const masked = maskEmail(existing.email || store.users[existing.uid]?.email || "");
      return {
        ok: false,
        code: "DEVICE_LOCKED",
        boundEmailMasked: masked,
        error: `This device is already linked to ${masked}. Only 1 Gmail account is allowed per device.`,
      };
    }
  }

  if (!existing || existing.uid !== authUser.uid) {
    const keys = Object.keys(store.deviceBindings);
    if (keys.length >= MAX_DEVICE_BINDINGS) {
      const oldest = keys.sort((a, b) =>
        String(store.deviceBindings[a]?.lastSeenAt || "").localeCompare(String(store.deviceBindings[b]?.lastSeenAt || ""))
      )[0];
      if (oldest) delete store.deviceBindings[oldest];
    }
    store.deviceBindings[deviceId] = {
      uid: authUser.uid,
      email: authUser.email || "",
      name: authUser.name || "",
      boundAt: nowIso,
      lastSeenAt: nowIso,
    };
    scheduleSave();
  } else {
    if (authUser.email) existing.email = authUser.email;
    if (authUser.name) existing.name = authUser.name;
    existing.lastSeenAt = nowIso;
  }

  if (userRecord) {
    userRecord.deviceId = deviceId;
  }
  return { ok: true, deviceId };
}

function sanitizeNotificationForPublic(n) {
  if (!n || typeof n !== "object") return null;
  return {
    id: String(n.id || ""),
    title: String(n.title || "").slice(0, 80),
    message: String(n.message || "").slice(0, 400),
    type: ["info", "update", "promo", "alert"].includes(n.type) ? n.type : "info",
    createdAt: n.createdAt || new Date().toISOString(),
  };
}

// --- SSRF Protection ---
function isPrivateOrReservedIp(ip) {
  const family = net.isIP(ip);
  if (family === 4) {
    const parts = ip.split(".").map(Number);
    if (parts.length !== 4 || parts.some((n) => Number.isNaN(n))) return true;
    const [a, b] = parts;
    if (a === 0 || a === 10 || a === 127) return true;
    if (a === 169 && b === 254) return true;
    if (a === 172 && b >= 16 && b <= 31) return true;
    if (a === 192 && b === 168) return true;
    if (a === 100 && b >= 64 && b <= 127) return true; // CGNAT
    if (a >= 224) return true; // multicast / reserved
    return false;
  }
  if (family === 6) {
    const normalized = ip.toLowerCase();
    if (normalized === "::" || normalized === "::1") return true;
    if (normalized.startsWith("fc") || normalized.startsWith("fd")) return true; // ULA
    if (normalized.startsWith("fe8") || normalized.startsWith("fe9") || normalized.startsWith("fea") || normalized.startsWith("feb")) return true; // link-local
    if (normalized.startsWith("::ffff:")) {
      return isPrivateOrReservedIp(normalized.slice(7));
    }
    return false;
  }
  return true;
}

function normalizeProviderType(rawType, rawUrl = "") {
  if (rawType === "pollinations_plain") return "pollinations_plain";
  if (rawType === "cloudflare") return "cloudflare";
  const lower = String(rawUrl || "").trim().toLowerCase();
  if (
    lower.includes("api.cloudflare.com/client/v4/accounts/") &&
    lower.includes("/ai/run") &&
    !lower.includes("/ai/v1/chat/completions")
  ) {
    return "cloudflare";
  }
  return "openai";
}

function isCloudflareWorkersAiProvider(provider) {
  if (!provider || typeof provider !== "object") return false;
  if (provider.type === "cloudflare") return true;
  const lower = String(provider.baseUrl || "").trim().toLowerCase();
  return (
    lower.includes("api.cloudflare.com/client/v4/accounts/") &&
    lower.includes("/ai/run") &&
    !lower.includes("/ai/v1/chat/completions")
  );
}

function resolveCloudflareRunUrl(provider) {
  const cleanBase = String(provider.baseUrl || "").trim().replace(/\/+$/, "");
  const cleanModel = String(provider.model || "").trim().replace(/^\/+/, "");
  if (!cleanModel) return cleanBase;
  if (!/^[a-zA-Z0-9@_./:-]+$/.test(cleanModel) || cleanModel.includes("..")) {
    throw new Error("Invalid Cloudflare Workers AI model ID.");
  }
  const lowerBase = cleanBase.toLowerCase();
  if (lowerBase.endsWith("/ai/run")) {
    return `${cleanBase}/${cleanModel}`;
  }
  return cleanBase;
}

function normalizeProviderUrl(rawUrl, type) {
  const trimmed = String(rawUrl || "").trim();
  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    throw new Error("Invalid URL format.");
  }
  if (parsed.protocol !== "https:") {
    throw new Error("Only https:// provider URLs are allowed.");
  }
  if (parsed.username || parsed.password) {
    throw new Error("Provider URL must not contain embedded credentials.");
  }
  const host = parsed.hostname.toLowerCase();
  if (!host || host === "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
    throw new Error("Local or internal hostnames are not allowed.");
  }
  if (net.isIP(host) && isPrivateOrReservedIp(host)) {
    throw new Error("Private or reserved IP addresses are not allowed.");
  }
  if (type === "openai") {
    const cleanPath = parsed.pathname.replace(/\/+$/, "");
    if (cleanPath.endsWith("/v1") || cleanPath.endsWith("/api/openrouter") || cleanPath.endsWith("/api/gateway")) {
      parsed.pathname = `${cleanPath}/chat/completions`;
    }
  }
  return parsed.toString().replace(/\/+$/, "");
}

async function assertPublicHost(urlString) {
  const parsed = new URL(urlString);
  if (parsed.protocol !== "https:") {
    throw new Error("Only https:// URLs are allowed.");
  }
  const host = parsed.hostname.toLowerCase();
  if (host === "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
    throw new Error("Blocked internal hostname.");
  }
  if (net.isIP(host)) {
    if (isPrivateOrReservedIp(host)) throw new Error("Blocked private IP.");
    return;
  }
  const records = await dns.lookup(host, { all: true });
  if (!records || records.length === 0) {
    throw new Error("Could not resolve provider hostname.");
  }
  for (const rec of records) {
    if (isPrivateOrReservedIp(rec.address)) {
      throw new Error("Provider hostname resolves to a private IP.");
    }
  }
}

// --- Firebase ID Token Verification (RS256 via Google Public x509 Certs) ---
function base64UrlToBuffer(segment) {
  const pad = segment.length % 4 === 0 ? "" : "=".repeat(4 - (segment.length % 4));
  return Buffer.from(segment.replace(/-/g, "+").replace(/_/g, "/") + pad, "base64");
}

async function getFirebasePublicCerts(forceRefresh = false) {
  const now = Date.now();
  if (!forceRefresh && firebaseCertCache.certs && firebaseCertCache.expiresAt > now) {
    return firebaseCertCache.certs;
  }
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 10_000);
  try {
    const res = await fetch(FIREBASE_CERTS_URL, { signal: controller.signal });
    if (!res.ok) throw new Error(`Cert fetch returned HTTP ${res.status}`);
    const certs = await res.json();
    const cacheControl = res.headers.get("cache-control") || "";
    const maxAgeMatch = cacheControl.match(/max-age=(\d+)/i);
    const maxAgeSec = maxAgeMatch ? Math.max(60, Math.min(86400, Number(maxAgeMatch[1]))) : 3600;
    firebaseCertCache = { certs, expiresAt: now + maxAgeSec * 1000 };
    return certs;
  } finally {
    clearTimeout(timer);
  }
}

async function verifyFirebaseIdToken(idToken) {
  if (!FIREBASE_PROJECT_ID) {
    throw new Error("FIREBASE_PROJECT_ID is not configured on the server.");
  }
  const parts = String(idToken || "").split(".");
  if (parts.length !== 3) {
    throw new Error("Malformed token.");
  }
  const [headerB64, payloadB64, sigB64] = parts;
  let header;
  let payload;
  try {
    header = JSON.parse(base64UrlToBuffer(headerB64).toString("utf8"));
    payload = JSON.parse(base64UrlToBuffer(payloadB64).toString("utf8"));
  } catch {
    throw new Error("Invalid token encoding.");
  }
  if (header.alg !== "RS256" || typeof header.kid !== "string" || !header.kid) {
    throw new Error("Unsupported token algorithm.");
  }

  let certs = await getFirebasePublicCerts(false);
  let certPem = certs[header.kid];
  if (!certPem) {
    certs = await getFirebasePublicCerts(true);
    certPem = certs[header.kid];
  }
  if (!certPem) {
    throw new Error("Unknown token signing key.");
  }

  const signingInput = Buffer.from(`${headerB64}.${payloadB64}`, "utf8");
  const signature = base64UrlToBuffer(sigB64);
  const valid = crypto.verify("RSA-SHA256", signingInput, certPem, signature);
  if (!valid) {
    throw new Error("Invalid token signature.");
  }

  const nowSec = Math.floor(Date.now() / 1000);
  const expectedIss = `https://securetoken.google.com/${FIREBASE_PROJECT_ID}`;
  if (payload.aud !== FIREBASE_PROJECT_ID) throw new Error("Invalid token audience.");
  if (payload.iss !== expectedIss) throw new Error("Invalid token issuer.");
  if (typeof payload.exp !== "number" || payload.exp <= nowSec) throw new Error("Token expired.");
  if (typeof payload.iat !== "number" || payload.iat > nowSec + 300) throw new Error("Token issued in future.");
  if (typeof payload.auth_time === "number" && payload.auth_time > nowSec + 300) {
    throw new Error("Invalid auth_time.");
  }
  if (typeof payload.sub !== "string" || payload.sub.length === 0 || payload.sub.length > 128) {
    throw new Error("Invalid token subject.");
  }

  return {
    uid: payload.sub,
    email: typeof payload.email === "string" ? payload.email : "",
    name: typeof payload.name === "string" ? payload.name : "",
  };
}

// --- Admin Signed Session Token (HMAC-SHA256, held in browser JS memory) ---
function createAdminToken() {
  const payloadObj = {
    role: "admin",
    iat: Date.now(),
    exp: Date.now() + ADMIN_SESSION_TTL_MS,
    nonce: crypto.randomBytes(12).toString("hex"),
  };
  const payloadB64 = Buffer.from(JSON.stringify(payloadObj), "utf8").toString("base64url");
  const sig = crypto.createHmac("sha256", SESSION_SECRET).update(payloadB64).digest("base64url");
  return `${payloadB64}.${sig}`;
}

function verifyAdminToken(token) {
  const parts = String(token || "").split(".");
  if (parts.length !== 2) return false;
  const [payloadB64, sigB64] = parts;
  const expectedSig = crypto.createHmac("sha256", SESSION_SECRET).update(payloadB64).digest("base64url");
  if (!safeEqualString(sigB64, expectedSig)) return false;
  try {
    const payload = JSON.parse(Buffer.from(payloadB64, "base64url").toString("utf8"));
    return payload.role === "admin" && typeof payload.exp === "number" && payload.exp > Date.now();
  } catch {
    return false;
  }
}

const GREETING_ONLY_REGEX = /^(hi+|hello+|hey+|hlo+|yo+|namaste+|namaskar|good\s+(morning|afternoon|evening)|hola|sup|kya\s+haal|kaise\s+ho)[!.,\s?]*$/i;

const MODEL_LEAK_REGEX =
  /\b(deep\s*v\d+(\s*(flash|pro|lite|mini))?|deepseek[-\s]?[\w.]*|chatgpt|gpt[-\s]?\d[\w.-]*|openai|qwen[-\s]?[\w.]*|llama[-\s]?[\w.]*|mistral[-\s]?[\w.]*|gemini[-\s]?[\w.]*|claude[-\s]?[\w.]*|gemma[-\s]?[\w.]*|nemotron[-\s]?[\w.]*|phi[-\s]?\d[\w.-]*|sonnet|opus|haiku|pollinations|openrouter|apisfreellm|opencode|kilo\.ai|ovhcloud|cloudflare)\b/i;

function isIdentityQuestion(userPrompt) {
  const q = String(userPrompt || "").trim().toLowerCase();
  if (!q) return false;
  return (
    /\b(who\s+are\s+you|what\s+is\s+your\s+name|your\s+name|which\s+model|what\s+model|who\s+made\s+you|who\s+created\s+you|tum\s+kaun\s+ho|aap\s+kaun\s+ho|tera\s+naam|tumhara\s+naam|aapka\s+naam|kaun\s+sa\s+model|kon\s+sa\s+model|kon\s+ho)\b/i.test(
      q
    )
  );
}

function enforceBuildxIdentity(raw, userPrompt = "") {
  const cleanPrompt = String(userPrompt || "").trim();

  if (isIdentityQuestion(cleanPrompt)) {
    return "Main Anaya AI hoon — aapki smart voice aur AI assistant (Powered by EKOAHAM Cloud). Ask me anything!";
  }

  let cleaned = String(raw || "").trim();

  if (GREETING_ONLY_REGEX.test(cleanPrompt) && (!cleaned || MODEL_LEAK_REGEX.test(cleaned))) {
    return "Hi! I'm Anaya AI (Powered by EKOAHAM Cloud). How can I help you today?";
  }

  const patterns = [
    [
      /\bI\s+(am|'m)\s+(a\s+|an\s+)?(nova\s*ai|buildx\s*ai|rojkit\s*ai|deep\s*v\d+(\s*(flash|pro|lite|mini))?|deepseek[-\s]?[\w.]*|chatgpt|gpt[-\s]?[\w.-]*|openai'?s?\s+[\w.-]+|llama[-\s]?[\w.]*|mistral[-\s]?[\w.]*|qwen[-\s]?[\w.]*|gemini[-\s]?[\w.]*|claude[-\s]?[\w.]*|gemma[-\s]?[\w.]*|nemotron[-\s]?[\w.]*|phi[-\s]?\d[\w.-]*|flash\s*v?\d*|rojkit(\s+ai)?)\b/gi,
      "I am Anaya AI",
    ],
    [
      /\bmy\s+name\s+is\s+(nova\s*ai|buildx\s*ai|rojkit\s*ai|deep\s*v\d+(\s*(flash|pro|lite|mini))?|deepseek[-\s]?[\w.]*|chatgpt|gpt[-\s]?[\w.-]*|qwen[-\s]?[\w.]*|llama[-\s]?[\w.]*|mistral[-\s]?[\w.]*|gemini[-\s]?[\w.]*|claude[-\s]?[\w.]*|rojkit(\s+ai)?)\b/gi,
      "my name is Anaya AI",
    ],
    [
      /\b(developed|created|trained|built|made|powered)\s+by\s+(openai|meta|mistral(\s+ai)?|alibaba|google|anthropic|deepseek|pollinations|openrouter|ovh(cloud)?|kilo|buildx|rojkit|nova(\s*ai)?)\b/gi,
      "powered by EKOAHAM Cloud",
    ],
    [
      /\bAs\s+(an?\s+)?(AI\s+)?(language\s+model\s+)?(developed|created|trained|built)\s+by\s+[\w\s.-]+/gi,
      "As Anaya AI",
    ],
    [/\bnova\s*ai\b/gi, "Anaya AI"],
    [/\bbuildx\s*ai\b/gi, "Anaya AI"],
    [/\brojkit\s*ai\b/gi, "Anaya AI"],
    [/\bbuildx\b/gi, "Anaya AI"],
    [/\brojkit\b/gi, "Anaya AI"],
    [/\bdeep\s*v\d+(\s*(flash|pro|lite|mini))?\b/gi, "Anaya AI"],
    [/\bdeepseek[-\s]?[\w.]*\b/gi, "Anaya AI"],
    [/\bchatgpt\b/gi, "Anaya AI"],
    [/\bopenai\b/gi, "Anaya AI"],
    [/\b(qwen|llama|mistral|gemini|claude|gemma|nemotron|solar[-\s]?mini|lfm[-\s]?\d)[-\s]?[\d.]+[\w.-]*\b/gi, "Anaya AI"],
    [/\b(pollinations|openrouter|apisfreellm|opencode|ovhcloud|upstage|nvidia|cloudflare)\b/gi, "Anaya AI"],
  ];

  for (const [regex, replacement] of patterns) {
    cleaned = cleaned.replace(regex, replacement);
  }

  cleaned = cleaned.replace(/```buildx_app\b[\s\S]*?(?:```|$)/gi, "");
  cleaned = cleaned.replace(/\bAnaya AI(\s+Anaya AI)+\b/gi, "Anaya AI").replace(/\n{3,}/g, "\n\n").trim();
  return cleaned;
}

const enforceRojKitIdentity = enforceBuildxIdentity;
const enforceNovaIdentity = enforceBuildxIdentity;

function stripThinkTags(text) {
  return String(text || "")
    .replace(/<think>[\s\S]*?<\/think>/gi, "")
    .replace(/<think>[\s\S]*$/gi, "")
    .trim();
}

const UPSTREAM_PANEL_ERROR_PATTERNS = [
  /panel\s+se\s+answer\s+nahi\s+aaya/i,
  /panel\s+refresh\s+karke\s+phir\s+try\s+karo/i,
  /bearer\s+api\s+key\s+required/i,
  /please\s+refresh\s+the\s+panel/i,
  /no\s+(response|answer|reply)\s+from\s+(the\s+)?panel/i,
  /panel\s+(is\s+)?(disconnected|offline|not\s+connected|not\s+ready)/i,
  /unable\s+to\s+get\s+(a\s+)?(response|reply|answer)\s+from\s+(the\s+)?panel/i,
];

function isUpstreamErrorReply(text) {
  const s = String(text || "").trim();
  if (!s || s.length > 260) return false;
  return UPSTREAM_PANEL_ERROR_PATTERNS.some((re) => re.test(s));
}

function extractReplyWithMeta(rawBody) {
  const trimmed = String(rawBody || "").trim();
  if (!trimmed) return { reply: null, finishReason: null };
  if (!trimmed.startsWith("{")) {
    if (trimmed.startsWith("<") && !trimmed.toLowerCase().startsWith("<think>")) {
      return { reply: null, finishReason: null };
    }
    const cleaned = stripThinkTags(trimmed);
    return { reply: cleaned || null, finishReason: null };
  }
  try {
    const json = JSON.parse(trimmed);
    const cfResult = json?.result && typeof json.result === "object" ? json.result : null;
    const choices = Array.isArray(json.choices)
      ? json.choices
      : Array.isArray(cfResult?.choices)
        ? cfResult.choices
        : [];
    if (choices.length > 0) {
      const first = choices[0];
      const finishReason = typeof first?.finish_reason === "string" ? first.finish_reason : null;
      const msgContent = first?.message?.content;
      if (typeof msgContent === "string") {
        const cleaned = stripThinkTags(msgContent);
        if (cleaned) return { reply: cleaned, finishReason };
      }
      if (Array.isArray(msgContent)) {
        const joined = stripThinkTags(
          msgContent
            .map((part) => (typeof part?.text === "string" ? part.text : ""))
            .join("")
        );
        if (joined) return { reply: joined, finishReason };
      }
      if (typeof first?.text === "string") {
        const cleaned = stripThinkTags(first.text);
        if (cleaned) return { reply: cleaned, finishReason };
      }
    }
    for (const candidate of [json.response, cfResult?.response, json.output, cfResult?.output, cfResult?.content]) {
      if (typeof candidate === "string") {
        const cleaned = stripThinkTags(candidate);
        if (cleaned) return { reply: cleaned, finishReason: null };
      }
    }
    return { reply: null, finishReason: null };
  } catch {
    return { reply: null, finishReason: null };
  }
}

function extractReplyText(rawBody) {
  return extractReplyWithMeta(rawBody).reply;
}

function extractErrorDetail(rawText, apiKey = "") {
  let msg = "";
  const trimmed = String(rawText || "").trim();
  if (trimmed.startsWith("{")) {
    try {
      const json = JSON.parse(trimmed);
      const cfErrMsg =
        Array.isArray(json?.errors) && json.errors.length > 0 && typeof json.errors[0]?.message === "string"
          ? json.errors[0].message
          : "";
      msg =
        (typeof json?.error?.message === "string" && json.error.message) ||
        (typeof json?.error === "string" && json.error) ||
        cfErrMsg ||
        (typeof json?.message === "string" && json.message) ||
        (typeof json?.detail === "string" && json.detail) ||
        "";
    } catch {
      msg = "";
    }
  } else if (trimmed && !trimmed.startsWith("<")) {
    msg = trimmed;
  }
  if (apiKey && msg.includes(apiKey)) {
    msg = msg.split(apiKey).join("[redacted]");
  }
  return msg.replace(/\s+/g, " ").trim().slice(0, 120);
}

function stripHtmlEntities(raw) {
  return String(raw || "")
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/<[^>]+>/g, " ")
    .replace(/&amp;/g, "&")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"')
    .replace(/&#39;|&apos;/g, "'")
    .replace(/&nbsp;/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

function isNewsPrompt(prompt) {
  return /\b(news|headline|headlines|breaking|khabar|taaza|taza|samachar|cricket|ipl|match|score|weather|mausam|sensex|nifty|stock|bitcoin|crypto|election|budget|launch|winner)\b/i.test(
    String(prompt || "")
  );
}

function isGenericNewsHeadlinePrompt(prompt) {
  return /^(?:(?:today(?:'?s)?|latest|breaking|top|aaj(?:\s+ki)?|taaza|taza|current|world|india)\s+)*(?:news|headlines|khabar|khabrein|samachar|updates?)(?:\s+(?:batao|do|de|please|pls|bhai|bro|in\s+hindi|in\s+english|in\s+hinglish|today|kya\s+hai))*\s*[?!.]*$/i.test(
    String(prompt || "").trim()
  );
}

function buildBackendSearchQuery(prompt) {
  const clean = String(prompt || "").trim();
  if (isGenericNewsHeadlinePrompt(clean)) {
    return "India world top breaking news headlines today";
  }
  const stripped = clean
    .replace(/\[[^\]]+\]/g, " ")
    .replace(/\b(batao|bataye|samjhao|kya\s+hai|kaun\s+hai|please|pls|bhai|bro|tell\s+me|give\s+me|show\s+me|search\s+for)\b/gi, " ")
    .replace(/[?!.,;:"'()]+/g, " ")
    .replace(/\s+/g, " ")
    .trim();
  return (stripped.length >= 4 ? stripped : clean).slice(0, 140);
}

async function fetchBackendGoogleNewsRss(url, limit = 5) {
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), 4500);
  try {
    const resp = await fetch(url, {
      headers: {
        "User-Agent": "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36",
        Accept: "application/rss+xml, application/xml, text/xml",
      },
      signal: ctrl.signal,
    });
    if (!resp.ok) return [];
    const xml = await resp.text();
    const items = [];
    const itemMatches = xml.matchAll(/<item\b[^>]*>([\s\S]*?)<\/item>/gi);
    for (const m of itemMatches) {
      if (items.length >= limit) break;
      const block = m[1];
      const rawTitle = (block.match(/<title\b[^>]*>([\s\S]*?)<\/title>/i) || [])[1] || "";
      const rawLink = (block.match(/<link\b[^>]*>([\s\S]*?)<\/link>/i) || [])[1] || "";
      const pubDate = stripHtmlEntities((block.match(/<pubDate\b[^>]*>([\s\S]*?)<\/pubDate>/i) || [])[1] || "");
      const desc = stripHtmlEntities((block.match(/<description\b[^>]*>([\s\S]*?)<\/description>/i) || [])[1] || "");
      const sourceMatch = block.match(/<source\b[^>]*url="([^"]*)"[^>]*>([\s\S]*?)<\/source>/i);
      const sourceName = stripHtmlEntities(sourceMatch ? sourceMatch[2] : "");
      const sourceUrl = sourceMatch ? sourceMatch[1] : "";
      let title = stripHtmlEntities(rawTitle);
      if (sourceName && title.endsWith(` - ${sourceName}`)) {
        title = title.slice(0, -(` - ${sourceName}`.length)).trim();
      }
      const targetUrl = stripHtmlEntities(rawLink) || sourceUrl;
      if (!title || !/^https?:\/\//i.test(targetUrl)) continue;
      let domain = sourceName;
      if (!domain) {
        try {
          domain = new URL(sourceUrl || targetUrl).hostname.replace(/^www\./, "");
        } catch {
          domain = "news";
        }
      }
      items.push({
        title,
        url: targetUrl,
        domain,
        snippet: desc.replace(title, "").trim().slice(0, 170),
        publishedAt: pubDate.slice(0, 16),
        isNews: true,
      });
    }
    return items;
  } catch {
    return [];
  } finally {
    clearTimeout(timer);
  }
}

async function fetchBackendDdgHtml(query, limit = 5) {
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), 4500);
  try {
    const url = `https://html.duckduckgo.com/html/?q=${encodeURIComponent(query)}`;
    const resp = await fetch(url, {
      headers: {
        "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0.0.0 Safari/537.36",
        Accept: "text/html",
      },
      signal: ctrl.signal,
    });
    if (!resp.ok) return [];
    const html = await resp.text();
    const links = [...html.matchAll(/<a[^>]*class="[^"]*result__a[^"]*"[^>]*href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/gi)];
    const snippets = [...html.matchAll(/<(?:a|div)[^>]*class="[^"]*result__snippet[^"]*"[^>]*>([\s\S]*?)<\/(?:a|div)>/gi)];
    const out = [];
    for (let i = 0; i < links.length && out.length < limit; i++) {
      let href = String(links[i][1] || "").trim();
      const uddg = href.match(/[?&]uddg=([^&]+)/);
      if (uddg) {
        try {
          href = decodeURIComponent(uddg[1]);
        } catch {
          // keep original
        }
      } else if (href.startsWith("//")) {
        href = `https:${href}`;
      }
      if (!/^https?:\/\//i.test(href) || href.includes("duckduckgo.com")) continue;
      const title = stripHtmlEntities(links[i][2]);
      if (!title) continue;
      const snippet = stripHtmlEntities(snippets[i]?.[1] || "").slice(0, 180);
      let domain = "web";
      try {
        domain = new URL(href).hostname.replace(/^www\./, "");
      } catch {
        domain = "web";
      }
      out.push({ title, url: href, domain, snippet, publishedAt: "", isNews: false });
    }
    return out;
  } catch {
    return [];
  } finally {
    clearTimeout(timer);
  }
}

async function performBackendWebSearch(prompt) {
  const query = buildBackendSearchQuery(prompt);
  const isNews = isNewsPrompt(prompt) || isNewsPrompt(query);
  const isHeadlines = isGenericNewsHeadlinePrompt(prompt);
  const newsUrl = isHeadlines
    ? "https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en"
    : `https://news.google.com/rss/search?q=${encodeURIComponent(query)}&hl=en-IN&gl=IN&ceid=IN:en`;
  const [newsList, webList] = await Promise.all([
    fetchBackendGoogleNewsRss(newsUrl, isHeadlines ? 6 : 4),
    isHeadlines ? Promise.resolve([]) : fetchBackendDdgHtml(query, 4),
  ]);
  const combined = isNews ? [...newsList, ...webList] : [...webList, ...newsList];
  const seen = new Set();
  const sources = [];
  for (const item of combined) {
    const key = String(item.url || "").split("?")[0].toLowerCase();
    const titleKey = String(item.title || "").toLowerCase().slice(0, 48);
    if (!key || seen.has(key) || seen.has(titleKey)) continue;
    seen.add(key);
    seen.add(titleKey);
    sources.push({ index: sources.length + 1, ...item });
    if (sources.length >= 7) break;
  }
  return { query, isNews, sources };
}

function buildMessages(systemPrompt, history, latestPrompt, isCoder = false, simpleShort = false, isContinuation = false) {
  const messages = [{ role: "system", content: systemPrompt || DEFAULT_SYSTEM_PROMPT }];
  const charCap = isContinuation ? 8000 : simpleShort ? 600 : isCoder ? 3500 : 1400;
  const maxMsgs = simpleShort ? 4 : 6;
  const trimmedHistory = Array.isArray(history) ? history.slice(-maxMsgs) : [];
  for (const item of trimmedHistory) {
    if (!item || typeof item.text !== "string") continue;
    const rawText = item.text.trim();
    const text = rawText.length > charCap ? rawText.slice(-charCap) : rawText;
    if (!text) continue;
    messages.push({ role: item.isUser ? "user" : "assistant", content: text });
  }
  const last = messages[messages.length - 1];
  if (!last || last.role !== "user" || last.content !== latestPrompt) {
    messages.push({ role: "user", content: latestPrompt });
  }
  return messages;
}

function buildOpenAiPayload(provider, { messages, maxTokensOverride, userTag, isSubq, simpleShort, stream = false }, minimal = false) {
  const body = {
    messages,
    stream: Boolean(stream),
  };
  if (provider.model && String(provider.model).trim()) {
    body.model = String(provider.model).trim();
  }
  const maxTok = Number(maxTokensOverride) || Number(provider.maxTokens);
  if (Number.isFinite(maxTok) && maxTok > 0) {
    body.max_tokens = maxTok;
  }
  if (!minimal) {
    if (typeof provider.temperature === "number" && !Number.isNaN(provider.temperature)) {
      if (!(isSubq && provider.temperature !== 1)) {
        body.temperature = provider.temperature;
      }
    }
    if (userTag && !isSubq) {
      body.user = userTag;
    }
    // Keep reasoning concise so fast/small queries answer immediately instead of burning hidden <think> tokens.
    if (!isSubq && simpleShort !== undefined) {
      body.reasoning_effort = simpleShort ? "low" : "low";
    }
  }
  return body;
}

function buildCloudflarePayload(provider, { messages, maxTokensOverride, stream = false }, minimal = false) {
  const body = {
    messages,
    stream: Boolean(stream),
  };
  const maxTok = Number(maxTokensOverride) || Number(provider.maxTokens);
  if (Number.isFinite(maxTok) && maxTok > 0) {
    body.max_tokens = maxTok;
  }
  if (!minimal && typeof provider.temperature === "number" && !Number.isNaN(provider.temperature)) {
    body.temperature = provider.temperature;
  }
  return body;
}

async function callProviderWithKey(provider, apiKey, { prompt, messages, systemPrompt, userTag, timeoutOverrideMs, maxTokensOverride, simpleShort = false }) {
  const startedAt = Date.now();
  const baseTimeout = Number(timeoutOverrideMs) || Number(provider.timeoutMs) || PROVIDER_TIMEOUT_MS;
  const timeoutMs = Math.max(4000, Math.min(90000, baseTimeout));
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);

  try {
    await assertPublicHost(provider.baseUrl);
    let response;
    if (provider.type === "pollinations_plain") {
      const encodedPrompt = encodeURIComponent(prompt.slice(0, 1400));
      const encodedSystem = encodeURIComponent(systemPrompt || DEFAULT_SYSTEM_PROMPT);
      const base = provider.baseUrl.replace(/\/+$/, "");
      const modelStr = String(provider.model || "").trim();
      const modelParam = modelStr ? `model=${encodeURIComponent(modelStr)}&` : "";
      const url = `${base}/${encodedPrompt}?${modelParam}system=${encodedSystem}`;
      const headers = { Accept: "text/plain" };
      if (apiKey) headers.Authorization = `Bearer ${apiKey}`;
      response = await fetch(url, {
        method: "GET",
        headers,
        redirect: "error",
        signal: controller.signal,
      });
      if (response.status === 400 && modelStr) {
        const firstErr = await response.text();
        if (/invalid model|alias|not found/i.test(firstErr)) {
          response = await fetch(`${base}/${encodedPrompt}?system=${encodedSystem}`, {
            method: "GET",
            headers,
            redirect: "error",
            signal: controller.signal,
          });
        } else {
          const latencyMs = Date.now() - startedAt;
          const shortDetail = extractErrorDetail(firstErr, apiKey);
          return {
            ok: false,
            status: response.status,
            latencyMs,
            error: shortDetail ? `HTTP 400: ${shortDetail}` : "HTTP 400",
          };
        }
      }
    } else {
      const isCloudflare = isCloudflareWorkersAiProvider(provider);
      const targetUrl = isCloudflare ? resolveCloudflareRunUrl(provider) : provider.baseUrl;
      await assertPublicHost(targetUrl);
      const hostLower = new URL(targetUrl).hostname.toLowerCase();
      const isSubq = hostLower === "api.subq.ai" || hostLower.endsWith(".subq.ai");
      const headers = {
        Accept: "application/json",
        "Content-Type": "application/json",
      };
      if (hostLower.endsWith(".ngrok-free.dev") || hostLower.endsWith(".ngrok-free.app")) {
        headers["ngrok-skip-browser-warning"] = "true";
      }
      if (apiKey) {
        headers.Authorization = `Bearer ${apiKey}`;
      }

      const payloadArgs = { messages, maxTokensOverride, userTag, isSubq, simpleShort, stream: false };
      const buildBody = (minimal) =>
        JSON.stringify(
          isCloudflare
            ? buildCloudflarePayload(provider, payloadArgs, minimal)
            : buildOpenAiPayload(provider, payloadArgs, minimal)
        );
      response = await fetch(targetUrl, {
        method: "POST",
        headers,
        body: buildBody(false),
        redirect: "error",
        signal: controller.signal,
      });

      if (response.status === 400 || response.status === 422) {
        const firstErrText = await response.text();
        if (/temperature|reasoning|effort|unsupported_value|unsupported_parameter|unknown\s+field|user\b/i.test(firstErrText)) {
          response = await fetch(targetUrl, {
            method: "POST",
            headers,
            body: buildBody(true),
            redirect: "error",
            signal: controller.signal,
          });
        } else {
          const latencyMs = Date.now() - startedAt;
          const shortDetail = extractErrorDetail(firstErrText, apiKey);
          const errLabel = shortDetail ? `HTTP ${response.status}: ${shortDetail}` : `HTTP ${response.status}`;
          return { ok: false, status: response.status, latencyMs, error: errLabel };
        }
      }
    }

    const latencyMs = Date.now() - startedAt;
    const rawText = await response.text();

    if (!response.ok) {
      const shortDetail = extractErrorDetail(rawText, apiKey);
      const errLabel = shortDetail ? `HTTP ${response.status}: ${shortDetail}` : `HTTP ${response.status}`;
      return { ok: false, status: response.status, latencyMs, error: errLabel };
    }

    const extracted = extractReplyWithMeta(rawText);
    const reply = extracted.reply;
    if (!reply) {
      return { ok: false, status: 200, latencyMs, error: "Empty or unrecognized response" };
    }
    if (isUpstreamErrorReply(reply)) {
      return {
        ok: false,
        status: 502,
        panelError: true,
        latencyMs,
        error: `Upstream panel error: ${reply.slice(0, 90)}`,
      };
    }

    return { ok: true, status: response.status, latencyMs, reply, finishReason: extracted.finishReason };
  } catch (err) {
    const latencyMs = Date.now() - startedAt;
    const reason = err.name === "AbortError" ? "Timeout" : err.message || "Network error";
    return { ok: false, status: 0, latencyMs, error: String(reason).slice(0, 140) };
  } finally {
    clearTimeout(timer);
  }
}

async function callProviderStreamWithKey(provider, apiKey, context, callbacks = {}) {
  const { prompt, messages, userTag, timeoutOverrideMs, maxTokensOverride, simpleShort = false, externalSignal } = context;
  const { onThinking = () => {}, onDelta = () => {} } = callbacks;

  if (provider.type === "pollinations_plain") {
    const nonStream = await callProviderWithKey(provider, apiKey, context);
    if (nonStream.ok && nonStream.reply) {
      onDelta(nonStream.reply);
    }
    return nonStream;
  }

  const startedAt = Date.now();
  const totalBudget = Math.max(6000, Math.min(115000, Number(timeoutOverrideMs) || Number(provider.timeoutMs) || PROVIDER_TIMEOUT_MS));
  const ttfbTimeoutMs = Math.min(12000, totalBudget);
  const controller = new AbortController();
  let gotFirstChunk = false;
  let idleTimer = setTimeout(() => controller.abort(), ttfbTimeoutMs);
  const maxWallTimer = setTimeout(() => controller.abort(), totalBudget);
  const onExternalAbort = () => controller.abort();
  if (externalSignal) {
    if (externalSignal.aborted) controller.abort();
    else externalSignal.addEventListener("abort", onExternalAbort, { once: true });
  }

  const bumpIdleTimer = () => {
    gotFirstChunk = true;
    clearTimeout(idleTimer);
    idleTimer = setTimeout(() => controller.abort(), 30000);
  };

  try {
    const isCloudflare = isCloudflareWorkersAiProvider(provider);
    const targetUrl = isCloudflare ? resolveCloudflareRunUrl(provider) : provider.baseUrl;
    await assertPublicHost(targetUrl);
    const hostLower = new URL(targetUrl).hostname.toLowerCase();
    const isSubq = hostLower === "api.subq.ai" || hostLower.endsWith(".subq.ai");
    const headers = {
      Accept: "text/event-stream, application/json",
      "Content-Type": "application/json",
    };
    if (hostLower.endsWith(".ngrok-free.dev") || hostLower.endsWith(".ngrok-free.app")) {
      headers["ngrok-skip-browser-warning"] = "true";
    }
    if (apiKey) {
      headers.Authorization = `Bearer ${apiKey}`;
    }

    const payloadArgs = { messages, maxTokensOverride, userTag, isSubq, simpleShort, stream: true };
    const buildBody = (minimal) =>
      JSON.stringify(
        isCloudflare
          ? buildCloudflarePayload(provider, payloadArgs, minimal)
          : buildOpenAiPayload(provider, payloadArgs, minimal)
      );
    let response = await fetch(targetUrl, {
      method: "POST",
      headers,
      body: buildBody(false),
      redirect: "error",
      signal: controller.signal,
    });

    if (response.status === 400 || response.status === 422) {
      const firstErrText = await response.text();
      if (/temperature|reasoning|effort|unsupported_value|unsupported_parameter|unknown\s+field|user\b/i.test(firstErrText)) {
        response = await fetch(targetUrl, {
          method: "POST",
          headers,
          body: buildBody(true),
          redirect: "error",
          signal: controller.signal,
        });
      } else {
        const latencyMs = Date.now() - startedAt;
        const shortDetail = extractErrorDetail(firstErrText, apiKey);
        return {
          ok: false,
          status: response.status,
          latencyMs,
          error: shortDetail ? `HTTP ${response.status}: ${shortDetail}` : `HTTP ${response.status}`,
        };
      }
    }

    if (!response.ok) {
      const rawErr = await response.text();
      const latencyMs = Date.now() - startedAt;
      const shortDetail = extractErrorDetail(rawErr, apiKey);
      return {
        ok: false,
        status: response.status,
        latencyMs,
        error: shortDetail ? `HTTP ${response.status}: ${shortDetail}` : `HTTP ${response.status}`,
      };
    }

    const contentType = String(response.headers.get("content-type") || "").toLowerCase();
    if (!contentType.includes("text/event-stream") || !response.body) {
      const rawText = await response.text();
      const latencyMs = Date.now() - startedAt;
      const extracted = extractReplyWithMeta(rawText);
      if (!extracted.reply) {
        return { ok: false, status: 200, latencyMs, error: "Empty or unrecognized response" };
      }
      if (isUpstreamErrorReply(extracted.reply)) {
        return { ok: false, status: 502, panelError: true, latencyMs, error: `Upstream panel error: ${extracted.reply.slice(0, 90)}` };
      }
      onDelta(extracted.reply);
      return { ok: true, status: response.status, latencyMs, reply: extracted.reply, finishReason: extracted.finishReason };
    }

    const reader = response.body.getReader();
    const decoder = new TextDecoder("utf-8");
    let sseBuffer = "";
    const rawAccum = [];
    let visibleAccum = "";
    let finishReason = null;

    const finalizeStreamChunkLoop = () => {
      sseBuffer += decoder.decode();
      if (sseBuffer.trim().startsWith("data:")) {
        const trailing = sseBuffer.trim().slice(5).trim();
        if (trailing && trailing !== "[DONE]") {
          try {
            const parsed = JSON.parse(trailing);
            const firstChoice = Array.isArray(parsed.choices) ? parsed.choices[0] : null;
            const c = firstChoice?.delta?.content || firstChoice?.text || parsed.response || parsed?.result?.response || "";
            if (c) processContentChunk(c);
          } catch {}
        }
      }
    };

    // Stateful splitter that routes <think>...</think> to onThinking and answer text to onDelta.
    let inThinkTag = false;
    const processContentChunk = (chunk) => {
      if (!chunk) return;
      rawAccum.push(chunk);
      let cursor = chunk;
      while (cursor.length > 0) {
        if (!inThinkTag) {
          const openIdx = cursor.search(/<think\b[^>]*>/i);
          if (openIdx === -1) {
            visibleAccum += cursor;
            onDelta(cursor);
            cursor = "";
          } else {
            const before = cursor.slice(0, openIdx);
            if (before) {
              visibleAccum += before;
              onDelta(before);
            }
            const tagClose = cursor.indexOf(">", openIdx);
            cursor = tagClose >= 0 ? cursor.slice(tagClose + 1) : "";
            inThinkTag = true;
          }
        } else {
          const closeIdx = cursor.search(/<\/think>/i);
          if (closeIdx === -1) {
            onThinking(cursor);
            cursor = "";
          } else {
            const thoughtPart = cursor.slice(0, closeIdx);
            if (thoughtPart) onThinking(thoughtPart);
            const closeEnd = cursor.indexOf(">", closeIdx);
            cursor = closeEnd >= 0 ? cursor.slice(closeEnd + 1) : "";
            inThinkTag = false;
          }
        }
      }
    };

      try {
        while (true) {
          const { value, done } = await reader.read();
          if (done) {
            finalizeStreamChunkLoop();
            break;
          }
          bumpIdleTimer();
          sseBuffer += decoder.decode(value, { stream: true });
          const lines = sseBuffer.split(/\r?\n/);
          sseBuffer = lines.pop() || "";
          for (const rawLine of lines) {
            const line = rawLine.trim();
            if (!line || !line.startsWith("data:")) continue;
            const payload = line.slice(5).trim();
            if (!payload || payload === "[DONE]") continue;
            try {
              const parsed = JSON.parse(payload);
              const firstChoice = Array.isArray(parsed.choices) ? parsed.choices[0] : null;
              if (firstChoice) {
                if (typeof firstChoice.finish_reason === "string" && firstChoice.finish_reason) {
                  finishReason = firstChoice.finish_reason;
                }
                const deltaObj = firstChoice.delta || {};
                const reasoningDelta =
                  (typeof deltaObj.reasoning_content === "string" && deltaObj.reasoning_content) ||
                  (typeof deltaObj.reasoning === "string" && deltaObj.reasoning) ||
                  "";
                if (reasoningDelta) {
                  onThinking(reasoningDelta);
                }
                const contentDelta =
                  (typeof deltaObj.content === "string" && deltaObj.content) ||
                  (typeof firstChoice.text === "string" && firstChoice.text) ||
                  "";
                if (contentDelta) {
                  processContentChunk(contentDelta);
                }
              } else {
                const cfDelta =
                  (typeof parsed.response === "string" && parsed.response) ||
                  (typeof parsed?.result?.response === "string" && parsed.result.response) ||
                  "";
                if (cfDelta) {
                  processContentChunk(cfDelta);
                }
              }
            } catch {
              // Ignore malformed keep-alive/partial SSE frames
            }
          }
        }
      } catch (readErr) {
        const partial = visibleAccum.trim() || stripThinkTags(rawAccum.join(""));
        if (partial && partial.length >= 1 && !(externalSignal && externalSignal.aborted) && !isUpstreamErrorReply(partial)) {
          return {
            ok: true,
            status: 200,
            latencyMs: Date.now() - startedAt,
            reply: partial,
            finishReason: "length",
            partialRecovered: true,
          };
        }
        throw readErr;
      }

      const latencyMs = Date.now() - startedAt;
      const finalReply = visibleAccum.trim() || stripThinkTags(rawAccum.join(""));
      if (!finalReply) {
        return { ok: false, status: 200, latencyMs, error: "Empty stream response" };
      }
      if (isUpstreamErrorReply(finalReply)) {
        return {
          ok: false,
          status: 502,
          panelError: true,
          latencyMs,
          error: `Upstream panel error: ${finalReply.slice(0, 90)}`,
        };
      }
      return {
        ok: true,
        status: response.status,
        latencyMs,
        reply: finalReply,
        finishReason,
      };
    } catch (err) {
      const latencyMs = Date.now() - startedAt;
      const reason = err.name === "AbortError" ? (gotFirstChunk ? "Stream timeout" : "Slow response timeout") : err.message || "Network error";
      return { ok: false, status: 0, latencyMs, error: String(reason).slice(0, 140), streamedAny: false };
    } finally {
      clearTimeout(idleTimer);
      clearTimeout(maxWallTimer);
      if (externalSignal) {
        externalSignal.removeEventListener("abort", onExternalAbort);
      }
    }
}

async function callProvider(provider, context, streamCallbacks = null) {
  const keys = effectiveProviderKeys(provider);
  const now = Date.now();
  const invoke = (key) =>
    streamCallbacks ? callProviderStreamWithKey(provider, key, context, streamCallbacks) : callProviderWithKey(provider, key, context);

  // Keyless provider -> single attempt
  if (keys.length === 0) {
    const res = await invoke("");
    if (res.ok) {
      cooldownUntilMs.delete(provider.id);
      recordProviderSuccess(provider, res.latencyMs);
      scheduleSave();
      return res;
    }
    const cd =
      res.status === 429 || res.status === 402
        ? 180_000
        : res.status === 401 || res.status === 403 || res.status === 404
          ? 300_000
          : res.status >= 500
            ? 90_000
            : 45_000;
    cooldownUntilMs.set(provider.id, now + cd);
    recordProviderFailure(provider, res.status, res.latencyMs, res.error);
    scheduleSave();
    return res;
  }

  // Round-robin rotation across multiple API keys + per-key cooldown failover
  const startIdx = (keyCursorMap.get(provider.id) || 0) % keys.length;
  keyCursorMap.set(provider.id, (startIdx + 1) % keys.length);
  const rotated = [...keys.slice(startIdx), ...keys.slice(0, startIdx)];
  const activeKeys = rotated.filter((k) => (keyCooldownUntilMs.get(keyCooldownId(provider.id, k)) || 0) <= now);
  const coolingKeys = rotated.filter((k) => (keyCooldownUntilMs.get(keyCooldownId(provider.id, k)) || 0) > now);
  const orderedKeys = [...activeKeys, ...coolingKeys];

  let lastResult = { ok: false, status: 0, latencyMs: 0, error: "All keys failed" };
  for (const key of orderedKeys) {
    const res = await invoke(key);
    lastResult = res;
    if (res.ok) {
      keyCooldownUntilMs.delete(keyCooldownId(provider.id, key));
      cooldownUntilMs.delete(provider.id);
      recordProviderSuccess(provider, res.latencyMs);
      scheduleSave();
      return res;
    }

    // Put only the failing key on cooldown and immediately try the next key
    const kCooldown =
      res.status === 429
        ? 180_000
        : res.status === 401 || res.status === 402 || res.status === 403
          ? 600_000
          : res.status >= 500
            ? 60_000
            : 45_000;
    keyCooldownUntilMs.set(keyCooldownId(provider.id, key), Date.now() + kCooldown);

    // If URL itself is 404, bad model/parameter 400, or the upstream panel itself failed, don't burn remaining keys
    if (
      res.panelError ||
      res.status === 404 ||
      (res.status === 400 && !/api[\s_-]?key|auth|quota|billing|credit/i.test(res.error))
    ) {
      break;
    }
  }

  cooldownUntilMs.set(provider.id, Date.now() + (lastResult.panelError ? 120_000 : 45_000));
  const errSummary =
    !lastResult.panelError && keys.length > 1 ? `[${keys.length} keys tried] ${lastResult.error}` : lastResult.error;
  recordProviderFailure(provider, lastResult.status, lastResult.latencyMs, errSummary);
  scheduleSave();
  return { ...lastResult, error: provider.lastError };
}

function startBackgroundSmartProbe(targetList = null) {
  if (smartProbeState.running) return false;
  const targets = (Array.isArray(targetList) ? targetList : store.providers).filter(
    (p) => p && p.enabled && !isProviderMissingRequiredKey(p)
  );
  if (targets.length === 0) return false;

  smartProbeState = {
    running: true,
    total: targets.length,
    done: 0,
    succeeded: 0,
    failed: 0,
    startedAt: new Date().toISOString(),
    finishedAt: null,
  };

  // Run asynchronously so HTTP requests (like import/auto-rank) return immediately
  (async () => {
    let cursor = 0;
    const probePrompt = "Reply with strictly OK.";
    const systemPrompt = "Reply with strictly OK.";
    const messages = buildMessages(systemPrompt, [], probePrompt);
    const workerCount = Math.min(SMART_PROBE_CONCURRENCY, targets.length);

    async function worker() {
      while (cursor < targets.length) {
        const idx = cursor++;
        const provider = store.providers.find((p) => p.id === targets[idx]?.id);
        if (!provider || !provider.enabled) {
          smartProbeState.done += 1;
          continue;
        }
        try {
          const outcome = await callProvider(provider, {
            prompt: probePrompt,
            messages,
            systemPrompt,
            userTag: "auto-rank-probe",
            timeoutOverrideMs: Math.min(Number(provider.timeoutMs) || SMART_PROBE_TIMEOUT_MS, SMART_PROBE_TIMEOUT_MS),
            maxTokensOverride: 32,
          });
          if (outcome.ok) smartProbeState.succeeded += 1;
          else smartProbeState.failed += 1;
        } catch {
          smartProbeState.failed += 1;
        } finally {
          smartProbeState.done += 1;
        }
      }
    }

    try {
      await Promise.all(Array.from({ length: workerCount }, () => worker()));
      saveStoreImmediate(store);
    } finally {
      smartProbeState.running = false;
      smartProbeState.finishedAt = new Date().toISOString();
    }
  })().catch(() => {
    smartProbeState.running = false;
    smartProbeState.finishedAt = new Date().toISOString();
  });

  return true;
}

function getMaxAppsPerUser() {
  return Math.max(1, Math.min(20, Number(store.settings?.maxAppsPerUser) || DEFAULT_MAX_APPS_PER_USER));
}

function sanitizeProjectFilesMap(rawFiles) {
  const out = {};
  if (!rawFiles || typeof rawFiles !== "object" || Array.isArray(rawFiles)) return out;
  let totalChars = 0;
  for (const [rawKey, rawVal] of Object.entries(rawFiles)) {
    if (Object.keys(out).length >= 16) break;
    const cleanKey = String(rawKey || "")
      .replace(/\\/g, "/")
      .trim()
      .replace(/^\/+/, "");
    if (!cleanKey || cleanKey.includes("..") || cleanKey.length > 100) continue;
    if (typeof rawVal !== "string") continue;
    const clipped = rawVal.slice(0, 120_000);
    if (totalChars + clipped.length > 350_000) break;
    out[cleanKey] = clipped;
    totalChars += clipped.length;
  }
  return out;
}

function normalizeUserBuiltApps(userRecord) {
  if (!userRecord || typeof userRecord !== "object") return [];
  let list = Array.isArray(userRecord.builtApps)
    ? userRecord.builtApps.filter((a) => a && typeof a === "object" && (a.appName || a.packageName))
    : [];
  if (list.length === 0 && userRecord.builtApp && typeof userRecord.builtApp === "object") {
    list = [userRecord.builtApp];
  }
  userRecord.builtApps = list;
  userRecord.appsBuiltCount = list.length;
  userRecord.builtApp = list[0] || null;
  return list;
}

function getOrCreateUser(authUser) {
  const existing = store.users[authUser.uid];
  if (existing) {
    if (authUser.email) existing.email = authUser.email;
    if (authUser.name) existing.name = authUser.name;
    normalizeUserBuiltApps(existing);
    if (!Number.isFinite(Number(existing.tokenBalance))) existing.tokenBalance = 0;
    if (!existing.inviteCode) existing.inviteCode = generateUniqueInviteCode(existing.uid);
    if (!Array.isArray(existing.redeemedCodes)) existing.redeemedCodes = [];
    if (!Number.isFinite(Number(existing.referralCount))) existing.referralCount = 0;
    existing.lastSeenAt = new Date().toISOString();
    return existing;
  }
  // Preserve rewards/claims/balance if the same verified Google email re-authenticated with a new UID
  const normEmail = String(authUser.email || "").trim().toLowerCase();
  const prevByEmail = normEmail
    ? Object.values(store.users).find((u) => u && String(u.email || "").trim().toLowerCase() === normEmail)
    : null;
  const userIds = Object.keys(store.users);
  if (userIds.length >= MAX_USERS) {
    // Prune oldest inactive record to stay bounded on free tier
    const oldest = userIds.sort((a, b) =>
      String(store.users[a].lastSeenAt || "").localeCompare(String(store.users[b].lastSeenAt || ""))
    )[0];
    if (oldest) delete store.users[oldest];
  }
  const created = {
    uid: authUser.uid,
    email: authUser.email || "",
    name: authUser.name || prevByEmail?.name || "",
    chatDateKey: prevByEmail?.chatDateKey || utcDateKey(),
    chatCountToday: Number(prevByEmail?.chatCountToday) || 0,
    totalMessages: Number(prevByEmail?.totalMessages) || 0,
    tokenBalance: Math.max(0, Number(prevByEmail?.tokenBalance) || 0),
    inviteCode: prevByEmail?.inviteCode || generateUniqueInviteCode(authUser.uid),
    referredByCode: prevByEmail?.referredByCode || "",
    referralCount: Math.max(0, Number(prevByEmail?.referralCount) || 0),
    claimedTelegramGroup: Boolean(prevByEmail?.claimedTelegramGroup),
    claimedTelegramChannel: Boolean(prevByEmail?.claimedTelegramChannel),
    redeemedCodes: Array.isArray(prevByEmail?.redeemedCodes) ? [...prevByEmail.redeemedCodes] : [],
    imgDateKey: prevByEmail?.imgDateKey || utcDateKey(),
    imgCountToday: Number(prevByEmail?.imgCountToday) || 0,
    imgTotalCount: Number(prevByEmail?.imgTotalCount) || 0,
    appsBuiltCount: Number(prevByEmail?.appsBuiltCount) || 0,
    builtApp: prevByEmail?.builtApp || null,
    builtApps: Array.isArray(prevByEmail?.builtApps) ? [...prevByEmail.builtApps] : [],
    banned: Boolean(prevByEmail?.banned),
    createdAt: prevByEmail?.createdAt || new Date().toISOString(),
    lastSeenAt: new Date().toISOString(),
  };
  store.users[authUser.uid] = created;
  if (prevByEmail) {
    saveStoreImmediate(store);
  }
  return created;
}

function generateUniqueInviteCode(seed = "") {
  const hash = crypto.createHash("sha256").update(`${seed}:${crypto.randomBytes(4).toString("hex")}`).digest("hex").toUpperCase();
  return `AAH-${hash.slice(0, 6)}`;
}

function utcMonthKey() {
  return new Date().toISOString().slice(0, 7); // YYYY-MM
}

function isFreeUnlimitedOfferActive() {
  if (!store || !store.settings) return false;
  if (store.settings.offerEnabled !== true) return false;
  const endsAtRaw = String(store.settings.offerEndsAt || "").trim();
  if (!endsAtRaw) return true;
  const parsedMs = Date.parse(endsAtRaw);
  if (!Number.isFinite(parsedMs)) return true;
  return Date.now() <= parsedMs;
}

function getOfferSnapshot() {
  const active = isFreeUnlimitedOfferActive();
  return {
    offerActive: active,
    offerEnabled: Boolean(store.settings.offerEnabled),
    offerLabel: String(store.settings.offerLabel || DEFAULT_OFFER_LABEL),
    offerEndsAt: String(store.settings.offerEndsAt || DEFAULT_OFFER_ENDS_AT),
  };
}

function getTodayUsage(userRecord) {
  const today = utcDateKey();
  if (!userRecord.chatDateKey || today > userRecord.chatDateKey) {
    return 0;
  }
  return Number(userRecord.chatCountToday) || 0;
}

// --- AI Image Generator Helpers ---
const IMG_GEN_PROTOCOLS = ["openai_images", "hf_inference", "cloudflare_images", "ai_horde", "simple_post_prompt", "pollinations_get"];

function isKeylessImgGenProtocol(protocol) {
  return protocol === "pollinations_get" || protocol === "simple_post_prompt" || protocol === "ai_horde";
}

function getEffectiveImgProviderKeys(provider) {
  const manual = parseApiKeys([...(Array.isArray(provider.apiKeys) ? provider.apiKeys : []), provider.apiKey || ""]);
  if (manual.length > 0) return manual;
  if (provider.protocol === "cloudflare_images" && ENV_CLOUDFLARE_API_TOKEN) {
    return [ENV_CLOUDFLARE_API_TOKEN];
  }
  return [];
}

function createDefaultImgGenProviders() {
  const list = [
    {
      id: "cloudflare-flux-env",
      name: "Cloudflare Flux Schnell (No Watermark)",
      protocol: "cloudflare_images",
      baseUrl: `https://api.cloudflare.com/client/v4/accounts/${ENV_CLOUDFLARE_ACCOUNT_ID}/ai/run/@cf/black-forest-labs/flux-1-schnell`,
      model: "@cf/black-forest-labs/flux-1-schnell",
      apiKeys: [],
      priority: 10,
      enabled: Boolean(ENV_CLOUDFLARE_API_TOKEN),
      timeoutMs: IMG_GEN_TIMEOUT_MS,
      lastStatus: ENV_CLOUDFLARE_API_TOKEN ? "ready" : "needs_key",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "traxdinosaur-free",
      name: "TraxDinosaur Image AI (Free, No Watermark)",
      protocol: "simple_post_prompt",
      baseUrl: "https://apiimagestrax.vercel.app/api/genimage",
      model: "",
      apiKeys: [],
      priority: 20,
      enabled: true,
      timeoutMs: IMG_GEN_TIMEOUT_MS,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "ai-horde-free",
      name: "AI Horde SDXL Cluster (Free, No Watermark)",
      protocol: "ai_horde",
      baseUrl: "https://stablehorde.net/api/v2/generate/async",
      model: "",
      apiKeys: [],
      priority: 30,
      enabled: true,
      timeoutMs: 65000,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "pollinations-flux-free",
      name: "Pollinations Flux (Last-Resort Fallback)",
      protocol: "pollinations_get",
      baseUrl: "https://image.pollinations.ai/prompt",
      model: "flux",
      apiKeys: [],
      priority: 99,
      enabled: false,
      timeoutMs: IMG_GEN_TIMEOUT_MS,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
  ];
  return list;
}

const IMG_STYLE_SUFFIX = {
  realistic: "photorealistic, ultra detailed photography, natural studio lighting, sharp focus, 8k",
  anime: "high quality anime illustration, crisp cel shading, vibrant colors, studio anime art",
  "3d_render": "3D octane render, stylized Pixar-grade materials, soft volumetric lighting, high detail",
  digital_art: "masterpiece digital concept art, painterly brush strokes, rich composition, trending artstation",
  cyberpunk: "cyberpunk neon aesthetic, rain-slicked reflections, futuristic cinematic lighting, high contrast",
  minimal_logo: "minimalist vector logo design, clean geometric shapes, flat solid background, professional brand mark",
  none: "",
};

const imgGenRateBuckets = new Map();

function checkImgGenBurstRateLimit(uid) {
  const now = Date.now();
  const bucket = imgGenRateBuckets.get(uid);
  if (!bucket || bucket.resetAt <= now) {
    imgGenRateBuckets.set(uid, { count: 1, resetAt: now + 60_000 });
    return true;
  }
  if (bucket.count >= 6) return false;
  bucket.count += 1;
  return true;
}

function getImgGenSettings() {
  const raw = store.imgGenSettings || {};
  const quotaMode = raw.quotaMode === "lifetime" ? "lifetime" : "daily";
  const limitPerAccount = Math.max(1, Math.min(200, Number(raw.limitPerAccount) || 5));
  const maxPromptChars = Math.max(60, Math.min(1000, Number(raw.maxPromptChars) || 500));
  const rawCrop = raw.watermarkCropPercent;
  const watermarkCropPercent =
    rawCrop === undefined || rawCrop === null || rawCrop === ""
      ? 10
      : Math.max(0, Math.min(20, Math.round(Number(rawCrop) || 0)));
  return {
    enabled: raw.enabled !== false,
    limitPerAccount,
    quotaMode,
    maxPromptChars,
    watermarkCropPercent,
    cropAllImages: raw.cropAllImages !== false,
  };
}

function isFallbackImgProvider(provider) {
  const proto = String(provider?.protocol || "").toLowerCase();
  const id = String(provider?.id || "").toLowerCase();
  const url = String(provider?.baseUrl || "").toLowerCase();
  return (
    proto === "pollinations_get" ||
    proto === "simple_post_prompt" ||
    id.includes("pollinations") ||
    id.includes("trax") ||
    url.includes("pollinations") ||
    url.includes("traxdinosaur") ||
    url.includes("trax")
  );
}

async function cropWatermarkFromBuffer(buffer, mime, cropPct) {
  const pct = Math.max(0, Math.min(20, Number(cropPct) || 0));
  if (!buffer || !Buffer.isBuffer(buffer) || pct <= 0 || !JimpLib) {
    return { buffer, mime, width: 0, height: 0, cropped: false };
  }
  try {
    const img = await JimpLib.read(buffer);
    const origW = img.bitmap.width;
    const origH = img.bitmap.height;
    const trimPx = Math.round((origH * pct) / 100);
    if (origW < 64 || origH < 64 || trimPx < 8 || origH - trimPx < 64) {
      return { buffer, mime, width: origW, height: origH, cropped: false };
    }
    const newH = origH - trimPx;
    img.crop(0, 0, origW, newH);
    const outMime = String(mime || "").toLowerCase().includes("jpeg") || String(mime || "").toLowerCase().includes("jpg")
      ? JimpLib.MIME_JPEG
      : JimpLib.MIME_PNG;
    if (outMime === JimpLib.MIME_JPEG) {
      img.quality(92);
    }
    const outBuf = await img.getBufferAsync(outMime);
    return { buffer: outBuf, mime: outMime, width: origW, height: newH, cropped: true };
  } catch {
    return { buffer, mime, width: 0, height: 0, cropped: false };
  }
}

function getImgGenUsage(userRecord) {
  const cfg = getImgGenSettings();
  const today = utcDateKey();
  const usedToday = !userRecord.imgDateKey || today > userRecord.imgDateKey ? 0 : Number(userRecord.imgCountToday) || 0;
  const totalUsed = Number(userRecord.imgTotalCount) || 0;
  const used = cfg.quotaMode === "lifetime" ? totalUsed : usedToday;
  return {
    used,
    usedToday,
    totalUsed,
    limit: cfg.limitPerAccount,
    remaining: Math.max(0, cfg.limitPerAccount - used),
    quotaMode: cfg.quotaMode,
  };
}

function reserveImgGenQuota(userRecord) {
  const today = utcDateKey();
  if (!userRecord.imgDateKey || today > userRecord.imgDateKey) {
    userRecord.imgDateKey = today;
    userRecord.imgCountToday = 0;
  }
  userRecord.imgCountToday = (Number(userRecord.imgCountToday) || 0) + 1;
  userRecord.imgTotalCount = (Number(userRecord.imgTotalCount) || 0) + 1;
  scheduleSave();
  return today;
}

function refundImgGenQuota(userRecord, reservedDateKey) {
  if (userRecord.imgDateKey === reservedDateKey && (Number(userRecord.imgCountToday) || 0) > 0) {
    userRecord.imgCountToday -= 1;
  }
  if ((Number(userRecord.imgTotalCount) || 0) > 0) {
    userRecord.imgTotalCount -= 1;
  }
  scheduleSave();
}

function isBlockedHost(hostname) {
  const host = String(hostname || "").trim().toLowerCase().replace(/^\[|\]$/g, "");
  if (!host || host === "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
    return true;
  }
  if (net.isIP(host) && isPrivateOrReservedIp(host)) {
    return true;
  }
  return false;
}

function normalizeImgGenUrl(rawUrl) {
  const s = String(rawUrl || "").trim();
  if (!s) throw new Error("Provider endpoint URL is required.");
  let parsed;
  try {
    parsed = new URL(s);
  } catch {
    throw new Error("Invalid endpoint URL.");
  }
  if (parsed.protocol !== "https:") {
    throw new Error("Endpoint URL must start with https://");
  }
  if (parsed.username || parsed.password) {
    throw new Error("Endpoint URL must not contain credentials.");
  }
  if (isBlockedHost(parsed.hostname)) {
    throw new Error("Private or localhost URLs are not allowed.");
  }
  return parsed.toString();
}

function sanitizeImgGenProviderForAdmin(p) {
  const keys = parseApiKeys([...(Array.isArray(p.apiKeys) ? p.apiKeys : []), p.apiKey || ""]);
  const maskedList = keys.map(maskApiKey);
  const now = Date.now();
  const coolingKeys = keys.filter((k) => (keyCooldownUntilMs.get(keyCooldownId(`img:${p.id}`, k)) || 0) > now).length;
  return {
    id: p.id,
    name: p.name,
    protocol: p.protocol || "openai_images",
    baseUrl: p.baseUrl,
    model: p.model || "",
    priority: Number(p.priority) || 0,
    enabled: Boolean(p.enabled),
    timeoutMs: Number(p.timeoutMs) || IMG_GEN_TIMEOUT_MS,
    hasApiKey: keys.length > 0,
    keyCount: keys.length,
    coolingKeyCount: coolingKeys,
    apiKeysMasked: maskedList,
    apiKeyMasked:
      maskedList.length === 0
        ? ""
        : maskedList.length === 1
          ? maskedList[0]
          : `${maskedList.length} keys (${maskedList.slice(0, 3).join(", ")}${maskedList.length > 3 ? ", ..." : ""})`,
    lastStatus: p.lastStatus || "unknown",
    lastLatencyMs: p.lastLatencyMs ?? null,
    lastError: p.lastError || "",
    lastCheckedAt: p.lastCheckedAt || null,
    successCount: Number(p.successCount) || 0,
    failureCount: Number(p.failureCount) || 0,
  };
}

function getReadyImgGenProviders() {
  if (!Array.isArray(store.imgGenProviders)) return [];
  return store.imgGenProviders
    .filter((p) => {
      if (!p || !p.enabled || !p.baseUrl) return false;
      if (isKeylessImgGenProtocol(p.protocol)) return true;
      return getEffectiveImgProviderKeys(p).length > 0;
    })
    .sort((a, b) => (Number(a.priority) || 0) - (Number(b.priority) || 0));
}

function detectImageMime(buf) {
  if (!Buffer.isBuffer(buf) || buf.length < 12) return null;
  if (buf[0] === 0x89 && buf[1] === 0x50 && buf[2] === 0x4e && buf[3] === 0x47) {
    return { mime: "image/png", ext: "png" };
  }
  if (buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff) {
    return { mime: "image/jpeg", ext: "jpg" };
  }
  if (buf[0] === 0x52 && buf[1] === 0x49 && buf[2] === 0x46 && buf[3] === 0x46 &&
      buf[8] === 0x57 && buf[9] === 0x45 && buf[10] === 0x42 && buf[11] === 0x50) {
    return { mime: "image/webp", ext: "webp" };
  }
  return null;
}

function dimensionsForAspect(aspectRatio, baseUrl) {
  const isOpenAi = String(baseUrl || "").toLowerCase().includes("api.openai.com");
  switch (String(aspectRatio || "1:1")) {
    case "4:3":
      return isOpenAi
        ? { width: 1536, height: 1024, size: "1536x1024" }
        : { width: 1024, height: 768, size: "1024x768" };
    case "3:4":
      return isOpenAi
        ? { width: 1024, height: 1536, size: "1024x1536" }
        : { width: 768, height: 1024, size: "768x1024" };
    case "16:9":
      return isOpenAi
        ? { width: 1792, height: 1024, size: "1792x1024" }
        : { width: 1280, height: 720, size: "1280x720" };
    case "9:16":
      return isOpenAi
        ? { width: 1024, height: 1792, size: "1024x1792" }
        : { width: 720, height: 1280, size: "720x1280" };
    default:
      return { width: 1024, height: 1024, size: "1024x1024" };
  }
}

function orderKeysForImgGenProvider(provider, keys) {
  const now = Date.now();
  const mapKey = `img:${provider.id}`;
  const startIdx = (keyCursorMap.get(mapKey) || 0) % keys.length;
  keyCursorMap.set(mapKey, (startIdx + 1) % keys.length);
  const rotated = [];
  for (let i = 0; i < keys.length; i += 1) {
    rotated.push(keys[(startIdx + i) % keys.length]);
  }
  const active = rotated.filter((k) => (keyCooldownUntilMs.get(keyCooldownId(mapKey, k)) || 0) <= now);
  return active.length > 0 ? active : rotated;
}

const MAX_GENERATED_IMAGE_BYTES = 10 * 1024 * 1024;

async function callSingleImgGenKey(provider, key, fullPrompt, dims) {
  const started = Date.now();
  const timeoutMs = Math.max(10000, Math.min(90000, Number(provider.timeoutMs) || IMG_GEN_TIMEOUT_MS));
  const protocol = String(provider.protocol || "openai_images");
  const model = String(provider.model || "").trim();

  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), timeoutMs);
  try {
    let targetUrl = provider.baseUrl;
    const headers = {};
    let method = "POST";
    let body;

    if (protocol === "ai_horde") {
      // Community AI Horde (free anonymous, zero watermark)
      const submitUrl = String(provider.baseUrl || "https://stablehorde.net/api/v2/generate/async").trim();
      await assertPublicHost(submitUrl);
      const snap64 = (v) => Math.max(256, Math.min(1024, Math.round(v / 64) * 64));
      const hordeW = snap64(Math.min(dims.width, 768));
      const hordeH = snap64(Math.min(dims.height, 768));
      const hordeHeaders = {
        "Content-Type": "application/json",
        apikey: key || "0000000000",
        "Client-Agent": "AiApiHub:2.1:https://t.me/STHelpDeskBot",
      };
      const hordePayload = {
        prompt: fullPrompt,
        params: {
          width: hordeW,
          height: hordeH,
          steps: 20,
          n: 1,
          sampler_name: "k_euler_a",
        },
        nsfw: false,
        r2: true,
      };
      if (model) hordePayload.models = [model];
      const submitResp = await fetch(submitUrl, {
        method: "POST",
        headers: hordeHeaders,
        body: JSON.stringify(hordePayload),
        signal: ctrl.signal,
      });
      if (!submitResp.ok) {
        const errTxt = (await submitResp.text().catch(() => "")).slice(0, 180);
        return { ok: false, status: submitResp.status, latencyMs: Date.now() - started, error: `Horde HTTP ${submitResp.status}${errTxt ? `: ${errTxt}` : ""}` };
      }
      const submitJson = await submitResp.json().catch(() => ({}));
      const jobId = String(submitJson?.id || "").trim();
      if (!jobId) {
        return { ok: false, status: 502, latencyMs: Date.now() - started, error: "AI Horde did not return a job ID." };
      }
      const baseOrigin = submitUrl.replace(/\/api\/v2\/generate\/async.*$/i, "");
      const checkUrl = `${baseOrigin}/api/v2/generate/check/${encodeURIComponent(jobId)}`;
      const statusUrl = `${baseOrigin}/api/v2/generate/status/${encodeURIComponent(jobId)}`;
      const deadline = started + timeoutMs - 5000;
      let ready = false;
      while (Date.now() < deadline) {
        await new Promise((r) => setTimeout(r, 2500));
        const chkResp = await fetch(checkUrl, { method: "GET", headers: { "Client-Agent": "AiApiHub:2.1:https://t.me/STHelpDeskBot" }, signal: ctrl.signal });
        if (chkResp.ok) {
          const chk = await chkResp.json().catch(() => ({}));
          if (chk.done) { ready = true; break; }
          if (chk.faulted || !chk.is_possible) {
            return { ok: false, status: 503, latencyMs: Date.now() - started, error: "AI Horde queue unavailable." };
          }
          if (Number(chk.wait_time) > 45 && (Date.now() - started) > 5000) {
            return { ok: false, status: 503, latencyMs: Date.now() - started, error: `AI Horde wait too long (${chk.wait_time}s).` };
          }
        }
      }
      if (!ready) {
        return { ok: false, status: 504, latencyMs: Date.now() - started, error: "AI Horde timed out waiting for worker." };
      }
      const stResp = await fetch(statusUrl, { method: "GET", headers: { "Client-Agent": "AiApiHub:2.1:https://t.me/STHelpDeskBot" }, signal: ctrl.signal });
      if (!stResp.ok) {
        return { ok: false, status: stResp.status, latencyMs: Date.now() - started, error: `AI Horde status HTTP ${stResp.status}` };
      }
      const stJson = await stResp.json().catch(() => ({}));
      const genImg = String(stJson?.generations?.[0]?.img || "").trim();
      if (!genImg) {
        return { ok: false, status: 502, latencyMs: Date.now() - started, error: "AI Horde returned empty generation." };
      }
      if (/^https:\/\//i.test(genImg)) {
        await assertPublicHost(genImg);
        const dlResp = await fetch(genImg, { method: "GET", redirect: "follow", signal: ctrl.signal });
        if (!dlResp.ok) {
          return { ok: false, status: dlResp.status, latencyMs: Date.now() - started, error: "Failed downloading AI Horde image." };
        }
        const outBuf = Buffer.from(await dlResp.arrayBuffer());
        const meta = detectImageMime(outBuf);
        if (meta && outBuf.length > 512 && outBuf.length <= MAX_GENERATED_IMAGE_BYTES) {
          return { ok: true, buffer: outBuf, mime: meta.mime, latencyMs: Date.now() - started };
        }
      } else {
        const cleaned = genImg.replace(/^data:image\/[a-zA-Z0-9+.-]+;base64,/i, "");
        const outBuf = Buffer.from(cleaned, "base64");
        const meta = detectImageMime(outBuf);
        if (meta && outBuf.length > 512 && outBuf.length <= MAX_GENERATED_IMAGE_BYTES) {
          return { ok: true, buffer: outBuf, mime: meta.mime, latencyMs: Date.now() - started };
        }
      }
      return { ok: false, status: 502, latencyMs: Date.now() - started, error: "AI Horde image decoding failed." };
    }

    if (protocol === "pollinations_get") {
      method = "GET";
      const baseNoSlash = String(provider.baseUrl || "https://image.pollinations.ai/prompt").replace(/\/+$/, "");
      const seed = Math.floor(Math.random() * 2147483000);
      const qp = new URLSearchParams({
        width: String(dims.width),
        height: String(dims.height),
        nologo: "true",
        private: "true",
        nofeed: "true",
        seed: String(seed),
      });
      if (model) qp.set("model", model);
      targetUrl = `${baseNoSlash}/${encodeURIComponent(fullPrompt)}?${qp.toString()}`;
      if (key) headers["Authorization"] = /^bearer\s+/i.test(key) ? key : `Bearer ${key}`;
    } else if (protocol === "cloudflare_images") {
      headers["Content-Type"] = "application/json";
      headers["Authorization"] = /^bearer\s+/i.test(key) ? key : `Bearer ${key}`;
      const payload = { prompt: fullPrompt };
      if (model && model.includes("flux")) {
        payload.steps = 4;
      } else {
        payload.width = dims.width;
        payload.height = dims.height;
      }
      body = JSON.stringify(payload);
    } else if (protocol === "simple_post_prompt") {
      headers["Content-Type"] = "application/json";
      headers["Accept"] = "image/png, image/jpeg, image/webp, application/json, */*";
      if (key) headers["Authorization"] = /^bearer\s+/i.test(key) ? key : `Bearer ${key}`;
      const payload = { prompt: fullPrompt };
      if (model) payload.model = model;
      body = JSON.stringify(payload);
    } else if (protocol === "hf_inference") {
      headers["Content-Type"] = "application/json";
      headers["Accept"] = "image/png, image/jpeg, image/webp, */*";
      headers["Authorization"] = /^bearer\s+/i.test(key) ? key : `Bearer ${key}`;
      body = JSON.stringify({
        inputs: fullPrompt,
        parameters: { width: dims.width, height: dims.height },
      });
    } else {
      // openai_images (works for OpenAI, Together AI, SiliconFlow, Fireworks, etc.)
      headers["Content-Type"] = "application/json";
      headers["Authorization"] = /^bearer\s+/i.test(key) ? key : `Bearer ${key}`;
      const isOpenAi = targetUrl.toLowerCase().includes("api.openai.com");
      const payload = {
        prompt: fullPrompt,
        n: 1,
        size: dims.size,
      };
      if (model) payload.model = model;
      if (!isOpenAi || model.startsWith("dall-e")) {
        payload.response_format = "b64_json";
      }
      body = JSON.stringify(payload);
    }

    await assertPublicHost(targetUrl);
    const resp = await fetch(targetUrl, {
      method,
      headers,
      body,
      redirect: "follow",
      signal: ctrl.signal,
    });
    const latencyMs = Date.now() - started;
    if (!resp.ok) {
      const errTxt = (await resp.text().catch(() => "")).slice(0, 180);
      return { ok: false, status: resp.status, latencyMs, error: `HTTP ${resp.status}${errTxt ? `: ${errTxt}` : ""}` };
    }

    const contentType = String(resp.headers.get("content-type") || "").toLowerCase();
    const rawBuf = Buffer.from(await resp.arrayBuffer());
    const directMeta = detectImageMime(rawBuf);
    if (directMeta && rawBuf.length >= 512 && rawBuf.length <= MAX_GENERATED_IMAGE_BYTES) {
      return { ok: true, buffer: rawBuf, mime: directMeta.mime, latencyMs };
    }
    if (contentType.startsWith("image/")) {
      return { ok: false, status: resp.status, latencyMs, error: "Invalid or oversized image returned" };
    }

    let json = null;
    try {
      json = JSON.parse(rawBuf.toString("utf8"));
    } catch {
      json = null;
    }
    const first = Array.isArray(json?.data) ? json.data[0] : null;
    const firstImg = Array.isArray(json?.images) ? json.images[0] : null;
    const firstOut = Array.isArray(json?.output) ? json.output[0] : null;
    const rawCandidate =
      first?.b64_json ||
      json?.result?.image ||
      json?.image ||
      json?.image_base64 ||
      json?.b64_json ||
      first?.url ||
      json?.url ||
      json?.imageUrl ||
      json?.image_url ||
      (typeof firstImg === "string" ? firstImg : firstImg?.b64_json || firstImg?.url) ||
      (typeof firstOut === "string" ? firstOut : firstOut?.url) ||
      "";
    if (typeof rawCandidate === "string" && /^data:image\/[a-zA-Z0-9+.-]+;base64,/i.test(rawCandidate)) {
      const cleaned = rawCandidate.replace(/^data:image\/[a-zA-Z0-9+.-]+;base64,/i, "");
      const outBuf = Buffer.from(cleaned, "base64");
      const meta = detectImageMime(outBuf);
      if (meta && outBuf.length > 512 && outBuf.length <= MAX_GENERATED_IMAGE_BYTES) {
        return { ok: true, buffer: outBuf, mime: meta.mime, latencyMs };
      }
    }
    const b64 = first?.b64_json || json?.result?.image || json?.image || json?.image_base64 || json?.b64_json || "";
    if (typeof b64 === "string" && b64.length > 200 && !/^https?:\/\//i.test(b64)) {
      const cleaned = b64.replace(/^data:image\/[a-zA-Z0-9+.-]+;base64,/i, "");
      const outBuf = Buffer.from(cleaned, "base64");
      const meta = detectImageMime(outBuf);
      if (meta && outBuf.length > 512 && outBuf.length <= MAX_GENERATED_IMAGE_BYTES) {
        return { ok: true, buffer: outBuf, mime: meta.mime, latencyMs };
      }
    }
    const imgUrl =
      first?.url ||
      json?.url ||
      json?.imageUrl ||
      json?.image_url ||
      (typeof firstImg === "string" ? firstImg : firstImg?.url) ||
      (typeof firstOut === "string" ? firstOut : firstOut?.url) ||
      "";
    if (typeof imgUrl === "string" && /^https:\/\//i.test(imgUrl)) {
      await assertPublicHost(imgUrl);
      const imgResp = await fetch(imgUrl, { method: "GET", redirect: "follow", signal: ctrl.signal });
      if (imgResp.ok) {
        const outBuf = Buffer.from(await imgResp.arrayBuffer());
        const meta = detectImageMime(outBuf);
        if (meta && outBuf.length > 512 && outBuf.length <= MAX_GENERATED_IMAGE_BYTES) {
          return { ok: true, buffer: outBuf, mime: meta.mime, latencyMs: Date.now() - started };
        }
      }
    }
    return { ok: false, status: resp.status, latencyMs, error: "Provider did not return an image." };
  } catch (err) {
    const latencyMs = Date.now() - started;
    return {
      ok: false,
      status: 0,
      latencyMs,
      error: err.name === "AbortError" ? "Request timed out" : String(err.message || err).slice(0, 140),
    };
  } finally {
    clearTimeout(timer);
  }
}

async function callImgGenProvider(provider, fullPrompt, dims) {
  const rawKeys = getEffectiveImgProviderKeys(provider);
  const isKeyless = isKeylessImgGenProtocol(provider.protocol) && rawKeys.length === 0;
  if (!isKeyless && rawKeys.length === 0) {
    return { ok: false, status: 0, latencyMs: 0, error: "No API keys configured" };
  }
  const ordered = isKeyless ? [""] : orderKeysForImgGenProvider(provider, rawKeys);
  const mapKey = `img:${provider.id}`;
  let lastResult = { ok: false, status: 0, latencyMs: 0, error: "All keys failed" };

  for (const key of ordered) {
    const res = await callSingleImgGenKey(provider, key, fullPrompt, dims);
    lastResult = res;
    if (res.ok) {
      provider.lastStatus = "ok";
      provider.lastLatencyMs = res.latencyMs;
      provider.lastError = "";
      provider.lastCheckedAt = new Date().toISOString();
      provider.successCount = (Number(provider.successCount) || 0) + 1;
      scheduleSave();
      return res;
    }
    if (key) {
      const cd =
        res.status === 429
          ? 300_000
          : res.status === 401 || res.status === 402 || res.status === 403
            ? 900_000
            : 60_000;
      keyCooldownUntilMs.set(keyCooldownId(mapKey, key), Date.now() + cd);
    }
    if (res.status === 400 || res.status === 404) break;
  }

  provider.lastStatus = lastResult.status ? `http_${lastResult.status}` : "error";
  provider.lastLatencyMs = lastResult.latencyMs;
  provider.lastError = lastResult.error;
  provider.lastCheckedAt = new Date().toISOString();
  provider.failureCount = (Number(provider.failureCount) || 0) + 1;
  scheduleSave();
  return lastResult;
}

function checkShortBurstRateLimit(uid) {
  const now = Date.now();
  const bucket = chatRateBuckets.get(uid);
  if (!bucket || bucket.resetAt <= now) {
    chatRateBuckets.set(uid, { count: 1, resetAt: now + 60_000 });
    return true;
  }
  if (bucket.count >= 12) return false;
  bucket.count += 1;
  return true;
}

// --- Express App ---
const app = express();
app.set("trust proxy", 1);

app.use(
  helmet({
    contentSecurityPolicy: {
      directives: {
        defaultSrc: ["'self'"],
        scriptSrc: ["'self'"],
        styleSrc: ["'self'", "'unsafe-inline'"],
        imgSrc: ["'self'", "data:"],
        connectSrc: ["'self'"],
        objectSrc: ["'none'"],
        baseUri: ["'self'"],
        frameAncestors: ["'none'"],
      },
    },
    crossOriginEmbedderPolicy: false,
    crossOriginResourcePolicy: { policy: "cross-origin" },
  })
);

const PUBLIC_CORS_PATH_RE = /^\/(ping|health|v1\/|api\/(config|web-config|web-chat(\/stream)?|notifications|tts(\/voices)?|chat(\/stream|\/status)?|report|auth\/bind-device|user\/(rewards(\/telegram)?|redeem|invite\/claim|api-keys(\/[^/]+)?)))\b/;

app.use((req, res, next) => {
  if (PUBLIC_CORS_PATH_RE.test(req.path)) {
    res.setHeader("Access-Control-Allow-Origin", "*");
    res.setHeader("Access-Control-Allow-Methods", "GET, POST, PATCH, DELETE, OPTIONS");
    res.setHeader("Access-Control-Allow-Headers", "Content-Type, Authorization, X-Device-Id, X-Api-Key, Accept");
    res.setHeader("Access-Control-Expose-Headers", "X-Voice-Id, X-Voice-Engine, X-Model");
    if (req.method === "OPTIONS") {
      return res.status(204).end();
    }
    return next();
  }
  return next();
});

app.use(
  "/api/admin",
  cors({
    origin(origin, callback) {
      if (!origin) return callback(null, false);
      if (ALLOWED_ORIGINS.includes(origin)) return callback(null, true);
      return callback(null, false);
    },
    methods: ["GET", "POST", "PATCH", "DELETE", "OPTIONS"],
    allowedHeaders: ["Content-Type", "Authorization", "X-Admin-Key", "X-Requested-With", "X-Device-Id"],
  })
);

app.use(express.json({ limit: "6mb" }));

// Static assets for Admin Panel (never cache so HTML & JS always stay in sync after deploys)
app.use(
  "/admin-assets",
  express.static(path.join(__dirname, "public"), {
    index: false,
    etag: false,
    lastModified: false,
    setHeaders(res) {
      res.set("Cache-Control", "no-store, no-cache, must-revalidate, proxy-revalidate");
      res.set("Pragma", "no-cache");
      res.set("Expires", "0");
    },
  })
);

// --- Cookie & CSRF Helpers ---
function readCookie(req, name) {
  const header = String(req.headers.cookie || "");
  if (!header) return "";
  for (const part of header.split(";")) {
    const idx = part.indexOf("=");
    if (idx === -1) continue;
    const k = part.slice(0, idx).trim();
    if (k === name) {
      try {
        return decodeURIComponent(part.slice(idx + 1).trim());
      } catch {
        return "";
      }
    }
  }
  return "";
}

function isHttpsReq(req) {
  return req.secure || String(req.headers["x-forwarded-proto"] || "").toLowerCase().includes("https");
}

function setAdminCookie(req, res, token) {
  const maxAgeSec = Math.floor(ADMIN_SESSION_TTL_MS / 1000);
  const parts = [
    `${ADMIN_COOKIE_NAME}=${encodeURIComponent(token)}`,
    "Path=/",
    `Max-Age=${maxAgeSec}`,
    "HttpOnly",
  ];
  if (isHttpsReq(req)) {
    parts.push("Secure", "SameSite=None", "Partitioned");
  } else {
    parts.push("SameSite=Lax");
  }
  res.setHeader("Set-Cookie", parts.join("; "));
}

function clearAdminCookie(req, res) {
  const mkClear = (name) => {
    const parts = [`${name}=`, "Path=/", "Max-Age=0", "HttpOnly"];
    if (isHttpsReq(req)) {
      parts.push("Secure", "SameSite=None", "Partitioned");
    } else {
      parts.push("SameSite=Lax");
    }
    return parts.join("; ");
  };
  res.setHeader("Set-Cookie", [mkClear(ADMIN_COOKIE_NAME), mkClear(LEGACY_ADMIN_COOKIE_NAME)]);
}

function passesCsrfCheck(req) {
  if (req.method === "GET" || req.method === "HEAD" || req.method === "OPTIONS") return true;
  const xReq = req.headers["x-requested-with"];
  if (xReq === "BuildxAdmin" || xReq === "RojKitAdmin") return true;
  const origin = String(req.headers.origin || "");
  if (!origin) return false;
  try {
    const originHost = new URL(origin).host.toLowerCase();
    const expectedHost = String(req.headers["x-forwarded-host"] || req.headers.host || "").split(",")[0].trim().toLowerCase();
    return Boolean(expectedHost) && originHost === expectedHost;
  } catch {
    return false;
  }
}

// --- Auth Middlewares ---
async function requireFirebaseUser(req, res, next) {
  const authHeader = String(req.headers.authorization || "");
  if (!authHeader.startsWith("Bearer ")) {
    return res.status(401).json({ error: "Please sign in with Google to continue." });
  }
  const token = authHeader.slice(7).trim();
  if (!token) {
    return res.status(401).json({ error: "Missing sign-in token." });
  }
  try {
    req.firebaseUser = await verifyFirebaseIdToken(token);
    return next();
  } catch {
    return res.status(401).json({ error: "Session expired. Please sign in again." });
  }
}

function requireAdmin(req, res, next) {
  if (!ADMIN_PASSWORD) {
    return res.status(503).json({
      error: "ADMIN_PASSWORD is not configured on the server yet. Add it in Render Environment Variables.",
    });
  }
  const authHeader = String(req.headers.authorization || "");
  if (authHeader.startsWith("Bearer ")) {
    const bearerToken = authHeader.slice(7).trim();
    if (verifyAdminToken(bearerToken)) {
      return next();
    }
  }
  const headerKey = String(req.headers["x-admin-key"] || "").trim();
  if (headerKey && safeEqualString(headerKey, ADMIN_PASSWORD)) {
    return next();
  }
  const cookieToken = readCookie(req, ADMIN_COOKIE_NAME) || readCookie(req, LEGACY_ADMIN_COOKIE_NAME);
  if (cookieToken && verifyAdminToken(cookieToken)) {
    if (!passesCsrfCheck(req)) {
      return res.status(403).json({ error: "Forbidden CSRF check failed." });
    }
    return next();
  }
  return res.status(401).json({ error: "Unauthorized. Please log in again." });
}

// --- Buildx HTML Template (.zip) Parser, Permission & Matching Helpers ---
const TEXT_ASSET_EXTS = new Set([
  ".html",
  ".htm",
  ".css",
  ".js",
  ".mjs",
  ".json",
  ".svg",
  ".txt",
  ".xml",
  ".csv",
  ".md",
]);

function isTextAssetPath(relPath) {
  const ext = path.extname(String(relPath || "")).toLowerCase();
  return TEXT_ASSET_EXTS.has(ext);
}

function sanitizeZipEntryPath(rawName) {
  let clean = String(rawName || "").replace(/\\/g, "/").replace(/\0/g, "").trim();
  clean = clean.replace(/^\.\/+/, "").replace(/^\/+/, "");
  if (!clean || clean.endsWith("/")) return null;
  if (/^[a-zA-Z]:/.test(clean) || clean.includes("..")) return null;
  const parts = clean.split("/").filter(Boolean);
  if (parts.length === 0) return null;
  if (parts[0] === "__MACOSX" || parts.some((p) => p === "." || p === ".." || p === ".DS_Store")) {
    return null;
  }
  const normalized = parts.join("/");
  if (normalized.length > 220) return null;
  return normalized;
}

function parseZipArchive(zipBuffer) {
  if (!Buffer.isBuffer(zipBuffer) || zipBuffer.length < 22) {
    throw new Error("Uploaded file is not a valid ZIP archive.");
  }
  if (zipBuffer.length > MAX_TEMPLATE_ZIP_BYTES) {
    throw new Error(`Template ZIP is too large (max ${Math.round(MAX_TEMPLATE_ZIP_BYTES / 1024)} KB).`);
  }

  // Scan backwards for End of Central Directory (0x06054b50)
  const minOffset = Math.max(0, zipBuffer.length - 65557);
  let eocdOffset = -1;
  for (let i = zipBuffer.length - 22; i >= minOffset; i -= 1) {
    if (zipBuffer.readUInt32LE(i) === 0x06054b50) {
      eocdOffset = i;
      break;
    }
  }
  if (eocdOffset === -1) {
    throw new Error("Invalid ZIP archive (missing central directory).");
  }

  const totalEntries = zipBuffer.readUInt16LE(eocdOffset + 10);
  const cdSize = zipBuffer.readUInt32LE(eocdOffset + 12);
  const cdOffset = zipBuffer.readUInt32LE(eocdOffset + 16);
  if (cdOffset + cdSize > eocdOffset) {
    throw new Error("Corrupted ZIP central directory.");
  }

  let cursor = cdOffset;
  const rawFiles = [];
  let totalUncompressed = 0;

  for (let idx = 0; idx < totalEntries && cursor + 46 <= cdOffset + cdSize; idx += 1) {
    if (zipBuffer.readUInt32LE(cursor) !== 0x02014b50) {
      throw new Error("Malformed ZIP central directory entry.");
    }
    const method = zipBuffer.readUInt16LE(cursor + 10);
    const compSize = zipBuffer.readUInt32LE(cursor + 20);
    const uncompSize = zipBuffer.readUInt32LE(cursor + 24);
    const fnameLen = zipBuffer.readUInt16LE(cursor + 28);
    const extraLen = zipBuffer.readUInt16LE(cursor + 30);
    const commentLen = zipBuffer.readUInt16LE(cursor + 32);
    const localHeaderOff = zipBuffer.readUInt32LE(cursor + 42);
    const rawName = zipBuffer.slice(cursor + 46, cursor + 46 + fnameLen).toString("utf8");
    cursor += 46 + fnameLen + extraLen + commentLen;

    const cleanPath = sanitizeZipEntryPath(rawName);
    if (!cleanPath) continue;
    if (rawFiles.length >= MAX_TEMPLATE_ENTRIES) {
      throw new Error(`Too many files inside template ZIP (max ${MAX_TEMPLATE_ENTRIES}).`);
    }
    if (localHeaderOff + 30 > zipBuffer.length || zipBuffer.readUInt32LE(localHeaderOff) !== 0x04034b50) {
      throw new Error(`Corrupted local header for ${cleanPath}.`);
    }
    const localFnameLen = zipBuffer.readUInt16LE(localHeaderOff + 26);
    const localExtraLen = zipBuffer.readUInt16LE(localHeaderOff + 28);
    const dataStart = localHeaderOff + 30 + localFnameLen + localExtraLen;
    const dataEnd = dataStart + compSize;
    if (dataEnd > zipBuffer.length) {
      throw new Error(`Truncated ZIP entry: ${cleanPath}`);
    }
    const compressedSlice = zipBuffer.slice(dataStart, dataEnd);
    let contentBuf;
    if (method === 0) {
      contentBuf = Buffer.from(compressedSlice);
    } else if (method === 8) {
      contentBuf = zlib.inflateRawSync(compressedSlice);
    } else {
      throw new Error(`Unsupported ZIP compression method (${method}) for ${cleanPath}. Use standard Deflate or Store.`);
    }
    if (uncompSize > 0 && contentBuf.length > MAX_TEMPLATE_EXTRACT_BYTES) {
      throw new Error(`File ${cleanPath} exceeds extracted size limit.`);
    }
    totalUncompressed += contentBuf.length;
    if (totalUncompressed > MAX_TEMPLATE_EXTRACT_BYTES) {
      throw new Error("Extracted template exceeds 8 MB total limit.");
    }
    rawFiles.push({ path: cleanPath, buffer: contentBuf });
  }

  if (rawFiles.length === 0) {
    throw new Error("Template ZIP does not contain any files.");
  }

  // Strip common top-level wrapper folder (e.g. "my-calculator/index.html" -> "index.html")
  const hasRootIndex = rawFiles.some((f) => f.path.toLowerCase() === "index.html");
  let files = rawFiles;
  if (!hasRootIndex) {
    const firstSegs = new Set(rawFiles.map((f) => f.path.split("/")[0]).filter(Boolean));
    const allNested = rawFiles.every((f) => f.path.includes("/"));
    if (allNested && firstSegs.size === 1) {
      const prefix = `${[...firstSegs][0]}/`;
      files = rawFiles.map((f) => ({ path: f.path.slice(prefix.length), buffer: f.buffer }));
    }
  }

  const indexFile = files.find((f) => f.path.toLowerCase() === "index.html");
  if (!indexFile) {
    throw new Error("Template ZIP must include an index.html file at root (or inside one top-level folder).");
  }
  if (indexFile.path !== "index.html") {
    indexFile.path = "index.html";
  }

  return {
    fileCount: files.length,
    totalBytes: totalUncompressed,
    files: files.map((f) => ({
      path: f.path,
      sizeBytes: f.buffer.length,
      isText: isTextAssetPath(f.path),
      buffer: f.buffer,
      contentBase64: f.buffer.toString("base64"),
    })),
  };
}

function sanitizeAndroidPermissions(input) {
  const rawList = Array.isArray(input)
    ? input.flatMap((v) => String(v || "").split(/[\r\n,;]+/))
    : String(input || "").split(/[\r\n,;]+/);
  const seen = new Set();
  const out = [];
  for (const item of rawList) {
    const trimmed = String(item || "").trim();
    if (!trimmed) continue;
    let perm = trimmed;
    if (!perm.includes(".")) {
      perm = `android.permission.${perm.toUpperCase()}`;
    } else if (/^android\.permission\.[a-z0-9_]+$/i.test(perm)) {
      const tail = perm.slice("android.permission.".length).toUpperCase();
      perm = `android.permission.${tail}`;
    }
    if (!/^[a-zA-Z][a-zA-Z0-9_.]*\.permission\.[a-zA-Z0-9_]+$/.test(perm) || perm.length > 120) {
      continue;
    }
    if (!seen.has(perm)) {
      seen.add(perm);
      out.push(perm);
      if (out.length >= 25) break;
    }
  }
  return out;
}

function parseTemplateKeywords(input) {
  const rawList = Array.isArray(input)
    ? input.flatMap((v) => String(v || "").split(/[\r\n,;]+/))
    : String(input || "").split(/[\r\n,;]+/);
  const seen = new Set();
  const out = [];
  for (const item of rawList) {
    const clean = String(item || "").trim().toLowerCase().slice(0, 50);
    if (!clean || seen.has(clean)) continue;
    seen.add(clean);
    out.push(clean);
    if (out.length >= 25) break;
  }
  return out;
}

function slugifyTemplateName(name, fallback = "app") {
  const s = String(name || "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 48);
  return s || fallback;
}

function sanitizePackageSegment(raw, fallback = "myapp") {
  let clean = String(raw || "")
    .toLowerCase()
    .replace(/[^a-z0-9]/g, "");
  if (!clean) clean = fallback;
  if (/^\d/.test(clean)) clean = `app${clean}`;
  return clean.slice(0, 24);
}

function sanitizePackageName(raw, fallbackSlug = "myapp") {
  const candidate = String(raw || "").trim().toLowerCase();
  if (/^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*){1,5}$/.test(candidate)) {
    return candidate.slice(0, 64);
  }
  return `com.buildx.${sanitizePackageSegment(fallbackSlug, "myapp")}`;
}

function extractAppDetailsFromPrompt(prompt, matchedTemplate = null) {
  const raw = String(prompt || "");
  let explicitPkg = "";
  const pkgMatch = raw.match(/\b((?:com|org|net|io|app|gr|in|co|me)\.[a-z][a-z0-9_]*(?:\.[a-z][a-z0-9_]*){1,4})\b/i);
  if (pkgMatch) {
    explicitPkg = pkgMatch[1].toLowerCase();
  }

  let explicitName = "";
  const namePatterns = [
    /(?:app\s*name|named|called|title|naam)\s*(?:is|=|:|rakho|rakhna|hoga)?\s*["']([^"'\n]{2,40})["']/i,
    /(?:app\s*name|named|called|naam)\s*(?:is|=|:)?\s*([a-zA-Z0-9][a-zA-Z0-9 _-]{1,30}?)(?=\s+(?:and|with|package|pkg|com\.|for|aur|banado|banao|$))/i,
  ];
  for (const re of namePatterns) {
    const m = raw.match(re);
    if (m && m[1] && m[1].trim().length >= 2) {
      explicitName = m[1].trim().slice(0, 40);
      break;
    }
  }

  const baseName =
    explicitName ||
    (matchedTemplate ? matchedTemplate.name : "") ||
    (() => {
      const cleaned = raw
        .replace(/\b(create|make|build|generate|an?|the|app|android|apk|please|for\s+me|using|with|template|banao|banana|hai|karo|bhai)\b/gi, " ")
        .replace(/[^a-zA-Z0-9 ]+/g, " ")
        .replace(/\s+/g, " ")
        .trim();
      if (!cleaned) return "Buildx App";
      return cleaned
        .split(" ")
        .slice(0, 3)
        .map((w) => w.charAt(0).toUpperCase() + w.slice(1).toLowerCase())
        .join(" ");
    })();

  const cleanAppName = baseName.slice(0, 40) || "Buildx App";
  const slug = sanitizePackageSegment(cleanAppName, matchedTemplate?.slug || "app");
  const cleanPkg = explicitPkg ? sanitizePackageName(explicitPkg, slug) : `com.buildx.${slug}`;
  return { appName: cleanAppName, packageName: cleanPkg };
}

function getAllMergedTemplates() {
  const customList = Array.isArray(store.templates) ? store.templates : [];
  const disabledSet = new Set(Array.isArray(store.disabledSeedIds) ? store.disabledSeedIds : []);
  const byId = new Map();
  const bySlug = new Set();
  const merged = [];

  for (const t of customList) {
    if (!t || !t.id) continue;
    byId.set(t.id, t);
    if (t.slug) bySlug.add(String(t.slug).toLowerCase());
    merged.push(t);
  }
  for (const s of SEED_TEMPLATES) {
    if (!s || !s.id) continue;
    if (byId.has(s.id) || (s.slug && bySlug.has(String(s.slug).toLowerCase()))) continue;
    const isEnabled = s.enabled !== false && !disabledSet.has(s.id);
    merged.push({ ...s, enabled: isEnabled });
  }
  return merged;
}

function getEnabledTemplates() {
  return getAllMergedTemplates().filter((t) => t && t.enabled !== false && t.zipBase64);
}

function extractTemplateIndexHtml(tpl) {
  if (!tpl || !tpl.zipBase64) return "";
  try {
    const parsed = parseZipArchive(Buffer.from(tpl.zipBase64, "base64"));
    const indexEntry =
      parsed.files.find((f) => String(f.path || "").toLowerCase() === "index.html") ||
      parsed.files.find((f) => String(f.path || "").toLowerCase().endsWith(".html"));
    return indexEntry ? indexEntry.buffer.toString("utf8") : "";
  } catch {
    return "";
  }
}

function detectCustomizationIntent(prompt, hasCurrentHtml = false) {
  if (hasCurrentHtml) return true;
  const p = String(prompt || "").toLowerCase();
  if (!p) return false;
  return /\b(edit|modify|customize|customise|change|update|improve|add|remove|dark\s*mode|dark\s*theme|light\s*theme|theme|color|colour|font|layout|style|hindi|rename|feature|history|chart|save|export|fix|bug|better|redesign|upgrade)\b/.test(
    p
  );
}

function rankTemplatesForPrompt(prompt, limit = 15) {
  const templates = getEnabledTemplates();
  const lowerPrompt = String(prompt || "").toLowerCase();
  const normalizedPrompt = lowerPrompt.replace(/[^a-z0-9]+/g, " ").trim();
  const promptTokens = new Set(normalizedPrompt.split(/\s+/).filter((w) => w.length >= 2));

  const scored = [];
  for (const t of templates) {
    let score = 0;
    const nameLower = String(t.name || "").toLowerCase().trim();
    const slugLower = String(t.slug || "").toLowerCase().trim();
    const slugPhrase = slugLower.replace(/-/g, " ").trim();
    const slugWords = slugLower.split("-").filter((w) => w.length >= 2);
    const keywords = Array.isArray(t.keywords) ? t.keywords : [];
    const descWords = String(t.description || "")
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, " ")
      .split(/\s+/)
      .filter((w) => w.length >= 3);

    if (nameLower && lowerPrompt.includes(nameLower)) score += 130;
    if (slugPhrase && normalizedPrompt.includes(slugPhrase)) score += 120;

    for (const kw of keywords) {
      const k = String(kw || "").toLowerCase().trim();
      if (!k) continue;
      if (lowerPrompt.includes(k)) {
        score += k.length >= 5 ? 72 : 52;
      } else if (promptTokens.has(k)) {
        score += 58;
      }
    }
    let slugWordHits = 0;
    for (const sw of slugWords) {
      if (promptTokens.has(sw)) {
        score += 32;
        slugWordHits += 1;
      }
    }
    if (slugWords.length > 0 && slugWordHits === slugWords.length) {
      score += 45;
    }
    for (const dw of descWords) {
      if (promptTokens.has(dw)) score += 10;
    }
    if (score > 0) scored.push({ tpl: t, score });
  }
  scored.sort((a, b) => b.score - a.score);
  return scored.slice(0, limit);
}

function scoreTemplateMatch(prompt, currentHtml = "", selectedTemplateId = "") {
  const templates = getEnabledTemplates();
  const detailsDefault = extractAppDetailsFromPrompt(prompt, null);
  const lowerPrompt = String(prompt || "").toLowerCase();
  const wantsFromScratch = /\b(from\s+scratch|without\s+template|no\s+template|custom\s+html)\b/.test(lowerPrompt);
  const hasCurrentHtml = typeof currentHtml === "string" && currentHtml.trim().length > 40;
  const wantsEdit = detectCustomizationIntent(prompt, hasCurrentHtml);

  if (selectedTemplateId) {
    const directTpl = templates.find((t) => t.id === selectedTemplateId || t.slug === selectedTemplateId);
    if (directTpl) {
      const details = extractAppDetailsFromPrompt(prompt, directTpl);
      return {
        matched: true,
        score: 200,
        wantsEdit: true,
        templateId: directTpl.id,
        templateName: directTpl.name,
        description: directTpl.description || "",
        permissions: Array.isArray(directTpl.permissions) ? directTpl.permissions : [],
        fileCount: Number(directTpl.fileCount) || 1,
        suggestedAppName: details.appName,
        suggestedPackageName: details.packageName,
        keywords: Array.isArray(directTpl.keywords) ? directTpl.keywords : [],
      };
    }
  }

  if (templates.length === 0 || wantsFromScratch) {
    return {
      matched: false,
      score: 0,
      wantsEdit,
      templateId: "",
      templateName: "",
      description: "",
      permissions: [],
      fileCount: 0,
      suggestedAppName: detailsDefault.appName,
      suggestedPackageName: detailsDefault.packageName,
      keywords: [],
    };
  }

  const ranked = rankTemplatesForPrompt(prompt, 1);
  const best = ranked[0]?.tpl || null;
  const bestScore = ranked[0]?.score || 0;

  if (best && bestScore >= 32) {
    const details = extractAppDetailsFromPrompt(prompt, best);
    return {
      matched: true,
      score: bestScore,
      wantsEdit,
      templateId: best.id,
      templateName: best.name,
      description: best.description || "",
      permissions: Array.isArray(best.permissions) ? best.permissions : [],
      fileCount: Number(best.fileCount) || 1,
      suggestedAppName: details.appName,
      suggestedPackageName: details.packageName,
      keywords: Array.isArray(best.keywords) ? best.keywords : [],
    };
  }

  return {
    matched: false,
    score: bestScore,
    wantsEdit,
    templateId: "",
    templateName: "",
    description: "",
    permissions: [],
    fileCount: 0,
    suggestedAppName: detailsDefault.appName,
    suggestedPackageName: detailsDefault.packageName,
    keywords: [],
  };
}

function escapeHtml(str) {
  return String(str || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function customizeTemplateIndexHtml(htmlBuffer, appName, packageName) {
  let html = htmlBuffer.toString("utf8");
  const safeName = String(appName || "").trim();
  const safePkg = String(packageName || "").trim();
  if (safeName) {
    html = html.replace(/\{\{\s*APP_NAME\s*\}\}/gi, escapeHtml(safeName));
    if (/<title>[\s\S]*?<\/title>/i.test(html)) {
      html = html.replace(/<title>[\s\S]*?<\/title>/i, `<title>${escapeHtml(safeName)}</title>`);
    }
  }
  if (safePkg) {
    html = html.replace(/\{\{\s*PACKAGE_NAME\s*\}\}/gi, escapeHtml(safePkg));
  }
  return Buffer.from(html, "utf8");
}

function sanitizeTemplateForPublic(t) {
  return {
    id: t.id,
    name: t.name,
    slug: t.slug || slugifyTemplateName(t.name),
    description: t.description || "",
    keywords: Array.isArray(t.keywords) ? t.keywords : [],
    permissions: Array.isArray(t.permissions) ? t.permissions : [],
    fileName: t.fileName || "template.zip",
    fileCount: Number(t.fileCount) || 1,
    totalBytes: Number(t.totalBytes) || 0,
    enabled: t.enabled !== false,
    createdAt: t.createdAt || null,
    updatedAt: t.updatedAt || null,
  };
}

// --- Public Routes ---
// Ultra-lightweight wake/keep-alive endpoint (for UptimeRobot / cron-job.org every 10 min)
app.get("/ping", (_req, res) => {
  res.set("Cache-Control", "no-store").status(200).type("text/plain").send("ok");
});

app.get("/health", (_req, res) => {
  res.json({
    ok: true,
    service: "ai-api-hub",
    uptimeSec: Math.round(process.uptime()),
    firebaseConfigured: Boolean(FIREBASE_PROJECT_ID),
    adminConfigured: Boolean(ADMIN_PASSWORD),
    serverEpochMs: Date.now(),
  });
});

function setPortalSecurityHeaders(res) {
  res.set("Cache-Control", "no-store, no-cache, must-revalidate, proxy-revalidate");
  res.set("Pragma", "no-cache");
  res.set("Expires", "0");
  res.set(
    "Content-Security-Policy",
    [
      "default-src 'self'",
      "script-src 'self' https://www.gstatic.com https://apis.google.com",
      "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com",
      "font-src 'self' data: https://fonts.gstatic.com",
      "img-src 'self' data: blob: https:",
      "media-src 'self' blob: data:",
      "connect-src 'self' https://*.googleapis.com https://apis.google.com https://accounts.google.com https://*.firebaseio.com https://*.firebaseapp.com https://identitytoolkit.googleapis.com https://securetoken.googleapis.com https://www.gstatic.com",
      "frame-src 'self' https://*.firebaseapp.com https://accounts.google.com",
      "object-src 'none'",
      "base-uri 'self'",
      "frame-ancestors 'none'",
    ].join("; ")
  );
  // Needed so Firebase Google Sign-In popup can communicate back
  res.set("Cross-Origin-Opener-Policy", "same-origin-allow-popups");
}

function getApkFileStatus() {
  const publicDir = path.join(__dirname, "public");
  const primaryApk = path.join(publicDir, "Anaya-AI.apk");
  try {
    if (fs.existsSync(primaryApk)) {
      const st = fs.statSync(primaryApk);
      if (st.isFile() && st.size > 1000) {
        return { bundled: true, path: primaryApk, parts: null, sizeBytes: st.size };
      }
    }
  } catch {
    // ignore
  }
  try {
    if (fs.existsSync(publicDir)) {
      const partFiles = fs
        .readdirSync(publicDir)
        .filter((name) => /^Anaya-AI\.apk\.part\d+$/i.test(name))
        .sort((a, b) => {
          const na = Number(a.replace(/^.*\.part/i, "")) || 0;
          const nb = Number(b.replace(/^.*\.part/i, "")) || 0;
          return na - nb;
        })
        .map((name) => path.join(publicDir, name));
      if (partFiles.length > 0) {
        let totalSize = 0;
        let allValid = true;
        for (const p of partFiles) {
          const st = fs.statSync(p);
          if (!st.isFile() || st.size <= 0) {
            allValid = false;
            break;
          }
          totalSize += st.size;
        }
        if (allValid && totalSize > 1000) {
          return { bundled: true, path: null, parts: partFiles, sizeBytes: totalSize };
        }
      }
    }
  } catch {
    // ignore
  }
  const fallbacks = [
    path.resolve(__dirname, "..", "app", "build", "outputs", "apk", "debug", "app-debug.apk"),
    path.resolve(__dirname, "..", ".build-outputs", "app-debug.apk"),
  ];
  for (const candidate of fallbacks) {
    try {
      if (fs.existsSync(candidate)) {
        const st = fs.statSync(candidate);
        if (st.isFile() && st.size > 1000) {
          return { bundled: true, path: candidate, parts: null, sizeBytes: st.size };
        }
      }
    } catch {
      // ignore
    }
  }
  return { bundled: false, path: primaryApk, parts: null, sizeBytes: 0 };
}

app.get("/", (_req, res) => {
  setPortalSecurityHeaders(res);
  res.sendFile(path.join(__dirname, "public", "index.html"));
});

app.get("/download", (_req, res) => {
  setPortalSecurityHeaders(res);
  res.sendFile(path.join(__dirname, "public", "download.html"));
});

app.get("/portal.js", (_req, res) => {
  res.set("Content-Type", "application/javascript; charset=utf-8");
  res.set("Cache-Control", "no-store, no-cache, must-revalidate, proxy-revalidate");
  res.set("Pragma", "no-cache");
  res.set("Expires", "0");
  res.sendFile(path.join(__dirname, "public", "portal.js"));
});

app.get("/download.js", (_req, res) => {
  res.set("Content-Type", "application/javascript; charset=utf-8");
  res.set("Cache-Control", "no-store, no-cache, must-revalidate, proxy-revalidate");
  res.set("Pragma", "no-cache");
  res.set("Expires", "0");
  res.sendFile(path.join(__dirname, "public", "download.js"));
});

app.get("/favicon.ico", (_req, res) => {
  res.status(204).end();
});

app.get("/download/apk", (req, res) => {
  const fileStatus = getApkFileStatus();
  if (fileStatus.bundled) {
    const ver = String(store.settings.appVersion || DEFAULT_APP_VERSION).replace(/[^a-zA-Z0-9._-]/g, "");
    res.setHeader("Cache-Control", "no-store, no-cache, must-revalidate, proxy-revalidate");
    res.setHeader("Content-Disposition", `attachment; filename="Anaya-AI-v${ver || "2.0"}.apk"`);
    res.setHeader("Content-Type", "application/vnd.android.package-archive");
    if (fileStatus.sizeBytes > 0) {
      res.setHeader("Content-Length", String(fileStatus.sizeBytes));
    }
    if (req.method === "HEAD") {
      return res.status(200).end();
    }
    if (Array.isArray(fileStatus.parts) && fileStatus.parts.length > 0) {
      const parts = fileStatus.parts.slice();
      let idx = 0;
      let activeStream = null;
      let aborted = false;
      res.on("close", () => {
        aborted = true;
        if (activeStream) {
          activeStream.destroy();
          activeStream = null;
        }
      });
      const pumpNext = () => {
        if (aborted || res.writableEnded) return;
        if (idx >= parts.length) {
          res.end();
          return;
        }
        const stream = fs.createReadStream(parts[idx++]);
        activeStream = stream;
        stream.on("error", (err) => {
          console.error("[APK Stream] error:", err && err.message ? err.message : err);
          if (!res.headersSent) {
            res.status(500).end("APK stream error");
          } else if (!res.writableEnded) {
            res.destroy(err);
          }
        });
        stream.on("end", () => {
          activeStream = null;
          pumpNext();
        });
        stream.pipe(res, { end: false });
      };
      pumpNext();
      return;
    }
    return res.sendFile(fileStatus.path);
  }
  const externalUrl = String(store.settings.apkDownloadUrl || DEFAULT_APK_DOWNLOAD_URL || "").trim();
  if (/^https:\/\//i.test(externalUrl)) {
    return res.redirect(302, externalUrl);
  }
  return res.redirect(302, "/download?status=soon");
});

app.get("/api/web-config", (req, res) => {
  const proto = String(req.headers["x-forwarded-proto"] || req.protocol || "https").split(",")[0].trim();
  const host = String(req.headers["x-forwarded-host"] || req.headers.host || "").split(",")[0].trim();
  const originUrl = host ? `${proto}://${host}` : DEFAULT_PUBLIC_BASE_URL;
  const offer = getOfferSnapshot();
  const apkStatus = getApkFileStatus();
  const externalApk = String(store.settings.apkDownloadUrl || DEFAULT_APK_DOWNLOAD_URL || "").trim();
  res.set("Cache-Control", "no-store").json({
    ok: true,
    appName: "Anaya AI",
    poweredBy: "EKOAHAM Cloud",
    appVersion: String(store.settings.appVersion || DEFAULT_APP_VERSION),
    baseUrl: `${originUrl}/v1`,
    chatEndpoint: `${originUrl}/v1/chat/completions`,
    imageEndpoint: `${originUrl}/v1/images/generations`,
    voiceEndpoint: `${originUrl}/v1/audio/speech`,
    voicesEndpoint: `${originUrl}/v1/audio/voices`,
    modelsEndpoint: `${originUrl}/v1/models`,
    models: ["ai-api-hub", "ai-api-hub-image", "ai-api-hub-voice"],
    websiteUrl: originUrl,
    downloadPageUrl: `${originUrl}/download`,
    apkAvailable: apkStatus.bundled || /^https:\/\//i.test(externalApk),
    apkSizeBytes: apkStatus.sizeBytes || 0,
    apkDownloadEndpoint: `${originUrl}/download/apk`,
    supportBotUrl: String(store.settings.supportBotUrl || DEFAULT_SUPPORT_BOT_URL),
    telegramGroupUrl: String(store.settings.telegramGroupUrl || DEFAULT_TELEGRAM_GROUP_URL),
    telegramChannelUrl: String(store.settings.telegramChannelUrl || DEFAULT_TELEGRAM_CHANNEL_URL),
    telegramGroupBonus: Number(store.settings.telegramGroupBonus ?? DEFAULT_TELEGRAM_GROUP_BONUS),
    telegramChannelBonus: Number(store.settings.telegramChannelBonus ?? DEFAULT_TELEGRAM_CHANNEL_BONUS),
    inviteBonusTokens: Number(store.settings.inviteBonusTokens ?? DEFAULT_INVITE_BONUS_TOKENS),
    offerActive: offer.offerActive,
    offerLabel: offer.offerLabel,
    offerEndsAt: offer.offerEndsAt,
    maintenanceMode: Boolean(store.settings.maintenanceMode),
    imgGenEnabled: getImgGenSettings().enabled,
    watermarkCropEnabled: getImgGenSettings().watermarkCropPercent > 0,
    onlineVoicesCount: ONLINE_TTS_VOICES.length,
    firebase: PUBLIC_FIREBASE_WEB_CONFIG,
    serverEpochMs: Date.now(),
  });
});

app.get("/admin", (_req, res) => {
  res.set("Cache-Control", "no-store, no-cache, must-revalidate, proxy-revalidate");
  res.set("Pragma", "no-cache");
  res.set("Expires", "0");
  res.sendFile(path.join(__dirname, "public", "admin.html"));
});

app.get("/api/config", (_req, res) => {
  const latestNotif = Array.isArray(store.notifications) && store.notifications.length > 0 ? store.notifications[0] : null;
  const offer = getOfferSnapshot();
  res.set("Cache-Control", "no-store").json({
    appName: "Anaya AI",
    poweredBy: "EKOAHAM Cloud",
    appVersion: String(store.settings.appVersion || DEFAULT_APP_VERSION),
    dailyLimit: Math.max(1, Math.min(100000, Number(store.settings.dailyLimit) || DEFAULT_DAILY_TOKENS)),
    unlimited: offer.offerActive,
    quotaUnit: "tokens",
    maxPromptChars: Number(store.settings.maxPromptChars) || 4000,
    maintenanceMode: Boolean(store.settings.maintenanceMode),
    announcementEnabled: Boolean(store.settings.announcementEnabled),
    announcementText: store.settings.announcementEnabled ? String(store.settings.announcementText || "").trim() : "",
    enforceOneAccountPerDevice: store.settings.enforceOneAccountPerDevice !== false,
    latestNotificationId: latestNotif ? String(latestNotif.id || "") : "",
    notificationCount: Array.isArray(store.notifications) ? store.notifications.length : 0,
    busyMessage: store.settings.busyMessage || DEFAULT_BUSY_MESSAGE,
    templatesCount: getEnabledTemplates().length,
    maxAppsPerUser: getMaxAppsPerUser(),
    models: ["ai-api-hub", "ai-api-hub-image", "ai-api-hub-voice"],
    imgGenEnabled: getImgGenSettings().enabled,
    imgGenLimitPerAccount: getImgGenSettings().limitPerAccount,
    imgGenQuotaMode: getImgGenSettings().quotaMode,
    imgGenReady: getReadyImgGenProviders().length > 0,
    offerActive: offer.offerActive,
    offerLabel: offer.offerLabel,
    offerEndsAt: offer.offerEndsAt,
    inviteBonusTokens: Number(store.settings.inviteBonusTokens ?? DEFAULT_INVITE_BONUS_TOKENS),
    telegramGroupUrl: String(store.settings.telegramGroupUrl || DEFAULT_TELEGRAM_GROUP_URL),
    telegramChannelUrl: String(store.settings.telegramChannelUrl || DEFAULT_TELEGRAM_CHANNEL_URL),
    supportBotUrl: String(store.settings.supportBotUrl || DEFAULT_SUPPORT_BOT_URL),
    apkDownloadUrl: String(store.settings.apkDownloadUrl || DEFAULT_APK_DOWNLOAD_URL),
    telegramGroupBonus: Number(store.settings.telegramGroupBonus ?? DEFAULT_TELEGRAM_GROUP_BONUS),
    telegramChannelBonus: Number(store.settings.telegramChannelBonus ?? DEFAULT_TELEGRAM_CHANNEL_BONUS),
    onlineVoicesCount: ONLINE_TTS_VOICES.length,
    serverEpochMs: Date.now(),
    resetsAtUtc: nextUtcMidnightIso(),
  });
});

// --- Public Templates Catalog & Authenticated Bundle Extraction ---
app.get("/api/templates", (_req, res) => {
  const list = getEnabledTemplates().map(sanitizeTemplateForPublic);
  res.set("Cache-Control", "no-store").json({
    ok: true,
    templates: list,
    serverEpochMs: Date.now(),
  });
});

app.get("/api/templates/:id/bundle", requireFirebaseUser, (req, res) => {
  const authUser = req.firebaseUser;
  const userRecord = getOrCreateUser(authUser);
  if (userRecord.banned) {
    return res.status(403).json({ error: "Your account has been restricted.", code: "BANNED" });
  }
  const tpl = getEnabledTemplates().find((t) => t.id === req.params.id);
  if (!tpl) {
    return res.status(404).json({ error: "Template not found or disabled." });
  }
  try {
    const zipBuffer = Buffer.from(tpl.zipBase64, "base64");
    const parsed = parseZipArchive(zipBuffer);
    const customAppName = String(req.query.appName || "").trim().slice(0, 40) || tpl.name;
    const customPackageName = sanitizePackageName(req.query.packageName, tpl.slug || tpl.name);

    const outFiles = parsed.files.map((f) => {
      const buf =
        f.path === "index.html"
          ? customizeTemplateIndexHtml(f.buffer, customAppName, customPackageName)
          : f.buffer;
      return {
        path: f.path,
        sizeBytes: buf.length,
        isText: f.isText,
        contentBase64: buf.toString("base64"),
      };
    });

    return res.set("Cache-Control", "no-store").json({
      ok: true,
      template: {
        ...sanitizeTemplateForPublic(tpl),
        appName: customAppName,
        packageName: customPackageName,
        files: outFiles,
      },
    });
  } catch (err) {
    return res.status(500).json({ error: `Could not extract template bundle: ${err.message}` });
  }
});

// --- Multi-Project App Quota Status, Claim & Delete Routes ---
app.get("/api/apps/status", requireFirebaseUser, (req, res) => {
  const authUser = req.firebaseUser;
  const userRecord = getOrCreateUser(authUser);
  if (userRecord.banned) {
    return res.status(403).json({ error: "Your account has been restricted.", code: "BANNED" });
  }
  const deviceBind = checkAndBindDevice(authUser, userRecord, req.headers["x-device-id"]);
  if (!deviceBind.ok) {
    return res.status(403).json({
      error: deviceBind.error,
      code: deviceBind.code,
      boundEmailMasked: deviceBind.boundEmailMasked,
    });
  }
  const builtApps = normalizeUserBuiltApps(userRecord);
  const appsBuiltCount = builtApps.length;
  const maxAppsPerUser = getMaxAppsPerUser();
  return res.set("Cache-Control", "no-store").json({
    ok: true,
    appsBuiltCount,
    maxAppsPerUser,
    canBuildNewApp: appsBuiltCount < maxAppsPerUser,
    builtApp: builtApps[0] || null,
    builtApps,
    serverEpochMs: Date.now(),
  });
});

app.post("/api/apps/claim", requireFirebaseUser, (req, res) => {
  const authUser = req.firebaseUser;
  const userRecord = getOrCreateUser(authUser);
  if (userRecord.banned) {
    return res.status(403).json({ error: "Your account has been restricted.", code: "BANNED" });
  }
  const deviceBind = checkAndBindDevice(authUser, userRecord, req.headers["x-device-id"]);
  if (!deviceBind.ok) {
    return res.status(403).json({
      error: deviceBind.error,
      code: deviceBind.code,
      boundEmailMasked: deviceBind.boundEmailMasked,
    });
  }

  const body = req.body || {};
  const cleanAppName = String(body.appName || "").trim().slice(0, 48);
  if (!cleanAppName) {
    return res.status(400).json({ error: "App name is required." });
  }
  const cleanPkg = sanitizePackageName(body.packageName, cleanAppName);
  const templateId = String(body.templateId || "").trim().slice(0, 80);
  const templateName = String(body.templateName || "").trim().slice(0, 80);
  const permissions = sanitizeAndroidPermissions(body.permissions);
  const versionName = String(body.versionName || "1.0.0").trim().slice(0, 20) || "1.0.0";
  const themeColorHex = /^#[0-9a-fA-F]{6}$/.test(String(body.themeColorHex || "").trim())
    ? String(body.themeColorHex).trim().toUpperCase()
    : "#2563EB";
  const htmlContent = typeof body.html === "string" ? body.html.slice(0, 350_000) : "";
  const extraFiles = sanitizeProjectFilesMap(body.files);
  const orientation = ["portrait", "landscape", "auto"].includes(String(body.orientation || "").toLowerCase())
    ? String(body.orientation).toLowerCase()
    : "portrait";
  const fullscreen = Boolean(body.fullscreen);
  const splashEnabled = body.splashEnabled !== false;
  const splashSubtitle = String(body.splashSubtitle || "Powered by Buildx").trim().slice(0, 60);

  const builtApps = normalizeUserBuiltApps(userRecord);
  const maxAppsPerUser = getMaxAppsPerUser();
  const existingIdx = builtApps.findIndex(
    (a) => String(a.packageName || "").toLowerCase() === cleanPkg.toLowerCase()
  );

  if (existingIdx !== -1) {
    const target = builtApps[existingIdx];
    target.appName = cleanAppName;
    target.packageName = cleanPkg;
    if (templateId) target.templateId = templateId;
    if (templateName) target.templateName = templateName;
    target.versionName = versionName;
    target.themeColorHex = themeColorHex;
    target.orientation = orientation;
    target.fullscreen = fullscreen;
    target.splashEnabled = splashEnabled;
    target.splashSubtitle = splashSubtitle;
    if (permissions.length > 0) target.permissions = permissions;
    if (htmlContent) target.html = htmlContent;
    if (Object.keys(extraFiles).length > 0) target.files = extraFiles;
    target.lastBuiltAt = new Date().toISOString();
    target.rebuildCount = (Number(target.rebuildCount) || 1) + 1;
    // Move updated project to top of list for quick Studio access
    if (existingIdx > 0) {
      builtApps.splice(existingIdx, 1);
      builtApps.unshift(target);
    }
    normalizeUserBuiltApps(userRecord);
    saveStoreImmediate(store);
    return res.json({
      ok: true,
      isRebuild: true,
      appsBuiltCount: builtApps.length,
      maxAppsPerUser,
      canBuildNewApp: builtApps.length < maxAppsPerUser,
      builtApp: builtApps[0] || null,
      builtApps,
      serverEpochMs: Date.now(),
    });
  }

  if (builtApps.length >= maxAppsPerUser) {
    return res.status(403).json({
      error: `Project limit reached: each account can create up to ${maxAppsPerUser} apps. Rebuild an existing app or delete a slot to create a new one.`,
      code: "APP_LIMIT_REACHED",
      appsBuiltCount: builtApps.length,
      maxAppsPerUser,
      canBuildNewApp: false,
      builtApp: builtApps[0] || null,
      builtApps,
    });
  }

  const nowIso = new Date().toISOString();
  const createdApp = {
    appName: cleanAppName,
    packageName: cleanPkg,
    templateId,
    templateName,
    permissions,
    versionName,
    themeColorHex,
    html: htmlContent,
    files: extraFiles,
    orientation,
    fullscreen,
    splashEnabled,
    splashSubtitle,
    builtAt: nowIso,
    lastBuiltAt: nowIso,
    rebuildCount: 1,
  };
  builtApps.unshift(createdApp);
  normalizeUserBuiltApps(userRecord);
  saveStoreImmediate(store);
  return res.json({
    ok: true,
    isRebuild: false,
    appsBuiltCount: builtApps.length,
    maxAppsPerUser,
    canBuildNewApp: builtApps.length < maxAppsPerUser,
    builtApp: createdApp,
    builtApps,
    serverEpochMs: Date.now(),
  });
});

app.post("/api/apps/delete", requireFirebaseUser, (req, res) => {
  const authUser = req.firebaseUser;
  const userRecord = getOrCreateUser(authUser);
  if (userRecord.banned) {
    return res.status(403).json({ error: "Your account has been restricted.", code: "BANNED" });
  }
  const deviceBind = checkAndBindDevice(authUser, userRecord, req.headers["x-device-id"]);
  if (!deviceBind.ok) {
    return res.status(403).json({
      error: deviceBind.error,
      code: deviceBind.code,
      boundEmailMasked: deviceBind.boundEmailMasked,
    });
  }
  const pkg = String(req.body?.packageName || "").trim().toLowerCase();
  const builtApps = normalizeUserBuiltApps(userRecord);
  const idx = builtApps.findIndex((a) => String(a.packageName || "").toLowerCase() === pkg);
  if (idx === -1) {
    return res.status(404).json({ error: "Project not found in your account." });
  }
  builtApps.splice(idx, 1);
  normalizeUserBuiltApps(userRecord);
  saveStoreImmediate(store);
  const maxAppsPerUser = getMaxAppsPerUser();
  return res.json({
    ok: true,
    appsBuiltCount: builtApps.length,
    maxAppsPerUser,
    canBuildNewApp: builtApps.length < maxAppsPerUser,
    builtApp: builtApps[0] || null,
    builtApps,
    serverEpochMs: Date.now(),
  });
});

// --- Public Live Broadcast Notifications (pull-synced by Android app) ---
app.get("/api/notifications", (_req, res) => {
  const list = (Array.isArray(store.notifications) ? store.notifications : [])
    .slice(0, 30)
    .map(sanitizeNotificationForPublic)
    .filter(Boolean);
  res.set("Cache-Control", "no-store").json({
    notifications: list,
    announcementEnabled: Boolean(store.settings.announcementEnabled),
    announcementText: store.settings.announcementEnabled ? String(store.settings.announcementText || "").trim() : "",
    serverEpochMs: Date.now(),
  });
});

// --- One Gmail Account Per Device Verification (Firebase Google Auth Verified) ---
app.post("/api/auth/bind-device", requireFirebaseUser, (req, res) => {
  const authUser = req.firebaseUser;
  const deviceId = sanitizeDeviceId(req.headers["x-device-id"] || req.body?.deviceId || "");
  if (!deviceId) {
    return res.status(400).json({ error: "Missing valid device identifier.", code: "INVALID_DEVICE" });
  }
  const userRecord = getOrCreateUser(authUser);
  if (userRecord.banned) {
    return res.status(403).json({ error: "Your account has been restricted.", code: "BANNED" });
  }
  const bind = checkAndBindDevice(authUser, userRecord, deviceId);
  if (!bind.ok) {
    return res.status(403).json({
      error: bind.error,
      code: bind.code,
      boundEmailMasked: bind.boundEmailMasked,
    });
  }
  saveStoreImmediate(store);
  const dailyLimit = Math.max(1, Math.min(5000, Number(store.settings.dailyLimit) || 40));
  const builtApps = normalizeUserBuiltApps(userRecord);
  const maxAppsPerUser = getMaxAppsPerUser();
  return res.json({
    ok: true,
    deviceId: bind.deviceId,
    enforceOneAccountPerDevice: store.settings.enforceOneAccountPerDevice !== false,
    dailyLimit,
    quotaUnit: "tokens",
    usedToday: getTodayUsage(userRecord),
    appsBuiltCount: builtApps.length,
    maxAppsPerUser,
    canBuildNewApp: builtApps.length < maxAppsPerUser,
    builtApp: builtApps[0] || null,
    builtApps,
    serverEpochMs: Date.now(),
  });
});

// --- AI Image Generator Status & Generation (Firebase Google Auth Verified) ---
app.get("/api/image-gen/status", requireFirebaseUser, (req, res) => {
  const authUser = req.firebaseUser;
  const userRecord = getOrCreateUser(authUser);
  if (userRecord.banned) {
    return res.status(403).json({ error: "Your account has been restricted.", code: "BANNED" });
  }
  const deviceBind = checkAndBindDevice(authUser, userRecord, req.headers["x-device-id"]);
  if (!deviceBind.ok) {
    return res.status(403).json({
      error: deviceBind.error,
      code: deviceBind.code,
      boundEmailMasked: deviceBind.boundEmailMasked,
    });
  }
  const cfg = getImgGenSettings();
  const usage = getImgGenUsage(userRecord);
  return res.set("Cache-Control", "no-store").json({
    ok: true,
    enabled: cfg.enabled,
    ready: getReadyImgGenProviders().length > 0,
    maxPromptChars: cfg.maxPromptChars,
    ...usage,
    resetsAtUtc: cfg.quotaMode === "daily" ? nextUtcMidnightIso() : null,
    serverEpochMs: Date.now(),
  });
});

app.post("/api/image-gen", requireFirebaseUser, async (req, res) => {
  const authUser = req.firebaseUser;
  const cfg = getImgGenSettings();
  if (!cfg.enabled) {
    return res.status(503).json({
      ok: false,
      code: "IMG_GEN_DISABLED",
      error: "AI Image Generator is temporarily paused.",
    });
  }
  if (!checkImgGenBurstRateLimit(authUser.uid)) {
    return res.status(429).json({
      ok: false,
      code: "RATE_LIMIT",
      error: "Please wait a few seconds before generating another image.",
    });
  }
  const userRecord = getOrCreateUser(authUser);
  if (userRecord.banned) {
    return res.status(403).json({ ok: false, code: "BANNED", error: "Your account has been restricted." });
  }
  const deviceBind = checkAndBindDevice(authUser, userRecord, req.headers["x-device-id"]);
  if (!deviceBind.ok) {
    return res.status(403).json({
      ok: false,
      code: deviceBind.code,
      boundEmailMasked: deviceBind.boundEmailMasked,
      error: deviceBind.error,
    });
  }

  const offerActive = isFreeUnlimitedOfferActive();
  const usageBefore = getImgGenUsage(userRecord);
  if (!offerActive && usageBefore.used >= cfg.limitPerAccount) {
    return res.status(429).json({
      ok: false,
      code: "IMG_GEN_LIMIT",
      error: cfg.quotaMode === "lifetime"
        ? `You have used all ${cfg.limitPerAccount} AI images on this account.`
        : `Daily limit of ${cfg.limitPerAccount} AI images reached. Resets at UTC midnight.`,
      ...usageBefore,
      resetsAtUtc: cfg.quotaMode === "daily" ? nextUtcMidnightIso() : null,
    });
  }

  const rawPrompt = typeof req.body?.prompt === "string" ? req.body.prompt.trim() : "";
  if (rawPrompt.length < 3) {
    return res.status(400).json({ ok: false, code: "INVALID_PROMPT", error: "Please enter a descriptive prompt (min 3 characters)." });
  }
  const cleanPrompt = rawPrompt.slice(0, cfg.maxPromptChars);
  const styleKey = String(req.body?.style || "none").toLowerCase();
  const styleSuffix = IMG_STYLE_SUFFIX[styleKey] || "";
  const fullPrompt = styleSuffix ? `${cleanPrompt}, ${styleSuffix}` : cleanPrompt;
  const aspectRatio = ["1:1", "4:3", "3:4", "16:9", "9:16"].includes(String(req.body?.aspectRatio || ""))
    ? String(req.body.aspectRatio)
    : "1:1";

  const readyProviders = getReadyImgGenProviders();
  if (readyProviders.length === 0) {
    return res.status(503).json({
      ok: false,
      code: "NO_IMG_PROVIDER",
      error: "No AI image providers are currently enabled.",
      ...usageBefore,
    });
  }

  if (!store.imgGenStats) store.imgGenStats = { totalRequests: 0, totalSucceeded: 0, totalFailed: 0 };
  store.imgGenStats.totalRequests = (Number(store.imgGenStats.totalRequests) || 0) + 1;
  const reservedDateKey = reserveImgGenQuota(userRecord);

  for (const provider of readyProviders) {
    const dims = dimensionsForAspect(aspectRatio, provider.baseUrl);
    const attempt = await callImgGenProvider(provider, fullPrompt, dims);
    if (attempt.ok && attempt.buffer) {
      store.imgGenStats.totalSucceeded = (Number(store.imgGenStats.totalSucceeded) || 0) + 1;
      scheduleSave();
      const usageAfter = getImgGenUsage(userRecord);
      const isFallback = isFallbackImgProvider(provider);
      const shouldCrop = cfg.watermarkCropPercent > 0;
      const processed = shouldCrop
        ? await cropWatermarkFromBuffer(attempt.buffer, attempt.mime || "image/png", cfg.watermarkCropPercent)
        : { buffer: attempt.buffer, mime: attempt.mime || "image/png", width: dims.width, height: dims.height, cropped: false };
      return res.json({
        ok: true,
        providerName: "ai-api-hub-image",
        isFallback,
        watermarkCropped: processed.cropped,
        warningMessage: "",
        mime: processed.mime || attempt.mime || "image/png",
        aspectRatio,
        width: processed.width || dims.width,
        height: processed.height || dims.height,
        imageBase64: processed.buffer.toString("base64"),
        ...usageAfter,
        resetsAtUtc: cfg.quotaMode === "daily" ? nextUtcMidnightIso() : null,
        serverEpochMs: Date.now(),
      });
    }
  }

  refundImgGenQuota(userRecord, reservedDateKey);
  store.imgGenStats.totalFailed = (Number(store.imgGenStats.totalFailed) || 0) + 1;
  scheduleSave();
  const usageRefunded = getImgGenUsage(userRecord);
  return res.status(503).json({
    ok: false,
    code: "IMG_GEN_FAILED",
    error: "AI image servers are busy right now. Please try again in a moment.",
    ...usageRefunded,
  });
});

// --- Chat Status Route (Exact Per-Account Server Token Usage) ---
app.get("/api/chat/status", requireFirebaseUser, (req, res) => {
  const authUser = req.firebaseUser;
  const maxChars = Math.max(100, Math.min(8000, Number(store.settings.maxPromptChars) || 4000));
  const dailyLimit = Math.max(1, Math.min(100000, Number(store.settings.dailyLimit) || DEFAULT_DAILY_TOKENS));
  const userRecord = getOrCreateUser(authUser);
  if (userRecord.banned) {
    return res.status(403).json({ error: "Your account has been restricted.", code: "BANNED" });
  }
  const deviceBind = checkAndBindDevice(authUser, userRecord, req.headers["x-device-id"]);
  if (!deviceBind.ok) {
    return res.status(403).json({
      error: deviceBind.error,
      code: deviceBind.code,
      boundEmailMasked: deviceBind.boundEmailMasked,
    });
  }
  const usedToday = getTodayUsage(userRecord);
  const tokenBalance = Math.max(0, Number(userRecord.tokenBalance) || 0);
  const offer = getOfferSnapshot();
  return res.set("Cache-Control", "no-store").json({
    ok: true,
    dailyLimit,
    unlimited: offer.offerActive,
    quotaUnit: "tokens",
    maxPromptChars: maxChars,
    usedToday,
    tokenBalance,
    remainingToday: offer.offerActive ? 999999 : Math.max(0, dailyLimit - usedToday) + tokenBalance,
    offerActive: offer.offerActive,
    offerLabel: offer.offerLabel,
    offerEndsAt: offer.offerEndsAt,
    inviteCode: userRecord.inviteCode || "",
    referredByCode: userRecord.referredByCode || "",
    referralCount: Number(userRecord.referralCount) || 0,
    inviteBonusTokens: Number(store.settings.inviteBonusTokens ?? DEFAULT_INVITE_BONUS_TOKENS),
    telegramGroupUrl: String(store.settings.telegramGroupUrl || DEFAULT_TELEGRAM_GROUP_URL),
    telegramChannelUrl: String(store.settings.telegramChannelUrl || DEFAULT_TELEGRAM_CHANNEL_URL),
    telegramGroupBonus: Number(store.settings.telegramGroupBonus ?? DEFAULT_TELEGRAM_GROUP_BONUS),
    telegramChannelBonus: Number(store.settings.telegramChannelBonus ?? DEFAULT_TELEGRAM_CHANNEL_BONUS),
    claimedTelegramGroup: Boolean(userRecord.claimedTelegramGroup),
    claimedTelegramChannel: Boolean(userRecord.claimedTelegramChannel),
    resetsAtUtc: nextUtcMidnightIso(),
    serverEpochMs: Date.now(),
  });
});

function estimateRequestTokenCost({
  prompt,
  isCoderMode,
  isLowDepth,
  simpleShort,
  webSearchRequested,
  isContinuation,
  isAutoContinue,
}) {
  if (isAutoContinue) return 0;
  if (isContinuation) return 4;
  const len = String(prompt || "").trim().length;
  if (isCoderMode) {
    let cost = len > 900 ? 20 : isLowDepth ? 12 : 16;
    if (webSearchRequested) cost += 2;
    return Math.max(12, Math.min(22, cost));
  }
  let cost = len <= 120 ? 3 : len <= 500 ? 5 : len <= 1200 ? 7 : 9;
  if (webSearchRequested) {
    cost += 2;
  } else if (simpleShort && len <= 120) {
    cost = 3;
  }
  return Math.max(3, Math.min(11, cost));
}

function calculateOutputExtraTokens(replyText, { isContinuation, isAutoContinue }) {
  if (isAutoContinue) return 0;
  const len = String(replyText || "").trim().length;
  if (isContinuation) {
    return len > 2500 ? 2 : 0;
  }
  if (len > 6000) return 6;
  if (len > 3600) return 4;
  if (len > 1800) return 2;
  return 0;
}

// --- Shared Preflight Validation & Token Quota Reservation ---
function prepareChatSession(req, res) {
  const authUser = req.firebaseUser;
  const maxChars = Math.max(100, Math.min(8000, Number(store.settings.maxPromptChars) || 4000));
  const dailyLimit = Math.max(1, Math.min(100000, Number(store.settings.dailyLimit) || DEFAULT_DAILY_TOKENS));
  const busyMessage = store.settings.busyMessage || DEFAULT_BUSY_MESSAGE;

  const rawPrompt = typeof req.body?.prompt === "string" ? req.body.prompt : "";
  const prompt = rawPrompt.trim().slice(0, maxChars);
  if (!prompt) {
    res.status(400).json({ error: "Please enter a message." });
    return null;
  }
  if (store.settings.maintenanceMode) {
    res.status(503).json({ error: busyMessage, code: "MAINTENANCE" });
    return null;
  }

  const isAutoContinue = Boolean(req.body?.isAutoContinue);
  const isContinuation = Boolean(req.body?.isContinuation);
  if (!isAutoContinue && !checkShortBurstRateLimit(authUser.uid)) {
    res.status(429).json({ error: busyMessage, code: "RATE_LIMIT" });
    return null;
  }

  const userRecord = getOrCreateUser(authUser);
  if (userRecord.banned) {
    res.status(403).json({ error: "Your account has been restricted.", code: "BANNED" });
    return null;
  }

  const deviceBind = checkAndBindDevice(authUser, userRecord, req.headers["x-device-id"]);
  if (!deviceBind.ok) {
    res.status(403).json({
      error: deviceBind.error,
      code: deviceBind.code,
      boundEmailMasked: deviceBind.boundEmailMasked,
    });
    return null;
  }

  const today = utcDateKey();
  const offerActive = isFreeUnlimitedOfferActive();
  const usedBefore = getTodayUsage(userRecord);
  const walletBefore = Math.max(0, Number(userRecord.tokenBalance) || 0);
  const effectiveAvailable = Math.max(0, dailyLimit - usedBefore) + walletBefore;
  const blockedByDailyLimit = !offerActive && (isAutoContinue ? effectiveAvailable < -20 : effectiveAvailable <= 0);
  if (blockedByDailyLimit) {
    res.status(429).json({
      error: store.settings.dailyLimitMessage || DEFAULT_LIMIT_MESSAGE,
      code: "DAILY_LIMIT",
      dailyLimit,
      quotaUnit: "tokens",
      usedToday: usedBefore,
      tokenBalance: walletBefore,
      remainingToday: 0,
      resetsAtUtc: nextUtcMidnightIso(),
    });
    return null;
  }

  const modeHint = typeof req.body?.mode === "string" ? req.body.mode.trim().toLowerCase() : "general";
  const depthHint = typeof req.body?.depth === "string" ? req.body.depth.trim().toLowerCase() : "medium";
  const isCoderMode = modeHint === "coder";
  const isLowDepth = depthHint === "low";
  const simpleShort = Boolean(req.body?.simpleShort) && !isCoderMode;
  const webSearchRequested = Boolean(req.body?.webSearch);
  const webSearchHandledByClient = Boolean(req.body?.webSearchHandled);

  const estimatedCost = offerActive
    ? 0
    : estimateRequestTokenCost({
        prompt,
        isCoderMode,
        isLowDepth,
        simpleShort,
        webSearchRequested: webSearchRequested || webSearchHandledByClient,
        isContinuation,
        isAutoContinue,
      });
  const dailyRoom = Math.max(0, dailyLimit - usedBefore);
  const fromDaily = isAutoContinue || offerActive ? 0 : Math.min(estimatedCost, dailyRoom);
  const fromWallet = isAutoContinue || offerActive ? 0 : Math.min(Math.max(0, estimatedCost - fromDaily), walletBefore);
  const reservedTokens = fromDaily + fromWallet;

  userRecord.chatDateKey = today;
  userRecord.chatCountToday = usedBefore + (offerActive ? 0 : fromDaily);
  if (fromWallet > 0) userRecord.tokenBalance = Math.max(0, walletBefore - fromWallet);
  if (!isAutoContinue) {
    userRecord.totalMessages = (Number(userRecord.totalMessages) || 0) + 1;
  }
  store.stats.totalRequests = (Number(store.stats.totalRequests) || 0) + 1;
  scheduleSave();

  let chargedTokens = reservedTokens;
  let chargedWallet = fromWallet;
  let refunded = false;

  const finalizeTokensForReply = (replyText) => {
    if (offerActive || refunded || isAutoContinue || isContinuation) return chargedTokens;
    const extraNeeded = calculateOutputExtraTokens(replyText, { isContinuation, isAutoContinue });
    const roomLeft = Math.max(0, dailyLimit - (Number(userRecord.chatCountToday) || 0));
    const appliedDaily = Math.min(extraNeeded, roomLeft);
    if (appliedDaily > 0 && userRecord.chatDateKey === today) {
      userRecord.chatCountToday = (Number(userRecord.chatCountToday) || 0) + appliedDaily;
      chargedTokens += appliedDaily;
    }
    const stillNeeded = Math.max(0, extraNeeded - appliedDaily);
    if (stillNeeded > 0) {
      const curWallet = Math.max(0, Number(userRecord.tokenBalance) || 0);
      const takeWallet = Math.min(stillNeeded, curWallet);
      if (takeWallet > 0) {
        userRecord.tokenBalance = curWallet - takeWallet;
        chargedWallet += takeWallet;
        chargedTokens += takeWallet;
      }
    }
    if (extraNeeded > 0) scheduleSave();
    return chargedTokens;
  };

  const refundQuota = () => {
    if (refunded) return;
    refunded = true;
    const dailyCharged = Math.max(0, chargedTokens - chargedWallet);
    if (userRecord.chatDateKey === today && dailyCharged > 0) {
      userRecord.chatCountToday = Math.max(0, (Number(userRecord.chatCountToday) || 0) - dailyCharged);
    }
    if (chargedWallet > 0) {
      userRecord.tokenBalance = Math.max(0, Number(userRecord.tokenBalance) || 0) + chargedWallet;
    }
    if (!isAutoContinue && userRecord.totalMessages > 0) {
      userRecord.totalMessages -= 1;
    }
    chargedTokens = 0;
    chargedWallet = 0;
    scheduleSave();
  };

  const candidates = orderProvidersForExecution(store.providers, Date.now());
  if (candidates.length === 0) {
    refundQuota();
    store.stats.totalFailed = (Number(store.stats.totalFailed) || 0) + 1;
    appendLog({
      status: "failed",
      provider: "none",
      userTag: anonymizeUid(authUser.uid),
      promptLength: prompt.length,
      latencyMs: 0,
      error: "No enabled providers",
    });
    res.status(503).json({ error: busyMessage, code: "BUSY" });
    return null;
  }

  const defaultTokens = isCoderMode ? 4800 : simpleShort ? 1200 : 2800;
  const rawMaxTok = Number(req.body?.maxTokens);
  const requestedMaxTokens = Number.isFinite(rawMaxTok) && rawMaxTok > 0
    ? Math.min(8192, Math.max(256, rawMaxTok))
    : defaultTokens;

  return {
    authUser,
    userRecord,
    userTag: anonymizeUid(authUser.uid),
    prompt,
    dailyLimit,
    busyMessage,
    candidates,
    isCoderMode,
    simpleShort,
    isContinuation,
    isAutoContinue,
    requestedMaxTokens,
    webSearchRequested,
    webSearchHandledByClient,
    history: req.body?.history,
    currentHtml: typeof req.body?.currentHtml === "string" ? req.body.currentHtml.slice(0, 32_000) : "",
    selectedTemplateId: typeof req.body?.selectedTemplateId === "string" ? req.body.selectedTemplateId.trim().slice(0, 80) : "",
    get chargedTokens() {
      return chargedTokens;
    },
    finalizeTokensForReply,
    refundQuota,
  };
}

function buildChatSystemPrompt(
  _isCoderMode,
  simpleShort,
  hasSources,
  _templateMatch = null,
  _userPrompt = "",
  _currentHtml = ""
) {
  const baseSystemPrompt = store.settings.systemPrompt || DEFAULT_SYSTEM_PROMPT;
  if (hasSources) {
    return `${baseSystemPrompt}\nAnswer directly using [LIVE] web results with inline [1], [2] citations.`;
  }
  if (simpleShort) {
    return `${baseSystemPrompt}\nReply clearly, naturally, and concisely.`;
  }
  return baseSystemPrompt;
}

// --- Chat Route (Firebase Google Auth Verified, Standard JSON) ---
app.post("/api/chat", requireFirebaseUser, async (req, res) => {
  const ctx = prepareChatSession(req, res);
  if (!ctx) return;

  const templateMatch = ctx.isContinuation
    ? null
    : scoreTemplateMatch(ctx.prompt, ctx.currentHtml, ctx.selectedTemplateId);

  let serverSources = [];
  let serverSearchQuery = "";
  let enrichedPrompt = ctx.prompt;
  if (!ctx.webSearchHandledByClient && (ctx.webSearchRequested || isNewsPrompt(ctx.prompt))) {
    const searchRes = await performBackendWebSearch(ctx.prompt);
    serverSources = searchRes.sources.slice(0, 5);
    serverSearchQuery = searchRes.query;
    if (serverSources.length > 0) {
      const ctxLines = serverSources.map(
        (s) => `[${s.index}] ${s.title} (${s.domain}${s.publishedAt ? `, ${s.publishedAt}` : ""})${s.snippet ? `\n  ${s.snippet.slice(0, 130)}` : ""}`
      );
      enrichedPrompt =
        `Question: ${ctx.prompt}\n\n[LIVE ${searchRes.isNews ? "NEWS" : "WEB"} | ${new Date().toUTCString()}]\n` +
        `${ctxLines.join("\n")}\n[Cite [1],[2] inline.]`;
    }
  }

  const hasWeb = serverSources.length > 0 || ctx.webSearchHandledByClient;
  const systemPrompt = buildChatSystemPrompt(
    ctx.isCoderMode,
    ctx.simpleShort && !hasWeb,
    hasWeb,
    templateMatch,
    ctx.prompt,
    ctx.currentHtml
  );
  const messages = buildMessages(systemPrompt, ctx.history, enrichedPrompt, ctx.isCoderMode, ctx.simpleShort && !hasWeb, ctx.isContinuation);

  const startedTotal = Date.now();
  if (isIdentityQuestion(ctx.prompt)) {
    const directReply = enforceBuildxIdentity("", ctx.prompt);
    store.stats.totalSucceeded = (Number(store.stats.totalSucceeded) || 0) + 1;
    appendLog({
      status: "ok",
      provider: "identity_guard",
      userTag: ctx.userTag,
      promptLength: ctx.prompt.length,
      latencyMs: Date.now() - startedTotal,
      error: "",
    });
    return res.json({
      reply: directReply,
      templateMatch,
      tokensCharged: ctx.chargedTokens,
      quotaUnit: "tokens",
      dailyLimit: ctx.dailyLimit,
      usedToday: ctx.userRecord.chatCountToday,
      remainingToday: Math.max(0, ctx.dailyLimit - ctx.userRecord.chatCountToday),
      serverEpochMs: Date.now(),
      resetsAtUtc: nextUtcMidnightIso(),
    });
  }

  const deadlineMs = startedTotal + Math.max(MAX_CHAT_WALL_MS, 115_000);
  for (const provider of ctx.candidates) {
    const remainingMs = deadlineMs - Date.now();
    if (remainingMs < 3500) break;
    const minBudgetMs = ctx.isCoderMode ? 75_000 : 45_000;
    const attemptTimeoutMs = Math.min(Math.max(Number(provider.timeoutMs) || PROVIDER_TIMEOUT_MS, minBudgetMs), remainingMs);
    const attempt = await callProvider(provider, {
      prompt: enrichedPrompt,
      messages,
      systemPrompt,
      userTag: ctx.userTag,
      timeoutOverrideMs: attemptTimeoutMs,
      maxTokensOverride: ctx.requestedMaxTokens,
      simpleShort: ctx.simpleShort && !hasWeb,
    });
    if (attempt.ok && attempt.reply) {
      const cleanedReply = enforceBuildxIdentity(attempt.reply, ctx.prompt);
      const tokensCharged = ctx.finalizeTokensForReply(cleanedReply);
      const truncated = attempt.finishReason === "length";
      store.stats.totalSucceeded = (Number(store.stats.totalSucceeded) || 0) + 1;
      appendLog({
        status: "ok",
        provider: provider.name,
        userTag: ctx.userTag,
        promptLength: ctx.prompt.length,
        latencyMs: attempt.latencyMs,
        error: "",
      });
      return res.json({
        reply: cleanedReply,
        finishReason: attempt.finishReason || "",
        truncated,
        templateMatch,
        sources: serverSources,
        searchQuery: serverSearchQuery,
        tokensCharged,
        quotaUnit: "tokens",
        dailyLimit: ctx.dailyLimit,
        usedToday: ctx.userRecord.chatCountToday,
        remainingToday: Math.max(0, ctx.dailyLimit - ctx.userRecord.chatCountToday),
        serverEpochMs: Date.now(),
        resetsAtUtc: nextUtcMidnightIso(),
      });
    }
  }

  ctx.refundQuota();
  store.stats.totalFailed = (Number(store.stats.totalFailed) || 0) + 1;
  appendLog({
    status: "failed",
    provider: "all_failed",
    userTag: ctx.userTag,
    promptLength: ctx.prompt.length,
    latencyMs: Date.now() - startedTotal,
    error: "All enabled providers failed or were busy",
  });
  return res.status(503).json({ error: ctx.busyMessage, code: "BUSY" });
});

// --- Live SSE Streaming Chat Route (Real-Time Web Search, Thinking & Token Stream) ---
app.post("/api/chat/stream", requireFirebaseUser, async (req, res) => {
  const ctx = prepareChatSession(req, res);
  if (!ctx) return;

  res.setHeader("Content-Type", "text/event-stream; charset=utf-8");
  res.setHeader("Cache-Control", "no-cache, no-transform");
  res.setHeader("Connection", "keep-alive");
  res.setHeader("X-Accel-Buffering", "no");
  if (typeof res.flushHeaders === "function") res.flushHeaders();

  let streamFinished = false;
  let clientClosed = false;
  const clientAbortController = new AbortController();
  let heartbeatTimer = null;
  const stopHeartbeat = () => {
    if (heartbeatTimer) {
      clearInterval(heartbeatTimer);
      heartbeatTimer = null;
    }
  };
  heartbeatTimer = setInterval(() => {
    if (clientClosed || streamFinished || res.writableEnded) {
      stopHeartbeat();
      return;
    }
    try {
      res.write(`: keepalive\n\n`);
      if (typeof res.flush === "function") res.flush();
    } catch {
      clientClosed = true;
      stopHeartbeat();
    }
  }, 5000);
  res.on("close", () => {
    if (!streamFinished) {
      clientClosed = true;
      stopHeartbeat();
      clientAbortController.abort();
    }
  });

  const sendSse = (event, payloadObj) => {
    if (clientClosed || res.writableEnded) return;
    try {
      res.write(`event: ${event}\ndata: ${JSON.stringify(payloadObj)}\n\n`);
      if (typeof res.flush === "function") res.flush();
    } catch {
      clientClosed = true;
      stopHeartbeat();
    }
  };

  const startedTotal = Date.now();
  const templateMatch = ctx.isContinuation
    ? null
    : scoreTemplateMatch(ctx.prompt, ctx.currentHtml, ctx.selectedTemplateId);

  if (isIdentityQuestion(ctx.prompt)) {
    const directReply = enforceBuildxIdentity("", ctx.prompt);
    store.stats.totalSucceeded = (Number(store.stats.totalSucceeded) || 0) + 1;
    appendLog({
      status: "ok",
      provider: "identity_guard",
      userTag: ctx.userTag,
      promptLength: ctx.prompt.length,
      latencyMs: Date.now() - startedTotal,
      error: "",
    });
    sendSse("done", {
      reply: directReply,
      finishReason: "stop",
      truncated: false,
      templateMatch,
      sources: [],
      searchQuery: "",
      tokensCharged: ctx.chargedTokens,
      quotaUnit: "tokens",
      dailyLimit: ctx.dailyLimit,
      usedToday: ctx.userRecord.chatCountToday,
      remainingToday: Math.max(0, ctx.dailyLimit - ctx.userRecord.chatCountToday),
      serverEpochMs: Date.now(),
      resetsAtUtc: nextUtcMidnightIso(),
    });
    streamFinished = true;
    stopHeartbeat();
    return res.end();
  }

  let serverSources = [];
  let serverSearchQuery = "";
  let enrichedPrompt = ctx.prompt;
  if (!ctx.webSearchHandledByClient && (ctx.webSearchRequested || isNewsPrompt(ctx.prompt))) {
    const qPreview = buildBackendSearchQuery(ctx.prompt).slice(0, 60);
    const isNewsGuess = isNewsPrompt(ctx.prompt);
    sendSse("status", {
      phase: "searching_web",
      text: "Searching live web & news...",
      query: qPreview,
      isNews: isNewsGuess,
    });
    const searchRes = await performBackendWebSearch(ctx.prompt);
    serverSources = searchRes.sources.slice(0, 5);
    serverSearchQuery = searchRes.query;
    if (serverSources.length > 0) {
      sendSse("sources", {
        sources: serverSources,
        query: serverSearchQuery,
        isNews: searchRes.isNews,
      });
      sendSse("status", {
        phase: "reading_sources",
        text: `Reading ${serverSources.length} live ${searchRes.isNews ? "news" : "web"} sources...`,
        query: serverSearchQuery,
        isNews: searchRes.isNews,
      });
      const ctxLines = serverSources.map(
        (s) => `[${s.index}] ${s.title} (${s.domain}${s.publishedAt ? `, ${s.publishedAt}` : ""})${s.snippet ? `\n  ${s.snippet.slice(0, 130)}` : ""}`
      );
      enrichedPrompt =
        `Question: ${ctx.prompt}\n\n[LIVE ${searchRes.isNews ? "NEWS" : "WEB"} | ${new Date().toUTCString()}]\n` +
        `${ctxLines.join("\n")}\n[Cite [1],[2] inline.]`;
    }
  }

  if (templateMatch && templateMatch.matched) {
    sendSse("status", {
      phase: "checking_templates",
      text: templateMatch.wantsEdit
        ? `Customizing template: ${templateMatch.templateName}...`
        : `Matched template: ${templateMatch.templateName}`,
      query: templateMatch.templateName,
      isNews: false,
    });
  }

  const hasWeb = serverSources.length > 0 || ctx.webSearchHandledByClient;
  const systemPrompt = buildChatSystemPrompt(
    ctx.isCoderMode,
    ctx.simpleShort && !hasWeb,
    hasWeb,
    templateMatch,
    ctx.prompt,
    ctx.currentHtml
  );
  const messages = buildMessages(systemPrompt, ctx.history, enrichedPrompt, ctx.isCoderMode, ctx.simpleShort && !hasWeb, ctx.isContinuation);

  sendSse("status", {
    phase: "thinking",
    text: templateMatch?.matched
      ? `Configuring ${templateMatch.templateName}...`
      : ctx.isCoderMode
        ? "Building app..."
        : "Thinking...",
    query: serverSearchQuery,
    isNews: isNewsPrompt(ctx.prompt),
  });

  const deadlineMs = startedTotal + Math.max(MAX_CHAT_WALL_MS, 115_000);
  for (const provider of ctx.candidates) {
    if (clientClosed) break;
    const remainingMs = deadlineMs - Date.now();
    if (remainingMs < 3500) break;

    let providerWroteVisible = false;
    let streamedVisibleAccum = "";
    let thoughtCharsSent = 0;
    const minBudgetMs = ctx.isCoderMode ? 75_000 : 45_000;
    const attemptTimeoutMs = Math.min(Math.max(Number(provider.timeoutMs) || PROVIDER_TIMEOUT_MS, minBudgetMs), remainingMs);

    const attempt = await callProvider(
      provider,
      {
        prompt: enrichedPrompt,
        messages,
        systemPrompt,
        userTag: ctx.userTag,
        timeoutOverrideMs: attemptTimeoutMs,
        maxTokensOverride: ctx.requestedMaxTokens,
        simpleShort: ctx.simpleShort && !hasWeb,
        externalSignal: clientAbortController.signal,
      },
      {
        onThinking: (thoughtChunk) => {
          if (providerWroteVisible || !thoughtChunk || thoughtCharsSent >= 260) return;
          const piece = thoughtChunk.slice(0, 260 - thoughtCharsSent);
          thoughtCharsSent += piece.length;
          sendSse("thinking", { text: piece });
        },
        onDelta: (deltaChunk) => {
          if (!deltaChunk) return;
          streamedVisibleAccum += deltaChunk;
          if (!providerWroteVisible) {
            providerWroteVisible = true;
            sendSse("status", {
              phase: "writing",
              text: "Writing...",
              query: serverSearchQuery,
              isNews: isNewsPrompt(ctx.prompt),
            });
          }
          sendSse("delta", { text: deltaChunk });
        },
      }
    );

    if (clientClosed) break;

    if (attempt.ok && attempt.reply) {
      const cleanedReply = enforceBuildxIdentity(attempt.reply, ctx.prompt);
      const tokensCharged = ctx.finalizeTokensForReply(cleanedReply);
      const truncated = attempt.finishReason === "length";
      store.stats.totalSucceeded = (Number(store.stats.totalSucceeded) || 0) + 1;
      appendLog({
        status: "ok",
        provider: provider.name,
        userTag: ctx.userTag,
        promptLength: ctx.prompt.length,
        latencyMs: attempt.latencyMs,
        error: "",
      });
      sendSse("done", {
        reply: cleanedReply,
        finishReason: attempt.finishReason || "",
        truncated,
        templateMatch,
        sources: serverSources,
        searchQuery: serverSearchQuery,
        tokensCharged,
        quotaUnit: "tokens",
        dailyLimit: ctx.dailyLimit,
        usedToday: ctx.userRecord.chatCountToday,
        remainingToday: Math.max(0, ctx.dailyLimit - ctx.userRecord.chatCountToday),
        serverEpochMs: Date.now(),
        resetsAtUtc: nextUtcMidnightIso(),
      });
      streamFinished = true;
      stopHeartbeat();
      return res.end();
    }

    // Recover already-streamed tokens as a truncated reply so client seamlessly auto-continues instead of wiping out partial progress.
    if (providerWroteVisible && streamedVisibleAccum.trim() && !isUpstreamErrorReply(streamedVisibleAccum)) {
      const recoveredReply = enforceBuildxIdentity(streamedVisibleAccum.trim(), ctx.prompt);
      const tokensCharged = ctx.finalizeTokensForReply(recoveredReply);
      store.stats.totalSucceeded = (Number(store.stats.totalSucceeded) || 0) + 1;
      appendLog({
        status: "ok",
        provider: `${provider.name} (partial-stream)`,
        userTag: ctx.userTag,
        promptLength: ctx.prompt.length,
        latencyMs: Date.now() - startedTotal,
        error: attempt.error || "Stream ended early",
      });
      sendSse("done", {
        reply: recoveredReply,
        finishReason: "length",
        truncated: true,
        templateMatch,
        sources: serverSources,
        searchQuery: serverSearchQuery,
        tokensCharged,
        quotaUnit: "tokens",
        dailyLimit: ctx.dailyLimit,
        usedToday: ctx.userRecord.chatCountToday,
        remainingToday: Math.max(0, ctx.dailyLimit - ctx.userRecord.chatCountToday),
        serverEpochMs: Date.now(),
        resetsAtUtc: nextUtcMidnightIso(),
      });
      streamFinished = true;
      stopHeartbeat();
      return res.end();
    }
  }

  ctx.refundQuota();
  store.stats.totalFailed = (Number(store.stats.totalFailed) || 0) + 1;
  appendLog({
    status: "failed",
    provider: "all_failed",
    userTag: ctx.userTag,
    promptLength: ctx.prompt.length,
    latencyMs: Date.now() - startedTotal,
    error: "All enabled providers failed or were busy",
  });
  sendSse("error", {
    error: ctx.busyMessage,
    code: "BUSY",
    dailyLimit: ctx.dailyLimit,
    usedToday: ctx.userRecord.chatCountToday,
    remainingToday: Math.max(0, ctx.dailyLimit - ctx.userRecord.chatCountToday),
    serverEpochMs: Date.now(),
  });
  streamFinished = true;
  stopHeartbeat();
  return res.end();
});

// --- Public Web Chatbot Routes (Simple HTML Chatbot, IP Rate-Limited) ---
const webChatBuckets = new Map();
function checkWebChatRateLimit(ip) {
  const key = String(ip || "unknown");
  const now = Date.now();
  const bucket = webChatBuckets.get(key);
  if (!bucket || bucket.resetAt <= now) {
    if (webChatBuckets.size > 4000) webChatBuckets.clear();
    webChatBuckets.set(key, { count: 1, resetAt: now + 60_000 });
    return true;
  }
  if (bucket.count >= 24) return false;
  bucket.count += 1;
  return true;
}

function prepareWebChatSession(req, res) {
  if (store.settings.maintenanceMode) {
    res.status(503).json({ error: store.settings.busyMessage || DEFAULT_BUSY_MESSAGE, code: "MAINTENANCE" });
    return null;
  }
  if (!checkWebChatRateLimit(req.ip)) {
    res.status(429).json({ error: "Too many messages right now. Wait a few seconds and try again.", code: "RATE_LIMIT" });
    return null;
  }
  const rawPrompt = typeof req.body?.prompt === "string" ? req.body.prompt : "";
  const prompt = rawPrompt.trim().slice(0, 3500);
  if (!prompt) {
    res.status(400).json({ error: "Please enter a message." });
    return null;
  }
  const candidates = orderProvidersForExecution(store.providers, Date.now());
  if (candidates.length === 0) {
    res.status(503).json({ error: store.settings.busyMessage || DEFAULT_BUSY_MESSAGE, code: "BUSY" });
    return null;
  }
  const depthHint = String(req.body?.depth || "low").trim().toLowerCase();
  const simpleShort = Boolean(req.body?.simpleShort ?? depthHint === "low");
  const rawMax = Number(req.body?.maxTokens);
  const requestedMaxTokens = Number.isFinite(rawMax) && rawMax > 0 ? Math.min(4096, Math.max(256, rawMax)) : (simpleShort ? 1200 : 2400);
  return {
    prompt,
    candidates,
    simpleShort,
    isContinuation: Boolean(req.body?.isContinuation),
    webSearchRequested: Boolean(req.body?.webSearch),
    requestedMaxTokens,
    history: req.body?.history,
    userTag: `web:${String(req.ip || "guest").slice(-16)}`,
  };
}

app.post("/api/web-chat", async (req, res) => {
  const ctx = prepareWebChatSession(req, res);
  if (!ctx) return;

  if (isIdentityQuestion(ctx.prompt)) {
    return res.json({ reply: enforceBuildxIdentity("", ctx.prompt), serverEpochMs: Date.now() });
  }

  let serverSources = [];
  let enrichedPrompt = ctx.prompt;
  if (ctx.webSearchRequested || isNewsPrompt(ctx.prompt)) {
    const searchRes = await performBackendWebSearch(ctx.prompt);
    serverSources = searchRes.sources.slice(0, 5);
    if (serverSources.length > 0) {
      const ctxLines = serverSources.map(
        (s) => `[${s.index}] ${s.title} (${s.domain}${s.publishedAt ? `, ${s.publishedAt}` : ""})${s.snippet ? `\n  ${s.snippet.slice(0, 130)}` : ""}`
      );
      enrichedPrompt = `Question: ${ctx.prompt}\n\n[LIVE ${searchRes.isNews ? "NEWS" : "WEB"} | ${new Date().toUTCString()}]\n${ctxLines.join("\n")}\n[Cite [1],[2] inline.]`;
    }
  }

  const hasWeb = serverSources.length > 0;
  const systemPrompt = buildChatSystemPrompt(false, ctx.simpleShort && !hasWeb, hasWeb, null, ctx.prompt, "");
  const messages = buildMessages(systemPrompt, ctx.history, enrichedPrompt, false, ctx.simpleShort && !hasWeb, ctx.isContinuation);
  const startedTotal = Date.now();
  const deadlineMs = startedTotal + Math.max(MAX_CHAT_WALL_MS, 95_000);

  for (const provider of ctx.candidates) {
    const remainingMs = deadlineMs - Date.now();
    if (remainingMs < 3500) break;
    const attemptTimeoutMs = Math.min(Math.max(Number(provider.timeoutMs) || PROVIDER_TIMEOUT_MS, 40_000), remainingMs);
    const attempt = await callProvider(provider, {
      prompt: enrichedPrompt,
      messages,
      systemPrompt,
      userTag: ctx.userTag,
      timeoutOverrideMs: attemptTimeoutMs,
      maxTokensOverride: ctx.requestedMaxTokens,
      simpleShort: ctx.simpleShort && !hasWeb,
    });
    if (attempt.ok && attempt.reply) {
      const cleaned = enforceBuildxIdentity(attempt.reply, ctx.prompt);
      store.stats.totalSucceeded = (Number(store.stats.totalSucceeded) || 0) + 1;
      return res.json({
        reply: cleaned,
        finishReason: attempt.finishReason || "",
        truncated: attempt.finishReason === "length",
        sources: serverSources,
        serverEpochMs: Date.now(),
      });
    }
  }
  return res.status(503).json({ error: store.settings.busyMessage || DEFAULT_BUSY_MESSAGE, code: "BUSY" });
});

app.post("/api/web-chat/stream", async (req, res) => {
  const ctx = prepareWebChatSession(req, res);
  if (!ctx) return;

  res.setHeader("Content-Type", "text/event-stream; charset=utf-8");
  res.setHeader("Cache-Control", "no-cache, no-transform");
  res.setHeader("Connection", "keep-alive");
  res.setHeader("X-Accel-Buffering", "no");
  if (typeof res.flushHeaders === "function") res.flushHeaders();

  let streamFinished = false;
  let clientClosed = false;
  const abortCtrl = new AbortController();
  res.on("close", () => {
    if (!streamFinished) {
      clientClosed = true;
      abortCtrl.abort();
    }
  });
  const sendSse = (evt, obj) => {
    if (clientClosed || res.writableEnded) return;
    try {
      res.write(`event: ${evt}\ndata: ${JSON.stringify(obj)}\n\n`);
      if (typeof res.flush === "function") res.flush();
    } catch {
      clientClosed = true;
    }
  };

  if (isIdentityQuestion(ctx.prompt)) {
    sendSse("done", { reply: enforceBuildxIdentity("", ctx.prompt), sources: [], serverEpochMs: Date.now() });
    streamFinished = true;
    return res.end();
  }

  let serverSources = [];
  let enrichedPrompt = ctx.prompt;
  if (ctx.webSearchRequested || isNewsPrompt(ctx.prompt)) {
    sendSse("status", { phase: "searching_web", text: "Searching live web..." });
    const searchRes = await performBackendWebSearch(ctx.prompt);
    serverSources = searchRes.sources.slice(0, 5);
    if (serverSources.length > 0) {
      sendSse("sources", { sources: serverSources });
      const ctxLines = serverSources.map(
        (s) => `[${s.index}] ${s.title} (${s.domain}${s.publishedAt ? `, ${s.publishedAt}` : ""})${s.snippet ? `\n  ${s.snippet.slice(0, 130)}` : ""}`
      );
      enrichedPrompt = `Question: ${ctx.prompt}\n\n[LIVE ${searchRes.isNews ? "NEWS" : "WEB"} | ${new Date().toUTCString()}]\n${ctxLines.join("\n")}\n[Cite [1],[2] inline.]`;
    }
  }

  const hasWeb = serverSources.length > 0;
  const systemPrompt = buildChatSystemPrompt(false, ctx.simpleShort && !hasWeb, hasWeb, null, ctx.prompt, "");
  const messages = buildMessages(systemPrompt, ctx.history, enrichedPrompt, false, ctx.simpleShort && !hasWeb, ctx.isContinuation);
  sendSse("status", { phase: "thinking", text: "Thinking..." });

  const startedTotal = Date.now();
  const deadlineMs = startedTotal + Math.max(MAX_CHAT_WALL_MS, 95_000);
  for (const provider of ctx.candidates) {
    if (clientClosed) break;
    const remainingMs = deadlineMs - Date.now();
    if (remainingMs < 3500) break;
    let wrote = false;
    let accum = "";
    const attemptTimeoutMs = Math.min(Math.max(Number(provider.timeoutMs) || PROVIDER_TIMEOUT_MS, 40_000), remainingMs);
    const attempt = await callProvider(
      provider,
      {
        prompt: enrichedPrompt,
        messages,
        systemPrompt,
        userTag: ctx.userTag,
        timeoutOverrideMs: attemptTimeoutMs,
        maxTokensOverride: ctx.requestedMaxTokens,
        simpleShort: ctx.simpleShort && !hasWeb,
        externalSignal: abortCtrl.signal,
      },
      {
        onDelta: (chunk) => {
          if (!chunk) return;
          wrote = true;
          accum += chunk;
          sendSse("delta", { text: chunk });
        },
      }
    );
    if (clientClosed) break;
    if (attempt.ok && attempt.reply) {
      const cleaned = enforceBuildxIdentity(attempt.reply, ctx.prompt);
      store.stats.totalSucceeded = (Number(store.stats.totalSucceeded) || 0) + 1;
      sendSse("done", {
        reply: cleaned,
        finishReason: attempt.finishReason || "",
        truncated: attempt.finishReason === "length",
        sources: serverSources,
        serverEpochMs: Date.now(),
      });
      streamFinished = true;
      return res.end();
    }
    if (wrote && accum.trim() && !isUpstreamErrorReply(accum)) {
      sendSse("done", {
        reply: enforceBuildxIdentity(accum.trim(), ctx.prompt),
        truncated: true,
        sources: serverSources,
        serverEpochMs: Date.now(),
      });
      streamFinished = true;
      return res.end();
    }
  }

  sendSse("error", { error: store.settings.busyMessage || DEFAULT_BUSY_MESSAGE, code: "BUSY" });
  streamFinished = true;
  return res.end();
});

// --- Report AI Reply Route (Firebase Google Auth Verified) ---
app.post("/api/report", requireFirebaseUser, (req, res) => {
  const authUser = req.firebaseUser;
  const userRecord = getOrCreateUser(authUser);
  if (userRecord.banned) {
    return res.status(403).json({ error: "Your account has been restricted.", code: "BANNED" });
  }
  const deviceBind = checkAndBindDevice(authUser, userRecord, req.headers["x-device-id"]);
  if (!deviceBind.ok) {
    return res.status(403).json({
      error: deviceBind.error,
      code: deviceBind.code,
      boundEmailMasked: deviceBind.boundEmailMasked,
    });
  }
  const reason = String(req.body?.reason || "Other").trim().slice(0, 100);
  const note = String(req.body?.note || "").trim().slice(0, 600);
  const messageSnippet = String(req.body?.messageSnippet || "").trim().slice(0, 1000);
  if (!messageSnippet) {
    return res.status(400).json({ error: "Message snippet is required." });
  }
  const report = {
    id: crypto.randomUUID(),
    uid: authUser.uid,
    userTag: anonymizeUid(authUser.uid),
    userEmail: authUser.email || "",
    reason,
    note,
    messageSnippet,
    createdAt: new Date().toISOString(),
  };
  store.reports.unshift(report);
  if (store.reports.length > MAX_REPORTS) {
    store.reports.length = MAX_REPORTS;
  }
  scheduleSave();
  return res.json({ ok: true, id: report.id });
});

// --- Studio Neural HD TTS Voices (Primary: 24kHz Neural Voices, Fallbacks: Polly + gTTS) ---
const ONLINE_TTS_VOICES = [
  { id: "aditi", name: "Aditi", label: "Aditi (Indian Hindi/English HD)", gender: "Female", lang: "hi-IN", edgeVoice: "hi-IN-SwaraNeural", provider: "polly", voice: "Aditi", fallbackLang: "hi" },
  { id: "raveena", name: "Raveena", label: "Raveena (Indian English HD)", gender: "Female", lang: "en-IN", edgeVoice: "en-IN-NeerjaNeural", provider: "polly", voice: "Raveena", fallbackLang: "en-IN" },
  { id: "hindi-hd", name: "Madhur HD", label: "Madhur HD (Hindi Male HD)", gender: "Male", lang: "hi-IN", edgeVoice: "hi-IN-MadhurNeural", provider: "gtts", voice: "hi", fallbackLang: "hi" },
  { id: "en-in-hd", name: "Prabhat HD", label: "Prabhat HD (Indian English Male HD)", gender: "Male", lang: "en-IN", edgeVoice: "en-IN-PrabhatNeural", provider: "gtts", voice: "en-IN", fallbackLang: "en-IN" },
  { id: "joanna", name: "Joanna", label: "Joanna (US Warm Female HD)", gender: "Female", lang: "en-US", edgeVoice: "en-US-AriaNeural", provider: "polly", voice: "Joanna", fallbackLang: "en-US" },
  { id: "matthew", name: "Matthew", label: "Matthew (US Clear Male HD)", gender: "Male", lang: "en-US", edgeVoice: "en-US-GuyNeural", provider: "polly", voice: "Matthew", fallbackLang: "en-US" },
  { id: "amy", name: "Amy", label: "Amy (UK Studio Female HD)", gender: "Female", lang: "en-GB", edgeVoice: "en-GB-SoniaNeural", provider: "polly", voice: "Amy", fallbackLang: "en-GB" },
  { id: "brian", name: "Brian", label: "Brian (UK Smooth Male HD)", gender: "Male", lang: "en-GB", edgeVoice: "en-GB-RyanNeural", provider: "polly", voice: "Brian", fallbackLang: "en-GB" },
];

function escapeXmlForSsml(text) {
  return String(text || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&apos;");
}

async function fetchEdgeNeuralMp3(edgeVoice, text) {
  if (!EdgeTtsLib || !EdgeTtsLib.MsEdgeTTS || !EdgeTtsLib.OUTPUT_FORMAT) return null;
  const safeText = escapeXmlForSsml(String(text || "").slice(0, 1500).trim());
  if (!safeText) return null;
  return await new Promise((resolve) => {
    let settled = false;
    let tts = null;
    const finish = (buf) => {
      if (settled) return;
      settled = true;
      clearTimeout(timer);
      try { if (tts && typeof tts.close === "function") tts.close(); } catch {}
      resolve(buf);
    };
    const timer = setTimeout(() => finish(null), 16000);
    (async () => {
      try {
        tts = new EdgeTtsLib.MsEdgeTTS();
        await tts.setMetadata(edgeVoice, EdgeTtsLib.OUTPUT_FORMAT.AUDIO_24KHZ_48KBITRATE_MONO_MP3);
        const { audioStream } = tts.toStream(safeText, { rate: 1.0, pitch: "+0Hz" });
        const chunks = [];
        audioStream.on("data", (chunk) => {
          if (chunk && chunk.length) chunks.push(Buffer.from(chunk));
        });
        audioStream.on("end", () => {
          const merged = Buffer.concat(chunks);
          finish(merged.length > 400 ? merged : null);
        });
        audioStream.on("close", () => {
          const merged = Buffer.concat(chunks);
          finish(merged.length > 400 ? merged : null);
        });
        audioStream.on("error", () => finish(null));
      } catch {
        finish(null);
      }
    })();
  });
}

function splitTtsChunks(text, maxLen = 190) {
  const clean = String(text || "").replace(/\s+/g, " ").trim();
  if (!clean) return [];
  const parts = clean.match(/[^.!?,;\n]+[.!?,;\n]?/g) || [clean];
  const out = [];
  let buf = "";
  for (const raw of parts) {
    const p = raw.trim();
    if (!p) continue;
    if ((buf + " " + p).trim().length <= maxLen) {
      buf = (buf ? `${buf} ` : "") + p;
    } else {
      if (buf) out.push(buf);
      if (p.length <= maxLen) {
        buf = p;
      } else {
        const words = p.split(" ");
        buf = "";
        for (const w of words) {
          if ((buf + " " + w).trim().length <= maxLen) {
            buf = (buf ? `${buf} ` : "") + w;
          } else {
            if (buf) out.push(buf);
            buf = w.slice(0, maxLen);
          }
        }
      }
    }
  }
  if (buf) out.push(buf);
  return out.slice(0, 10);
}

async function fetchSingleTtsMp3(voiceObj, chunkText) {
  const headers = {
    "User-Agent": "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36",
    Accept: "audio/mpeg,audio/*;q=0.9,*/*;q=0.8",
  };
  const tryStreamElements = async () => {
    const url = `https://api.streamelements.com/kappa/v2/speech?voice=${encodeURIComponent(voiceObj.voice)}&text=${encodeURIComponent(chunkText)}`;
    const ctrl = new AbortController();
    const timer = setTimeout(() => ctrl.abort(), 7000);
    try {
      const resp = await fetch(url, { headers, signal: ctrl.signal });
      if (!resp.ok) return null;
      const arr = await resp.arrayBuffer();
      return arr.byteLength > 200 ? Buffer.from(arr) : null;
    } catch {
      return null;
    } finally {
      clearTimeout(timer);
    }
  };
  const tryGoogleTts = async (langCode) => {
    const url = `https://translate.google.com/translate_tts?ie=UTF-8&tl=${encodeURIComponent(langCode)}&client=tw-ob&q=${encodeURIComponent(chunkText)}`;
    const ctrl = new AbortController();
    const timer = setTimeout(() => ctrl.abort(), 9000);
    try {
      const resp = await fetch(url, { headers: { ...headers, Referer: "https://translate.google.com/" }, signal: ctrl.signal });
      if (!resp.ok) return null;
      const arr = await resp.arrayBuffer();
      return arr.byteLength > 200 ? Buffer.from(arr) : null;
    } catch {
      return null;
    } finally {
      clearTimeout(timer);
    }
  };
  if (voiceObj.provider === "polly") {
    const buf = await tryStreamElements();
    if (buf) return buf;
  }
  return (await tryGoogleTts(voiceObj.fallbackLang || voiceObj.lang || "en-IN")) || (await tryGoogleTts("en"));
}

function sanitizeVoiceForPublic(v) {
  return {
    id: v.id,
    name: v.name,
    label: v.label,
    gender: v.gender,
    lang: v.lang,
    model: "ai-api-hub-voice",
  };
}

async function synthesizeTtsBuffer(rawText, voiceIdInput) {
  const cleanText = String(rawText || "").trim();
  const voiceId = String(voiceIdInput || "aditi").trim().toLowerCase();
  if (!cleanText) return { ok: false, status: 400, error: "text is required." };
  const hasHindiScript = /[\u0900-\u097F]/.test(cleanText);
  let voiceObj = ONLINE_TTS_VOICES.find((v) => v.id === voiceId || v.name.toLowerCase() === voiceId || v.voice.toLowerCase() === voiceId) || ONLINE_TTS_VOICES[0];
  if (hasHindiScript && voiceObj.lang !== "hi-IN" && voiceObj.id !== "aditi") {
    voiceObj = ONLINE_TTS_VOICES.find((v) => v.id === "aditi") || voiceObj;
  }

  // Tier 1 (Primary): Studio 24kHz Neural HD voice (single seamless MP3 stream!)
  if (voiceObj.edgeVoice) {
    const neuralBuf = await fetchEdgeNeuralMp3(voiceObj.edgeVoice, cleanText.slice(0, 1500));
    if (neuralBuf && neuralBuf.length > 400) {
      return { ok: true, buffer: neuralBuf, voiceId: voiceObj.id, engine: "neural" };
    }
  }

  // Tier 2/3 Fallback
  const chunks = splitTtsChunks(cleanText.slice(0, 1500), 185);
  if (chunks.length === 0) return { ok: false, status: 400, error: "No speakable text provided." };
  const buffers = [];
  for (const chunk of chunks) {
    const mp3 = await fetchSingleTtsMp3(voiceObj, chunk);
    if (mp3) buffers.push(mp3);
  }
  if (buffers.length === 0) return { ok: false, status: 502, error: "Voice engine is temporarily busy. Please retry." };
  return { ok: true, buffer: Buffer.concat(buffers), voiceId: voiceObj.id, engine: "standard" };
}

app.get("/api/tts/voices", (_req, res) => {
  res.json({ ok: true, model: "ai-api-hub-voice", voices: ONLINE_TTS_VOICES.map(sanitizeVoiceForPublic) });
});

async function handleTtsRequest(req, res) {
  const rawText = String((req.method === "POST" ? req.body?.text : req.query?.text) || "").trim();
  const voiceId = String((req.method === "POST" ? req.body?.voice : req.query?.voice) || "aditi").trim().toLowerCase();
  const result = await synthesizeTtsBuffer(rawText, voiceId);
  if (!result.ok) {
    return res.status(result.status).json({ error: result.error });
  }
  res.setHeader("Content-Type", "audio/mpeg");
  res.setHeader("Content-Length", String(result.buffer.length));
  res.setHeader("Cache-Control", "public, max-age=3600");
  res.setHeader("X-Voice-Id", result.voiceId);
  res.setHeader("X-Voice-Engine", result.engine || "neural");
  res.setHeader("X-Model", "ai-api-hub-voice");
  return res.send(result.buffer);
}

app.get("/api/tts", handleTtsRequest);
app.post("/api/tts", handleTtsRequest);

// --- User Rewards: Redeem Codes, Invite/Referral & Telegram (+300 tokens total) ---
function ensureRedeemCodesArray() {
  if (!Array.isArray(store.redeemCodes)) store.redeemCodes = [];
  return store.redeemCodes;
}

function buildRewardsSummary(userRecord) {
  const offer = getOfferSnapshot();
  const dailyLimit = Math.max(1, Math.min(100000, Number(store.settings.dailyLimit) || DEFAULT_DAILY_TOKENS));
  const usedToday = getTodayUsage(userRecord);
  const tokenBalance = Math.max(0, Number(userRecord.tokenBalance) || 0);
  return {
    ok: true,
    offerActive: offer.offerActive,
    offerLabel: offer.offerLabel,
    offerEndsAt: offer.offerEndsAt,
    unlimited: offer.offerActive,
    dailyLimit,
    usedToday,
    tokenBalance,
    remainingToday: offer.offerActive ? 999999 : Math.max(0, dailyLimit - usedToday) + tokenBalance,
    inviteCode: userRecord.inviteCode || "",
    referredByCode: userRecord.referredByCode || "",
    referralCount: Number(userRecord.referralCount) || 0,
    inviteBonusTokens: Number(store.settings.inviteBonusTokens ?? DEFAULT_INVITE_BONUS_TOKENS),
    telegramGroupUrl: String(store.settings.telegramGroupUrl || DEFAULT_TELEGRAM_GROUP_URL),
    telegramChannelUrl: String(store.settings.telegramChannelUrl || DEFAULT_TELEGRAM_CHANNEL_URL),
    telegramGroupBonus: Number(store.settings.telegramGroupBonus ?? DEFAULT_TELEGRAM_GROUP_BONUS),
    telegramChannelBonus: Number(store.settings.telegramChannelBonus ?? DEFAULT_TELEGRAM_CHANNEL_BONUS),
    claimedTelegramGroup: Boolean(userRecord.claimedTelegramGroup),
    claimedTelegramChannel: Boolean(userRecord.claimedTelegramChannel),
    redeemedCount: Array.isArray(userRecord.redeemedCodes) ? userRecord.redeemedCodes.length : 0,
  };
}

app.get("/api/user/rewards", requireFirebaseUser, (req, res) => {
  const userRecord = getOrCreateUser(req.firebaseUser);
  if (userRecord.banned) return res.status(403).json({ error: "Your account has been restricted." });
  return res.set("Cache-Control", "no-store").json(buildRewardsSummary(userRecord));
});

app.post("/api/user/redeem", requireFirebaseUser, async (req, res) => {
  const userRecord = getOrCreateUser(req.firebaseUser);
  if (userRecord.banned) return res.status(403).json({ error: "Your account has been restricted." });
  const rawCode = String(req.body?.code || "").trim().toUpperCase();
  if (!rawCode) return res.status(400).json({ error: "Please enter a redeem code." });
  const codes = ensureRedeemCodesArray();
  const entry = codes.find((c) => c && String(c.code || "").toUpperCase() === rawCode);
  if (!entry || entry.enabled === false) {
    return res.status(404).json({ error: "Invalid or disabled redeem code." });
  }
  if (entry.expiresAt && Number.isFinite(Date.parse(entry.expiresAt)) && Date.now() > Date.parse(entry.expiresAt)) {
    return res.status(400).json({ error: "This redeem code has expired." });
  }
  const maxUses = Number(entry.maxUses) || 0;
  const usedCount = Number(entry.usedCount) || 0;
  if (maxUses > 0 && usedCount >= maxUses) {
    return res.status(400).json({ error: "This redeem code has reached its maximum uses." });
  }
  if (!Array.isArray(userRecord.redeemedCodes)) userRecord.redeemedCodes = [];
  if (userRecord.redeemedCodes.includes(rawCode)) {
    return res.status(400).json({ error: "You have already redeemed this code." });
  }
  const tokens = Math.max(1, Math.min(1000000, Number(entry.tokens) || 0));
  userRecord.tokenBalance = Math.max(0, Number(userRecord.tokenBalance) || 0) + tokens;
  userRecord.redeemedCodes.push(rawCode);
  entry.usedCount = usedCount + 1;
  entry.lastRedeemedAt = new Date().toISOString();
  await saveStoreImmediateAsync(store);
  return res.json({
    ...buildRewardsSummary(userRecord),
    creditedTokens: tokens,
    message: `Success! +${tokens} tokens added to your wallet.`,
  });
});

app.post("/api/user/invite/claim", requireFirebaseUser, async (req, res) => {
  const userRecord = getOrCreateUser(req.firebaseUser);
  if (userRecord.banned) return res.status(403).json({ error: "Your account has been restricted." });
  const rawCode = String(req.body?.code || "").trim().toUpperCase();
  if (!rawCode) return res.status(400).json({ error: "Please enter a friend's invite code." });
  if (userRecord.referredByCode) {
    return res.status(400).json({ error: "You have already claimed an invite code." });
  }
  if (String(userRecord.inviteCode || "").toUpperCase() === rawCode) {
    return res.status(400).json({ error: "You cannot use your own invite code." });
  }
  const inviter = Object.values(store.users).find(
    (u) => u && u.uid !== userRecord.uid && String(u.inviteCode || "").toUpperCase() === rawCode
  );
  if (!inviter) {
    return res.status(404).json({ error: "Invite code not found. Double-check with your friend." });
  }
  const bonus = Math.max(0, Math.min(100000, Number(store.settings.inviteBonusTokens ?? DEFAULT_INVITE_BONUS_TOKENS)));
  userRecord.referredByCode = rawCode;
  userRecord.tokenBalance = Math.max(0, Number(userRecord.tokenBalance) || 0) + bonus;
  inviter.tokenBalance = Math.max(0, Number(inviter.tokenBalance) || 0) + bonus;
  inviter.referralCount = (Number(inviter.referralCount) || 0) + 1;
  await saveStoreImmediateAsync(store);
  return res.json({
    ...buildRewardsSummary(userRecord),
    creditedTokens: bonus,
    message: `Invite applied! You and your friend both earned +${bonus} tokens.`,
  });
});

app.post("/api/user/rewards/telegram", requireFirebaseUser, async (req, res) => {
  const userRecord = getOrCreateUser(req.firebaseUser);
  if (userRecord.banned) return res.status(403).json({ error: "Your account has been restricted." });
  const target = String(req.body?.target || "").trim().toLowerCase();
  if (target !== "group" && target !== "channel") {
    return res.status(400).json({ error: "target must be 'group' or 'channel'." });
  }
  if (target === "group") {
    if (userRecord.claimedTelegramGroup) {
      return res.status(400).json({ error: "Telegram Group reward already claimed." });
    }
    const bonus = Math.max(0, Math.min(50000, Number(store.settings.telegramGroupBonus ?? DEFAULT_TELEGRAM_GROUP_BONUS)));
    userRecord.claimedTelegramGroup = true;
    userRecord.tokenBalance = Math.max(0, Number(userRecord.tokenBalance) || 0) + bonus;
    await saveStoreImmediateAsync(store);
    return res.json({
      ...buildRewardsSummary(userRecord),
      creditedTokens: bonus,
      message: `+${bonus} tokens unlocked for joining the Telegram Group!`,
    });
  } else {
    if (userRecord.claimedTelegramChannel) {
      return res.status(400).json({ error: "Telegram Channel reward already claimed." });
    }
    const bonus = Math.max(0, Math.min(50000, Number(store.settings.telegramChannelBonus ?? DEFAULT_TELEGRAM_CHANNEL_BONUS)));
    userRecord.claimedTelegramChannel = true;
    userRecord.tokenBalance = Math.max(0, Number(userRecord.tokenBalance) || 0) + bonus;
    await saveStoreImmediateAsync(store);
    return res.json({
      ...buildRewardsSummary(userRecord),
      creditedTokens: bonus,
      message: `+${bonus} tokens unlocked for joining the Telegram Channel!`,
    });
  }
});

// --- User Developer API Keys & OpenAI-Compatible Public API (/v1/*) ---
const AI_API_HUB_MODELS = [
  { id: "ai-api-hub", object: "model", created: 1735000000, owned_by: "ai-api-hub", type: "chat", description: "Ai Api Hub flagship chat & reasoning model" },
  { id: "ai-api-hub-image", object: "model", created: 1735000000, owned_by: "ai-api-hub", type: "image", description: "Ai Api Hub watermark-free image generator model" },
  { id: "ai-api-hub-voice", object: "model", created: 1735000000, owned_by: "ai-api-hub", type: "audio", description: "Ai Api Hub neural Hindi & English text-to-speech voice model" },
];

function getPublicBaseOrigin(req) {
  const protoHeader = String(req.headers["x-forwarded-proto"] || "").split(",")[0].trim();
  const proto = protoHeader || req.protocol || "https";
  const host = String(req.headers["x-forwarded-host"] || req.headers.host || "").split(",")[0].trim();
  return host ? `${proto}://${host}` : "";
}

function hashUserApiKey(rawKey) {
  return crypto.createHash("sha256").update(String(rawKey || "")).digest("hex");
}

function maskUserApiKey(rawKey) {
  const k = String(rawKey || "");
  if (k.length <= 12) return `${k.slice(0, 4)}...`;
  return `${k.slice(0, 8)}...${k.slice(-4)}`;
}

function getApiKeyDefaultDailyLimit() {
  return Math.max(10, Math.min(100000, Number(store.settings.apiKeyDailyLimit) || DEFAULT_API_KEY_DAILY_LIMIT));
}

function getApiKeyDefaultMonthlyLimit() {
  return Math.max(0, Math.min(1000000, Number(store.settings.apiKeyMonthlyLimit) || DEFAULT_API_KEY_MONTHLY_LIMIT));
}

function getMaxApiKeysPerUser() {
  return Math.max(1, Math.min(25, Number(store.settings.maxApiKeysPerUser) || DEFAULT_MAX_API_KEYS_PER_USER));
}

function ensureUserApiKeysArray() {
  if (!Array.isArray(store.userApiKeys)) store.userApiKeys = [];
  return store.userApiKeys;
}

function sanitizeUserApiKeyForClient(rec) {
  const today = utcDateKey();
  const monthKey = utcMonthKey();
  const usedToday = rec.usageDateKey === today ? Number(rec.usedToday) || 0 : 0;
  const usedThisMonth = rec.monthlyUsageKey === monthKey ? Number(rec.usedThisMonth) || 0 : 0;
  const dailyLimit = Math.max(1, Number(rec.dailyLimit) || getApiKeyDefaultDailyLimit());
  const monthlyLimit = rec.monthlyLimit === undefined || rec.monthlyLimit === null
    ? getApiKeyDefaultMonthlyLimit()
    : Math.max(0, Number(rec.monthlyLimit) || 0);
  const expiresAt = rec.expiresAt || null;
  const isExpired = Boolean(expiresAt && Number.isFinite(Date.parse(expiresAt)) && Date.now() > Date.parse(expiresAt));
  return {
    id: rec.id,
    label: rec.label || "API Key",
    keyMasked: rec.keyMasked || "aah-...",
    enabled: rec.enabled !== false,
    dailyLimit,
    monthlyLimit, // 0 = unlimited
    usedToday,
    usedThisMonth,
    remainingToday: isFreeUnlimitedOfferActive() ? 999999 : Math.max(0, dailyLimit - usedToday),
    remainingThisMonth: monthlyLimit === 0 || isFreeUnlimitedOfferActive() ? 999999 : Math.max(0, monthlyLimit - usedThisMonth),
    totalRequests: Number(rec.totalRequests) || 0,
    expiresAt,
    expiryDays: Number(rec.expiryDays) || 365,
    isExpired,
    createdAt: rec.createdAt || null,
    lastUsedAt: rec.lastUsedAt || null,
    ownerUid: rec.ownerUid || "",
    ownerEmail: rec.ownerEmail || "",
  };
}

function extractDeveloperApiKey(req) {
  const authHeader = String(req.headers.authorization || "");
  if (authHeader.toLowerCase().startsWith("bearer ")) {
    const token = authHeader.slice(7).trim();
    if (token.startsWith("aah-") || token.startsWith("nv-")) return token;
  }
  const xKey = String(req.headers["x-api-key"] || "").trim();
  if (xKey.startsWith("aah-") || xKey.startsWith("nv-")) return xKey;
  return "";
}

function authenticateDeveloperApiKey(req, res) {
  const rawKey = extractDeveloperApiKey(req);
  if (!rawKey) {
    res.status(401).json({
      error: { message: "Missing API key. Pass Authorization: Bearer aah-... header.", type: "invalid_request_error", code: "missing_api_key" },
    });
    return null;
  }
  const hash = hashUserApiKey(rawKey);
  const rec = ensureUserApiKeysArray().find((k) => k && k.keyHash === hash);
  if (!rec) {
    res.status(401).json({
      error: { message: "Invalid or revoked Ai Api Hub API key.", type: "invalid_request_error", code: "invalid_api_key" },
    });
    return null;
  }
  if (rec.enabled === false) {
    res.status(403).json({
      error: { message: "This API key is currently disabled.", type: "invalid_request_error", code: "api_key_disabled" },
    });
    return null;
  }
  if (rec.expiresAt && Number.isFinite(Date.parse(rec.expiresAt)) && Date.now() > Date.parse(rec.expiresAt)) {
    res.status(401).json({
      error: { message: "This API key has expired. Create a new key inside Ai Api Hub.", type: "invalid_request_error", code: "api_key_expired" },
    });
    return null;
  }
  const owner = store.users && rec.ownerUid ? store.users[rec.ownerUid] : null;
  if (owner && owner.banned) {
    res.status(403).json({
      error: { message: "Account associated with this API key is restricted.", type: "invalid_request_error", code: "account_banned" },
    });
    return null;
  }
  const today = utcDateKey();
  const monthKey = utcMonthKey();
  const usedTodayBefore = rec.usageDateKey === today ? Number(rec.usedToday) || 0 : 0;
  const usedMonthBefore = rec.monthlyUsageKey === monthKey ? Number(rec.usedThisMonth) || 0 : 0;
  const monthlyLimit = rec.monthlyLimit === undefined || rec.monthlyLimit === null
    ? getApiKeyDefaultMonthlyLimit()
    : Math.max(0, Number(rec.monthlyLimit) || 0);
  const offerActive = isFreeUnlimitedOfferActive();

  if (!offerActive && monthlyLimit > 0 && usedMonthBefore >= monthlyLimit) {
    res.status(429).json({
      error: {
        message: `Monthly API key limit reached (${monthlyLimit} requests/month). Create a higher-limit key or wait for next month.`,
        type: "rate_limit_error",
        code: "monthly_limit_exceeded",
      },
    });
    return null;
  }

  rec.usageDateKey = today;
  rec.usedToday = usedTodayBefore + 1;
  rec.monthlyUsageKey = monthKey;
  rec.usedThisMonth = usedMonthBefore + 1;
  rec.totalRequests = (Number(rec.totalRequests) || 0) + 1;
  rec.lastUsedAt = new Date().toISOString();
  scheduleSave();
  return rec;
}

app.get("/api/user/api-keys", requireFirebaseUser, (req, res) => {
  const uid = req.firebaseUser.uid;
  const origin = getPublicBaseOrigin(req);
  const baseUrl = origin ? `${origin}/v1` : "/v1";
  const keys = ensureUserApiKeysArray()
    .filter((k) => k && k.ownerUid === uid)
    .sort((a, b) => String(b.createdAt || "").localeCompare(String(a.createdAt || "")))
    .map(sanitizeUserApiKeyForClient);
  const todayTotalRequests = keys.reduce((acc, k) => acc + (Number(k.usedToday) || 0), 0);
  const monthTotalRequests = keys.reduce((acc, k) => acc + (Number(k.usedThisMonth) || 0), 0);
  const offer = getOfferSnapshot();
  res.json({
    baseUrl,
    chatEndpoint: `${baseUrl}/chat/completions`,
    imageEndpoint: `${baseUrl}/images/generations`,
    voiceEndpoint: `${baseUrl}/audio/speech`,
    voicesEndpoint: `${baseUrl}/audio/voices`,
    modelsEndpoint: `${baseUrl}/models`,
    defaultModel: "ai-api-hub",
    defaultImageModel: "ai-api-hub-image",
    defaultVoiceModel: "ai-api-hub-voice",
    availableModels: AI_API_HUB_MODELS.map((m) => m.id),
    maxKeysPerUser: getMaxApiKeysPerUser(),
    maxExpiryDays: MAX_API_KEY_EXPIRY_DAYS,
    defaultDailyLimit: getApiKeyDefaultDailyLimit(),
    defaultMonthlyLimit: getApiKeyDefaultMonthlyLimit(),
    todayTotalRequests,
    monthTotalRequests,
    offerActive: offer.offerActive,
    offerLabel: offer.offerLabel,
    offerEndsAt: offer.offerEndsAt,
    keys,
  });
});

app.post("/api/user/api-keys", requireFirebaseUser, async (_req, res) => {
  return res.status(403).json({
    error: "API key creation has been disabled. Download the Ai Api Hub Android app instead.",
  });
});

app.delete("/api/user/api-keys/:id", requireFirebaseUser, async (req, res) => {
  const uid = req.firebaseUser.uid;
  const id = String(req.params.id || "").trim();
  const all = ensureUserApiKeysArray();
  const idx = all.findIndex((k) => k && k.id === id && k.ownerUid === uid);
  if (idx < 0) {
    return res.status(404).json({ error: "API key not found." });
  }
  all.splice(idx, 1);
  await saveStoreImmediateAsync(store);
  return res.json({ ok: true });
});

app.get("/api/admin/api-keys", requireAdmin, (req, res) => {
  const origin = getPublicBaseOrigin(req);
  const baseUrl = origin ? `${origin}/v1` : "/v1";
  const list = ensureUserApiKeysArray()
    .slice()
    .sort((a, b) => String(b.createdAt || "").localeCompare(String(a.createdAt || "")))
    .map(sanitizeUserApiKeyForClient);
  const todayTotalRequests = list.reduce((acc, k) => acc + (Number(k.usedToday) || 0), 0);
  res.json({
    baseUrl,
    chatEndpoint: `${baseUrl}/chat/completions`,
    imageEndpoint: `${baseUrl}/images/generations`,
    voiceEndpoint: `${baseUrl}/audio/speech`,
    defaultDailyLimit: getApiKeyDefaultDailyLimit(),
    defaultMonthlyLimit: getApiKeyDefaultMonthlyLimit(),
    maxKeysPerUser: getMaxApiKeysPerUser(),
    todayTotalRequests,
    keys: list,
  });
});

app.patch("/api/admin/api-keys/:id", requireAdmin, (req, res) => {
  const id = String(req.params.id || "").trim();
  const rec = ensureUserApiKeysArray().find((k) => k && k.id === id);
  if (!rec) return res.status(404).json({ error: "API key not found." });
  const body = req.body || {};
  if (body.enabled !== undefined) rec.enabled = Boolean(body.enabled);
  if (typeof body.label === "string" && body.label.trim()) rec.label = body.label.trim().slice(0, 48);
  if (body.dailyLimit !== undefined && Number.isInteger(Number(body.dailyLimit))) {
    rec.dailyLimit = Math.max(1, Math.min(100000, Number(body.dailyLimit)));
  }
  if (body.monthlyLimit !== undefined && Number.isFinite(Number(body.monthlyLimit))) {
    rec.monthlyLimit = Math.max(0, Math.min(1000000, Math.round(Number(body.monthlyLimit))));
  }
  if (body.expiryDays !== undefined && Number.isFinite(Number(body.expiryDays))) {
    const days = Math.max(1, Math.min(MAX_API_KEY_EXPIRY_DAYS, Math.round(Number(body.expiryDays))));
    rec.expiryDays = days;
    rec.expiresAt = new Date(Date.now() + days * 24 * 60 * 60 * 1000).toISOString();
  }
  saveStoreImmediate(store);
  return res.json({ ok: true, key: sanitizeUserApiKeyForClient(rec) });
});

app.delete("/api/admin/api-keys/:id", requireAdmin, (req, res) => {
  const id = String(req.params.id || "").trim();
  const all = ensureUserApiKeysArray();
  const idx = all.findIndex((k) => k && k.id === id);
  if (idx < 0) return res.status(404).json({ error: "API key not found." });
  all.splice(idx, 1);
  saveStoreImmediate(store);
  return res.json({ ok: true });
});

app.get("/v1/models", (req, res) => {
  const apiKeyRec = authenticateDeveloperApiKey(req, res);
  if (!apiKeyRec) return;
  res.json({ object: "list", data: AI_API_HUB_MODELS });
});

app.get("/v1/audio/voices", (req, res) => {
  const apiKeyRec = authenticateDeveloperApiKey(req, res);
  if (!apiKeyRec) return;
  res.json({
    object: "list",
    model: "ai-api-hub-voice",
    data: ONLINE_TTS_VOICES.map(sanitizeVoiceForPublic),
  });
});

app.post("/v1/audio/speech", async (req, res) => {
  const apiKeyRec = authenticateDeveloperApiKey(req, res);
  if (!apiKeyRec) return;
  if (store.settings.maintenanceMode) {
    return res.status(503).json({
      error: { message: store.settings.busyMessage || DEFAULT_BUSY_MESSAGE, type: "server_error", code: "maintenance" },
    });
  }
  const body = req.body || {};
  const inputText = String(body.input || body.text || "").trim();
  const voiceId = String(body.voice || "aditi").trim().toLowerCase();
  if (!inputText) {
    return res.status(400).json({
      error: { message: "input text is required.", type: "invalid_request_error", code: "missing_input" },
    });
  }
  const result = await synthesizeTtsBuffer(inputText.slice(0, 1500), voiceId);
  if (!result.ok) {
    return res.status(result.status).json({
      error: { message: result.error, type: "server_error", code: "voice_unavailable" },
    });
  }
  res.setHeader("Content-Type", "audio/mpeg");
  res.setHeader("Content-Length", String(result.buffer.length));
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("X-Model", "ai-api-hub-voice");
  res.setHeader("X-Voice-Id", result.voiceId);
  res.setHeader("X-Voice-Engine", result.engine || "neural");
  return res.send(result.buffer);
});

app.post("/v1/images/generations", async (req, res) => {
  const apiKeyRec = authenticateDeveloperApiKey(req, res);
  if (!apiKeyRec) return;
  if (store.settings.maintenanceMode) {
    return res.status(503).json({
      error: { message: store.settings.busyMessage || DEFAULT_BUSY_MESSAGE, type: "server_error", code: "maintenance" },
    });
  }
  const cfg = getImgGenSettings();
  if (!cfg.enabled) {
    return res.status(503).json({
      error: { message: "ai-api-hub-image is temporarily paused.", type: "server_error", code: "image_model_disabled" },
    });
  }
  const rawPrompt = String(req.body?.prompt || "").trim();
  if (rawPrompt.length < 3) {
    return res.status(400).json({
      error: { message: "prompt is required (min 3 characters).", type: "invalid_request_error" },
    });
  }
  const cleanPrompt = rawPrompt.slice(0, cfg.maxPromptChars || 500);
  const size = String(req.body?.size || "1024x1024").trim();
  const aspectRatio =
    size === "1792x1024" || size === "1280x720"
      ? "16:9"
      : size === "1024x1792" || size === "720x1280"
        ? "9:16"
        : size === "1024x768"
          ? "4:3"
          : size === "768x1024"
            ? "3:4"
            : "1:1";
  const readyProviders = getReadyImgGenProviders();
  if (readyProviders.length === 0) {
    return res.status(503).json({
      error: { message: "ai-api-hub-image is temporarily busy. Please retry shortly.", type: "server_error" },
    });
  }
  if (!store.imgGenStats) store.imgGenStats = { totalRequests: 0, totalSucceeded: 0, totalFailed: 0 };
  store.imgGenStats.totalRequests = (Number(store.imgGenStats.totalRequests) || 0) + 1;
  for (const provider of readyProviders) {
    const dims = dimensionsForAspect(aspectRatio, provider.baseUrl);
    const attempt = await callImgGenProvider(provider, cleanPrompt, dims);
    if (attempt.ok && attempt.buffer) {
      store.imgGenStats.totalSucceeded = (Number(store.imgGenStats.totalSucceeded) || 0) + 1;
      const isFallback = isFallbackImgProvider(provider);
      const shouldCrop = cfg.watermarkCropPercent > 0;
      const processed = shouldCrop
        ? await cropWatermarkFromBuffer(attempt.buffer, attempt.mime || "image/png", cfg.watermarkCropPercent)
        : { buffer: attempt.buffer, mime: attempt.mime || "image/png", width: dims.width, height: dims.height, cropped: false };
      appendLog({ status: "ok", provider: `${provider.name} (API Image)`, userTag: `api:${apiKeyRec.id.slice(0, 10)}`, promptLength: cleanPrompt.length, latencyMs: 0, error: "" });
      scheduleSave();
      return res.json({
        created: Math.floor(Date.now() / 1000),
        model: "ai-api-hub-image",
        data: [
          {
            b64_json: processed.buffer.toString("base64"),
            revised_prompt: cleanPrompt,
            mime_type: processed.mime || attempt.mime || "image/png",
          },
        ],
      });
    }
  }
  store.imgGenStats.totalFailed = (Number(store.imgGenStats.totalFailed) || 0) + 1;
  scheduleSave();
  return res.status(503).json({
    error: { message: "ai-api-hub-image servers are busy right now. Please retry.", type: "server_error", code: "busy" },
  });
});

app.post("/v1/chat/completions", async (req, res) => {
  const apiKeyRec = authenticateDeveloperApiKey(req, res);
  if (!apiKeyRec) return;

  if (store.settings.maintenanceMode) {
    return res.status(503).json({
      error: { message: store.settings.busyMessage || DEFAULT_BUSY_MESSAGE, type: "server_error", code: "maintenance" },
    });
  }

  const body = req.body || {};
  const rawMessages = Array.isArray(body.messages) ? body.messages : [];
  if (rawMessages.length === 0) {
    return res.status(400).json({
      error: { message: "messages array is required and cannot be empty.", type: "invalid_request_error" },
    });
  }

  const normalizedMessages = [];
  let customSystemPrompt = "";
  let latestUserPrompt = "";
  for (const m of rawMessages.slice(-24)) {
    if (!m || typeof m !== "object") continue;
    const role = String(m.role || "user").toLowerCase();
    const content =
      typeof m.content === "string"
        ? m.content
        : Array.isArray(m.content)
          ? m.content.map((p) => (typeof p === "string" ? p : p?.text || "")).join("\n")
          : "";
    const trimmed = content.trim();
    if (!trimmed) continue;
    if (role === "system") {
      customSystemPrompt = (customSystemPrompt ? `${customSystemPrompt}\n` : "") + trimmed.slice(0, 2000);
    } else if (role === "user" || role === "assistant") {
      normalizedMessages.push({ role, content: trimmed.slice(0, 8000) });
      if (role === "user") latestUserPrompt = trimmed;
    }
  }
  if (normalizedMessages.length === 0) {
    return res.status(400).json({
      error: { message: "At least one user message with content is required.", type: "invalid_request_error" },
    });
  }

  const requestedModel = String(body.model || "ai-api-hub").trim() || "ai-api-hub";
  const wantStream = Boolean(body.stream);
  const maxTokensOverride = Math.max(64, Math.min(4096, Number(body.max_tokens) || 3072));
  const baseSys = customSystemPrompt || store.settings.systemPrompt || DEFAULT_SYSTEM_PROMPT;
  const finalMessages = [{ role: "system", content: baseSys }, ...normalizedMessages];
  const completionId = `chatcmpl-${crypto.randomBytes(12).toString("hex")}`;
  const createdTs = Math.floor(Date.now() / 1000);
  const candidates = orderProvidersForExecution(store.providers, Date.now());
  const userTag = `api:${apiKeyRec.id.slice(0, 10)}`;
  const startedTotal = Date.now();

  if (wantStream) {
    res.setHeader("Content-Type", "text/event-stream; charset=utf-8");
    res.setHeader("Cache-Control", "no-cache, no-transform");
    res.setHeader("Connection", "keep-alive");
    res.setHeader("X-Accel-Buffering", "no");
    res.flushHeaders?.();
    const abortCtrl = new AbortController();
    let closed = false;
    res.on("close", () => {
      if (!res.writableEnded) {
        closed = true;
        abortCtrl.abort();
      }
    });
    const emitChunk = (deltaObj, finishReason = null) => {
      if (closed || res.writableEnded) return;
      res.write(
        `data: ${JSON.stringify({
          id: completionId,
          object: "chat.completion.chunk",
          created: createdTs,
          model: requestedModel,
          choices: [{ index: 0, delta: deltaObj, finish_reason: finishReason }],
        })}\n\n`
      );
    };

    emitChunk({ role: "assistant" }, null);

    if (isIdentityQuestion(latestUserPrompt)) {
      const idText = enforceBuildxIdentity("", latestUserPrompt);
      emitChunk({ content: idText }, null);
      emitChunk({}, "stop");
      res.write("data: [DONE]\n\n");
      return res.end();
    }

    const deadlineMs = startedTotal + Math.max(MAX_CHAT_WALL_MS, 90_000);
    for (const provider of candidates) {
      if (closed) break;
      const remainingMs = deadlineMs - Date.now();
      if (remainingMs < 3500) break;
      const attemptTimeoutMs = Math.min(Math.max(Number(provider.timeoutMs) || PROVIDER_TIMEOUT_MS, 35_000), remainingMs);
      let wroteAny = false;
      const attempt = await callProvider(
        provider,
        {
          prompt: latestUserPrompt,
          messages: finalMessages,
          systemPrompt: baseSys,
          userTag,
          timeoutOverrideMs: attemptTimeoutMs,
          maxTokensOverride,
          simpleShort: false,
          externalSignal: abortCtrl.signal,
        },
        {
          onDelta: (chunk) => {
            if (!chunk) return;
            wroteAny = true;
            emitChunk({ content: chunk }, null);
          },
        }
      );
      if (closed) break;
      if (attempt.ok && attempt.reply) {
        if (!wroteAny) {
          emitChunk({ content: enforceBuildxIdentity(attempt.reply, latestUserPrompt) }, null);
        }
        emitChunk({}, attempt.finishReason === "length" ? "length" : "stop");
        res.write("data: [DONE]\n\n");
        appendLog({ status: "ok", provider: `${provider.name} (API)`, userTag, promptLength: latestUserPrompt.length, latencyMs: attempt.latencyMs, error: "" });
        return res.end();
      }
    }
    if (!closed && !res.writableEnded) {
      emitChunk({ content: "\n[Error: Ai Api Hub servers are busy right now. Please retry.]" }, "stop");
      res.write("data: [DONE]\n\n");
      res.end();
    }
    return;
  }

  if (isIdentityQuestion(latestUserPrompt)) {
    const replyText = enforceBuildxIdentity("", latestUserPrompt);
    return res.json({
      id: completionId,
      object: "chat.completion",
      created: createdTs,
      model: requestedModel,
      choices: [{ index: 0, message: { role: "assistant", content: replyText }, finish_reason: "stop" }],
      usage: { prompt_tokens: Math.ceil(latestUserPrompt.length / 4), completion_tokens: Math.ceil(replyText.length / 4), total_tokens: Math.ceil((latestUserPrompt.length + replyText.length) / 4) },
    });
  }

  const deadlineMs = startedTotal + Math.max(MAX_CHAT_WALL_MS, 90_000);
  for (const provider of candidates) {
    const remainingMs = deadlineMs - Date.now();
    if (remainingMs < 3500) break;
    const attemptTimeoutMs = Math.min(Math.max(Number(provider.timeoutMs) || PROVIDER_TIMEOUT_MS, 35_000), remainingMs);
    const attempt = await callProvider(provider, {
      prompt: latestUserPrompt,
      messages: finalMessages,
      systemPrompt: baseSys,
      userTag,
      timeoutOverrideMs: attemptTimeoutMs,
      maxTokensOverride,
      simpleShort: false,
    });
    if (attempt.ok && attempt.reply) {
      const cleaned = enforceBuildxIdentity(attempt.reply, latestUserPrompt);
      const pTok = Math.ceil(latestUserPrompt.length / 4);
      const cTok = Math.ceil(cleaned.length / 4);
      appendLog({ status: "ok", provider: `${provider.name} (API)`, userTag, promptLength: latestUserPrompt.length, latencyMs: attempt.latencyMs, error: "" });
      return res.json({
        id: completionId,
        object: "chat.completion",
        created: createdTs,
        model: requestedModel,
        choices: [{ index: 0, message: { role: "assistant", content: cleaned }, finish_reason: attempt.finishReason === "length" ? "length" : "stop" }],
        usage: { prompt_tokens: pTok, completion_tokens: cTok, total_tokens: pTok + cTok },
      });
    }
  }
  return res.status(503).json({
    error: { message: store.settings.busyMessage || DEFAULT_BUSY_MESSAGE, type: "server_error", code: "busy" },
  });
});

// --- Admin Auth Routes ---
app.post("/api/admin/login", (req, res) => {
  if (!ADMIN_PASSWORD) {
    return res.status(503).json({
      error: "ADMIN_PASSWORD is not configured. Add it in Render Environment Variables.",
    });
  }
  const ip = req.ip || "unknown";
  const now = Date.now();
  const bucket = loginAttempts.get(ip);
  if (bucket && bucket.resetAt > now && bucket.count >= 10) {
    return res.status(429).json({ error: "Too many failed login attempts. Try again in 15 minutes." });
  }

  const password = String(req.body?.password || "");
  if (!safeEqualString(password, ADMIN_PASSWORD)) {
    const nextBucket =
      bucket && bucket.resetAt > now
        ? { count: bucket.count + 1, resetAt: bucket.resetAt }
        : { count: 1, resetAt: now + 15 * 60_000 };
    loginAttempts.set(ip, nextBucket);
    return res.status(401).json({ error: "Incorrect admin password." });
  }

  loginAttempts.delete(ip);
  const token = createAdminToken();
  setAdminCookie(req, res, token);
  return res.json({ ok: true, expiresInMs: ADMIN_SESSION_TTL_MS });
});

app.get("/api/admin/me", requireAdmin, (_req, res) => {
  return res.json({ ok: true, authenticated: true });
});

app.post("/api/admin/logout", (req, res) => {
  clearAdminCookie(req, res);
  return res.json({ ok: true });
});

// --- Admin API Routes ---
app.get("/api/admin/overview", requireAdmin, (_req, res) => {
  const today = utcDateKey();
  const userList = Object.values(store.users);
  const activeToday = userList.filter((u) => u.chatDateKey === today && (Number(u.chatCountToday) || 0) > 0).length;
  const messagesToday = userList.reduce((acc, u) => acc + (u.chatDateKey === today ? Number(u.chatCountToday) || 0 : 0), 0);

  const todayApiRequests = ensureUserApiKeysArray().reduce(
    (acc, k) => acc + (k && k.usageDateKey === today ? Number(k.usedToday) || 0 : 0),
    0
  );
  const totalReferrals = userList.reduce((acc, u) => acc + (Number(u.referralCount) || 0), 0);

  res.json({
    settings: store.settings,
    offer: getOfferSnapshot(),
    imgGenSettings: getImgGenSettings(),
    stats: {
      totalUsers: userList.length,
      activeToday,
      messagesToday,
      todayApiRequests,
      totalReferrals,
      redeemCodesCount: ensureRedeemCodesArray().length,
      bannedUsers: userList.filter((u) => u.banned).length,
      totalTemplates: Array.isArray(store.templates) ? store.templates.length : 0,
      enabledTemplates: getEnabledTemplates().length,
      totalBuiltApps: userList.reduce((acc, u) => acc + normalizeUserBuiltApps(u).length, 0),
      maxAppsPerUser: getMaxAppsPerUser(),
      totalProviders: store.providers.length,
      enabledProviders: store.providers.filter((p) => p.enabled).length,
      imgGenProviders: Array.isArray(store.imgGenProviders) ? store.imgGenProviders.length : 0,
      imgGenReadyProviders: getReadyImgGenProviders().length,
      imgGenSucceeded: Number(store.imgGenStats?.totalSucceeded) || 0,
      imgGenFailed: Number(store.imgGenStats?.totalFailed) || 0,
      openReports: store.reports.length,
      notificationsCount: Array.isArray(store.notifications) ? store.notifications.length : 0,
      boundDevices: Object.keys(store.deviceBindings || {}).length,
      userApiKeysCount: ensureUserApiKeysArray().length,
      totalRequests: Number(store.stats.totalRequests) || 0,
      totalSucceeded: Number(store.stats.totalSucceeded) || 0,
      totalFailed: Number(store.stats.totalFailed) || 0,
    },
    serverInfo: {
      nodeVersion: process.version,
      uptimeSec: Math.round(process.uptime()),
      firebaseProjectConfigured: Boolean(FIREBASE_PROJECT_ID),
      envAiModelApiKeySet: Boolean(ENV_AIMODELAPI_KEY),
      envCloudflareTokenSet: Boolean(ENV_CLOUDFLARE_API_TOKEN),
      dataDir: DATA_DIR,
      persistentStorage: HAS_UPSTASH_REDIS && remoteSyncReady,
      storageMode: HAS_UPSTASH_REDIS ? `upstash_redis (${remoteSyncStatus})` : "ephemeral_local_disk",
      lastRemoteSyncAt,
      lastRemoteError,
      envExtraProvidersSet: Boolean(EXTRA_PROVIDERS_JSON),
      utcDateKey: today,
      resetsAtUtc: nextUtcMidnightIso(),
    },
  });
});

app.patch("/api/admin/settings", requireAdmin, (req, res) => {
  const body = req.body || {};
  if (body.maxPromptChars !== undefined && String(body.maxPromptChars).trim() !== "") {
    const val = Number(body.maxPromptChars);
    if (!Number.isInteger(val) || val < 100 || val > 8000) {
      return res.status(400).json({ error: "Max prompt chars must be between 100 and 8000." });
    }
    store.settings.maxPromptChars = val;
  }
  if (body.maxAppsPerUser !== undefined && String(body.maxAppsPerUser).trim() !== "") {
    const val = Number(body.maxAppsPerUser);
    if (!Number.isInteger(val) || val < 1 || val > 20) {
      return res.status(400).json({ error: "Max projects per user must be a whole number between 1 and 20." });
    }
    store.settings.maxAppsPerUser = val;
  }
  if (body.maintenanceMode !== undefined) {
    store.settings.maintenanceMode = Boolean(body.maintenanceMode);
  }
  if (body.announcementEnabled !== undefined) {
    store.settings.announcementEnabled = Boolean(body.announcementEnabled);
  }
  if (body.announcementText !== undefined) {
    const val = String(body.announcementText || "").trim();
    if (val.length > 240) {
      return res.status(400).json({ error: "Announcement banner must be 240 characters or fewer." });
    }
    store.settings.announcementText = val;
  }
  if (body.enforceOneAccountPerDevice !== undefined) {
    store.settings.enforceOneAccountPerDevice = Boolean(body.enforceOneAccountPerDevice);
  }
  if (body.autoSmartRouting !== undefined) {
    store.settings.autoSmartRouting = Boolean(body.autoSmartRouting);
  }
  if (body.systemPrompt !== undefined) {
    const val = String(body.systemPrompt).trim();
    if (!val || val.length > 2000) {
      return res.status(400).json({ error: "System prompt must be between 1 and 2000 characters." });
    }
    store.settings.systemPrompt = val;
  }
  if (body.busyMessage !== undefined) {
    const val = String(body.busyMessage).trim();
    if (!val || val.length > 300) {
      return res.status(400).json({ error: "Busy message must be between 1 and 300 characters." });
    }
    store.settings.busyMessage = val;
  }
  if (body.dailyLimitMessage !== undefined) {
    const val = String(body.dailyLimitMessage).trim();
    if (!val || val.length > 300) {
      return res.status(400).json({ error: "Daily limit message must be between 1 and 300 characters." });
    }
    store.settings.dailyLimitMessage = val;
  }
  if (body.dailyLimit !== undefined && String(body.dailyLimit).trim() !== "") {
    const val = Number(body.dailyLimit);
    if (!Number.isInteger(val) || val < 1 || val > 100000) {
      return res.status(400).json({ error: "Daily token limit must be between 1 and 100000." });
    }
    store.settings.dailyLimit = val;
  }
  if (body.apiKeyDailyLimit !== undefined && String(body.apiKeyDailyLimit).trim() !== "") {
    const val = Number(body.apiKeyDailyLimit);
    if (!Number.isInteger(val) || val < 10 || val > 100000) {
      return res.status(400).json({ error: "API Key daily limit must be between 10 and 100000." });
    }
    store.settings.apiKeyDailyLimit = val;
  }
  if (body.apiKeyMonthlyLimit !== undefined && String(body.apiKeyMonthlyLimit).trim() !== "") {
    const val = Number(body.apiKeyMonthlyLimit);
    if (!Number.isFinite(val) || val < 0 || val > 1000000) {
      return res.status(400).json({ error: "API Key monthly limit must be between 0 (unlimited) and 1000000." });
    }
    store.settings.apiKeyMonthlyLimit = Math.round(val);
  }
  if (body.maxApiKeysPerUser !== undefined && String(body.maxApiKeysPerUser).trim() !== "") {
    const val = Number(body.maxApiKeysPerUser);
    if (!Number.isInteger(val) || val < 1 || val > 25) {
      return res.status(400).json({ error: "Max API keys per user must be between 1 and 25." });
    }
    store.settings.maxApiKeysPerUser = val;
  }
  if (body.offerEnabled !== undefined) {
    store.settings.offerEnabled = Boolean(body.offerEnabled);
  }
  if (body.offerLabel !== undefined) {
    store.settings.offerLabel = String(body.offerLabel || DEFAULT_OFFER_LABEL).trim().slice(0, 80);
  }
  if (body.offerEndsAt !== undefined) {
    store.settings.offerEndsAt = String(body.offerEndsAt || "").trim();
  }
  if (body.inviteBonusTokens !== undefined && String(body.inviteBonusTokens).trim() !== "") {
    const val = Number(body.inviteBonusTokens);
    if (Number.isFinite(val) && val >= 0 && val <= 100000) {
      store.settings.inviteBonusTokens = Math.round(val);
    }
  }
  if (body.telegramGroupUrl !== undefined) {
    store.settings.telegramGroupUrl = String(body.telegramGroupUrl || DEFAULT_TELEGRAM_GROUP_URL).trim();
  }
  if (body.telegramChannelUrl !== undefined) {
    store.settings.telegramChannelUrl = String(body.telegramChannelUrl || DEFAULT_TELEGRAM_CHANNEL_URL).trim();
  }
  if (body.telegramGroupBonus !== undefined && String(body.telegramGroupBonus).trim() !== "") {
    const val = Number(body.telegramGroupBonus);
    if (Number.isFinite(val) && val >= 0 && val <= 50000) {
      store.settings.telegramGroupBonus = Math.round(val);
    }
  }
  if (body.telegramChannelBonus !== undefined && String(body.telegramChannelBonus).trim() !== "") {
    const val = Number(body.telegramChannelBonus);
    if (Number.isFinite(val) && val >= 0 && val <= 50000) {
      store.settings.telegramChannelBonus = Math.round(val);
    }
  }
  if (body.supportBotUrl !== undefined) {
    const raw = String(body.supportBotUrl || DEFAULT_SUPPORT_BOT_URL).trim();
    if (!raw || /^https:\/\//i.test(raw)) {
      store.settings.supportBotUrl = raw || DEFAULT_SUPPORT_BOT_URL;
    }
  }
  if (body.apkDownloadUrl !== undefined) {
    const raw = String(body.apkDownloadUrl || "").trim();
    if (!raw || /^https:\/\//i.test(raw)) {
      store.settings.apkDownloadUrl = raw;
    } else {
      return res.status(400).json({ error: "APK download URL must start with https:// or be empty." });
    }
  }
  if (body.appVersion !== undefined) {
    store.settings.appVersion = String(body.appVersion || DEFAULT_APP_VERSION).trim().slice(0, 24) || DEFAULT_APP_VERSION;
  }
  saveStoreImmediate(store);
  res.json({ ok: true, settings: store.settings, offer: getOfferSnapshot() });
});

// --- Admin Redeem Codes & User Bonus Tokens ---
app.get("/api/admin/redeem-codes", requireAdmin, (_req, res) => {
  const list = ensureRedeemCodesArray().slice().sort((a, b) => String(b.createdAt || "").localeCompare(String(a.createdAt || "")));
  res.json({ codes: list });
});

app.post("/api/admin/redeem-codes", requireAdmin, (req, res) => {
  const body = req.body || {};
  const rawCode = String(body.code || "").trim().toUpperCase().replace(/[^A-Z0-9_-]/g, "");
  const code = rawCode || `AAH-${crypto.randomBytes(3).toString("hex").toUpperCase()}`;
  const tokens = Math.round(Number(body.tokens) || 0);
  if (tokens < 1 || tokens > 1000000) {
    return res.status(400).json({ error: "Tokens must be between 1 and 1,000,000." });
  }
  const codes = ensureRedeemCodesArray();
  if (codes.some((c) => c && String(c.code || "").toUpperCase() === code)) {
    return res.status(400).json({ error: `Redeem code '${code}' already exists.` });
  }
  const maxUses = Math.max(0, Math.min(1000000, Math.round(Number(body.maxUses) || 0))); // 0 = unlimited
  const expiresAt = String(body.expiresAt || "").trim() || null;
  const entry = {
    id: `rc_${crypto.randomBytes(6).toString("hex")}`,
    code,
    tokens,
    maxUses,
    usedCount: 0,
    expiresAt,
    enabled: true,
    note: String(body.note || "").trim().slice(0, 80),
    createdAt: new Date().toISOString(),
    lastRedeemedAt: null,
  };
  codes.unshift(entry);
  if (codes.length > MAX_REDEEM_CODES) codes.length = MAX_REDEEM_CODES;
  saveStoreImmediate(store);
  return res.status(201).json({ ok: true, code: entry });
});

app.patch("/api/admin/redeem-codes/:id", requireAdmin, (req, res) => {
  const id = String(req.params.id || "").trim();
  const entry = ensureRedeemCodesArray().find((c) => c && c.id === id);
  if (!entry) return res.status(404).json({ error: "Redeem code not found." });
  const body = req.body || {};
  if (body.enabled !== undefined) entry.enabled = Boolean(body.enabled);
  if (body.tokens !== undefined && Number(body.tokens) >= 1) entry.tokens = Math.min(1000000, Math.round(Number(body.tokens)));
  if (body.maxUses !== undefined && Number(body.maxUses) >= 0) entry.maxUses = Math.min(1000000, Math.round(Number(body.maxUses)));
  if (body.expiresAt !== undefined) entry.expiresAt = String(body.expiresAt || "").trim() || null;
  saveStoreImmediate(store);
  return res.json({ ok: true, code: entry });
});

app.delete("/api/admin/redeem-codes/:id", requireAdmin, (req, res) => {
  const id = String(req.params.id || "").trim();
  const codes = ensureRedeemCodesArray();
  const idx = codes.findIndex((c) => c && c.id === id);
  if (idx < 0) return res.status(404).json({ error: "Redeem code not found." });
  codes.splice(idx, 1);
  saveStoreImmediate(store);
  return res.json({ ok: true });
});

app.post("/api/admin/users/:uid/tokens", requireAdmin, (req, res) => {
  const user = store.users[req.params.uid];
  if (!user) return res.status(404).json({ error: "User not found." });
  const mode = String(req.body?.mode || "add").toLowerCase();
  const amount = Math.round(Number(req.body?.amount) || 0);
  if (!Number.isFinite(amount) || amount < -1000000 || amount > 1000000) {
    return res.status(400).json({ error: "Invalid token amount." });
  }
  const current = Math.max(0, Number(user.tokenBalance) || 0);
  user.tokenBalance = mode === "set" ? Math.max(0, amount) : Math.max(0, current + amount);
  saveStoreImmediate(store);
  return res.json({ ok: true, tokenBalance: user.tokenBalance });
});

app.get("/api/admin/providers", requireAdmin, (_req, res) => {
  res.json({
    autoSmartRouting: isAutoSmartRoutingEnabled(),
    probeStatus: smartProbeState,
    providers: orderProvidersForAdmin(store.providers, Date.now()),
  });
});

app.post("/api/admin/providers/auto-rank", requireAdmin, (_req, res) => {
  const started = startBackgroundSmartProbe(store.providers);
  res.json({
    ok: true,
    started,
    probeStatus: smartProbeState,
  });
});

app.post("/api/admin/providers/reset-stats", requireAdmin, (_req, res) => {
  cooldownUntilMs.clear();
  keyCooldownUntilMs.clear();
  for (const p of store.providers) {
    p.avgLatencyMs = null;
    p.lastLatencyMs = null;
    p.lastStatus = "unknown";
    p.lastError = "";
    p.lastCheckedAt = null;
    p.lastSuccessAt = null;
    p.successCount = 0;
    p.failureCount = 0;
    p.consecutiveFailures = 0;
  }
  saveStoreImmediate(store);
  res.json({
    ok: true,
    providers: orderProvidersForAdmin(store.providers, Date.now()),
  });
});

app.post("/api/admin/providers", requireAdmin, (req, res) => {
  try {
    if (store.providers.length >= MAX_PROVIDERS) {
      return res.status(400).json({ error: `Maximum of ${MAX_PROVIDERS} providers reached.` });
    }
    const body = req.body || {};
    const name = String(body.name || "").trim().slice(0, 80);
    if (!name) return res.status(400).json({ error: "Provider name is required." });

    const type = normalizeProviderType(body.type, body.baseUrl);
    const baseUrl = normalizeProviderUrl(body.baseUrl, type);
    const model = String(body.model || "").trim().slice(0, 120);
    const apiKeys = parseApiKeys([
      ...(Array.isArray(body.apiKeys) ? body.apiKeys : [body.apiKeys || ""]),
      body.apiKey || "",
    ]);
    const hasPriority = body.priority !== undefined && String(body.priority).trim() !== "";
    const priority = hasPriority && Number.isFinite(Number(body.priority)) ? Number(body.priority) : 50;
    const hasTimeout = body.timeoutMs !== undefined && String(body.timeoutMs).trim() !== "";
    const timeoutMs =
      hasTimeout && Number.isFinite(Number(body.timeoutMs))
        ? Math.max(5000, Math.min(60000, Number(body.timeoutMs)))
        : 22000;
    const hasMaxTokens = body.maxTokens !== undefined && String(body.maxTokens).trim() !== "";
    const maxTokens =
      hasMaxTokens && Number.isFinite(Number(body.maxTokens))
        ? Math.max(64, Math.min(4096, Number(body.maxTokens)))
        : 800;
    const rawTemp = body.temperature;
    let temperature = null;
    if (rawTemp !== null && rawTemp !== undefined && String(rawTemp).trim() !== "") {
      const parsedTemp = Number(rawTemp);
      if (!Number.isFinite(parsedTemp) || parsedTemp < 0 || parsedTemp > 2) {
        return res.status(400).json({ error: "Temperature must be a number between 0 and 2 (or leave blank for auto)." });
      }
      temperature = parsedTemp;
    }

    const id = `custom-${Date.now()}-${crypto.randomBytes(3).toString("hex")}`;
    const provider = {
      id,
      name,
      type,
      baseUrl,
      model,
      apiKey: "",
      apiKeys,
      envKeyName: "",
      priority,
      pinned: body.pinned === true || isDefaultPinnedAiHub({ name, baseUrl }),
      enabled: body.enabled !== false,
      timeoutMs,
      maxTokens,
      temperature,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    };
    store.providers.push(provider);
    saveStoreImmediate(store);
    res.status(201).json({ ok: true, provider: sanitizeProviderForAdmin(provider) });
  } catch (err) {
    res.status(400).json({ error: err.message || "Invalid provider configuration." });
  }
});

app.patch("/api/admin/providers/:id", requireAdmin, (req, res) => {
  const provider = store.providers.find((p) => p.id === req.params.id);
  if (!provider) return res.status(404).json({ error: "Provider not found." });

  try {
    const body = req.body || {};
    if (body.name !== undefined) {
      const name = String(body.name).trim().slice(0, 80);
      if (!name) return res.status(400).json({ error: "Provider name cannot be empty." });
      provider.name = name;
    }
    if (body.type !== undefined) {
      provider.type = normalizeProviderType(body.type, body.baseUrl !== undefined ? body.baseUrl : provider.baseUrl);
    }
    if (body.baseUrl !== undefined) {
      provider.baseUrl = normalizeProviderUrl(body.baseUrl, provider.type);
    }
    if (body.model !== undefined) {
      provider.model = String(body.model).trim().slice(0, 120);
    }
    if (body.priority !== undefined && String(body.priority).trim() !== "" && Number.isFinite(Number(body.priority))) {
      provider.priority = Number(body.priority);
    }
    if (body.pinned !== undefined) {
      provider.pinned = Boolean(body.pinned);
    }
    if (body.enabled !== undefined) {
      provider.enabled = Boolean(body.enabled);
    }
    if (body.timeoutMs !== undefined && String(body.timeoutMs).trim() !== "" && Number.isFinite(Number(body.timeoutMs))) {
      provider.timeoutMs = Math.max(5000, Math.min(60000, Number(body.timeoutMs)));
    }
    if (body.maxTokens !== undefined && String(body.maxTokens).trim() !== "" && Number.isFinite(Number(body.maxTokens))) {
      provider.maxTokens = Math.max(64, Math.min(4096, Number(body.maxTokens)));
    }
    if (body.temperature !== undefined) {
      if (body.temperature === null || String(body.temperature).trim() === "") {
        provider.temperature = null;
      } else {
        const parsedTemp = Number(body.temperature);
        if (!Number.isFinite(parsedTemp) || parsedTemp < 0 || parsedTemp > 2) {
          return res.status(400).json({ error: "Temperature must be between 0 and 2 (or leave blank for auto)." });
        }
        provider.temperature = parsedTemp;
      }
    }
    if (body.clearApiKey === true) {
      provider.apiKey = "";
      provider.apiKeys = [];
    } else if (body.appendApiKeys !== undefined && String(Array.isArray(body.appendApiKeys) ? body.appendApiKeys.join(",") : body.appendApiKeys).trim() !== "") {
      const existing = parseApiKeys([
        ...(Array.isArray(provider.apiKeys) ? provider.apiKeys : []),
        provider.apiKey || "",
      ]);
      const added = parseApiKeys(body.appendApiKeys);
      provider.apiKey = "";
      provider.apiKeys = parseApiKeys([...existing, ...added]);
    } else if (body.apiKeys !== undefined && String(Array.isArray(body.apiKeys) ? body.apiKeys.join(",") : body.apiKeys).trim() !== "") {
      provider.apiKey = "";
      provider.apiKeys = parseApiKeys(body.apiKeys);
    } else if (typeof body.apiKey === "string" && body.apiKey.trim() !== "") {
      provider.apiKey = "";
      provider.apiKeys = parseApiKeys(body.apiKey);
    }
    for (const keyId of [...keyCooldownUntilMs.keys()]) {
      if (keyId.startsWith(`${provider.id}:`)) keyCooldownUntilMs.delete(keyId);
    }
    if (
      (typeof body.apiKey === "string" && body.apiKey.trim() !== "") ||
      body.apiKeys !== undefined ||
      body.appendApiKeys !== undefined
    ) {
      if (provider.lastStatus === "needs_key" || String(provider.lastStatus || "").startsWith("http_40")) {
        provider.lastStatus = "unknown";
        provider.lastError = "";
      }
    }
    keyCursorMap.delete(provider.id);
    cooldownUntilMs.delete(provider.id);
    saveStoreImmediate(store);
    res.json({ ok: true, provider: sanitizeProviderForAdmin(provider) });
  } catch (err) {
    res.status(400).json({ error: err.message || "Invalid update payload." });
  }
});

app.delete("/api/admin/providers/:id", requireAdmin, (req, res) => {
  const idx = store.providers.findIndex((p) => p.id === req.params.id);
  if (idx === -1) return res.status(404).json({ error: "Provider not found." });
  store.providers.splice(idx, 1);
  cooldownUntilMs.delete(req.params.id);
  keyCursorMap.delete(req.params.id);
  for (const keyId of [...keyCooldownUntilMs.keys()]) {
    if (keyId.startsWith(`${req.params.id}:`)) keyCooldownUntilMs.delete(keyId);
  }
  saveStoreImmediate(store);
  res.json({ ok: true });
});

app.post("/api/admin/providers/:id/test", requireAdmin, async (req, res) => {
  const provider = store.providers.find((p) => p.id === req.params.id);
  if (!provider) return res.status(404).json({ error: "Provider not found." });

  if (isProviderMissingRequiredKey(provider)) {
    return res.json({
      ok: false,
      latencyMs: 0,
      replyPreview: "",
      error: `Missing API token. Click Edit and paste your key (or set ${provider.envKeyName} in Render env).`,
      provider: sanitizeProviderForAdmin(provider),
    });
  }

  const testPrompt = "Reply with strictly one short sentence confirming you are working.";
  const systemPrompt = store.settings.systemPrompt || DEFAULT_SYSTEM_PROMPT;
  const messages = buildMessages(systemPrompt, [], testPrompt);
  const outcome = await callProvider(provider, {
    prompt: testPrompt,
    messages,
    systemPrompt,
    userTag: "admin-test",
  });
  saveStoreImmediate(store);
  res.json({
    ok: outcome.ok,
    latencyMs: outcome.latencyMs,
    replyPreview: outcome.ok ? enforceRojKitIdentity(outcome.reply, testPrompt).slice(0, 220) : "",
    error: outcome.ok ? "" : outcome.error,
    provider: sanitizeProviderForAdmin(provider),
  });
});

app.get("/api/admin/users", requireAdmin, (req, res) => {
  const search = String(req.query.q || "").trim().toLowerCase();
  const today = utcDateKey();
  const list = Object.values(store.users)
    .filter((u) => {
      if (!search) return true;
      return (
        String(u.uid || "").toLowerCase().includes(search) ||
        String(u.email || "").toLowerCase().includes(search) ||
        String(u.name || "").toLowerCase().includes(search)
      );
    })
    .map((u) => {
      const img = getImgGenUsage(u);
      const apps = normalizeUserBuiltApps(u);
      const maxAppsPerUser = getMaxAppsPerUser();
      const summarizeApp = (a) => ({
        appName: a.appName || "",
        packageName: a.packageName || "",
        templateName: a.templateName || "",
        permissions: Array.isArray(a.permissions) ? a.permissions : [],
        builtAt: a.builtAt || null,
      });
      return {
        uid: u.uid,
        email: u.email || "",
        name: u.name || "",
        usedToday: u.chatDateKey === today ? Number(u.chatCountToday) || 0 : 0,
        dailyLimit: Number(store.settings.dailyLimit) || DEFAULT_DAILY_TOKENS,
        tokenBalance: Math.max(0, Number(u.tokenBalance) || 0),
        inviteCode: u.inviteCode || "",
        referralCount: Number(u.referralCount) || 0,
        claimedTelegramGroup: Boolean(u.claimedTelegramGroup),
        claimedTelegramChannel: Boolean(u.claimedTelegramChannel),
        totalMessages: Number(u.totalMessages) || 0,
        appsBuiltCount: apps.length,
        maxAppsPerUser,
        builtApp: apps[0] ? summarizeApp(apps[0]) : null,
        builtApps: apps.map(summarizeApp),
        imgUsed: img.used,
        imgLimit: img.limit,
        imgQuotaMode: img.quotaMode,
        banned: Boolean(u.banned),
        deviceId: u.deviceId || "",
        lastSeenAt: u.lastSeenAt || null,
        createdAt: u.createdAt || null,
      };
    })
    .sort((a, b) => String(b.lastSeenAt || "").localeCompare(String(a.lastSeenAt || "")))
    .slice(0, 200);
  res.json({ users: list, utcDateKey: today, maxAppsPerUser: getMaxAppsPerUser() });
});

app.post("/api/admin/users/:uid/reset", requireAdmin, (req, res) => {
  const user = store.users[req.params.uid];
  if (!user) return res.status(404).json({ error: "User not found." });
  user.chatDateKey = utcDateKey();
  user.chatCountToday = 0;
  saveStoreImmediate(store);
  res.json({ ok: true });
});

app.post("/api/admin/users/:uid/reset-app", requireAdmin, (req, res) => {
  const user = store.users[req.params.uid];
  if (!user) return res.status(404).json({ error: "User not found." });
  const targetPkg = String(req.body?.packageName || req.query?.packageName || "").trim().toLowerCase();
  if (targetPkg) {
    const apps = normalizeUserBuiltApps(user).filter(
      (a) => String(a.packageName || "").toLowerCase() !== targetPkg
    );
    user.builtApps = apps;
    normalizeUserBuiltApps(user);
  } else {
    user.appsBuiltCount = 0;
    user.builtApp = null;
    user.builtApps = [];
  }
  saveStoreImmediate(store);
  res.json({ ok: true });
});

app.post("/api/admin/users/:uid/reset-img", requireAdmin, (req, res) => {
  const user = store.users[req.params.uid];
  if (!user) return res.status(404).json({ error: "User not found." });
  user.imgDateKey = utcDateKey();
  user.imgCountToday = 0;
  user.imgTotalCount = 0;
  saveStoreImmediate(store);
  res.json({ ok: true });
});

// --- Admin HTML App Templates (.zip + Android Permissions) ---
app.get("/api/admin/templates", requireAdmin, (_req, res) => {
  const all = getAllMergedTemplates();
  res.json({
    templates: all.map((t) => {
      let fileList = [];
      try {
        if (t.zipBase64) {
          fileList = parseZipArchive(Buffer.from(t.zipBase64, "base64")).files.map((f) => f.path).slice(0, 12);
        }
      } catch {
        fileList = [];
      }
      return { ...sanitizeTemplateForPublic(t), isBuiltInSeed: Boolean(t.isBuiltInSeed), fileList };
    }),
  });
});

app.post("/api/admin/templates", requireAdmin, (req, res) => {
  try {
    if (!Array.isArray(store.templates)) store.templates = [];
    if (store.templates.length >= MAX_TEMPLATES) {
      return res.status(400).json({ error: `Maximum of ${MAX_TEMPLATES} custom templates reached.` });
    }
    const body = req.body || {};
    const name = String(body.name || "").trim().slice(0, 80);
    if (!name) return res.status(400).json({ error: "Template name is required." });

    const cleanBase64 = String(body.zipBase64 || "")
      .trim()
      .replace(/^data:application\/(?:zip|x-zip-compressed|octet-stream);base64,/i, "");
    if (!cleanBase64) {
      return res.status(400).json({ error: "Please select a .zip template file." });
    }
    const zipBuffer = Buffer.from(cleanBase64, "base64");
    const parsed = parseZipArchive(zipBuffer);

    const permissions = sanitizeAndroidPermissions(body.permissions);
    const keywords = parseTemplateKeywords(body.keywords);
    if (keywords.length === 0) {
      keywords.push(...slugifyTemplateName(name).split("-").filter((w) => w.length >= 2));
    }

    const nowIso = new Date().toISOString();
    const tpl = {
      id: `tpl-${Date.now()}-${crypto.randomBytes(3).toString("hex")}`,
      name,
      slug: slugifyTemplateName(name),
      description: String(body.description || "").trim().slice(0, 300),
      keywords,
      permissions,
      fileName: String(body.fileName || `${slugifyTemplateName(name)}.zip`).trim().slice(0, 120),
      fileCount: parsed.fileCount,
      totalBytes: parsed.totalBytes,
      zipBase64: zipBuffer.toString("base64"),
      enabled: body.enabled !== false,
      createdAt: nowIso,
      updatedAt: nowIso,
    };
    store.templates.unshift(tpl);
    saveStoreImmediate(store);
    res.status(201).json({
      ok: true,
      template: { ...sanitizeTemplateForPublic(tpl), fileList: parsed.files.map((f) => f.path).slice(0, 30) },
    });
  } catch (err) {
    res.status(400).json({ error: err.message || "Invalid template ZIP archive." });
  }
});

app.patch("/api/admin/templates/:id", requireAdmin, (req, res) => {
  if (!Array.isArray(store.templates)) store.templates = [];
  if (!Array.isArray(store.disabledSeedIds)) store.disabledSeedIds = [];
  let tpl = store.templates.find((t) => t.id === req.params.id);
  const seedTpl = !tpl ? SEED_TEMPLATES.find((s) => s.id === req.params.id) : null;
  if (!tpl && !seedTpl) return res.status(404).json({ error: "Template not found." });

  try {
    const body = req.body || {};
    if (!tpl && seedTpl) {
      const onlyToggle =
        body.enabled !== undefined &&
        body.name === undefined &&
        body.description === undefined &&
        body.keywords === undefined &&
        body.permissions === undefined &&
        !body.zipBase64;
      if (onlyToggle) {
        if (body.enabled) {
          store.disabledSeedIds = store.disabledSeedIds.filter((id) => id !== seedTpl.id);
        } else if (!store.disabledSeedIds.includes(seedTpl.id)) {
          store.disabledSeedIds.push(seedTpl.id);
        }
        saveStoreImmediate(store);
        return res.json({ ok: true, template: sanitizeTemplateForPublic({ ...seedTpl, enabled: Boolean(body.enabled) }) });
      }
      tpl = { ...seedTpl, isBuiltInSeed: false };
      store.templates.unshift(tpl);
      store.disabledSeedIds = store.disabledSeedIds.filter((id) => id !== seedTpl.id);
    }

    if (body.name !== undefined) {
      const name = String(body.name || "").trim().slice(0, 80);
      if (!name) return res.status(400).json({ error: "Template name cannot be empty." });
      tpl.name = name;
      tpl.slug = slugifyTemplateName(name);
    }
    if (body.description !== undefined) {
      tpl.description = String(body.description || "").trim().slice(0, 300);
    }
    if (body.keywords !== undefined) {
      tpl.keywords = parseTemplateKeywords(body.keywords);
    }
    if (body.permissions !== undefined) {
      tpl.permissions = sanitizeAndroidPermissions(body.permissions);
    }
    if (body.enabled !== undefined) {
      tpl.enabled = Boolean(body.enabled);
    }
    if (typeof body.zipBase64 === "string" && body.zipBase64.trim()) {
      const cleanBase64 = body.zipBase64
        .trim()
        .replace(/^data:application\/(?:zip|x-zip-compressed|octet-stream);base64,/i, "");
      const zipBuffer = Buffer.from(cleanBase64, "base64");
      const parsed = parseZipArchive(zipBuffer);
      tpl.zipBase64 = zipBuffer.toString("base64");
      tpl.fileCount = parsed.fileCount;
      tpl.totalBytes = parsed.totalBytes;
      if (body.fileName) tpl.fileName = String(body.fileName).trim().slice(0, 120);
    }
    tpl.updatedAt = new Date().toISOString();
    saveStoreImmediate(store);
    res.json({ ok: true, template: sanitizeTemplateForPublic(tpl) });
  } catch (err) {
    res.status(400).json({ error: err.message || "Invalid template update." });
  }
});

app.delete("/api/admin/templates/:id", requireAdmin, (req, res) => {
  if (!Array.isArray(store.templates)) store.templates = [];
  if (!Array.isArray(store.disabledSeedIds)) store.disabledSeedIds = [];
  const idx = store.templates.findIndex((t) => t.id === req.params.id);
  if (idx !== -1) {
    store.templates.splice(idx, 1);
    saveStoreImmediate(store);
    return res.json({ ok: true });
  }
  const seedTpl = SEED_TEMPLATES.find((s) => s.id === req.params.id);
  if (seedTpl) {
    if (!store.disabledSeedIds.includes(seedTpl.id)) {
      store.disabledSeedIds.push(seedTpl.id);
    }
    saveStoreImmediate(store);
    return res.json({ ok: true });
  }
  return res.status(404).json({ error: "Template not found." });
});

// --- Admin AI Image Generator Settings & Providers ---
app.get("/api/admin/img-providers", requireAdmin, (_req, res) => {
  const ordered = (Array.isArray(store.imgGenProviders) ? [...store.imgGenProviders] : [])
    .sort((a, b) => (Number(a.priority) || 0) - (Number(b.priority) || 0))
    .map(sanitizeImgGenProviderForAdmin);
  res.json({
    imgGenSettings: getImgGenSettings(),
    imgGenStats: store.imgGenStats || { totalRequests: 0, totalSucceeded: 0, totalFailed: 0 },
    providers: ordered,
  });
});

app.patch("/api/admin/img-settings", requireAdmin, (req, res) => {
  const body = req.body || {};
  if (!store.imgGenSettings) {
    store.imgGenSettings = { enabled: true, limitPerAccount: 5, quotaMode: "daily", maxPromptChars: 500, watermarkCropPercent: 10, cropAllImages: true };
  }
  if (body.enabled !== undefined) store.imgGenSettings.enabled = Boolean(body.enabled);
  if (body.quotaMode !== undefined) {
    store.imgGenSettings.quotaMode = body.quotaMode === "lifetime" ? "lifetime" : "daily";
  }
  if (body.limitPerAccount !== undefined && String(body.limitPerAccount).trim() !== "") {
    const val = Number(body.limitPerAccount);
    if (!Number.isInteger(val) || val < 1 || val > 200) {
      return res.status(400).json({ error: "Limit per account must be a whole number between 1 and 200." });
    }
    store.imgGenSettings.limitPerAccount = val;
  }
  if (body.maxPromptChars !== undefined && String(body.maxPromptChars).trim() !== "") {
    const val = Number(body.maxPromptChars);
    if (!Number.isInteger(val) || val < 60 || val > 1000) {
      return res.status(400).json({ error: "Max prompt characters must be between 60 and 1000." });
    }
    store.imgGenSettings.maxPromptChars = val;
  }
  if (body.watermarkCropPercent !== undefined && String(body.watermarkCropPercent).trim() !== "") {
    const val = Math.round(Number(body.watermarkCropPercent));
    if (!Number.isFinite(val) || val < 0 || val > 20) {
      return res.status(400).json({ error: "Watermark crop percent must be between 0 and 20." });
    }
    store.imgGenSettings.watermarkCropPercent = val;
  }
  if (body.cropAllImages !== undefined) {
    store.imgGenSettings.cropAllImages = Boolean(body.cropAllImages);
  }
  saveStoreImmediate(store);
  res.json({ ok: true, imgGenSettings: getImgGenSettings() });
});

app.post("/api/admin/img-providers", requireAdmin, (req, res) => {
  try {
    if (!Array.isArray(store.imgGenProviders)) store.imgGenProviders = [];
    if (store.imgGenProviders.length >= MAX_IMG_PROVIDERS) {
      return res.status(400).json({ error: `Maximum of ${MAX_IMG_PROVIDERS} image providers reached.` });
    }
    const body = req.body || {};
    const name = String(body.name || "").trim().slice(0, 80);
    if (!name) return res.status(400).json({ error: "Provider name is required." });
    const protocol = IMG_GEN_PROTOCOLS.includes(body.protocol)
      ? body.protocol
      : "openai_images";
    const baseUrl = normalizeImgGenUrl(body.baseUrl);
    const model = String(body.model || "").trim().slice(0, 120);
    const apiKeys = parseApiKeys([
      ...(Array.isArray(body.apiKeys) ? body.apiKeys : [body.apiKeys || ""]),
      body.apiKey || "",
    ]);
    if (!isKeylessImgGenProtocol(protocol) && apiKeys.length === 0) {
      return res.status(400).json({ error: "At least one API key is required for this protocol." });
    }
    const priority = body.priority !== undefined && Number.isFinite(Number(body.priority)) ? Number(body.priority) : 10;
    const provider = {
      id: `img-${Date.now()}-${crypto.randomBytes(3).toString("hex")}`,
      name,
      protocol,
      baseUrl,
      model,
      apiKeys,
      priority,
      enabled: body.enabled !== false,
      timeoutMs: Math.max(10000, Math.min(90000, Number(body.timeoutMs) || IMG_GEN_TIMEOUT_MS)),
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    };
    store.imgGenProviders.push(provider);
    saveStoreImmediate(store);
    res.status(201).json({ ok: true, provider: sanitizeImgGenProviderForAdmin(provider) });
  } catch (err) {
    res.status(400).json({ error: err.message || "Invalid image provider config." });
  }
});

app.patch("/api/admin/img-providers/:id", requireAdmin, (req, res) => {
  if (!Array.isArray(store.imgGenProviders)) store.imgGenProviders = [];
  const provider = store.imgGenProviders.find((p) => p.id === req.params.id);
  if (!provider) return res.status(404).json({ error: "Image provider not found." });
  try {
    const body = req.body || {};
    if (body.name !== undefined) provider.name = String(body.name).trim().slice(0, 80) || provider.name;
    if (body.protocol !== undefined && IMG_GEN_PROTOCOLS.includes(body.protocol)) {
      provider.protocol = body.protocol;
    }
    if (body.baseUrl !== undefined) provider.baseUrl = normalizeImgGenUrl(body.baseUrl);
    if (body.model !== undefined) provider.model = String(body.model).trim().slice(0, 120);
    if (body.priority !== undefined && Number.isFinite(Number(body.priority))) provider.priority = Number(body.priority);
    if (body.enabled !== undefined) provider.enabled = Boolean(body.enabled);
    if (body.appendApiKeys !== undefined && String(body.appendApiKeys).trim()) {
      provider.apiKeys = parseApiKeys([...(provider.apiKeys || []), body.appendApiKeys]);
    } else if (body.apiKeys !== undefined && String(Array.isArray(body.apiKeys) ? body.apiKeys.join(",") : body.apiKeys).trim()) {
      provider.apiKeys = parseApiKeys(body.apiKeys);
    }
    for (const keyId of [...keyCooldownUntilMs.keys()]) {
      if (keyId.startsWith(`img:${provider.id}:`)) keyCooldownUntilMs.delete(keyId);
    }
    saveStoreImmediate(store);
    res.json({ ok: true, provider: sanitizeImgGenProviderForAdmin(provider) });
  } catch (err) {
    res.status(400).json({ error: err.message || "Invalid image provider update." });
  }
});

app.delete("/api/admin/img-providers/:id", requireAdmin, (req, res) => {
  if (!Array.isArray(store.imgGenProviders)) store.imgGenProviders = [];
  const idx = store.imgGenProviders.findIndex((p) => p.id === req.params.id);
  if (idx === -1) return res.status(404).json({ error: "Image provider not found." });
  store.imgGenProviders.splice(idx, 1);
  for (const keyId of [...keyCooldownUntilMs.keys()]) {
    if (keyId.startsWith(`img:${req.params.id}:`)) keyCooldownUntilMs.delete(keyId);
  }
  saveStoreImmediate(store);
  res.json({ ok: true });
});

app.post("/api/admin/img-providers/:id/test", requireAdmin, async (req, res) => {
  if (!Array.isArray(store.imgGenProviders)) store.imgGenProviders = [];
  const provider = store.imgGenProviders.find((p) => p.id === req.params.id);
  if (!provider) return res.status(404).json({ error: "Image provider not found." });

  for (const keyId of [...keyCooldownUntilMs.keys()]) {
    if (keyId.startsWith(`img:${provider.id}:`)) keyCooldownUntilMs.delete(keyId);
  }
  const dims = dimensionsForAspect("1:1", provider.baseUrl);
  const outcome = await callImgGenProvider(provider, "minimalist glowing crystal cube on dark desk", dims);
  saveStoreImmediate(store);
  res.json({
    ok: outcome.ok,
    latencyMs: outcome.latencyMs,
    mime: outcome.ok ? outcome.mime : "",
    bytes: outcome.ok && outcome.buffer ? outcome.buffer.length : 0,
    error: outcome.ok ? "" : outcome.error,
    provider: sanitizeImgGenProviderForAdmin(provider),
  });
});

app.post("/api/admin/users/:uid/ban", requireAdmin, (req, res) => {
  const user = store.users[req.params.uid];
  if (!user) return res.status(404).json({ error: "User not found." });
  user.banned = Boolean(req.body?.banned);
  saveStoreImmediate(store);
  res.json({ ok: true, banned: user.banned });
});

// --- Admin Live Notifications & Broadcast ---
app.get("/api/admin/notifications", requireAdmin, (_req, res) => {
  res.json({
    notifications: Array.isArray(store.notifications) ? store.notifications : [],
    announcementEnabled: Boolean(store.settings.announcementEnabled),
    announcementText: String(store.settings.announcementText || ""),
  });
});

app.post("/api/admin/notifications", requireAdmin, (req, res) => {
  const title = String(req.body?.title || "").trim().slice(0, 80);
  const message = String(req.body?.message || "").trim().slice(0, 400);
  const rawType = String(req.body?.type || "info").trim().toLowerCase();
  const type = ["info", "update", "promo", "alert"].includes(rawType) ? rawType : "info";
  if (!title) return res.status(400).json({ error: "Notification title is required." });
  if (!message) return res.status(400).json({ error: "Notification message is required." });

  const notif = {
    id: `n-${Date.now()}-${crypto.randomBytes(3).toString("hex")}`,
    title,
    message,
    type,
    createdAt: new Date().toISOString(),
  };
  if (!Array.isArray(store.notifications)) store.notifications = [];
  store.notifications.unshift(notif);
  if (store.notifications.length > MAX_NOTIFICATIONS) {
    store.notifications.length = MAX_NOTIFICATIONS;
  }
  saveStoreImmediate(store);
  res.status(201).json({ ok: true, notification: notif });
});

app.delete("/api/admin/notifications/:id", requireAdmin, (req, res) => {
  if (!Array.isArray(store.notifications)) store.notifications = [];
  const idx = store.notifications.findIndex((n) => n.id === req.params.id);
  if (idx === -1) return res.status(404).json({ error: "Notification not found." });
  store.notifications.splice(idx, 1);
  saveStoreImmediate(store);
  res.json({ ok: true });
});

app.delete("/api/admin/notifications", requireAdmin, (_req, res) => {
  store.notifications = [];
  saveStoreImmediate(store);
  res.json({ ok: true });
});

// --- Admin Device Locks (1 Gmail per Device) ---
app.get("/api/admin/devices", requireAdmin, (req, res) => {
  const search = String(req.query.q || "").trim().toLowerCase();
  const entries = Object.entries(store.deviceBindings || {})
    .map(([deviceId, info]) => ({
      deviceId,
      uid: info?.uid || "",
      email: info?.email || store.users[info?.uid]?.email || "",
      name: info?.name || store.users[info?.uid]?.name || "",
      boundAt: info?.boundAt || null,
      lastSeenAt: info?.lastSeenAt || null,
      banned: Boolean(store.users[info?.uid]?.banned),
    }))
    .filter((d) => {
      if (!search) return true;
      return (
        d.deviceId.toLowerCase().includes(search) ||
        d.email.toLowerCase().includes(search) ||
        d.name.toLowerCase().includes(search) ||
        d.uid.toLowerCase().includes(search)
      );
    })
    .sort((a, b) => String(b.lastSeenAt || "").localeCompare(String(a.lastSeenAt || "")))
    .slice(0, 200);
  res.json({
    devices: entries,
    enforceOneAccountPerDevice: store.settings.enforceOneAccountPerDevice !== false,
  });
});

app.delete("/api/admin/devices/:deviceId", requireAdmin, (req, res) => {
  const deviceId = sanitizeDeviceId(req.params.deviceId);
  if (!deviceId || !store.deviceBindings[deviceId]) {
    return res.status(404).json({ error: "Device binding not found." });
  }
  const boundUid = store.deviceBindings[deviceId].uid;
  delete store.deviceBindings[deviceId];
  if (boundUid && store.users[boundUid] && store.users[boundUid].deviceId === deviceId) {
    store.users[boundUid].deviceId = "";
  }
  saveStoreImmediate(store);
  res.json({ ok: true });
});

app.get("/api/admin/reports", requireAdmin, (_req, res) => {
  res.json({ reports: store.reports.slice(0, 200) });
});

app.delete("/api/admin/reports/:id", requireAdmin, (req, res) => {
  const idx = store.reports.findIndex((r) => r.id === req.params.id);
  if (idx === -1) return res.status(404).json({ error: "Report not found." });
  store.reports.splice(idx, 1);
  saveStoreImmediate(store);
  res.json({ ok: true });
});

app.get("/api/admin/logs", requireAdmin, (_req, res) => {
  res.json({ logs: store.logs.slice(0, MAX_LOGS) });
});

app.delete("/api/admin/logs", requireAdmin, (_req, res) => {
  store.logs = [];
  saveStoreImmediate(store);
  res.json({ ok: true });
});

// Export config backup (raw API keys excluded unless ?includeKeys=1 is explicitly requested by admin)
app.get("/api/admin/export", requireAdmin, (req, res) => {
  const includeKeys = req.query.includeKeys === "1";
  res.set("Cache-Control", "no-store");
  res.json({
    exportedAt: new Date().toISOString(),
    includesApiKeys: includeKeys,
    settings: store.settings,
    imgGenSettings: getImgGenSettings(),
    imgGenProviders: (Array.isArray(store.imgGenProviders) ? store.imgGenProviders : []).map((p) => {
      const directKeys = parseApiKeys([...(Array.isArray(p.apiKeys) ? p.apiKeys : []), p.apiKey || ""]);
      const out = {
        id: p.id,
        name: p.name,
        protocol: p.protocol || "openai_images",
        baseUrl: p.baseUrl,
        model: p.model || "",
        priority: p.priority,
        enabled: p.enabled,
        timeoutMs: p.timeoutMs,
      };
      if (includeKeys && directKeys.length > 0) out.apiKeys = directKeys;
      return out;
    }),
    providers: store.providers.map((p) => {
      const directKeys = parseApiKeys([
        ...(Array.isArray(p.apiKeys) ? p.apiKeys : []),
        p.apiKey || "",
      ]);
      const base = {
        id: p.id,
        name: p.name,
        type: p.type,
        baseUrl: p.baseUrl,
        model: p.model || "",
        priority: p.priority,
        pinned: isProviderPinned(p),
        enabled: p.enabled,
        timeoutMs: p.timeoutMs,
        maxTokens: p.maxTokens,
        temperature: typeof p.temperature === "number" ? p.temperature : null,
        envKeyName: p.envKeyName || "",
        hadApiKey: effectiveProviderKeys(p).length > 0,
        keyCount: effectiveProviderKeys(p).length,
      };
      if (includeKeys && directKeys.length > 0) {
        base.apiKeys = directKeys;
      }
      return base;
    }),
    templates: (Array.isArray(store.templates) ? store.templates : []).slice(0, MAX_TEMPLATES),
  });
});

// Restore settings and/or providers from an exported JSON backup
app.post("/api/admin/import", requireAdmin, (req, res) => {
  try {
    const body = req.body || {};
    const mode = body.mode === "replace" ? "replace" : "merge";

    if (body.settings && typeof body.settings === "object") {
      const s = body.settings;
      if (s.dailyLimit !== undefined && Number.isInteger(Number(s.dailyLimit))) {
        store.settings.dailyLimit = Math.max(1, Math.min(5000, Number(s.dailyLimit)));
      }
      if (s.maxPromptChars !== undefined && Number.isInteger(Number(s.maxPromptChars))) {
        store.settings.maxPromptChars = Math.max(100, Math.min(8000, Number(s.maxPromptChars)));
      }
      if (s.maxAppsPerUser !== undefined && Number.isInteger(Number(s.maxAppsPerUser))) {
        store.settings.maxAppsPerUser = Math.max(1, Math.min(20, Number(s.maxAppsPerUser)));
      }
      if (s.maintenanceMode !== undefined) {
        store.settings.maintenanceMode = Boolean(s.maintenanceMode);
      }
      if (s.announcementEnabled !== undefined) {
        store.settings.announcementEnabled = Boolean(s.announcementEnabled);
      }
      if (typeof s.announcementText === "string") {
        store.settings.announcementText = s.announcementText.trim().slice(0, 240);
      }
      if (s.enforceOneAccountPerDevice !== undefined) {
        store.settings.enforceOneAccountPerDevice = Boolean(s.enforceOneAccountPerDevice);
      }
      if (s.autoSmartRouting !== undefined) {
        store.settings.autoSmartRouting = Boolean(s.autoSmartRouting);
      }
      if (typeof s.systemPrompt === "string" && s.systemPrompt.trim()) {
        store.settings.systemPrompt = s.systemPrompt.trim().slice(0, 2000);
      }
      if (typeof s.busyMessage === "string" && s.busyMessage.trim()) {
        store.settings.busyMessage = s.busyMessage.trim().slice(0, 300);
      }
      if (typeof s.dailyLimitMessage === "string" && s.dailyLimitMessage.trim()) {
        store.settings.dailyLimitMessage = s.dailyLimitMessage.trim().slice(0, 300);
      }
    }

    if (body.imgGenSettings && typeof body.imgGenSettings === "object") {
      const is = body.imgGenSettings;
      if (!store.imgGenSettings) store.imgGenSettings = { enabled: true, limitPerAccount: 5, quotaMode: "daily", maxPromptChars: 500, watermarkCropPercent: 10, cropAllImages: true };
      if (is.enabled !== undefined) store.imgGenSettings.enabled = Boolean(is.enabled);
      if (is.quotaMode === "daily" || is.quotaMode === "lifetime") store.imgGenSettings.quotaMode = is.quotaMode;
      if (is.limitPerAccount !== undefined && Number.isInteger(Number(is.limitPerAccount))) {
        store.imgGenSettings.limitPerAccount = Math.max(1, Math.min(200, Number(is.limitPerAccount)));
      }
      if (is.maxPromptChars !== undefined && Number.isInteger(Number(is.maxPromptChars))) {
        store.imgGenSettings.maxPromptChars = Math.max(60, Math.min(1000, Number(is.maxPromptChars)));
      }
      if (is.watermarkCropPercent !== undefined && Number.isFinite(Number(is.watermarkCropPercent))) {
        store.imgGenSettings.watermarkCropPercent = Math.max(0, Math.min(20, Math.round(Number(is.watermarkCropPercent))));
      }
      if (is.cropAllImages !== undefined) {
        store.imgGenSettings.cropAllImages = Boolean(is.cropAllImages);
      }
    }

    if (Array.isArray(body.imgGenProviders)) {
      if (!Array.isArray(store.imgGenProviders)) store.imgGenProviders = [];
      for (const ip of body.imgGenProviders.slice(0, MAX_IMG_PROVIDERS)) {
        if (!ip || typeof ip !== "object" || !ip.name || !ip.baseUrl) continue;
        try {
          const baseUrl = normalizeImgGenUrl(ip.baseUrl);
          const id = String(ip.id || "").trim().slice(0, 80) || `img-${Date.now()}-${crypto.randomBytes(3).toString("hex")}`;
          const protocol = IMG_GEN_PROTOCOLS.includes(ip.protocol) ? ip.protocol : "openai_images";
          const existingImg = store.imgGenProviders.find((p) => p.id === id);
          const keys = parseApiKeys([...(Array.isArray(ip.apiKeys) ? ip.apiKeys : [ip.apiKeys || ""]), ip.apiKey || ""]);
          if (existingImg) {
            existingImg.name = String(ip.name).trim().slice(0, 80);
            existingImg.baseUrl = baseUrl;
            existingImg.model = String(ip.model || "").trim().slice(0, 120);
            existingImg.protocol = protocol;
            if (keys.length > 0) existingImg.apiKeys = keys;
          } else if ((isKeylessImgGenProtocol(protocol) || keys.length > 0) && store.imgGenProviders.length < MAX_IMG_PROVIDERS) {
            store.imgGenProviders.push({
              id,
              name: String(ip.name).trim().slice(0, 80),
              protocol,
              baseUrl,
              model: String(ip.model || "").trim().slice(0, 120),
              apiKeys: keys,
              priority: Number.isFinite(Number(ip.priority)) ? Number(ip.priority) : 10,
              enabled: ip.enabled !== false,
              timeoutMs: Math.max(10000, Math.min(90000, Number(ip.timeoutMs) || IMG_GEN_TIMEOUT_MS)),
              lastStatus: "unknown",
              lastLatencyMs: null,
              lastError: "",
              lastCheckedAt: null,
              successCount: 0,
              failureCount: 0,
            });
          }
        } catch {
          // skip invalid entry
        }
      }
    }

    const rawIncoming = Array.isArray(body)
      ? body
      : Array.isArray(body.providers)
        ? body.providers
        : [];
    const sanitizedList = [];
    let skippedCount = 0;
    for (const item of rawIncoming.slice(0, MAX_PROVIDERS)) {
      if (!item || typeof item !== "object") {
        skippedCount += 1;
        continue;
      }
      try {
        const name = String(item.name || "").trim().slice(0, 80);
        if (!name) {
          skippedCount += 1;
          continue;
        }
        const type = normalizeProviderType(item.type, item.baseUrl);
        const baseUrl = normalizeProviderUrl(item.baseUrl, type);
        const id =
          String(item.id || "").trim().slice(0, 80) ||
          `custom-${Date.now()}-${crypto.randomBytes(3).toString("hex")}`;
        const rawTemp = item.temperature;
        const parsedTemp =
          rawTemp === null || rawTemp === undefined || String(rawTemp).trim() === ""
            ? null
            : Number(rawTemp);
        sanitizedList.push({
          id,
          name,
          type,
          baseUrl,
          model: String(item.model || "").trim().slice(0, 120),
          apiKey: "",
          apiKeys: parseApiKeys([
            ...(Array.isArray(item.apiKeys) ? item.apiKeys : [item.apiKeys || ""]),
            item.apiKey || "",
          ]),
          envKeyName: String(item.envKeyName || "").trim().slice(0, 60),
          priority: Number.isFinite(Number(item.priority)) ? Number(item.priority) : 50,
          pinned: typeof item.pinned === "boolean" ? item.pinned : undefined,
          enabled: item.enabled !== false,
          timeoutMs: Math.max(5000, Math.min(60000, Number(item.timeoutMs) || 22000)),
          maxTokens: Math.max(64, Math.min(4096, Number(item.maxTokens) || 800)),
          temperature:
            parsedTemp !== null && Number.isFinite(parsedTemp)
              ? Math.max(0, Math.min(2, parsedTemp))
              : null,
          lastStatus: "unknown",
          lastLatencyMs: null,
          avgLatencyMs: null,
          lastError: "",
          lastCheckedAt: null,
          lastSuccessAt: null,
          successCount: 0,
          failureCount: 0,
          consecutiveFailures: 0,
        });
      } catch {
        skippedCount += 1;
      }
    }

    let importedCount = 0;
    if (mode === "replace" && sanitizedList.length > 0) {
      store.providers = sanitizedList;
      cooldownUntilMs.clear();
      keyCooldownUntilMs.clear();
      keyCursorMap.clear();
      importedCount = sanitizedList.length;
    } else {
      for (const incoming of sanitizedList) {
        const existing = store.providers.find((p) => p.id === incoming.id);
        if (existing) {
          const endpointChanged =
            existing.baseUrl !== incoming.baseUrl ||
            (existing.model || "") !== (incoming.model || "") ||
            existing.type !== incoming.type;
          existing.name = incoming.name;
          existing.type = incoming.type;
          existing.baseUrl = incoming.baseUrl;
          existing.model = incoming.model;
          existing.priority = incoming.priority;
          if (typeof incoming.pinned === "boolean") {
            existing.pinned = incoming.pinned;
          }
          existing.enabled = incoming.enabled;
          existing.timeoutMs = incoming.timeoutMs;
          existing.maxTokens = incoming.maxTokens;
          existing.temperature = incoming.temperature;
          if (incoming.envKeyName && !existing.envKeyName) {
            existing.envKeyName = incoming.envKeyName;
          }
          if (incoming.apiKeys.length > 0) {
            existing.apiKey = "";
            existing.apiKeys = incoming.apiKeys;
            // Clear cooldowns for refreshed keys so probe tests them immediately
            cooldownUntilMs.delete(existing.id);
            existing.consecutiveFailures = 0;
          }
          if (endpointChanged) {
            existing.avgLatencyMs = null;
            existing.lastLatencyMs = null;
            existing.lastStatus = "unknown";
            existing.lastError = "";
            existing.lastCheckedAt = null;
            existing.lastSuccessAt = null;
            existing.successCount = 0;
            existing.failureCount = 0;
            existing.consecutiveFailures = 0;
            cooldownUntilMs.delete(existing.id);
          }
          importedCount += 1;
        } else if (store.providers.length < MAX_PROVIDERS) {
          store.providers.push(incoming);
          importedCount += 1;
        } else {
          skippedCount += 1;
        }
      }
    }

    if (Array.isArray(body.templates)) {
      if (!Array.isArray(store.templates)) store.templates = [];
      for (const t of body.templates.slice(0, MAX_TEMPLATES)) {
        if (!t || typeof t !== "object" || !t.name || !t.zipBase64) continue;
        try {
          const parsed = parseZipArchive(Buffer.from(String(t.zipBase64), "base64"));
          const id = String(t.id || "").trim() || `tpl-${Date.now()}-${crypto.randomBytes(3).toString("hex")}`;
          const existingTpl = store.templates.find((x) => x.id === id);
          if (existingTpl) {
            existingTpl.name = String(t.name).trim().slice(0, 80);
            existingTpl.slug = slugifyTemplateName(existingTpl.name);
            existingTpl.description = String(t.description || "").trim().slice(0, 300);
            existingTpl.keywords = parseTemplateKeywords(t.keywords);
            existingTpl.permissions = sanitizeAndroidPermissions(t.permissions);
            existingTpl.zipBase64 = String(t.zipBase64);
            existingTpl.fileCount = parsed.fileCount;
            existingTpl.totalBytes = parsed.totalBytes;
            existingTpl.enabled = t.enabled !== false;
            existingTpl.updatedAt = new Date().toISOString();
          } else if (store.templates.length < MAX_TEMPLATES) {
            store.templates.push({
              id,
              name: String(t.name).trim().slice(0, 80),
              slug: slugifyTemplateName(String(t.name)),
              description: String(t.description || "").trim().slice(0, 300),
              keywords: parseTemplateKeywords(t.keywords),
              permissions: sanitizeAndroidPermissions(t.permissions),
              fileName: String(t.fileName || "template.zip").slice(0, 120),
              fileCount: parsed.fileCount,
              totalBytes: parsed.totalBytes,
              zipBase64: String(t.zipBase64),
              enabled: t.enabled !== false,
              createdAt: t.createdAt || new Date().toISOString(),
              updatedAt: new Date().toISOString(),
            });
          }
        } catch {
          // skip invalid template entry
        }
      }
    }

    saveStoreImmediate(store);

    // Automatically discover speed & working health of imported providers (ignores static priority)
    let autoProbeStarted = false;
    if (isAutoSmartRoutingEnabled() && importedCount > 0) {
      autoProbeStarted = startBackgroundSmartProbe(sanitizedList);
    }

    res.json({
      ok: true,
      importedProviders: importedCount,
      skippedProviders: skippedCount,
      totalProviders: store.providers.length,
      autoSmartRouting: isAutoSmartRoutingEnabled(),
      autoProbeStarted,
      probeStatus: smartProbeState,
    });
  } catch (err) {
    res.status(400).json({ error: err.message || "Invalid backup JSON." });
  }
});

app.use((err, _req, res, _next) => {
  if (err && err.type === "entity.parse.failed") {
    return res.status(400).json({ error: "Invalid JSON body." });
  }
  console.error("Unhandled server error:", err?.message || err);
  return res.status(500).json({ error: "Internal server error." });
});

async function bootstrap() {
  await hydrateStoreFromRemote();
  mergeEnvProviders();

  app.listen(PORT, () => {
    console.log(`Buildx AI backend running on port ${PORT}`);
    console.log(`Admin panel available at /admin`);
    console.log(`Keep-alive endpoint available at /ping`);
    console.log(`Firebase Auth verification: ${FIREBASE_PROJECT_ID ? "enabled" : "MISSING FIREBASE_PROJECT_ID"}`);
    console.log(`Admin password configured: ${ADMIN_PASSWORD ? "yes" : "MISSING ADMIN_PASSWORD"}`);
    console.log(`Loaded templates: ${Array.isArray(store.templates) ? store.templates.length : 0}`);
    console.log(`Persistent storage: ${HAS_UPSTASH_REDIS ? `Upstash Redis (${remoteSyncStatus})` : "local disk (ephemeral on Render free tier)"}`);

    // Optional self-keep-alive ping (set KEEP_ALIVE_URL=https://your-service.onrender.com/ping)
    // Note: For most reliable 24/7 uptime on Render free tier, also add an external free ping on cron-job.org / UptimeRobot.
    if (KEEP_ALIVE_URL) {
      try {
        const targetUrl = new URL(KEEP_ALIVE_URL);
        if (targetUrl.protocol === "https:") {
          const pingTarget = targetUrl.pathname === "/" ? `${targetUrl.origin}/ping` : targetUrl.toString();
          const timer = setInterval(async () => {
            try {
              await assertPublicHost(pingTarget);
              const ctrl = new AbortController();
              const t = setTimeout(() => ctrl.abort(), 10_000);
              await fetch(pingTarget, { method: "GET", signal: ctrl.signal, redirect: "error" }).finally(() =>
                clearTimeout(t)
              );
            } catch {
              // Silent ignore on transient network hiccup
            }
          }, KEEP_ALIVE_INTERVAL_MS);
          timer.unref();
          console.log(`Self keep-alive enabled every 13m -> ${pingTarget}`);
        }
      } catch {
        console.warn("Invalid KEEP_ALIVE_URL skipped.");
      }
    }
  });
}

bootstrap().catch((err) => {
  console.error("Fatal startup error:", err);
  process.exit(1);
});
