window.USE_API = window.USE_API ?? true;

const API_BASE_STORAGE_KEY = "bayport_api_base";
const LOCAL_API_DEFAULT = "http://localhost:8080/api";
const PRODUCTION_API_DEFAULT = "https://bayport-vet-clinic.onrender.com/api";
const INVALID_API_BASE_PATTERNS = [
  /<[^>]*>/,
  /your-azure-app/i,
  /your-app-xxxxx/i,
  /example\.com/i,
  /placeholder/i,
];

window.isValidApiBase = function isValidApiBase(url) {
  const raw = String(url || "").trim();
  if (!raw) return false;
  if (INVALID_API_BASE_PATTERNS.some((re) => re.test(raw))) return false;
  try {
    const u = new URL(raw);
    if (u.protocol !== "http:" && u.protocol !== "https:") return false;
    const host = u.hostname || "";
    if (!host || host.includes("<") || host.includes(">")) return false;
    return true;
  } catch {
    return false;
  }
};

window.normalizeApiBase = function normalizeApiBase(url) {
  let base = String(url || "").trim().replace(/\/+$/, "");
  if (!base) return "";
  if (/^https?:\/\/[^/]+$/i.test(base)) base += "/api";
  return base;
};

function isDesktopPage() {
  try {
    if (window.desktopBridge && window.desktopBridge.isDesktopApp) return true;
    if (window.location && window.location.protocol === "file:") return true;
  } catch (_) {}
  return false;
}

function getSameOriginApiBase() {
  try {
    if (isDesktopPage()) return "";
    const origin = window.location.origin || "";
    if (!origin || origin === "null") return "";
    return `${origin.replace(/\/+$/, "")}/api`;
  } catch (_) {
    return "";
  }
}

window.isStaticHostedSite = function isStaticHostedSite() {
  if (isDesktopPage()) return false;
  if (window.BAYPORT_USE_SAME_ORIGIN_API) return true;
  try {
    const h = (window.location.hostname || "").toLowerCase();
    if (
      h.includes("netlify.app")
      || h.includes("vercel.app")
      || h === "bayportvc.org"
      || h.endsWith(".bayportvc.org")
    ) {
      return true;
    }
  } catch (_) {}
  return false;
};

function readStoredApiBase() {
  // Same-origin /api only when the host proxies it (Netlify). Vercel has no /api proxy —
  // forcing same-origin there makes login hang on "Starting server…" with a 404.
  if (window.BAYPORT_USE_SAME_ORIGIN_API) {
    const sameOrigin = getSameOriginApiBase();
    if (sameOrigin) {
      try {
        localStorage.setItem(API_BASE_STORAGE_KEY, sameOrigin);
      } catch (_) {}
      return sameOrigin;
    }
  }
  // Prefer the build-time deploy URL over a stale localStorage override.
  const deployRaw = (window.BAYPORT_API_BASE || "").trim();
  const storedRaw = (() => {
    try {
      return (localStorage.getItem(API_BASE_STORAGE_KEY) || "").trim();
    } catch (_) {
      return "";
    }
  })();
  const raw = deployRaw || storedRaw;
  if (!raw) return "";
  if (!window.isValidApiBase(raw)) {
    try {
      localStorage.removeItem(API_BASE_STORAGE_KEY);
    } catch (_) {}
    if (window.BAYPORT_API_BASE === raw) window.BAYPORT_API_BASE = "";
    return "";
  }
  const normalized = window.normalizeApiBase(raw);
  try {
    const pageOriginApi = getSameOriginApiBase();
    if (
      pageOriginApi
      && normalized === pageOriginApi
      && !window.BAYPORT_USE_SAME_ORIGIN_API
      && window.isStaticHostedSite
      && window.isStaticHostedSite()
    ) {
      localStorage.removeItem(API_BASE_STORAGE_KEY);
      const deployBase = window.normalizeApiBase(deployRaw);
      return window.isValidApiBase(deployBase) ? deployBase : "";
    }
    // Drop cached same-origin / wrong-host overrides when deploy-env has a real API.
    if (
      deployRaw
      && storedRaw
      && window.normalizeApiBase(storedRaw) !== window.normalizeApiBase(deployRaw)
      && window.isStaticHostedSite
      && window.isStaticHostedSite()
    ) {
      localStorage.removeItem(API_BASE_STORAGE_KEY);
      return window.normalizeApiBase(deployRaw);
    }
  } catch (_) {}
  if (!deployRaw && isStaleLocalStaticApi(normalized)) {
    try {
      localStorage.removeItem(API_BASE_STORAGE_KEY);
    } catch (_) {}
    return "";
  }
  return normalized;
}

function isStaleLocalStaticApi(base) {
  const localDefault = defaultLocalApiBase();
  if (!localDefault || localDefault === base) return false;
  try {
    const storedUrl = new URL(base);
    const pageHost = window.location.hostname || "";
    const pagePort = window.location.port || "";
    const localHost = pageHost === "localhost" || pageHost === "127.0.0.1";
    return localHost
      && pagePort
      && pagePort !== "8080"
      && (storedUrl.hostname === "localhost" || storedUrl.hostname === "127.0.0.1")
      && storedUrl.port === pagePort;
  } catch (_) {
    return false;
  }
}

function defaultLocalApiBase() {
  if (window.location.protocol === "file:") return LOCAL_API_DEFAULT;
  const host = window.location.hostname || "";
  if (host === "localhost" || host === "127.0.0.1") {
    const port = window.location.port || "";
    if (!port || port === "8080") {
      return `${window.location.origin.replace(/\/+$/, "")}/api`;
    }
    return LOCAL_API_DEFAULT;
  }
  return "";
}

window.setApiBase = function setApiBase(url) {
  const value = String(url || "").trim();
  if (!value) {
    localStorage.removeItem(API_BASE_STORAGE_KEY);
    window.BAYPORT_API_BASE = "";
    window.API_BASE = window.resolveApiBase();
    return window.API_BASE;
  }
  if (!window.isValidApiBase(value)) {
    throw new Error("Invalid API base URL. Use a real https://host/api address (no placeholders like <your-azure-app>).");
  }
  const normalized = window.normalizeApiBase(value);
  localStorage.setItem(API_BASE_STORAGE_KEY, normalized);
  window.BAYPORT_API_BASE = normalized;
  window.API_BASE = normalized;
  return window.API_BASE;
};

window.resolveApiBase = function resolveApiBase() {
  if (typeof window !== 'undefined' && window.desktopBridge && window.desktopBridge.apiBase) {
    return window.normalizeApiBase(window.desktopBridge.apiBase);
  }
  const stored = readStoredApiBase();
  if (stored) return stored;

  const origin = window.location.origin.replace(/\/+$/, "");
  const sameOriginApi = `${origin}/api`;
  const host = window.location.hostname || "";
  const explicit = window.normalizeApiBase((window.API_BASE || "").trim());
  // Do not use same-origin /api on hosted static sites (Netlify, etc.) — there is no Spring there → HTML 404.
  if (explicit && explicit !== sameOriginApi && window.isValidApiBase(explicit)) return explicit;

  const localDefault = defaultLocalApiBase();
  if (localDefault) return localDefault;

  if (typeof window !== "undefined") {
    if (window.BAYPORT_USE_SAME_ORIGIN_API) {
      const sameOrigin = getSameOriginApiBase();
      if (sameOrigin) return sameOrigin;
    }
    const pageHost = (window.location.hostname || "").toLowerCase();
    if (pageHost.includes("netlify.app") || pageHost.includes("vercel.app")) {
      return PRODUCTION_API_DEFAULT;
    }
  }

  return "";
};
window.API_BASE = window.resolveApiBase();
const API_TIMEOUT_LOCAL = 30000;
const API_TIMEOUT_CLOUD = 180000;
const API_DISABLED_ERR = "Backend integration is required. Please keep USE_API=true so the server endpoints remain reachable.";

window.isHostedProductionSite = function isHostedProductionSite() {
  if (window.isStaticHostedSite && window.isStaticHostedSite()) return true;
  try {
    const h = (window.location.hostname || "").toLowerCase();
    if (h.includes("netlify.app") || h.includes("vercel.app") || h.includes("onrender.com")) {
      return true;
    }
  } catch (_) {}
  return window.isCloudApiHost && window.isCloudApiHost();
};

window.isCloudApiHost = function isCloudApiHost(base) {
  const b = String(base || window.resolveApiBase() || "").toLowerCase();
  if (
    b.includes("onrender.com") ||
    b.includes("netlify.app") ||
    b.includes("/.netlify/functions/") ||
    b.includes("koyeb.app") ||
    b.includes("railway.app") ||
    b.includes("vercel.app")
  ) {
    return true;
  }
  if (window.isStaticHostedSite && window.isStaticHostedSite()) {
    try {
      const sameOrigin = `${window.location.origin.replace(/\/+$/, "")}/api`.toLowerCase();
      if (b === sameOrigin) return true;
    } catch (_) {}
  }
  return false;
};

window.getApiTimeout = function getApiTimeout() {
  return window.isCloudApiHost() ? API_TIMEOUT_CLOUD : API_TIMEOUT_LOCAL;
};

(function addCloudPreconnect() {
  try {
    const base = window.resolveApiBase() || "";
    if (!window.isCloudApiHost(base)) return;
    const origin = new URL(base).origin;
    if (!document.querySelector("link[data-bayport-preconnect]")) {
      const link = document.createElement("link");
      link.rel = "preconnect";
      link.href = origin;
      link.setAttribute("data-bayport-preconnect", "1");
      document.head.appendChild(link);
    }
  } catch (_) {}
})();

window.formatPrice = function formatPrice(value) {
  const num = Number(value ?? 0);
  return num.toLocaleString("en-PH", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
};

function ensureApiEnabled() {
  if (!window.USE_API) {
    throw new Error(API_DISABLED_ERR);
  }
}

function buildApiUrl(path) {
  let base = window.normalizeApiBase(window.resolveApiBase() ?? "");
  if (!base) {
    throw new Error(
      "API base URL is not configured. In Netlify set BAYPORT_API_BASE to your Render API (e.g. https://your-app.onrender.com/api), redeploy, or run: localStorage.setItem(\"bayport_api_base\",\"https://…/api\") then reload.",
    );
  }
  let p = path.startsWith("/") ? path : `/${path}`;
  if (base.endsWith("/api") && p.startsWith("/api/")) {
    p = p.slice(4);
  }
  window.API_BASE = base;
  return base + p;
}
window.buildApiUrl = buildApiUrl;

/** Download a PDF from the API with auth and trigger a browser save. */
window.downloadBayportPdf = async function downloadBayportPdf(path, filename) {
  const token = window.Api && typeof window.Api.token === "function" ? window.Api.token() : null;
  if (!token) {
    throw new Error("Please sign in again to download PDFs.");
  }
  const response = await fetch(buildApiUrl(path), {
    method: "GET",
    headers: {
      Accept: "application/pdf",
      Authorization: `Bearer ${token}`,
    },
  });
  if (!response.ok) {
    let detail = `PDF request failed (${response.status})`;
    try {
      const ct = (response.headers.get("content-type") || "").toLowerCase();
      if (ct.includes("application/json")) {
        const j = await response.json();
        detail = j.message || j.error || detail;
      } else {
        const text = await response.text();
        if (text && text.trim()) detail = text.trim().slice(0, 240);
      }
    } catch (_) {}
    throw new Error(detail);
  }
  const blob = await response.blob();
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename || "bayport.pdf";
  document.body.appendChild(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  return blob;
};

window.ApiHttp = async function apiHttp(
  path,
  { method = "GET", headers = {}, body, timeoutMs = window.getApiTimeout(), token } = {},
) {
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), timeoutMs);

  const deviceHeaders = {};
  try {
    if (typeof window.getDeviceId === "function") {
      deviceHeaders["X-Bayport-Device-Id"] = window.getDeviceId();
    }
    if (window.desktopBridge && window.desktopBridge.isDesktopApp) {
      deviceHeaders["X-Bayport-Client"] = "desktop";
    }
  } catch (_) {}

  const res = await fetch(buildApiUrl(path), {
    method,
    headers: {
      Accept: "application/json",
      ...(body instanceof FormData ? {} : { "Content-Type": "application/json" }),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...deviceHeaders,
      ...headers,
    },
    body: body instanceof FormData ? body : body ? JSON.stringify(body) : undefined,
    signal: ctrl.signal,
  }).catch((err) => {
    // Better error messages for connection issues
    if (err.name === "AbortError") {
      throw new Error("Request timeout - the backend server may be slow or unresponsive");
    } else if (typeof navigator !== "undefined" && navigator.onLine === false) {
      throw new Error("No Internet Connection.");
    } else if (err.message && err.message.includes("Failed to fetch")) {
      throw new Error("Cannot connect to backend server. Please ensure the application is running and the backend server has started.");
    } else if (err.message && err.message.includes("NetworkError")) {
      throw new Error("Network error - cannot reach the backend server at " + window.API_BASE);
    } else {
      throw new Error(err.message || "Connection error");
    }
  });

  clearTimeout(timer);

  if (!res.ok) {
    let textBody = "";
    let parsed = null;
    try {
      textBody = await res.text();
      parsed = textBody ? JSON.parse(textBody) : null;
    } catch {
      textBody = textBody || res.statusText;
    }
    if (parsed && typeof parsed === "object") {
      // Log structured backend error details for easier debugging (including "cause" when present).
      console.error("API error", {
        path: parsed.path,
        status: parsed.status,
        error: parsed.error,
        message: parsed.message,
        cause: parsed.cause,
      });
    } else {
      console.error("API error raw body:", textBody);
    }
    // Extract clean error message — prefer actionable email/API text over generic wrappers
    let cleanMessage = parsed?.message || parsed?.error || textBody || res.statusText;
    const causeStr = typeof parsed?.cause === "string" ? parsed.cause : "";
    if (causeStr) {
      const jsonMatch = causeStr.match(/\{[\s\S]*\}/);
      if (jsonMatch) {
        try {
          const j = JSON.parse(jsonMatch[0]);
          if (j.message) cleanMessage = j.message;
        } catch (_) {}
      }
      if (cleanMessage === "Unexpected server error" || cleanMessage === "Bad Request") {
        cleanMessage = causeStr
          .replace(/^\w+Exception:\s*(Resend failed:\s*|Brevo failed:\s*)?/i, "")
          .trim();
        if (jsonMatch) {
          try {
            const j = JSON.parse(jsonMatch[0]);
            if (j.message) cleanMessage = j.message;
          } catch (_) {}
        }
      }
    }
    if (typeof cleanMessage === "string" && parsed?.error && parsed.error !== cleanMessage
        && parsed.error.length > cleanMessage.length && !cleanMessage.includes("only send")) {
      cleanMessage = parsed.error;
    }
    // Remove any JSON formatting artifacts
    if (typeof cleanMessage === 'string') {
      cleanMessage = cleanMessage.replace(/^400\s*-\s*\{?\s*/, '').replace(/\}?\s*$/, '');
      // If it's still JSON-like, try to parse it
      if (cleanMessage.trim().startsWith('{')) {
        try {
          const jsonMsg = JSON.parse(cleanMessage);
          cleanMessage = jsonMsg.message || jsonMsg.error || cleanMessage;
        } catch (e) {
          // Keep original if parsing fails
        }
      }
    }
    if (res.status === 401 && !String(path).includes("/auth/")) {
      localStorage.removeItem("token");
      localStorage.removeItem("jwt");
      localStorage.removeItem("role");
      const page = (location.pathname.split("/").pop() || "").toLowerCase();
      if (page !== "login.html" && page !== "index.html") {
        sessionStorage.setItem("bayport_login_notice", "That sign-in has ended. Please sign in again.");
        location.href = "login.html";
      }
    }
    const err = new Error(cleanMessage);
    if (parsed && typeof parsed === "object") {
      const retry = Number(parsed.retryAfterSeconds);
      if (Number.isFinite(retry) && retry >= 0) err.retryAfterSeconds = retry;
      if (parsed.locked) err.locked = true;
    }
    throw err;
  }

  const text = await res.text();
  try {
    if (!text || text.trim() === '') {
      return null;
    }
    const parsed = JSON.parse(text);
    // If the response is an array, ensure it's always an array (not null)
    if (Array.isArray(parsed)) {
      return parsed;
    }
    return parsed;
  } catch {
    return text;
  }
};

window.Api = {
  _petsListCache: { data: null, ts: 0, ttl: 15000 },
  invalidatePetsCache() {
    window.Api._petsListCache.data = null;
    window.Api._petsListCache.ts = 0;
  },
  token() {
    return localStorage.getItem("jwt") || localStorage.getItem("token") || null;
  },

  health: {
    check: () => ApiHttp("/health"),
  },

  backups: {
    status: () => ApiHttp("/backup-status", { token: Api.token() }),
    list: () => ApiHttp("/admin/backups", { token: Api.token() }),
    create: () => ApiHttp("/admin/backups", { method: "POST", token: Api.token() }),
    restore: (id, confirm) => ApiHttp(`/admin/backups/${encodeURIComponent(id)}/restore`, {
      method: "POST",
      token: Api.token(),
      body: { confirm },
    }),
    download: (id) => window.downloadBayportPdf(`/admin/backups/${encodeURIComponent(id)}/download`, `${id}.zip`),
  },

  admin: {
    health: () => ApiHttp("/admin/health", { token: Api.token() }),
    smsStatus: () => ApiHttp("/admin/sms", { token: Api.token() }),
    smsOutbound: (enabled) => ApiHttp("/admin/sms/outbound", {
      method: "POST",
      token: Api.token(),
      body: { enabled: !!enabled },
    }),
    sessions: () => ApiHttp("/admin/sessions", { token: Api.token() }),
    revokeSession: (id) => ApiHttp(`/admin/sessions/${encodeURIComponent(id)}/revoke`, {
      method: "POST",
      token: Api.token(),
    }),
  },

  auth: {
    login: (username, password, otp) => ApiHttp("/auth/login", {
      method: "POST",
      body: { username, password },
    }),
    verifyMfa: (mfaToken, code) => ApiHttp("/auth/mfa/verify", {
      method: "POST",
      body: { mfaToken, code },
    }),
    resendMfa: (mfaToken) => ApiHttp("/auth/mfa/resend", {
      method: "POST",
      body: { mfaToken },
    }),
    logout: () => ApiHttp("/auth/logout", { method: "POST", token: Api.token() }),
    bindSession: () => ApiHttp("/me/session/bind", { method: "POST", token: Api.token() }),
    totpQr: (token) => ApiHttp("/me/totp-qr", { token }),
    confirmTotp: (token, code) => ApiHttp("/me/totp/confirm", {
      method: "POST",
      token,
      body: { code },
    }),
    reenrollTotp: (currentPassword, code) => ApiHttp("/me/totp/reenroll", {
      method: "POST",
      token: Api.token(),
      body: { currentPassword, code },
    }),
    requestPasswordReset: (email) => ApiHttp("/auth/password-reset/request", {
      method: "POST",
      body: { email },
    }),
    confirmPasswordReset: (email, code, newPassword) => ApiHttp("/auth/password-reset/confirm", {
      method: "POST",
      body: { email, code, newPassword },
    }),
    replaceDefaultPassword: (username, currentPassword, newPassword) => ApiHttp("/auth/password/replace-default", {
      method: "POST",
      body: { username, currentPassword, newPassword },
    }),
  },

  notifications: {
    testEmail: (to, subject, message) =>
      ApiHttp("/notifications/test-email", {
        method: "POST",
        body: { to, subject, message },
        token: Api.token(),
        timeoutMs: 120000,
      }),
    list: () => ApiHttp("/notifications", { token: Api.token() }),
    getAll: () => ApiHttp("/notifications/all", { token: Api.token() }),
    markRead: (id) => ApiHttp(`/notifications/${id}/read`, { 
      method: "POST", 
      token: Api.token() 
    }),
    markAllRead: () => ApiHttp("/notifications/read-all", { 
      method: "POST", 
      token: Api.token() 
    }),
    getCount: () => ApiHttp("/notifications/count", { token: Api.token() }),
  },

  pets: {
    list: async () => {
      const cache = window.Api._petsListCache;
      const now = Date.now();
      if (cache.data && now - cache.ts < cache.ttl) {
        return cache.data;
      }
      const data = await ApiHttp("/pets", { token: Api.token() });
      cache.data = data;
      cache.ts = now;
      return data;
    },
    get: (id) => ApiHttp(`/pets/${id}`, { token: Api.token() }),
    changes: (id) => ApiHttp(`/pets/${id}/changes`, { token: Api.token() }),
    create: async (pet) => {
      const created = await ApiHttp("/pets", { method: "POST", body: pet, token: Api.token() });
      window.Api.invalidatePetsCache();
      return created;
    },
    update: async (pet) => {
      const updated = await ApiHttp(`/pets/${pet.id}`, { method: "PUT", body: pet, token: Api.token() });
      window.Api.invalidatePetsCache();
      return updated;
    },
    remove: async (id) => {
      const result = await ApiHttp(`/pets/${id}`, { method: "DELETE", token: Api.token() });
      window.Api.invalidatePetsCache();
      return result;
    },
    search: (name) => ApiHttp(`/pets/search?q=${encodeURIComponent(name)}`, { token: Api.token() }),
    uploadPhoto: (id, file) => {
      const fd = new FormData();
      fd.append("file", file);
      return ApiHttp(`/pets/${id}/photo`, { method: "POST", body: fd, token: Api.token() });
    },
    addProcedure: (id, proc) => ApiHttp(`/pets/${id}/procedures`, {
      method: "POST",
      body: proc,
      token: Api.token(),
    }).then((r) => { window.Api.invalidatePetsCache(); return r; }),
    updateProcedure: (petId, procedureId, body) => ApiHttp(`/pets/${petId}/procedures/${procedureId}`, {
      method: "PUT",
      body,
      token: Api.token(),
    }),
    deleteProcedure: (petId, procedureId) => ApiHttp(`/pets/${petId}/procedures/${procedureId}`, {
      method: "DELETE",
      token: Api.token(),
    }),
    downloadProfilePdf: (id) =>
      window.downloadBayportPdf(`/pets/${id}/pdf`, `Pet_Profile_${id}.pdf`),
    downloadAllPdf: () =>
      window.downloadBayportPdf(
        "/pets/pdf/all",
        `All_Pets_Report_${new Date().toISOString().split("T")[0]}.pdf`,
      ),
    downloadMedicalHistoryPdf: (petId, petName) =>
      window.downloadBayportPdf(
        `/pets/${petId}/medical-history/pdf`,
        `Medical_History_${String(petName || "pet").replace(/[^a-zA-Z0-9]/g, "_")}.pdf`,
      ),
  },

  medicalRecords: {
    list: (petId) => ApiHttp(`/pets/${petId}/medical-records`, { token: Api.token() }),
    get: (petId, recordId) => ApiHttp(`/pets/${petId}/medical-records/${recordId}`, { token: Api.token() }),
    create: (petId, record) => ApiHttp(`/pets/${petId}/medical-records`, {
      method: "POST",
      body: record,
      token: Api.token(),
    }),
    update: (petId, recordId, record) => ApiHttp(`/pets/${petId}/medical-records/${recordId}`, {
      method: "PUT",
      body: record,
      token: Api.token(),
    }),
    remove: (petId, recordId) => ApiHttp(`/pets/${petId}/medical-records/${recordId}`, {
      method: "DELETE",
      token: Api.token(),
    }),
    uploadAttachment: (petId, recordId, file) => {
      const fd = new FormData();
      fd.append("file", file);
      return ApiHttp(`/pets/${petId}/medical-records/${recordId}/attachment`, {
        method: "POST",
        body: fd,
        token: Api.token(),
      });
    },
    vaccinationSchedule: (petId) => ApiHttp(`/pets/${petId}/vaccination-schedule`, { token: Api.token() }),
  },

  procedures: {
    create: (petId, procedure) => ApiHttp(`/pets/${petId}/procedures`, {
      method: "POST",
      body: procedure,
      token: Api.token(),
    }),
    update: (petId, procedureId, procedure) => ApiHttp(`/pets/${petId}/procedures/${procedureId}`, {
      method: "PUT",
      body: procedure,
      token: Api.token(),
    }),
    delete: (petId, procedureId) => ApiHttp(`/pets/${petId}/procedures/${procedureId}`, {
      method: "DELETE",
      token: Api.token(),
    }),
  },

  reminders: {
    list() {
      return ApiHttp("/reminders", { token: Api.token() });
    },
    listByPet(petId) {
      return ApiHttp(`/reminders/pet/${petId}`, { token: Api.token() });
    },
    add(data) {
      return ApiHttp("/reminders", {
        method: "POST",
        body: data,
        token: Api.token(),
      });
    },
    update(id, data) {
      return ApiHttp(`/reminders/${id}`, {
        method: "PUT",
        body: data,
        token: Api.token(),
      });
    },
    remove(id) {
      return ApiHttp(`/reminders/${id}`, {
        method: "DELETE",
        token: Api.token(),
      });
    },
    sendEmail(id, payload) {
      return ApiHttp(`/reminder-email/${id}`, {
        method: "POST",
        body: payload,
        token: Api.token(),
        timeoutMs: 120000,
      });
    },
    dispatchDue(payload) {
      return ApiHttp("/reminders/dispatch-due", {
        method: "POST",
        body: payload && typeof payload === "object" ? payload : {},
        token: Api.token(),
      });
    },
  },


  owners: {
    list: () => ApiHttp("/owners", { token: Api.token() }),
    search: (term) => {
      const q = new URLSearchParams({ q: term ?? "" }).toString();
      return ApiHttp(`/owners/search?${q}`, { token: Api.token() });
    },
    get: (id) => ApiHttp(`/owners/${id}`, { token: Api.token() }),
    create: (owner) => ApiHttp("/owners", { method: "POST", body: owner, token: Api.token() }),
    update: (owner) => ApiHttp(`/owners/${owner.id}`, { method: "PUT", body: owner, token: Api.token() }),
    remove: (id) => ApiHttp(`/owners/${id}`, { method: "DELETE", token: Api.token() }),
  },

  appts: {
    list: (currentUser) => {
      const url = currentUser ? `/appointments?currentUser=${encodeURIComponent(currentUser)}` : "/appointments";
      return ApiHttp(url, { token: Api.token() });
    },
    listByDate: (date) => ApiHttp(`/appointments?date=${encodeURIComponent(date)}`, { token: Api.token() }),
    listForVet: (name) => ApiHttp(`/appointments?vet=${encodeURIComponent(name)}`, { token: Api.token() }),
    listUnassigned: () => ApiHttp("/appointments?unassigned=true", { token: Api.token() }),
    listVets: () => ApiHttp("/appointments/vets", { token: Api.token() }),
    get: (id) => ApiHttp(`/appointments/${id}`, { token: Api.token() }),
    create: (appt) => ApiHttp("/appointments", { method: "POST", body: appt, token: Api.token() }),
    update: (appt) => ApiHttp(`/appointments/${appt.id}`, { method: "PUT", body: appt, token: Api.token() }),
    approve: (id) => ApiHttp(`/appointments/${id}/approve`, { method: "POST", token: Api.token() }),
    done: (id) => ApiHttp(`/appointments/${id}/done`, { method: "POST", token: Api.token() }),
    cancel: (id) => ApiHttp(`/appointments/${id}/cancel`, { method: "POST", token: Api.token() }),
    remove: (id) => ApiHttp(`/appointments/${id}`, { method: "DELETE", token: Api.token() }),
  },

  rx: {
    list: () => ApiHttp("/prescriptions", { token: Api.token() }),
    get: (id) => ApiHttp(`/prescriptions/${id}`, { token: Api.token() }),
    create: (rx) => ApiHttp("/prescriptions", { method: "POST", body: rx, token: Api.token() }),
    downloadPdf: async (id, groupKey) => {
      const blob = await window.downloadBayportPdf(
        `/prescriptions/${id}/pdf?group=${encodeURIComponent(groupKey || "")}`,
        `Prescription_${id}.pdf`,
      );
      return blob;
    },
    update: (rx) => ApiHttp(`/prescriptions/${rx.id}`, { method: "PUT", body: rx, token: Api.token() }),
    remove: (id) => ApiHttp(`/prescriptions/${id}`, { method: "DELETE", token: Api.token() }),
    dispense: (id) => ApiHttp(`/prescriptions/${id}/dispense`, { method: "POST", token: Api.token() }),
    archive: (id, archived) => ApiHttp(`/prescriptions/${id}/archive?archived=${archived}`, {
      method: "PATCH",
      token: Api.token(),
    }),
  },

  users: {
    list: () => ApiHttp("/users", { token: Api.token() }),
    get: (id) => ApiHttp(`/users/${id}`, { token: Api.token() }),
    create: (user) => ApiHttp("/users", { method: "POST", body: user, token: Api.token() }),
    update: (user) => ApiHttp(`/users/${user.id}`, { method: "PUT", body: user, token: Api.token() }),
    deactivate: (id, reason) => ApiHttp(`/users/${id}/deactivate`, { method: "POST", body: reason ? { reason } : {}, token: Api.token() }),
    activate: (id, reason) => ApiHttp(`/users/${id}/activate`, { method: "POST", body: reason ? { reason } : {}, token: Api.token() }),
    resetMfa: (id) => ApiHttp(`/users/${id}/reset-mfa`, { method: "POST", token: Api.token() }),
    remove: (id) => ApiHttp(`/users/${id}`, { method: "DELETE", token: Api.token() }),
  },

  reports: {
    summary: (period, from, to) => {
      const params = new URLSearchParams({
        period,
        ...(from ? { from } : {}),
        ...(to ? { to } : {}),
      }).toString();
      return ApiHttp(`/reports/summary?${params}`, { token: Api.token() });
    },
    downloadPdf: (period, from, to, preparedBy) => {
      const params = new URLSearchParams({
        period: period || "day",
        preparedBy: preparedBy || "",
      });
      if (from) params.append("from", from);
      if (to) params.append("to", to);
      const name = `Bayport_Summary_${from || ""}_${to || ""}.pdf`;
      return window.downloadBayportPdf(`/reports/summary/pdf?${params.toString()}`, name);
    },
    log: (from, to) => {
      const params = new URLSearchParams({ from, to }).toString();
      return ApiHttp(`/ops/log?${params}`, { token: Api.token() });
    },
  },

  inventory: {
    list: () => ApiHttp("/inventory", { token: Api.token() }),
    get: (id) => ApiHttp(`/inventory/${id}`, { token: Api.token() }),
    create: (item) => ApiHttp("/inventory", { method: "POST", body: item, token: Api.token() }),
    update: (item) => ApiHttp(`/inventory/${item.id}`, { method: "PUT", body: item, token: Api.token() }),
    remove: (id) => ApiHttp(`/inventory/${id}`, { method: "DELETE", token: Api.token() }),
    mergeCatalog: () =>
      ApiHttp("/inventory/merge-catalog", { method: "POST", token: Api.token() }),
    uploadPhoto: (id, file) => {
      const fd = new FormData();
      fd.append("file", file);
      return ApiHttp(`/inventory/${id}/photo`, { method: "POST", body: fd, token: Api.token() });
    },
    downloadPdf: (type, search, preparedBy) => {
      const params = new URLSearchParams({ type: type || "products" });
      if (search) params.append("search", search);
      if (preparedBy) params.append("preparedBy", preparedBy);
      const today = new Date().toISOString().slice(0, 10);
      const tabLabel = type === "services" ? "Services" : "Products";
      const suffix = search ? "_filtered" : "";
      const name = `Bayport_Inventory_${tabLabel}_${today}${suffix}.pdf`;
      return window.downloadBayportPdf(`/inventory/export/pdf?${params.toString()}`, name);
    },
  },

  consultations: {
    create: (body) => ApiHttp("/consultations", { method: "POST", body, token: Api.token() })
      .then((r) => { window.Api.invalidatePetsCache(); return r; }),
    get: (id) => ApiHttp(`/consultations/${id}`, { token: Api.token() }),
    updateFollowUp: (id, body) =>
      ApiHttp(`/consultations/${encodeURIComponent(id)}/follow-up`, {
        method: "PUT",
        body,
        token: Api.token(),
      }),
    downloadPdf: (id) =>
      window.downloadBayportPdf(
        `/consultations/${encodeURIComponent(id)}/pdf`,
        `Case_Summary_${id}.pdf`
      ),
  },

  billing: {
    list: () => ApiHttp("/billing", { token: Api.token() }),
    get: (id) => ApiHttp(`/billing/${id}`, { token: Api.token() }),
    create: (record) => ApiHttp("/billing", { method: "POST", body: record, token: Api.token() }),
    savePendingCart: (body) =>
      ApiHttp("/billing/pending-cart", { method: "POST", body, token: Api.token() }),
    pay: (id) => ApiHttp(`/billing/${id}/pay`, { method: "POST", token: Api.token() }),
    voidInvoice: (id, reason) =>
      ApiHttp(`/billing/${id}/void`, {
        method: "POST",
        body: { reason: reason || "" },
        token: Api.token(),
      }),
    remove: (id) => ApiHttp(`/billing/${id}`, { method: "DELETE", token: Api.token() }),
  },

  sales: {
    list: () => ApiHttp("/sales", { token: Api.token() }),
    summary: (days = 7) => ApiHttp(`/sales/summary?days=${days}`, { token: Api.token() }),
    posHistory: (limit = 40) =>
      ApiHttp(`/sales/pos-recent?limit=${encodeURIComponent(limit)}`, { token: Api.token() }),
    receipt: (saleId) => ApiHttp(`/sales/${saleId}/receipt`, { token: Api.token() }),
    stream: () => new EventSource(`${window.API_BASE}/sales/stream`),
  },

  pos: {
    checkout: (body) =>
      ApiHttp("/sales/checkout", { method: "POST", body, token: Api.token() }),
  },
  printJobs: {
    enqueue: (body) => ApiHttp("/print-jobs", { method: "POST", body, token: Api.token() }),
    poll: (branchCode) => ApiHttp(`/print-jobs/poll?branchCode=${encodeURIComponent(branchCode)}`, { token: Api.token() }),
    markProcessing: (id) => ApiHttp(`/print-jobs/${id}/processing`, { method: "POST", token: Api.token() }),
    markPrinted: (id) => ApiHttp(`/print-jobs/${id}/printed`, { method: "POST", token: Api.token() }),
    markFailed: (id, error) => ApiHttp(`/print-jobs/${id}/failed`, { method: "POST", body: { error }, token: Api.token() }),
  },

  doctors: {
    list: () => ApiHttp("/doctors", { token: Api.token() }),
    get: (id) => ApiHttp(`/doctors/${id}`, { token: Api.token() }),
    create: (doctor) => ApiHttp("/doctors", { method: "POST", body: doctor, token: Api.token() }),
    update: (doctor) => ApiHttp(`/doctors/${doctor.id}`, { method: "PUT", body: doctor, token: Api.token() }),
    remove: (id) => ApiHttp(`/doctors/${id}`, { method: "DELETE", token: Api.token() }),
  },
  email: {
    status: () =>
      ApiHttp("/email/status", {
        method: "GET",
        token: Api.token(),
      }),
    send: (to, subject, message) =>
      ApiHttp("/email/send", {
        method: "POST",
        body: { to, subject, message },
        token: Api.token(),
      }),

    templates: {
      list: (type) =>
        ApiHttp(`/email/templates/${(type || "PET").toUpperCase()}`, {
          method: "GET",
          token: Api.token(),
        }),
    },
  },
};


const DB_KEY = "bayport_recent";
function db() {
  const raw = localStorage.getItem(DB_KEY);
  return raw ? JSON.parse(raw) : { recent: [] };
}
function saveRecent(data) {
  localStorage.setItem(DB_KEY, JSON.stringify(data));
}
function pushRecent(text) {
  const data = db();
  // Get current user name from localStorage
  const userName = localStorage.getItem('userDisplayName') || localStorage.getItem('username') || 'System';
  const textWithUser = `${userName} ${text}`;
  data.recent.unshift({ text: textWithUser, ts: Date.now() });
  data.recent = data.recent.slice(0, 20);
  saveRecent(data);
}
function clearRecent() {
  saveRecent({ recent: [] });
}

window.renderRecent = function renderRecent(el) {
  const entries = db().recent;
  const clearBtn = document.createElement("div");
  clearBtn.className = "mb-2";
  clearBtn.innerHTML = `<button class='border px-3 py-1 rounded-md text-sm hover:bg-gray-50' onclick='window._clearRecent()'>Clear recent activity</button>`;
  el.innerHTML = "";
  el.appendChild(clearBtn);
  const wrap = document.createElement("div");
  wrap.innerHTML = entries.length
    ? entries.map((i) => `<div class='text-sm'>${new Date(i.ts).toLocaleString()} — ${i.text}</div>`).join("")
    : `<div class='text-gray-500'>Nothing yet.</div>`;
  el.appendChild(wrap);
};

window._clearRecent = () => {
  clearRecent();
  const el = document.getElementById("recentList");
  if (el) {
    window.renderRecent(el);
  }
};

async function repoListPets() {
  ensureApiEnabled();
  return Api.pets.list();
}

async function repoGetPet(id) {
  ensureApiEnabled();
  try {
    return await Api.pets.get(id);
  } catch (error) {
    // Handle 404 or other errors gracefully
    if (error.message && error.message.includes('404')) {
      return null;
    }
    throw error;
  }
}

async function repoAddPet(pet, file) {
  ensureApiEnabled();
  const created = await Api.pets.create(pet);
  let finalPet = created;
  if (file) {
    await Api.pets.uploadPhoto(created.id, file);
    finalPet = await Api.pets.get(created.id);
  }
  return finalPet;
}

async function repoUpdatePet(pet, photoFile) {
  ensureApiEnabled();
  const updated = await Api.pets.update(pet);
  let finalPet = updated;
  if (photoFile) {
    await Api.pets.uploadPhoto(pet.id, photoFile);
    finalPet = await Api.pets.get(pet.id);
  }
  return finalPet;
}

async function repoDeletePet(id) {
  ensureApiEnabled();
  await Api.pets.remove(id);
}

async function repoListOwners() {
  ensureApiEnabled();
  return Api.owners.list();
}

async function repoSearchOwners(term) {
  ensureApiEnabled();
  return Api.owners.search(term);
}

async function repoGetOwner(id) {
  ensureApiEnabled();
  return Api.owners.get(id);
}

async function repoAddOwner(owner) {
  ensureApiEnabled();
  const created = await Api.owners.create(owner);
  return created;
}

async function repoUpdateOwner(owner) {
  ensureApiEnabled();
  const updated = await Api.owners.update(owner);
  return updated;
}

async function repoListAppts() {
  ensureApiEnabled();
  return Api.appts.list();
}

async function repoGetAppt(id) {
  ensureApiEnabled();
  return Api.appts.get(id);
}

async function repoAddAppt(appt) {
  ensureApiEnabled();
  const created = await Api.appts.create(appt);
  return created;
}

async function repoUpdateAppt(appt) {
  ensureApiEnabled();
  const updated = await Api.appts.update(appt);
  return updated;
}

async function repoDeleteAppt(id) {
  ensureApiEnabled();
  await Api.appts.remove(id);
}

async function repoApproveAppt(id) {
  ensureApiEnabled();
  await Api.appts.approve(id);
}

async function repoDoneAppt(id) {
  ensureApiEnabled();
  await Api.appts.done(id);
}

async function repoCancelAppt(id) {
  ensureApiEnabled();
  await Api.appts.cancel(id);
}

async function repoListRx() {
  ensureApiEnabled();
  return Api.rx.list();
}

async function repoGetRx(id) {
  ensureApiEnabled();
  return Api.rx.get(id);
}

async function repoAddRx(rx) {
  ensureApiEnabled();
  const created = await Api.rx.create(rx);
  return created;
}

async function repoUpdateRx(rx) {
  ensureApiEnabled();
  const updated = await Api.rx.update(rx);
  return updated;
}

async function repoDeleteRx(id) {
  ensureApiEnabled();
  await Api.rx.remove(id);
}

async function repoDispenseRx(id) {
  ensureApiEnabled();
  await Api.rx.dispense(id);
}

async function repoArchiveRx(id, archived = true) {
  ensureApiEnabled();
  await Api.rx.archive(id, archived);
}

async function repoListUsers() {
  ensureApiEnabled();
  return Api.users.list();
}

async function repoGetUser(id) {
  ensureApiEnabled();
  return Api.users.get(id);
}

async function repoAddUser(user) {
  ensureApiEnabled();
  const created = await Api.users.create(user);
  return created;
}

async function repoUpdateUser(user) {
  ensureApiEnabled();
  const updated = await Api.users.update(user);
  return updated;
}

async function repoDeleteUser(id) {
  ensureApiEnabled();
  await Api.users.remove(id);
}

async function repoSummary(period, from, to) {
  ensureApiEnabled();
  return Api.reports.summary(period, from, to);
}

async function repoAddProcedure(petId, procedure) {
  ensureApiEnabled();
  procedure.vet = typeof getUserName === "function" ? getUserName() : procedure.vet;
  await Api.pets.addProcedure(petId, procedure);
}

async function repoUpdateProcedure(petId, procedureId, updated) {
  ensureApiEnabled();
  await Api.pets.updateProcedure(petId, procedureId, updated);
}

async function repoDeleteProcedure(petId, procedureId) {
  ensureApiEnabled();
  await Api.pets.deleteProcedure(petId, procedureId);
}

window.repoCreateAppt = repoAddAppt;
window.repoCreateRx = repoAddRx;
window.repoCreateUser = repoAddUser;

window.fileToDataURL = function fileToDataURL(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = (e) => resolve(e.target.result);
    reader.onerror = reject;
    reader.readAsDataURL(file);
  });
};

/** Warm the hosted API before the first user action (helps after deploys / cold starts). */
(function setupBackendWarmup() {
  function warmBackend() {
    if (!window.isHostedProductionSite || !window.isHostedProductionSite()) return;
    try {
      // Netlify only: warm via function. On Vercel call Render /health directly.
      const healthUrl = window.buildApiUrl("/health");
      const warmUrl = window.BAYPORT_USE_SAME_ORIGIN_API ? "/.netlify/functions/warm-api" : healthUrl;
      const ctrl = new AbortController();
      const t = setTimeout(() => ctrl.abort(), API_TIMEOUT_CLOUD);
      fetch(warmUrl, { method: "GET", cache: "no-store", signal: ctrl.signal })
        .then((res) => {
          if (res.ok) {
            window.__bayportBackendReady = true;
            return null;
          }
          if (warmUrl === healthUrl) return null;
          return fetch(healthUrl, { method: "GET", cache: "no-store", signal: ctrl.signal });
        })
        .then((res) => {
          if (res && res.ok) window.__bayportBackendReady = true;
        })
        .catch(() => {})
        .finally(() => clearTimeout(t));
    } catch (_) {}
  }

  window.warmBackend = warmBackend;

  /** Wait briefly for API readiness (retry /health). Do not block login for minutes. */
  window.ensureBackendReady = async function ensureBackendReady(maxWaitMs = 20000) {
    if (!window.isHostedProductionSite || !window.isHostedProductionSite()) return true;
    if (window.__bayportBackendReady) return true;
    const started = Date.now();
    let lastErr = "";
    while (Date.now() - started < maxWaitMs) {
      try {
        await ApiHttp("/health", { timeoutMs: 8000 });
        window.__bayportBackendReady = true;
        return true;
      } catch (err) {
        lastErr = (err && err.message) || "";
        // CORS / blocked origin will never recover by waiting — fail fast.
        if (/Failed to fetch|CORS|NetworkError|Cannot connect/i.test(lastErr)) {
          window.__bayportBackendCorsLikely = true;
          return false;
        }
        await new Promise((r) => setTimeout(r, 1500));
      }
    }
    return false;
  };

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", warmBackend);
  } else {
    warmBackend();
  }

  setInterval(() => {
    if (document.visibilityState === "visible") warmBackend();
  }, 5 * 60 * 1000);
})();

