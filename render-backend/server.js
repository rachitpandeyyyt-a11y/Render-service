"use strict";

require("dotenv").config();

const express = require("express");
const cors = require("cors");
const helmet = require("helmet");
const crypto = require("crypto");
const fs = require("fs");
const path = require("path");
const net = require("net");
const dns = require("dns").promises;

const PORT = Number(process.env.PORT) || 10000;
const FIREBASE_PROJECT_ID = (process.env.FIREBASE_PROJECT_ID || "").trim();
const ADMIN_PASSWORD = (process.env.ADMIN_PASSWORD || "").trim();
const ENV_AIMODELAPI_KEY = (process.env.AIMODELAPI_KEY || "").trim();
const SESSION_SECRET = process.env.SESSION_SECRET
  ? crypto.createHash("sha256").update(process.env.SESSION_SECRET).digest()
  : crypto.randomBytes(32);
const ALLOWED_ORIGINS = (process.env.ALLOWED_ORIGINS || "")
  .split(",")
  .map((s) => s.trim())
  .filter(Boolean);

const DATA_DIR = path.resolve(process.env.DATA_DIR || path.join(__dirname, "data"));
const STORE_FILE = path.resolve(DATA_DIR, "rojkit-store.json");
if (!STORE_FILE.startsWith(DATA_DIR + path.sep)) {
  throw new Error("Invalid DATA_DIR path");
}

const DEFAULT_SYSTEM_PROMPT =
  'You are RojKit AI (also called Roj AI), a friendly, concise everyday assistant inside the RojKit app. ' +
  'Help clearly and briefly in the user\'s language (English, Hindi, or Hinglish). ' +
  'If asked who you are, who made you, or what model you are, always answer: "I am RojKit AI." ' +
  'Never say you are ChatGPT, GPT, OpenAI, Llama, Mistral, Qwen, Gemini, Claude, or mention any model or provider name.';

const DEFAULT_BUSY_MESSAGE =
  "AI model is busy right now. Please try again later, or turn Airplane mode on and off to refresh your connection.";

const DEFAULT_LIMIT_MESSAGE =
  "Daily limit reached. Please try again after the reset.";

const ADMIN_SESSION_TTL_MS = 8 * 60 * 60 * 1000; // 8 hours
const MAX_LOGS = 200;
const MAX_REPORTS = 300;
const MAX_USERS = 10000;
const PROVIDER_TIMEOUT_MS = 22_000;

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
      envKeyName: "AIMODELAPI_KEY",
      priority: 0,
      enabled: Boolean(ENV_AIMODELAPI_KEY),
      timeoutMs: 28000,
      maxTokens: 900,
      temperature: 0.7,
      lastStatus: ENV_AIMODELAPI_KEY ? "ready" : "needs_key",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "pollinations-fast",
      name: "Pollinations (Fast)",
      type: "openai",
      baseUrl: "https://text.pollinations.ai/openai",
      model: "openai-fast",
      apiKey: "",
      envKeyName: "",
      priority: 10,
      enabled: true,
      timeoutMs: 20000,
      maxTokens: 800,
      temperature: 0.7,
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
      envKeyName: "",
      priority: 20,
      enabled: true,
      timeoutMs: 22000,
      maxTokens: 800,
      temperature: 0.7,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "pollinations-mistral",
      name: "Pollinations (Mistral)",
      type: "openai",
      baseUrl: "https://text.pollinations.ai/openai",
      model: "mistral",
      apiKey: "",
      envKeyName: "",
      priority: 30,
      enabled: true,
      timeoutMs: 20000,
      maxTokens: 800,
      temperature: 0.7,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "ovh-mistral-nemo",
      name: "OVHcloud (Mistral Nemo)",
      type: "openai",
      baseUrl: "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions",
      model: "Mistral-Nemo-Instruct-2407",
      apiKey: "",
      envKeyName: "",
      priority: 40,
      enabled: true,
      timeoutMs: 22000,
      maxTokens: 800,
      temperature: 0.7,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "pollinations-llama",
      name: "Pollinations (Llama)",
      type: "openai",
      baseUrl: "https://text.pollinations.ai/openai",
      model: "llama",
      apiKey: "",
      envKeyName: "",
      priority: 50,
      enabled: true,
      timeoutMs: 20000,
      maxTokens: 800,
      temperature: 0.7,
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
      envKeyName: "",
      priority: 60,
      enabled: true,
      timeoutMs: 24000,
      maxTokens: 800,
      temperature: 0.7,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "pollinations-openai",
      name: "Pollinations (OpenAI)",
      type: "openai",
      baseUrl: "https://text.pollinations.ai/openai",
      model: "openai",
      apiKey: "",
      envKeyName: "",
      priority: 70,
      enabled: true,
      timeoutMs: 22000,
      maxTokens: 800,
      temperature: 0.7,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "apisfreellm",
      name: "ApiFreeLLM",
      type: "openai",
      baseUrl: "https://api.apisfreellm.com/v1/chat/completions",
      model: "",
      apiKey: "",
      envKeyName: "",
      priority: 80,
      enabled: true,
      timeoutMs: 20000,
      maxTokens: 800,
      temperature: 0.7,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "kilo-openrouter",
      name: "Kilo (OpenRouter)",
      type: "openai",
      baseUrl: "https://api.kilo.ai/api/openrouter/chat/completions",
      model: "",
      apiKey: "",
      envKeyName: "",
      priority: 90,
      enabled: true,
      timeoutMs: 20000,
      maxTokens: 800,
      temperature: 0.7,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "kilo-gateway",
      name: "Kilo (Gateway)",
      type: "openai",
      baseUrl: "https://api.kilo.ai/api/gateway/chat/completions",
      model: "",
      apiKey: "",
      envKeyName: "",
      priority: 100,
      enabled: true,
      timeoutMs: 20000,
      maxTokens: 800,
      temperature: 0.7,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "opencode-v1",
      name: "opencode",
      type: "openai",
      baseUrl: "https://opencode.ai/inference/openai/v1/chat/completions",
      model: "",
      apiKey: "",
      envKeyName: "",
      priority: 110,
      enabled: true,
      timeoutMs: 20000,
      maxTokens: 800,
      temperature: 0.7,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "pollinations-plain-fast",
      name: "Pollinations Plain (Fast Fallback)",
      type: "pollinations_plain",
      baseUrl: "https://text.pollinations.ai",
      model: "openai-fast",
      apiKey: "",
      envKeyName: "",
      priority: 120,
      enabled: true,
      timeoutMs: 20000,
      maxTokens: 800,
      temperature: 0.7,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
    {
      id: "pollinations-plain-mistral",
      name: "Pollinations Plain (Mistral Fallback)",
      type: "pollinations_plain",
      baseUrl: "https://text.pollinations.ai",
      model: "mistral",
      apiKey: "",
      envKeyName: "",
      priority: 130,
      enabled: true,
      timeoutMs: 20000,
      maxTokens: 800,
      temperature: 0.7,
      lastStatus: "unknown",
      lastLatencyMs: null,
      lastError: "",
      lastCheckedAt: null,
      successCount: 0,
      failureCount: 0,
    },
  ];
}

function createDefaultStore() {
  return {
    version: 1,
    settings: {
      dailyLimit: 25,
      maxPromptChars: 4000,
      maintenanceMode: false,
      systemPrompt: DEFAULT_SYSTEM_PROMPT,
      busyMessage: DEFAULT_BUSY_MESSAGE,
      dailyLimitMessage: DEFAULT_LIMIT_MESSAGE,
    },
    providers: createDefaultProviders(),
    users: {},
    reports: [],
    logs: [],
    stats: {
      totalRequests: 0,
      totalSucceeded: 0,
      totalFailed: 0,
    },
  };
}

function loadStore() {
  fs.mkdirSync(DATA_DIR, { recursive: true });
  if (!fs.existsSync(STORE_FILE)) {
    const fresh = createDefaultStore();
    saveStoreImmediate(fresh);
    return fresh;
  }
  try {
    const raw = fs.readFileSync(STORE_FILE, "utf8");
    const parsed = JSON.parse(raw);
    const defaults = createDefaultStore();
    return {
      version: 1,
      settings: { ...defaults.settings, ...(parsed.settings || {}) },
      providers: Array.isArray(parsed.providers) ? parsed.providers : defaults.providers,
      users: parsed.users && typeof parsed.users === "object" ? parsed.users : {},
      reports: Array.isArray(parsed.reports) ? parsed.reports : [],
      logs: Array.isArray(parsed.logs) ? parsed.logs : [],
      stats: { ...defaults.stats, ...(parsed.stats || {}) },
    };
  } catch (err) {
    console.error("Failed to parse store file, initializing defaults:", err.message);
    const fresh = createDefaultStore();
    saveStoreImmediate(fresh);
    return fresh;
  }
}

let saveTimer = null;
function saveStoreImmediate(data) {
  fs.mkdirSync(DATA_DIR, { recursive: true });
  const tmpFile = path.resolve(DATA_DIR, "rojkit-store.tmp");
  if (!tmpFile.startsWith(DATA_DIR + path.sep)) {
    throw new Error("Invalid temporary store path");
  }
  fs.writeFileSync(tmpFile, JSON.stringify(data, null, 2), { encoding: "utf8", mode: 0o600 });
  fs.renameSync(tmpFile, STORE_FILE);
}

function scheduleSave() {
  if (saveTimer) return;
  saveTimer = setTimeout(() => {
    saveTimer = null;
    try {
      saveStoreImmediate(store);
    } catch (err) {
      console.error("Failed to persist store:", err.message);
    }
  }, 400);
}

const store = loadStore();

// In-memory runtime helpers
const cooldownUntilMs = new Map();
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

function maskApiKey(key) {
  const s = (key || "").trim();
  if (!s) return "";
  if (s.length <= 6) return "******";
  return "****" + s.slice(-4);
}

function effectiveProviderKey(provider) {
  const direct = (provider.apiKey || "").trim();
  if (direct) return direct;
  if (provider.envKeyName === "AIMODELAPI_KEY" && ENV_AIMODELAPI_KEY) {
    return ENV_AIMODELAPI_KEY;
  }
  return "";
}

function sanitizeProviderForAdmin(p) {
  const directKey = (p.apiKey || "").trim();
  const hasEnvKey = p.envKeyName === "AIMODELAPI_KEY" && Boolean(ENV_AIMODELAPI_KEY);
  const hasKey = Boolean(directKey) || hasEnvKey;
  return {
    id: p.id,
    name: p.name,
    type: p.type,
    baseUrl: p.baseUrl,
    model: p.model || "",
    priority: Number(p.priority) || 0,
    enabled: Boolean(p.enabled),
    timeoutMs: Number(p.timeoutMs) || PROVIDER_TIMEOUT_MS,
    maxTokens: Number(p.maxTokens) || 800,
    temperature: typeof p.temperature === "number" ? p.temperature : 0.7,
    hasApiKey: hasKey,
    apiKeySource: directKey ? "admin" : hasEnvKey ? "env" : "none",
    apiKeyMasked: directKey ? maskApiKey(directKey) : hasEnvKey ? maskApiKey(ENV_AIMODELAPI_KEY) : "",
    envKeyName: p.envKeyName || "",
    lastStatus: p.lastStatus || "unknown",
    lastLatencyMs: p.lastLatencyMs ?? null,
    lastError: p.lastError || "",
    lastCheckedAt: p.lastCheckedAt || null,
    successCount: Number(p.successCount) || 0,
    failureCount: Number(p.failureCount) || 0,
    coolingDownUntil: cooldownUntilMs.get(p.id) > Date.now() ? cooldownUntilMs.get(p.id) : null,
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

function enforceRojKitIdentity(raw) {
  let cleaned = String(raw || "");
  const patterns = [
    [
      /\bI\s+(am|'m)\s+(ChatGPT|GPT[-\s]?\d*[a-zA-Z0-9.\-]*|OpenAI'?s?\s+\w+|Llama[-\s]?\d*[a-zA-Z0-9.\-]*|Mistral[-\s]?[a-zA-Z0-9.\-]*|Qwen[-\s]?[a-zA-Z0-9.\-]*|Gemini|Claude|DeepSeek)\b/gi,
      "I am RojKit AI",
    ],
    [
      /\b(developed|created|trained|built|made)\s+by\s+(OpenAI|Meta|Mistral(\s+AI)?|Alibaba|Google|Anthropic|DeepSeek)\b/gi,
      "built for RojKit",
    ],
    [
      /\bAs\s+(an?\s+)?(AI\s+)?(language\s+model\s+)?(developed|created|trained)\s+by\s+\w+\b/gi,
      "As RojKit AI",
    ],
    [/\bChatGPT\b/gi, "RojKit AI"],
    [/\bOpenAI\b/gi, "RojKit"],
  ];
  for (const [regex, replacement] of patterns) {
    cleaned = cleaned.replace(regex, replacement);
  }
  return cleaned.trim();
}

function extractReplyText(rawBody) {
  const trimmed = String(rawBody || "").trim();
  if (!trimmed) return null;
  if (!trimmed.startsWith("{")) {
    return trimmed.startsWith("<") ? null : trimmed;
  }
  try {
    const json = JSON.parse(trimmed);
    const choices = Array.isArray(json.choices) ? json.choices : [];
    if (choices.length > 0) {
      const first = choices[0];
      const msgContent = first?.message?.content;
      if (typeof msgContent === "string" && msgContent.trim()) return msgContent.trim();
      if (Array.isArray(msgContent)) {
        const joined = msgContent
          .map((part) => (typeof part?.text === "string" ? part.text : ""))
          .join("")
          .trim();
        if (joined) return joined;
      }
      if (typeof first?.text === "string" && first.text.trim()) return first.text.trim();
    }
    if (typeof json.response === "string" && json.response.trim()) return json.response.trim();
    if (typeof json.output === "string" && json.output.trim()) return json.output.trim();
    return null;
  } catch {
    return null;
  }
}

function buildMessages(systemPrompt, history, latestPrompt) {
  const messages = [{ role: "system", content: systemPrompt || DEFAULT_SYSTEM_PROMPT }];
  const trimmedHistory = Array.isArray(history) ? history.slice(-6) : [];
  for (const item of trimmedHistory) {
    if (!item || typeof item.text !== "string") continue;
    const text = item.text.trim().slice(0, 1200);
    if (!text) continue;
    messages.push({ role: item.isUser ? "user" : "assistant", content: text });
  }
  const last = messages[messages.length - 1];
  if (!last || last.role !== "user" || last.content !== latestPrompt) {
    messages.push({ role: "user", content: latestPrompt });
  }
  return messages;
}

async function callProvider(provider, { prompt, messages, systemPrompt, userTag }) {
  const startedAt = Date.now();
  const timeoutMs = Math.max(5000, Math.min(60000, Number(provider.timeoutMs) || PROVIDER_TIMEOUT_MS));
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);

  try {
    await assertPublicHost(provider.baseUrl);
    const apiKey = effectiveProviderKey(provider);

    let response;
    if (provider.type === "pollinations_plain") {
      const encodedPrompt = encodeURIComponent(prompt.slice(0, 1400));
      const encodedSystem = encodeURIComponent(systemPrompt || DEFAULT_SYSTEM_PROMPT);
      const modelParam = provider.model ? `model=${encodeURIComponent(provider.model)}&` : "";
      const url = `${provider.baseUrl.replace(/\/+$/, "")}/${encodedPrompt}?${modelParam}system=${encodedSystem}`;
      const headers = { Accept: "text/plain" };
      if (apiKey) headers.Authorization = `Bearer ${apiKey}`;
      response = await fetch(url, {
        method: "GET",
        headers,
        redirect: "error",
        signal: controller.signal,
      });
    } else {
      const body = {
        messages,
        temperature: typeof provider.temperature === "number" ? provider.temperature : 0.7,
        max_tokens: Number(provider.maxTokens) || 800,
        stream: false,
      };
      if (provider.model && String(provider.model).trim()) {
        body.model = String(provider.model).trim();
      }
      if (userTag) {
        body.user = userTag;
      }
      const headers = {
        Accept: "application/json",
        "Content-Type": "application/json",
      };
      if (apiKey) {
        headers.Authorization = `Bearer ${apiKey}`;
      }
      response = await fetch(provider.baseUrl, {
        method: "POST",
        headers,
        body: JSON.stringify(body),
        redirect: "error",
        signal: controller.signal,
      });
    }

    const latencyMs = Date.now() - startedAt;
    const rawText = await response.text();

    if (!response.ok) {
      const cooldownMs =
        response.status === 429
          ? 180_000
          : response.status === 401 || response.status === 403 || response.status === 404
            ? 300_000
            : response.status >= 500
              ? 90_000
              : 45_000;
      cooldownUntilMs.set(provider.id, Date.now() + cooldownMs);
      provider.lastStatus = `http_${response.status}`;
      provider.lastLatencyMs = latencyMs;
      provider.lastError = `HTTP ${response.status}`;
      provider.lastCheckedAt = new Date().toISOString();
      provider.failureCount = (Number(provider.failureCount) || 0) + 1;
      scheduleSave();
      return { ok: false, latencyMs, error: `HTTP ${response.status}` };
    }

    const reply = extractReplyText(rawText);
    if (!reply) {
      cooldownUntilMs.set(provider.id, Date.now() + 45_000);
      provider.lastStatus = "empty";
      provider.lastLatencyMs = latencyMs;
      provider.lastError = "Empty or unrecognized response";
      provider.lastCheckedAt = new Date().toISOString();
      provider.failureCount = (Number(provider.failureCount) || 0) + 1;
      scheduleSave();
      return { ok: false, latencyMs, error: "Empty response" };
    }

    cooldownUntilMs.delete(provider.id);
    provider.lastStatus = "ok";
    provider.lastLatencyMs = latencyMs;
    provider.lastError = "";
    provider.lastCheckedAt = new Date().toISOString();
    provider.successCount = (Number(provider.successCount) || 0) + 1;
    scheduleSave();
    return { ok: true, latencyMs, reply };
  } catch (err) {
    const latencyMs = Date.now() - startedAt;
    const reason = err.name === "AbortError" ? "Timeout" : err.message || "Network error";
    cooldownUntilMs.set(provider.id, Date.now() + 60_000);
    provider.lastStatus = "error";
    provider.lastLatencyMs = latencyMs;
    provider.lastError = String(reason).slice(0, 140);
    provider.lastCheckedAt = new Date().toISOString();
    provider.failureCount = (Number(provider.failureCount) || 0) + 1;
    scheduleSave();
    return { ok: false, latencyMs, error: String(reason).slice(0, 140) };
  } finally {
    clearTimeout(timer);
  }
}

function getOrCreateUser(authUser) {
  const existing = store.users[authUser.uid];
  if (existing) {
    if (authUser.email) existing.email = authUser.email;
    if (authUser.name) existing.name = authUser.name;
    existing.lastSeenAt = new Date().toISOString();
    return existing;
  }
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
    name: authUser.name || "",
    chatDateKey: utcDateKey(),
    chatCountToday: 0,
    totalMessages: 0,
    banned: false,
    createdAt: new Date().toISOString(),
    lastSeenAt: new Date().toISOString(),
  };
  store.users[authUser.uid] = created;
  return created;
}

function getTodayUsage(userRecord) {
  const today = utcDateKey();
  if (!userRecord.chatDateKey || today > userRecord.chatDateKey) {
    return 0;
  }
  return Number(userRecord.chatCountToday) || 0;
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
  })
);

app.use(
  cors({
    origin(origin, callback) {
      if (!origin) return callback(null, false);
      if (ALLOWED_ORIGINS.includes(origin)) return callback(null, true);
      return callback(null, false);
    },
    methods: ["GET", "POST", "PATCH", "DELETE", "OPTIONS"],
    allowedHeaders: ["Content-Type", "Authorization", "X-Admin-Key"],
  })
);

app.use(express.json({ limit: "64kb" }));

// Static assets for Admin Panel
app.use("/admin-assets", express.static(path.join(__dirname, "public"), { index: false }));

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
  return res.status(401).json({ error: "Unauthorized. Please log in again." });
}

// --- Public Routes ---
app.get("/health", (_req, res) => {
  res.json({
    ok: true,
    service: "rojkit-ai-backend",
    uptimeSec: Math.round(process.uptime()),
    firebaseConfigured: Boolean(FIREBASE_PROJECT_ID),
    adminConfigured: Boolean(ADMIN_PASSWORD),
    enabledProviders: store.providers.filter((p) => p.enabled).length,
    serverEpochMs: Date.now(),
  });
});

app.get("/", (_req, res) => {
  res.redirect("/admin");
});

app.get("/admin", (_req, res) => {
  res.sendFile(path.join(__dirname, "public", "admin.html"));
});

app.get("/api/config", (_req, res) => {
  res.json({
    dailyLimit: Number(store.settings.dailyLimit) || 25,
    maxPromptChars: Number(store.settings.maxPromptChars) || 4000,
    maintenanceMode: Boolean(store.settings.maintenanceMode),
    busyMessage: store.settings.busyMessage || DEFAULT_BUSY_MESSAGE,
    serverEpochMs: Date.now(),
    resetsAtUtc: nextUtcMidnightIso(),
  });
});

// --- Chat Route (Firebase Google Auth Verified) ---
app.post("/api/chat", requireFirebaseUser, async (req, res) => {
  const authUser = req.firebaseUser;
  const maxChars = Math.max(100, Math.min(8000, Number(store.settings.maxPromptChars) || 4000));
  const dailyLimit = Math.max(1, Math.min(500, Number(store.settings.dailyLimit) || 25));
  const busyMessage = store.settings.busyMessage || DEFAULT_BUSY_MESSAGE;

  const rawPrompt = typeof req.body?.prompt === "string" ? req.body.prompt : "";
  const prompt = rawPrompt.trim().slice(0, maxChars);
  if (!prompt) {
    return res.status(400).json({ error: "Please enter a message." });
  }

  if (store.settings.maintenanceMode) {
    return res.status(503).json({ error: busyMessage, code: "MAINTENANCE" });
  }

  if (!checkShortBurstRateLimit(authUser.uid)) {
    return res.status(429).json({ error: busyMessage, code: "RATE_LIMIT" });
  }

  const userRecord = getOrCreateUser(authUser);
  if (userRecord.banned) {
    return res.status(403).json({ error: "Your account has been restricted.", code: "BANNED" });
  }

  const today = utcDateKey();
  const usedBefore = getTodayUsage(userRecord);
  if (usedBefore >= dailyLimit) {
    return res.status(429).json({
      error: store.settings.dailyLimitMessage || `Daily limit of ${dailyLimit} messages reached.`,
      code: "DAILY_LIMIT",
      dailyLimit,
      usedToday: usedBefore,
      remainingToday: 0,
      resetsAtUtc: nextUtcMidnightIso(),
    });
  }

  // Reserve quota atomically in single-threaded Node before upstream call
  userRecord.chatDateKey = today;
  userRecord.chatCountToday = usedBefore + 1;
  userRecord.totalMessages = (Number(userRecord.totalMessages) || 0) + 1;
  store.stats.totalRequests = (Number(store.stats.totalRequests) || 0) + 1;
  scheduleSave();

  const refundQuota = () => {
    if (userRecord.chatDateKey === today && userRecord.chatCountToday > 0) {
      userRecord.chatCountToday -= 1;
    }
    if (userRecord.totalMessages > 0) {
      userRecord.totalMessages -= 1;
    }
    scheduleSave();
  };

  const enabledProviders = [...store.providers]
    .filter((p) => p.enabled)
    .sort((a, b) => (Number(a.priority) || 0) - (Number(b.priority) || 0));

  const now = Date.now();
  const active = enabledProviders.filter((p) => (cooldownUntilMs.get(p.id) || 0) <= now);
  const cooling = enabledProviders.filter((p) => (cooldownUntilMs.get(p.id) || 0) > now);
  const candidates = [...active, ...cooling];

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
    return res.status(503).json({ error: busyMessage, code: "BUSY" });
  }

  const systemPrompt = store.settings.systemPrompt || DEFAULT_SYSTEM_PROMPT;
  const messages = buildMessages(systemPrompt, req.body?.history, prompt);
  const userTag = anonymizeUid(authUser.uid);

  const startedTotal = Date.now();
  for (const provider of candidates) {
    const attempt = await callProvider(provider, { prompt, messages, systemPrompt, userTag });
    if (attempt.ok && attempt.reply) {
      const cleanedReply = enforceRojKitIdentity(attempt.reply);
      store.stats.totalSucceeded = (Number(store.stats.totalSucceeded) || 0) + 1;
      appendLog({
        status: "ok",
        provider: provider.name,
        userTag,
        promptLength: prompt.length,
        latencyMs: attempt.latencyMs,
        error: "",
      });
      return res.json({
        reply: cleanedReply,
        dailyLimit,
        usedToday: userRecord.chatCountToday,
        remainingToday: Math.max(0, dailyLimit - userRecord.chatCountToday),
        serverEpochMs: Date.now(),
        resetsAtUtc: nextUtcMidnightIso(),
      });
    }
  }

  refundQuota();
  store.stats.totalFailed = (Number(store.stats.totalFailed) || 0) + 1;
  appendLog({
    status: "failed",
    provider: "all_failed",
    userTag,
    promptLength: prompt.length,
    latencyMs: Date.now() - startedTotal,
    error: "All enabled providers failed or were busy",
  });
  return res.status(503).json({ error: busyMessage, code: "BUSY" });
});

// --- Report AI Reply Route (Firebase Google Auth Verified) ---
app.post("/api/report", requireFirebaseUser, (req, res) => {
  const authUser = req.firebaseUser;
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
  return res.json({ ok: true, token, expiresInMs: ADMIN_SESSION_TTL_MS });
});

// --- Admin API Routes ---
app.get("/api/admin/overview", requireAdmin, (_req, res) => {
  const today = utcDateKey();
  const userList = Object.values(store.users);
  const activeToday = userList.filter((u) => u.chatDateKey === today && (Number(u.chatCountToday) || 0) > 0).length;
  const messagesToday = userList.reduce((acc, u) => acc + (u.chatDateKey === today ? Number(u.chatCountToday) || 0 : 0), 0);

  res.json({
    settings: store.settings,
    stats: {
      totalUsers: userList.length,
      activeToday,
      messagesToday,
      bannedUsers: userList.filter((u) => u.banned).length,
      totalProviders: store.providers.length,
      enabledProviders: store.providers.filter((p) => p.enabled).length,
      openReports: store.reports.length,
      totalRequests: Number(store.stats.totalRequests) || 0,
      totalSucceeded: Number(store.stats.totalSucceeded) || 0,
      totalFailed: Number(store.stats.totalFailed) || 0,
    },
    serverInfo: {
      nodeVersion: process.version,
      uptimeSec: Math.round(process.uptime()),
      firebaseProjectConfigured: Boolean(FIREBASE_PROJECT_ID),
      envAiModelApiKeySet: Boolean(ENV_AIMODELAPI_KEY),
      dataDir: DATA_DIR,
      utcDateKey: today,
      resetsAtUtc: nextUtcMidnightIso(),
    },
  });
});

app.patch("/api/admin/settings", requireAdmin, (req, res) => {
  const body = req.body || {};
  if (body.dailyLimit !== undefined) {
    const val = Number(body.dailyLimit);
    if (!Number.isInteger(val) || val < 1 || val > 500) {
      return res.status(400).json({ error: "Daily limit must be a whole number between 1 and 500." });
    }
    store.settings.dailyLimit = val;
  }
  if (body.maxPromptChars !== undefined) {
    const val = Number(body.maxPromptChars);
    if (!Number.isInteger(val) || val < 100 || val > 8000) {
      return res.status(400).json({ error: "Max prompt chars must be between 100 and 8000." });
    }
    store.settings.maxPromptChars = val;
  }
  if (body.maintenanceMode !== undefined) {
    store.settings.maintenanceMode = Boolean(body.maintenanceMode);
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
  saveStoreImmediate(store);
  res.json({ ok: true, settings: store.settings });
});

app.get("/api/admin/providers", requireAdmin, (_req, res) => {
  const ordered = [...store.providers]
    .sort((a, b) => (Number(a.priority) || 0) - (Number(b.priority) || 0))
    .map(sanitizeProviderForAdmin);
  res.json({ providers: ordered });
});

app.post("/api/admin/providers", requireAdmin, (req, res) => {
  try {
    const body = req.body || {};
    const name = String(body.name || "").trim().slice(0, 80);
    if (!name) return res.status(400).json({ error: "Provider name is required." });

    const type = body.type === "pollinations_plain" ? "pollinations_plain" : "openai";
    const baseUrl = normalizeProviderUrl(body.baseUrl, type);
    const model = String(body.model || "").trim().slice(0, 120);
    const apiKey = String(body.apiKey || "").trim().slice(0, 500);
    const priority = Number.isFinite(Number(body.priority)) ? Number(body.priority) : 50;
    const timeoutMs = Math.max(5000, Math.min(60000, Number(body.timeoutMs) || 22000));
    const maxTokens = Math.max(64, Math.min(4096, Number(body.maxTokens) || 800));
    const temperature = Math.max(0, Math.min(2, Number(body.temperature ?? 0.7)));

    const id = `custom-${Date.now()}-${crypto.randomBytes(3).toString("hex")}`;
    const provider = {
      id,
      name,
      type,
      baseUrl,
      model,
      apiKey,
      envKeyName: "",
      priority,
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
      provider.type = body.type === "pollinations_plain" ? "pollinations_plain" : "openai";
    }
    if (body.baseUrl !== undefined) {
      provider.baseUrl = normalizeProviderUrl(body.baseUrl, provider.type);
    }
    if (body.model !== undefined) {
      provider.model = String(body.model).trim().slice(0, 120);
    }
    if (body.priority !== undefined && Number.isFinite(Number(body.priority))) {
      provider.priority = Number(body.priority);
    }
    if (body.enabled !== undefined) {
      provider.enabled = Boolean(body.enabled);
    }
    if (body.timeoutMs !== undefined && Number.isFinite(Number(body.timeoutMs))) {
      provider.timeoutMs = Math.max(5000, Math.min(60000, Number(body.timeoutMs)));
    }
    if (body.maxTokens !== undefined && Number.isFinite(Number(body.maxTokens))) {
      provider.maxTokens = Math.max(64, Math.min(4096, Number(body.maxTokens)));
    }
    if (body.temperature !== undefined && Number.isFinite(Number(body.temperature))) {
      provider.temperature = Math.max(0, Math.min(2, Number(body.temperature)));
    }
    if (body.clearApiKey === true) {
      provider.apiKey = "";
    } else if (typeof body.apiKey === "string" && body.apiKey.trim() !== "") {
      provider.apiKey = body.apiKey.trim().slice(0, 500);
    }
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
  saveStoreImmediate(store);
  res.json({ ok: true });
});

app.post("/api/admin/providers/:id/test", requireAdmin, async (req, res) => {
  const provider = store.providers.find((p) => p.id === req.params.id);
  if (!provider) return res.status(404).json({ error: "Provider not found." });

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
    replyPreview: outcome.ok ? enforceRojKitIdentity(outcome.reply).slice(0, 220) : "",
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
    .map((u) => ({
      uid: u.uid,
      email: u.email || "",
      name: u.name || "",
      usedToday: u.chatDateKey === today ? Number(u.chatCountToday) || 0 : 0,
      dailyLimit: Number(store.settings.dailyLimit) || 25,
      totalMessages: Number(u.totalMessages) || 0,
      banned: Boolean(u.banned),
      lastSeenAt: u.lastSeenAt || null,
      createdAt: u.createdAt || null,
    }))
    .sort((a, b) => String(b.lastSeenAt || "").localeCompare(String(a.lastSeenAt || "")))
    .slice(0, 200);
  res.json({ users: list, utcDateKey: today });
});

app.post("/api/admin/users/:uid/reset", requireAdmin, (req, res) => {
  const user = store.users[req.params.uid];
  if (!user) return res.status(404).json({ error: "User not found." });
  user.chatDateKey = utcDateKey();
  user.chatCountToday = 0;
  saveStoreImmediate(store);
  res.json({ ok: true });
});

app.post("/api/admin/users/:uid/ban", requireAdmin, (req, res) => {
  const user = store.users[req.params.uid];
  if (!user) return res.status(404).json({ error: "User not found." });
  user.banned = Boolean(req.body?.banned);
  saveStoreImmediate(store);
  res.json({ ok: true, banned: user.banned });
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

// Safe config export (excludes raw API keys so backup files never leak secrets)
app.get("/api/admin/export", requireAdmin, (_req, res) => {
  res.json({
    exportedAt: new Date().toISOString(),
    settings: store.settings,
    providers: store.providers.map((p) => ({
      id: p.id,
      name: p.name,
      type: p.type,
      baseUrl: p.baseUrl,
      model: p.model || "",
      priority: p.priority,
      enabled: p.enabled,
      timeoutMs: p.timeoutMs,
      maxTokens: p.maxTokens,
      temperature: p.temperature,
      envKeyName: p.envKeyName || "",
      hadApiKey: Boolean((p.apiKey || "").trim()),
    })),
  });
});

app.use((err, _req, res, _next) => {
  if (err && err.type === "entity.parse.failed") {
    return res.status(400).json({ error: "Invalid JSON body." });
  }
  console.error("Unhandled server error:", err?.message || err);
  return res.status(500).json({ error: "Internal server error." });
});

app.listen(PORT, () => {
  console.log(`RojKit AI backend running on port ${PORT}`);
  console.log(`Admin panel available at /admin`);
  console.log(`Firebase Auth verification: ${FIREBASE_PROJECT_ID ? "enabled" : "MISSING FIREBASE_PROJECT_ID"}`);
  console.log(`Admin password configured: ${ADMIN_PASSWORD ? "yes" : "MISSING ADMIN_PASSWORD"}`);
});
