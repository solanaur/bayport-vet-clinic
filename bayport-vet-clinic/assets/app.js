/* ===========================================================
   Bayport Veterinary Clinic — Main App Script (Frontend)
   =========================================================== */

(function installBayportDialogs() {
  if (window.bayportConfirm) return;
  const css = `
    .bp-dialog-backdrop{position:fixed;inset:0;z-index:5000;display:flex;align-items:center;justify-content:center;padding:16px;background:rgba(16,24,40,.45)}
    .bp-dialog{width:min(440px,100%);background:#fff;color:#101828;border-radius:8px;box-shadow:0 16px 40px rgba(16,24,40,.18);padding:20px}
    .bp-dialog h3{margin:0 0 8px;font-size:18px;font-weight:600}
    .bp-dialog p{margin:0;font-size:14px;line-height:1.45;color:#475467;white-space:pre-wrap}
    .bp-dialog-actions{display:flex;justify-content:flex-end;gap:8px;margin-top:16px}
    .bp-dialog input{display:block;width:100%;margin-top:12px;border:1px solid #d0d5dd;border-radius:8px;padding:10px;font-size:15px}
  `;
  const style = document.createElement("style");
  style.id = "bayport-dialog-css";
  style.textContent = css;
  (document.head || document.documentElement).appendChild(style);

  function openDialog(message, options) {
    const opts = options || {};
    return new Promise((resolve) => {
      const backdrop = document.createElement("div");
      backdrop.className = "bp-dialog-backdrop";
      backdrop.setAttribute("role", "dialog");
      backdrop.setAttribute("aria-modal", "true");
      const title = opts.title || (opts.confirm ? "Please confirm" : "Bayport");
      const okLabel = opts.okLabel || (opts.confirm ? "Continue" : "OK");
      backdrop.innerHTML = `
        <div class="bp-dialog">
          <h3></h3>
          <p></p>
          <div class="bp-dialog-actions">
            ${opts.confirm ? '<button type="button" class="bp-btn-secondary" data-act="cancel">Cancel</button>' : ""}
            <button type="button" class="bp-btn-primary" data-act="ok"></button>
          </div>
        </div>`;
      backdrop.querySelector("h3").textContent = title;
      backdrop.querySelector("p").textContent = String(message ?? "");
      backdrop.querySelector("[data-act='ok']").textContent = okLabel;
      const finish = (value) => {
        backdrop.remove();
        resolve(value);
      };
      backdrop.querySelector("[data-act='ok']").addEventListener("click", () => finish(true));
      backdrop.querySelector("[data-act='cancel']")?.addEventListener("click", () => finish(false));
      backdrop.addEventListener("click", (event) => {
        if (event.target === backdrop && opts.confirm) finish(false);
      });
      (document.body || document.documentElement).appendChild(backdrop);
      backdrop.querySelector("[data-act='ok']").focus();
    });
  }

  window.bayportAlert = function (message, options) {
    return openDialog(message, options || {});
  };
  window.bayportConfirm = function (message, options) {
    return openDialog(message, Object.assign({ confirm: true }, options || {}));
  };
  window.bayportPrompt = function (message, options) {
    const opts = options || {};
    return new Promise((resolve) => {
      const backdrop = document.createElement("div");
      backdrop.className = "bp-dialog-backdrop";
      backdrop.setAttribute("role", "dialog");
      backdrop.setAttribute("aria-modal", "true");
      backdrop.innerHTML = `
        <div class="bp-dialog">
          <h3></h3>
          <p></p>
          <input data-act="input" />
          <div class="bp-dialog-actions">
            <button type="button" class="bp-btn-secondary" data-act="cancel">Cancel</button>
            <button type="button" class="bp-btn-primary" data-act="ok">Continue</button>
          </div>
        </div>`;
      backdrop.querySelector("h3").textContent = opts.title || "Bayport";
      backdrop.querySelector("p").textContent = String(message ?? "");
      const input = backdrop.querySelector("[data-act='input']");
      input.type = opts.password ? "password" : "text";
      const finish = (value) => {
        backdrop.remove();
        resolve(value);
      };
      backdrop.querySelector("[data-act='ok']").addEventListener("click", () => finish(input.value));
      backdrop.querySelector("[data-act='cancel']").addEventListener("click", () => finish(null));
      input.addEventListener("keydown", (event) => {
        if (event.key === "Enter") finish(input.value);
      });
      (document.body || document.documentElement).appendChild(backdrop);
      input.focus();
    });
  };
  window.alert = function (message) {
    window.bayportAlert(message);
  };
})();

/** Size a preview iframe to its document, scrolling only past 85vh. */
window.bayportFitPreviewFrame = function bayportFitPreviewFrame(frame) {
  if (!frame) return;
  const fit = () => {
    try {
      const doc = frame.contentDocument;
      const body = doc && doc.body;
      const root = doc && doc.documentElement;
      if (!body || !root) return;
      const content = Math.max(body.scrollHeight || 0, root.scrollHeight || 0, body.offsetHeight || 0);
      const max = Math.floor(window.innerHeight * 0.85) - 56;
      const height = Math.max(80, Math.min(content + 2, Math.max(120, max)));
      frame.style.height = height + "px";
      frame.style.maxHeight = "85vh";
      root.style.overflow = content > height ? "auto" : "hidden";
    } catch (_) {}
  };
  frame.onload = fit;
  requestAnimationFrame(fit);
  setTimeout(fit, 50);
};

(function injectBayportDesign() {
  try {
    // Match app canvas during multipage swaps so the browser interstitial is not stark white.
    document.documentElement.style.backgroundColor = "#f4f6fa";
  } catch (_) {}
  try {
    if (document.getElementById("bayport-design-css")) return;
    const link = document.createElement("link");
    link.id = "bayport-design-css";
    link.rel = "stylesheet";
    link.href = "assets/bayport-design.css?v=20261212o";
    (document.head || document.documentElement).appendChild(link);
  } catch (_) {}
  try {
    const file = (location.pathname.split("/").pop() || "").toLowerCase();
    const accentMap = {
      "dashboard.html": "blue",
      "billing.html": "blue",
      "consultations.html": "blue",
      "appointments.html": "blue",
      "pos.html": "blue",
      "inventory.html": "green",
      "pet-records.html": "teal",
      "pet-profile.html": "teal",
      "reports.html": "purple",
      "reminders.html": "blue",
      "manage-users.html": "blue",
      "activity-logs.html": "blue",
      "recycle-bin.html": "blue",
      "backups.html": "blue",
      "health.html": "blue",
      "sms.html": "blue",
      "settings.html": "blue",
      "access-devices.html": "blue",
    };
    const accent = accentMap[file] || "blue";
    const apply = () => document.body?.setAttribute("data-bp-page", accent);
    if (document.body) apply();
    else document.addEventListener("DOMContentLoaded", apply, { once: true });
  } catch (_) {}
})();

(function bootBayportSidebarState() {
  try {
    const collapsed = localStorage.getItem("bayport_sidebar_collapsed") === "1";
    if (!collapsed) return;
    document.documentElement.classList.add("bp-sidebar-collapsed-pending");
    if (document.getElementById("bp-sidebar-boot-styles")) return;
    const style = document.createElement("style");
    style.id = "bp-sidebar-boot-styles";
    style.textContent = `
      html.bp-sidebar-collapsed-pending aside:has(#sidebarNav),
      html.bp-sidebar-collapsed-pending aside.bp-sidebar {
        width: 0 !important;
        min-width: 0 !important;
        max-width: 0 !important;
        padding: 0 !important;
        margin: 0 !important;
        border: 0 !important;
        overflow: hidden !important;
        opacity: 0;
        pointer-events: none;
      }
    `;
    (document.head || document.documentElement).appendChild(style);
  } catch (_) {}
})();

window.tryLogin = async function(username, password, role, otp) {
  ensureApiEnabled();
  try {
    let payload = null;
    let lastErr = null;
    const attempts = window.isHostedProductionSite && window.isHostedProductionSite() ? 3 : 1;
    for (let i = 0; i < attempts; i++) {
      try {
        if (i > 0 && typeof window.ensureBackendReady === "function") {
          await window.ensureBackendReady(90000);
        }
        payload = await Api.auth.login(username, password, otp);
        lastErr = null;
        break;
      } catch (err) {
        lastErr = err;
        const msg = String(err?.message || "");
        const retryable = msg.includes("timeout") || msg.includes("Abort") || msg.includes("Cannot connect");
        if (!retryable || i >= attempts - 1) throw err;
        await new Promise((r) => setTimeout(r, 2500));
      }
    }
    if (!payload && lastErr) throw lastErr;
    if (payload.status === "PASSWORD_CHANGE_REQUIRED") {
      return {
        ok: false,
        msg: "PASSWORD_CHANGE_REQUIRED",
        username: payload.username,
        message: payload.message || "Choose a new password of at least 10 characters.",
      };
    }
    if (payload.status === "MFA_REQUIRED") {
      return {
        ok: false,
        msg: "MFA_REQUIRED",
        mfaToken: payload.mfaToken || "",
        mfaType: payload.mfaType || "EMAIL",
        mfaMessage: payload.message || "",
        emailSent: !!payload.emailSent,
        smsSent: !!payload.smsSent,
      };
    }
    if (payload.status === "MFA_SETUP_REQUIRED") {
      return {
        ok: false,
        msg: "MFA_SETUP_REQUIRED",
        mfaSetupToken: payload.mfaSetupToken || "",
        message: payload.message || "",
      };
    }
    if (payload.status === "TOS_REQUIRED") {
      return { ok: false, msg: "TOS_REQUIRED", username: payload.username, currentVersion: payload.currentVersion };
    }
    if (!payload || !payload.role) {
      return { ok: false, msg: "Unable to read login response." };
    }
    localStorage.setItem("role", payload.role);
    localStorage.setItem("userDisplayName", payload.name);
    localStorage.setItem("userRecordName", payload.recordName || payload.name || "");
    localStorage.setItem("username", payload.username);
    localStorage.setItem("userId", payload.id);
    localStorage.removeItem("modules");
    if (payload.token) {
      localStorage.setItem("token", payload.token);
      localStorage.setItem("jwt", payload.token);
    }
    if (payload.sessionId) {
      localStorage.setItem("bayport_session_id", payload.sessionId);
    }
    if (typeof window.trustCurrentDevice === "function" && !window.isDeviceLockEnabled()) {
      window.trustCurrentDevice("Auto-trusted on login");
    }
    if (typeof window.isDeviceLockEnabled === "function" && window.isDeviceLockEnabled()
        && typeof window.isCurrentDeviceAuthorized === "function" && !window.isCurrentDeviceAuthorized()) {
      return {
        ok: false,
        msg: "Unauthorized device. Ask an administrator to trust this device.",
      };
    }
    return {
      ok: true,
      totpSetup: false,
      totpUri: "",
    };
  } catch (err) {
    const raw = err.message || "Unable to reach the server.";
    let msg = raw;
    if (raw.includes("Failed to fetch") || raw.includes("Cannot connect to backend")) {
      msg = "Cannot connect to backend server. The server may still be starting — wait a moment and try again.";
    } else if (raw.includes("timeout") || raw.includes("Abort")) {
      msg = "Clinic server is taking longer than usual. Wait a moment and click Log In again.";
    } else if (raw.includes("401") && raw.length < 80) {
      msg = "Invalid username or password.";
    }
    const out = { ok: false, msg };
    const retry = Number(err?.retryAfterSeconds);
    if (Number.isFinite(retry) && retry >= 0) out.retryAfterSeconds = retry;
    if (err?.locked) out.locked = true;
    return out;
  }
};

/**
 * Normalize pet DOB values from API (string, Date, or [y,m,d] array) to yyyy-mm-dd.
 */
window.bayportNormalizeDob = function bayportNormalizeDob(dob) {
  if (dob == null || dob === "") return "";
  if (Array.isArray(dob) && dob.length >= 3) {
    return `${dob[0]}-${String(dob[1]).padStart(2, "0")}-${String(dob[2]).padStart(2, "0")}`;
  }
  if (dob instanceof Date && !Number.isNaN(dob.getTime())) {
    return dob.toISOString().slice(0, 10);
  }
  const s = String(dob).trim();
  if (s.length >= 10) return s.slice(0, 10);
  return s;
};

/**
 * Compute age fields from a DOB (yyyy-mm-dd).
 * Returns { value, unit: 'weeks'|'months'|'years', age, ageDisplay } or null.
 * Under 1 year shows weeks/months instead of "0 years".
 */
window.bayportAgeFromDob = function bayportAgeFromDob(dobStr) {
  const normalized = window.bayportNormalizeDob(dobStr);
  if (!normalized || normalized.length < 10) return null;
  try {
    const dob = new Date(normalized.slice(0, 10) + "T12:00:00");
    if (Number.isNaN(dob.getTime())) return null;
    const now = new Date();
    if (dob > now) return null;
    let months =
      (now.getFullYear() - dob.getFullYear()) * 12 + (now.getMonth() - dob.getMonth());
    if (now.getDate() < dob.getDate()) months -= 1;
    if (months < 0) months = 0;
    if (months < 1) {
      const days = Math.max(0, Math.floor((now.getTime() - dob.getTime()) / 86400000));
      const weeks = Math.max(0, Math.floor(days / 7));
      return {
        value: weeks,
        unit: "weeks",
        age: 0,
        ageDisplay: weeks === 1 ? "1 week" : `${weeks} weeks`,
      };
    }
    if (months < 12) {
      return {
        value: months,
        unit: "months",
        age: 0,
        ageDisplay: months === 1 ? "1 month" : `${months} months`,
      };
    }
    const years = Math.floor(months / 12);
    const remMonths = months % 12;
    let ageDisplay = years === 1 ? "1 year" : `${years} years`;
    if (remMonths > 0) {
      ageDisplay += remMonths === 1 ? " 1 month" : ` ${remMonths} months`;
    }
    return {
      value: years,
      unit: "years",
      age: years,
      ageDisplay,
    };
  } catch (_) {
    return null;
  }
};

/** Display pet age from date of birth (preferred), ageDisplay, or numeric age. */
window.formatPetAge = function formatPetAge(p) {
  if (!p) return "";
  const dob = window.bayportNormalizeDob(p.dateOfBirth);
  if (dob) {
    const fromDob = window.bayportAgeFromDob(dob);
    if (fromDob?.ageDisplay) return fromDob.ageDisplay;
  }
  const disp = p.ageDisplay != null ? String(p.ageDisplay).trim() : "";
  // Prefer stored display unless it is a useless "0 years" / "0 yr" label.
  if (disp && !/^0(\.0+)?\s*(years?|yrs?)$/i.test(disp)) return disp;
  if (p.age != null && p.age !== "" && Number(p.age) > 0) {
    const n = Number(p.age);
    return n === 1 ? "1 year" : `${n} years`;
  }
  return disp || "";
};

/* ===== Log out ===== */
window.clearAuthSession = function (options) {
  const opts = options || {};
  localStorage.removeItem("role");
  localStorage.removeItem("userDisplayName");
  localStorage.removeItem("userRecordName");
  localStorage.removeItem("username");
  localStorage.removeItem("userId");
  localStorage.removeItem("token");
  localStorage.removeItem("jwt");
  localStorage.removeItem("bayport_session_id");
  if (opts.clearRememberedUsername) {
    localStorage.removeItem("bayport_remember_username");
  }
  try {
    sessionStorage.removeItem("posPrefillBillingId");
    sessionStorage.removeItem("posPrefillPetId");
    sessionStorage.removeItem("posPrefillDiscount");
    sessionStorage.removeItem("posFocusPendingBilling");
  } catch (_) {}
};

window.logout = async function() {
  const confirmed = await window.bayportConfirm("Are you sure you want to log out?");
  if (!confirmed) return;
  try {
    if (window.Api && window.Api.auth && typeof window.Api.auth.logout === "function" && window.Api.token && window.Api.token()) {
      await window.Api.auth.logout();
    }
  } catch (_) {}
  window.clearAuthSession({ clearRememberedUsername: true });
  sessionStorage.setItem("bayport_login_reset", "1");
  location.href = "index.html";
};

/* ===== Role & Sidebar ===== */
const CONFIG = {
  admin:        ["dashboard","pet-records","appointments","consultations","inventory","billing","reports","reminders","activity-logs","recycle-bin","backups","health","sms","manage-users","settings","access-devices"],
  /** Clinical focus: no billing, inventory, or reports in nav (billing still flows from consultations). */
  vet:          ["dashboard","pet-records","appointments","consultations","reminders"],
  // Front Office = reception + pharmacy — no Consultations module (vet/clinical only).
  front_office: ["dashboard","pet-records","appointments","inventory","billing","reminders"],
  receptionist: ["dashboard","pet-records","appointments","inventory","billing","reminders"],
  pharmacist:   ["dashboard","pet-records","appointments","inventory","billing","reminders"]
};

/** Role stored on the account, matched to the screens that role can open. */
window.canonicalStaffRole = function (role) {
  const r = String(role || "").trim().toLowerCase();
  if (r === "veterinarian") return "vet";
  if (r === "administrator") return "admin";
  if (r === "receptionist" || r === "pharmacist" || r === "staff") return "front_office";
  return r;
};

const LABEL = {
  "dashboard":"Dashboard",
  "pet-records":"Pet profiles",
  "appointments":"Appointments",
  "consultations":"Consultations & Rx",
  "prescriptions":"Consultations & Rx",
  "billing":"Billing",
  "activity-logs":"Activity Logs",
  "recycle-bin":"Recycle Bin",
  "backups":"Backups",
  "health":"System Health",
  "sms":"SMS / Semaphore",
  "inventory":"Inventory",
  "reports":"Reports",
  "reminders":"Reminders",
  "manage-users":"Users & Roles",
  "settings":"Settings",
  "access-devices":"Access & Devices"
};

/** Shorter labels in the sidebar only (less visual noise). */
const SIDEBAR_LABEL = {
  ...LABEL,
  "pet-records": "Pet profiles",
  "manage-users": "Users & Roles",
  "billing": "Billing"
};

/** Inline SVG for sidebar rows — compact, muted by default. */
const SIDEBAR_ICONS = {
  dashboard: `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M4 6a2 2 0 012-2h2a2 2 0 012 2v2a2 2 0 01-2 2H6a2 2 0 01-2-2V6zM14 6a2 2 0 012-2h2a2 2 0 012 2v2a2 2 0 01-2 2h-2a2 2 0 01-2-2V6zM4 16a2 2 0 012-2h2a2 2 0 012 2v2a2 2 0 01-2 2H6a2 2 0 01-2-2v-2zM14 16a2 2 0 012-2h2a2 2 0 012 2v2a2 2 0 01-2 2h-2a2 2 0 01-2-2v-2z"/></svg>`,
  "pet-records": `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 6.253v13m0-13C10.832 5.477 9.246 5 7.5 5S4.168 5.477 3 6.253v13C4.168 18.477 5.754 18 7.5 18s3.332.477 4.5 1.253m0-13C13.168 5.477 14.754 5 16.5 5c1.747 0 3.332.477 4.5 1.253v13C19.832 18.477 18.247 18 16.5 18c-1.746 0-3.332.477-4.5 1.253"/></svg>`,
  appointments: `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M8 7V3m8 4V3m-9 8h10M5 21h14a2 2 0 002-2V7a2 2 0 00-2-2H5a2 2 0 00-2 2v12a2 2 0 002 2z"/></svg>`,
  consultations: `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M9 5H7a2 2 0 00-2 2v12a2 2 0 002 2h10a2 2 0 002-2V7a2 2 0 00-2-2h-2M9 5a2 2 0 002 2h2a2 2 0 002-2M9 5a2 2 0 012-2h2a2 2 0 012 2m-3 7h3m-3 4h3m-6-4h.01M9 16h.01"/></svg>`,
  prescriptions: `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M19.428 15.428a2 2 0 00-1.022-.547l-2.387-.477a6 6 0 00-3.86.517l-.318.158a6 6 0 01-3.86.517L6.05 15.21a2 2 0 00-1.806.547M8 4h8l-1 1v5.172a2 2 0 00.586 1.414l5 5c1.26 1.26.367 3.414-1.415 3.414H4.828c-1.782 0-2.674-2.154-1.414-3.414l5-5A2 2 0 009 10.172V5L8 4z"/></svg>`,
  billing: `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M17 9V7a2 2 0 00-2-2H5a2 2 0 00-2 2v6a2 2 0 002 2h2m2 4h10a2 2 0 002-2v-6a2 2 0 00-2-2H9a2 2 0 00-2 2v2a2 2 0 002 2z"/></svg>`,
  pos: `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M3 3h2l.4 2M7 13h10l4-8H5.4M7 13L5.4 5M7 13l-2.293 2.293c-.63.63-.184 1.707.707 1.707H17m0 0a2 2 0 100 4 2 2 0 000-4zm-8 2a2 2 0 11-4 0 2 2 0 014 0z"/></svg>`,
  inventory: `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M20 7l-8-4-8 4m16 0l-8 4m8-4v10l-8 4m0-10L4 7m8 4v10M4 7v10l8 4"/></svg>`,
  reports: `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M9 19v-6a2 2 0 00-2-2H5a2 2 0 00-2 2v6a2 2 0 002 2h2a2 2 0 002-2zm0 0V9a2 2 0 012-2h2a2 2 0 012 2v10m-6 0a2 2 0 002 2h2a2 2 0 002-2m0 0V5a2 2 0 012-2h2a2 2 0 012 2v14a2 2 0 01-2 2h-2a2 2 0 01-2-2z"/></svg>`,
  reminders: `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M15 17h5l-1.405-1.405A2.032 2.032 0 0118 14.158V11a6.002 6.002 0 00-4-5.659V5a2 2 0 10-4 0v.341C7.67 6.165 6 8.388 6 11v3.159c0 .538-.214 1.055-.595 1.436L4 17h5m6 0v1a3 3 0 11-6 0v-1m6 0H9"/></svg>`,
  settings: `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M10.325 4.317c.426-1.756 2.924-1.756 3.35 0a1.724 1.724 0 002.573 1.066c1.543-.94 3.31.826 2.37 2.37a1.724 1.724 0 001.065 2.572c1.756.426 1.756 2.924 0 3.35a1.724 1.724 0 00-1.066 2.573c.94 1.543-.826 3.31-2.37 2.37a1.724 1.724 0 00-2.572 1.065c-.426 1.756-2.924 1.756-3.35 0a1.724 1.724 0 00-2.573-1.066c-1.543.94-3.31-.826-2.37-2.37a1.724 1.724 0 00-1.065-2.572c-1.756-.426-1.756-2.924 0-3.35a1.724 1.724 0 001.066-2.573c-.94-1.543.826-3.31 2.37-2.37.996.608 2.296.07 2.572-1.065z"/><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M15 12a3 3 0 11-6 0 3 3 0 016 0z"/></svg>`,
  "manage-users": `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 4.354a4 4 0 110 5.292M15 21H3v-1a6 6 0 0112 0v1zm0 0h6v-1a6 6 0 00-9-5.197M13 7a4 4 0 11-8 0 4 4 0 018 0z"/></svg>`,
  "activity-logs": `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 8v4l3 3m6-3a9 9 0 11-18 0 9 9 0 0118 0z"/></svg>`,
  "recycle-bin": `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M19 7l-.867 12.142A2 2 0 0116.138 21H7.862a2 2 0 01-1.995-1.858L5 7m5 4v6m4-6v6m1-10V4a1 1 0 00-1-1h-4a1 1 0 00-1 1v3M4 7h16"/></svg>`,
  "backups": `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M4 7v10c0 1.1.9 2 2 2h12a2 2 0 002-2V7M4 7l8 5 8-5M4 7h16"/></svg>`,
  "health": `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M4.318 6.318a4.5 4.5 0 000 6.364L12 20.364l7.682-7.682a4.5 4.5 0 00-6.364-6.364L12 7.636l-1.318-1.318a4.5 4.5 0 00-6.364 0z"/></svg>`,
  sms: `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M8 10h.01M12 10h.01M16 10h.01M9 16H5a2 2 0 01-2-2V6a2 2 0 012-2h14a2 2 0 012 2v8a2 2 0 01-2 2h-5l-5 5v-5z"/></svg>`,
  help: `<svg class="h-[18px] w-[18px] shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M8.228 9c.549-1.165 2.03-2 3.772-2 2.21 0 4 1.343 4 3 0 1.4-1.278 2.575-3.006 2.907-.542.104-.994.54-.994 1.093m0 3h.01M21 12a9 9 0 11-18 0 9 9 0 0118 0z"/></svg>`
};

const NAV_TOOLTIPS = {
  dashboard: "Overview and shortcuts for your role",
  "pet-records": "Search and open pet profiles",
  appointments: "Schedule and manage visits",
  consultations: "Visits, diagnosis, procedures, and prescriptions",
  prescriptions: "Visits, diagnosis, procedures, and prescriptions",
  billing: "Invoices and balances",
  pos: "Checkout and receipts",
  inventory: "Stock and catalog",
  reports: "Revenue and operational summaries",
  reminders: "Vaccination and pet owner email reminders",
  "manage-users": "Staff accounts and roles",
  "activity-logs": "Who changed what",
  "recycle-bin": "Restore deleted records",
  backups: "Save and restore clinic records",
  health: "Database, disk, mail, and backup status",
  sms: "Semaphore balance, recent texts, pause or resume outbound SMS",
  settings: "Users, reports, audit, backups, SMS, and signed-in devices",
  "access-devices": "See where Bayport is signed in and sign devices out"
};

/**
 * Collapsible groups — Admin nav is management-focused; clinical modules stay in CONFIG.
 */
const _SIDEBAR_FRONT_OFFICE = [
  { label: "Core workflow", open: true, keys: ["dashboard", "pet-records", "appointments"] },
  { label: "Operations", open: true, keys: ["billing", "inventory", "reminders"] }
];
const SIDEBAR_GROUPS = {
  admin: [
    { label: "Overview", open: true, keys: ["dashboard"] },
    { label: "Patient care", open: true, keys: ["pet-records", "consultations", "reminders"] },
    { label: "Clinic Management", open: true, keys: ["billing", "inventory"] },
    { label: "Clinic settings", open: true, keys: ["settings"] }
  ],
  vet: [
    { label: "Core workflow", open: true, keys: ["dashboard", "pet-records", "appointments", "consultations", "reminders"] }
  ],
  front_office: _SIDEBAR_FRONT_OFFICE,
  receptionist: _SIDEBAR_FRONT_OFFICE,
  pharmacist: _SIDEBAR_FRONT_OFFICE
};

const ROLE_COPY = {
  admin:{ welcome:"" },
  vet:{ welcome:"" },
  front_office:{ welcome:"" },
  receptionist:{ welcome:"" },
  pharmacist:{ welcome:"" }
};

window.getRole = function(){ return localStorage.getItem("role") || ""; };
window.getUserName = function(){ return localStorage.getItem("userDisplayName") || ""; };

/** All name variants for the logged-in user (display, legacy record, username). */
window.getUserVetNames = function () {
  const names = [];
  const add = (s) => {
    const t = String(s || "").trim();
    if (!t) return;
    if (!names.some((n) => n.toLowerCase() === t.toLowerCase())) names.push(t);
  };
  add(localStorage.getItem("userDisplayName"));
  add(localStorage.getItem("userRecordName"));
  add(localStorage.getItem("username"));
  return names;
};

/** True when the appointment's vet field matches the logged-in vet (any known name variant). */
window.isAssignedVetForAppointment = function (appointmentVet) {
  const vet = String(appointmentVet || "").trim();
  if (!vet) return false;
  const norm = (s) =>
    String(s || "")
      .trim()
      .toLowerCase()
      .replace(/^dr\.?\s*/i, "")
      .replace(/\s+/g, " ")
      .trim();
  const target = norm(vet);
  return window.getUserVetNames().some((n) => n === vet || norm(n) === target);
};

/** Display title under the user name in the global header (not the same as the account role key). */
window.getBayportHeaderRoleTitle = function () {
  const r = String(window.getRole() || "").toLowerCase();
  if (r === "admin") return "Administrator";
  if (r === "vet") return "Vet";
  if (typeof window.isFrontOffice === "function" && window.isFrontOffice(r)) return "Staff";
  return "Staff";
};

/** Shared HTML escape for visual helpers. */
window.bpEscHtml = function (s) {
  return String(s ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
};

/** Semantic status badges — Paid, Pending, Cancelled, Out of stock. */
window.bpStatusBadge = function (status) {
  const u = String(status || "").toUpperCase();
  if (u === "PAID") return '<span class="bp-badge bp-badge--paid">Paid</span>';
  if (u === "PENDING") return '<span class="bp-badge bp-badge--pending">Pending</span>';
  if (u === "VOID" || u === "VOIDED") return '<span class="bp-badge bp-badge--danger">Voided</span>';
  if (u === "COMPLETED" || u === "DONE") return '<span class="bp-badge bp-badge--completed">Completed</span>';
  if (u === "CANCELLED" || u === "CANCELED") return '<span class="bp-badge bp-badge--cancelled">Cancelled</span>';
  if (u === "DRAFT") return '<span class="bp-badge bp-badge--draft">Draft</span>';
  if (u === "OUT OF STOCK" || u === "OUT") return '<span class="bp-badge bp-badge--danger">Out of stock</span>';
  if (u === "SUCCESS") return '<span class="bp-badge bp-badge--paid">Success</span>';
  if (u === "FAILED") return '<span class="bp-badge bp-badge--danger">Failed</span>';
  if (u === "ADMIN" || u === "ADMINISTRATOR") return '<span class="bp-badge bp-chip--blue">Admin</span>';
  if (u === "VET" || u === "VETERINARIAN") return '<span class="bp-badge bp-chip--teal">Vet</span>';
  if (u === "FRONT_OFFICE" || u === "RECEPTIONIST" || u === "PHARMACIST" || u === "STAFF") {
    return '<span class="bp-badge bp-chip--purple">Front Office</span>';
  }
  return `<span class="bp-badge bp-badge--muted">${window.bpEscHtml(String(status || u))}</span>`;
};

const BP_EMPTY_ICONS = {
  calendar:
    '<svg fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="1.75" d="M8 7V3m8 4V3m-9 8h10M5 21h14a2 2 0 002-2V7a2 2 0 00-2-2H5a2 2 0 00-2 2v12a2 2 0 002 2z"/></svg>',
  document:
    '<svg fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="1.75" d="M9 12h6m-6 4h6m2 5H7a2 2 0 01-2-2V5a2 2 0 012-2h5.586a1 1 0 01.707.293l5.414 5.414a1 1 0 01.293.707V19a2 2 0 01-2 2z"/></svg>',
  box: '<svg fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="1.75" d="M20 7l-8-4-8 4m16 0l-8 4m8-4v10l-8 4m0-10L4 7m8 4v10M4 7v10l8 4"/></svg>',
  search:
    '<svg fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="1.75" d="M21 21l-6-6m2-5a7 7 0 11-14 0 7 7 0 0114 0z"/></svg>',
};

/** Understated empty state with gray icon. */
window.bpEmptyState = function (message, iconKey, extraClass) {
  const ic = BP_EMPTY_ICONS[iconKey] || BP_EMPTY_ICONS.document;
  const cls = ["bp-empty-state", extraClass].filter(Boolean).join(" ");
  return `<div class="${cls}"><div class="bp-empty-state-icon">${ic}</div><span>${window.bpEscHtml(message)}</span></div>`;
};
const RECEIPT_PRINTER_KEY = "bayport_receipt_printer";
const BRANCH_CODE_KEY = "bayport_branch_code";
const CLINIC_SETTINGS_KEY = "bayport_clinic_settings";
window.getPreferredReceiptPrinter = function() {
  return localStorage.getItem(RECEIPT_PRINTER_KEY) || "";
};
window.setPreferredReceiptPrinter = function(deviceName) {
  if (!deviceName) {
    localStorage.removeItem(RECEIPT_PRINTER_KEY);
    return;
  }
  localStorage.setItem(RECEIPT_PRINTER_KEY, String(deviceName));
};
window.listDesktopPrinters = async function() {
  try {
    if (!window.desktopBridge?.listPrinters) return [];
    const printers = await window.desktopBridge.listPrinters();
    return Array.isArray(printers) ? printers : [];
  } catch {
    return [];
  }
};
window.getBranchCode = function() {
  return localStorage.getItem(BRANCH_CODE_KEY) || "default-clinic";
};
window.setBranchCode = function(code) {
  if (!code || !String(code).trim()) return;
  localStorage.setItem(BRANCH_CODE_KEY, String(code).trim());
};
window.queueCloudPrint = async function queueCloudPrint(html, deviceName) {
  return Api.printJobs.enqueue({
    branchCode: window.getBranchCode(),
    deviceName: deviceName || "",
    receiptHtml: html,
  });
};
const DEVICE_ID_KEY = "bayport_device_id";
const TRUSTED_DEVICES_KEY = "bayport_trusted_devices";
const DEVICE_LOCK_KEY = "bayport_device_lock_enabled";

window.getDeviceId = function () {
  let id = localStorage.getItem(DEVICE_ID_KEY);
  if (!id) {
    const raw = [navigator.userAgent, screen.width, screen.height, navigator.language].join("|");
    id = "dev_" + Array.from(raw).reduce((h, c) => ((h << 5) - h + c.charCodeAt(0)) | 0, 0).toString(36);
    localStorage.setItem(DEVICE_ID_KEY, id);
  }
  return id;
};

window.getTrustedDevices = function () {
  try {
    const list = JSON.parse(localStorage.getItem(TRUSTED_DEVICES_KEY) || "[]");
    return Array.isArray(list) ? list : [];
  } catch {
    return [];
  }
};

window.trustCurrentDevice = function (label) {
  const id = window.getDeviceId();
  const list = window.getTrustedDevices().filter((d) => d.id !== id);
  list.push({ id, label: label || "This device", trustedAt: new Date().toISOString() });
  localStorage.setItem(TRUSTED_DEVICES_KEY, JSON.stringify(list));
};

window.isDeviceLockEnabled = function () {
  return localStorage.getItem(DEVICE_LOCK_KEY) === "1";
};

window.setDeviceLockEnabled = function (on) {
  localStorage.setItem(DEVICE_LOCK_KEY, on ? "1" : "0");
};

window.isCurrentDeviceAuthorized = function () {
  if (!window.isDeviceLockEnabled()) return true;
  const id = window.getDeviceId();
  return window.getTrustedDevices().some((d) => d.id === id);
};

window.enforceDeviceAuthorization = function () {
  if (window.isCurrentDeviceAuthorized()) return true;
  alert("Unauthorized device. Ask an administrator to approve this device.");
  if (typeof window.logout === "function") window.logout();
  else location.href = "login.html";
  return false;
};

/** True when Rx group can be edited (draft/saved or incomplete clinical fields). */
window.canEditPrescriptionGroup = function (groupRxs) {
  if (!Array.isArray(groupRxs) || !groupRxs.length) return false;
  const status = String(groupRxs[0].rxStatus || "SAVED").toUpperCase();
  if (status === "DRAFT" || status === "SAVED") return true;
  if (status === "DONE") {
    const first = groupRxs[0];
    const sig = first.directions && String(first.directions).trim();
    const incomplete =
      !first.drug ||
      !sig ||
      sig === "As directed" ||
      !first.dispenseQty ||
      !first.owner;
    return incomplete;
  }
  return false;
};

window.resolveVetLicenseNo = async function (prescriber) {
  const settings = window.getClinicSettings();
  if (settings.defaultVetLicenseNo && String(settings.defaultVetLicenseNo).trim()) {
    return String(settings.defaultVetLicenseNo).trim();
  }
  const name = String(prescriber || "").trim();
  if (!name) return "";
  try {
    if (window.Api && typeof window.Api.doctors?.list === "function") {
      const doctors = await window.Api.doctors.list();
      const match = (doctors || []).find(
        (d) => String(d.fullName || "").toLowerCase() === name.toLowerCase()
      );
      return match?.licenseNo ? String(match.licenseNo).trim() : "";
    }
  } catch (e) {
    console.warn("License lookup:", e);
  }
  return "";
};

window.formatPetLastVaccination = function (pet) {
  const v = typeof window.resolvePetLastVaccination === "function"
    ? window.resolvePetLastVaccination(pet)
    : pet;
  if (!v) return "";
  const parts = [];
  if (v.date) parts.push(String(v.date).slice(0, 10));
  if (v.place) parts.push(String(v.place).trim());
  if (v.vet) parts.push("Vet: " + String(v.vet).trim());
  return parts.join("  \u2022  ");
};

/** Resolve last vaccination date, place, and vet (stored fields or latest vaccination procedure). */
window.resolvePetLastVaccination = function (pet) {
  if (!pet) return { date: "", place: "", vet: "", summary: "" };
  let date = pet.lastVaccinationDate ? String(pet.lastVaccinationDate).slice(0, 10) : "";
  let place = pet.lastVaccinationPlace ? String(pet.lastVaccinationPlace).trim() : "";
  let vet = pet.lastVaccinationVet ? String(pet.lastVaccinationVet).trim() : "";
  if (!date) {
    const procs = pet.procedures || [];
    let latest = null;
    for (const pr of procs) {
      const d = pr?.performedAt ? String(pr.performedAt).slice(0, 10) : "";
      if (!d) continue;
      const cat = String(pr.category || "").toLowerCase();
      const nm = String(pr.name || "").toLowerCase();
      const notes = String(pr.notes || "").toLowerCase();
      const combined = nm + " " + notes + " " + cat;
      const isVacc =
        cat.includes("vaccin") ||
        combined.includes("vaccine") ||
        combined.includes("vaccination") ||
        combined.includes("rabies") ||
        combined.includes("dhppi") ||
        combined.includes("fvrcp");
      if (!isVacc) continue;
      if (!latest || d > latest.date) {
        latest = { date: d, vet: pr.vet ? String(pr.vet).trim() : "" };
      }
    }
    if (latest) {
      date = latest.date;
      if (!vet && latest.vet) vet = latest.vet;
      if (!place) place = "Bayport Veterinary Clinic, Para\u00f1aque City";
    }
  }
  const summaryParts = [];
  if (date) summaryParts.push(date);
  if (place) summaryParts.push(place);
  if (vet) summaryParts.push("Vet: " + vet);
  return {
    date,
    place,
    vet,
    summary: summaryParts.join("  \u2022  "),
  };
};

window.getClinicSettings = function() {
  const defaults = {
    name: "Bayport Veterinary Clinic",
    address: "0383 Quirino, Ave Don Galo, Parañaque City",
    logoDataUrl: "",
    rxBlankTemplate: "",
    defaultVetLicenseNo: "",
  };
  try {
    const raw = localStorage.getItem(CLINIC_SETTINGS_KEY);
    if (!raw) return defaults;
    const parsed = JSON.parse(raw);
    return {
      ...defaults,
      ...(parsed && typeof parsed === "object" ? parsed : {}),
    };
  } catch {
    return defaults;
  }
};
window.setClinicSettings = function(settings) {
  const current = window.getClinicSettings();
  const next = {
    ...current,
    ...(settings && typeof settings === "object" ? settings : {}),
  };
  localStorage.setItem(CLINIC_SETTINGS_KEY, JSON.stringify(next));
};

window.ensureLoggedIn = function(){
  if(!localStorage.getItem("role")) location.href="login.html";
  if (typeof window.enforceDeviceAuthorization === "function") window.enforceDeviceAuthorization();
  if (typeof window.ensureAccessDeviceSession === "function") {
    window.ensureAccessDeviceSession();
  }
  // Deployed modules feel slow when Render is cold — ping health in the background.
  if (typeof window.warmBayportApi === "function") window.warmBayportApi();
};

/** Compact loading copy for module content areas while cloud data fetches. */
window.bpModuleLoadingHtml = function (message) {
  const msg = String(message || "Loading…");
  const safe =
    typeof window.bpEscHtml === "function"
      ? window.bpEscHtml(msg)
      : msg.replace(/&/g, "&amp;").replace(/</g, "&lt;");
  return `<div class="bp-module-loading" role="status">${safe}</div>`;
};

/** Warm module HTML into the HTTP cache. */
window.prefetchBayportModule = function (href) {
  try {
    const path = String(href || "").split("?")[0];
    if (!path || !path.endsWith(".html")) return;
    window.__bpPrefetched = window.__bpPrefetched || new Set();
    if (window.__bpPrefetched.has(path)) return;
    window.__bpPrefetched.add(path);
    const abs = new URL(path, location.href).href;
    fetch(abs, { credentials: "same-origin", priority: "low" }).catch(() => {});
    if (!document.querySelector(`link[data-bp-prefetch="${path}"]`)) {
      const link = document.createElement("link");
      link.rel = "prefetch";
      link.as = "document";
      link.href = path;
      link.dataset.bpPrefetch = path;
      document.head.appendChild(link);
    }
  } catch (_) {}
};

window.prerenderBayportModule = function (href) {
  if (typeof window.prefetchBayportModule === "function") window.prefetchBayportModule(href);
};

window.bpModuleRouteLoadingHtml = function (label) {
  const title = String(label || "Loading").trim() || "Loading";
  const safe =
    typeof window.bpEscHtml === "function"
      ? window.bpEscHtml(title)
      : title.replace(/&/g, "&amp;").replace(/</g, "&lt;");
  return (
    `<div class="bp-route-loading" role="status" aria-live="polite">` +
    `<div class="bp-route-loading-card">` +
    `<div class="bp-route-loading-spinner" aria-hidden="true"></div>` +
    `<div class="bp-route-loading-title">${safe}</div>` +
    `<div class="bp-route-loading-sub">Loading module…</div>` +
    `<div class="bp-route-loading-skeleton" aria-hidden="true"><span></span><span></span><span></span><span></span></div>` +
    `</div></div>`
  );
};

/** True after sidebar handoff starts — in-flight page scripts must stop touching the DOM. */
window.bpIsLeavingPage = function () {
  return !!window.__bpNavigatingAway;
};

window.showBayportRouteLoading = function (label) {
  // Mark leave before wiping DOM so async refreshes (queue poll, etc.) bail out.
  window.__bpNavigatingAway = true;
  const main = document.querySelector("main");
  if (!main) return false;
  main.innerHTML =
    typeof window.bpModuleRouteLoadingHtml === "function"
      ? window.bpModuleRouteLoadingHtml(label)
      : `<div class="bp-module-loading">Loading…</div>`;
  main.setAttribute("aria-busy", "true");
  // Hide transient overlays (do not remove — page timers may still reference them).
  ["modalRoot", "actionMenuRoot", "toastRoot", "drawerRoot"].forEach((id) => {
    const el = document.getElementById(id);
    if (el) {
      el.hidden = true;
      el.innerHTML = "";
    }
  });
  return true;
};

/**
 * Module handoff: keep header/sidebar, replace main with route loading immediately
 * so the previous module never flashes, then navigate after that paint.
 * Page scripts still load via a normal document navigation (safe for onclick / let / const).
 */
window.bayportNavigate = function (href, opts) {
  opts = opts || {};
  const label = opts.label || "Loading";
  let url;
  try {
    url = new URL(href, location.href);
  } catch (_) {
    window.__bpNavigatingAway = true;
    location.href = href;
    return;
  }

  const next = url.pathname + url.search + url.hash;
  if (!opts.force && next === location.pathname + location.search + location.hash) return;

  window.__bpNavGen = (window.__bpNavGen || 0) + 1;
  const gen = window.__bpNavGen;
  window.__bpNavigatingAway = true;

  // Immediate visual commit: clear old module UI now; caller already set destination highlight.
  window.showBayportRouteLoading(label);

  if (typeof window.prefetchBayportModule === "function") {
    window.prefetchBayportModule(url.pathname + url.search);
  }

  const go = () => {
    if (gen !== window.__bpNavGen) return;
    location.href = href;
  };

  // Two animation frames: guarantee the loading shell is painted before unload.
  requestAnimationFrame(() => {
    requestAnimationFrame(go);
  });
};

window.warmBayportApi = function () {
  if (window.__bayportApiWarmed) return;
  try {
    if (!window.isCloudApiHost || !window.isCloudApiHost()) return;
  } catch (_) {
    return;
  }
  window.__bayportApiWarmed = true;
  try {
    if (window.Api && Api.health && typeof Api.health.check === "function") {
      Api.health.check().catch(() => {});
    }
  } catch (_) {}
};

/** Register this browser in admin Access & Devices (including pre-feature JWTs). */
window.ensureAccessDeviceSession = function () {
  if (window.__bayportSessionBindStarted) return;
  const token = localStorage.getItem("jwt") || localStorage.getItem("token");
  if (!token) return;
  if (!window.Api || !Api.auth || typeof Api.auth.bindSession !== "function") return;
  window.__bayportSessionBindStarted = true;
  Api.auth.bindSession()
    .then((payload) => {
      if (!payload) return;
      if (payload.token) {
        localStorage.setItem("token", payload.token);
        localStorage.setItem("jwt", payload.token);
      }
      if (payload.sessionId) {
        localStorage.setItem("bayport_session_id", payload.sessionId);
      }
    })
    .catch(() => {
      window.__bayportSessionBindStarted = false;
    });
};

/** Unified Front Office + legacy role checks (for cloud JWT `front_office`). */
window.isFrontOffice = function(role) {
  const r = (role || "").toLowerCase();
  return r === "front_office" || r === "receptionist" || r === "pharmacist";
};

/** Soft-delete pets/owners — matches DELETE /api/pets PreAuthorize roles. */
window.canSoftDeleteClinicRecords = function(role) {
  const r = String(role || (typeof window.getRole === "function" ? window.getRole() : "") || "").toLowerCase();
  return r === "admin" || window.isFrontOffice(r);
};

/** Map sub-pages to the sidebar item that should stay highlighted. */
function normalizeActiveFile(activeFile) {
  const f = String(activeFile || "").toLowerCase();
  if (f === "appointments-calendar.html") return "appointments.html";
  if (f === "reminders-calendar.html") return "reminders.html";
  // Settings hub children keep Settings highlighted in the sidebar.
  if ([
    "settings.html",
    "manage-users.html",
    "reports.html",
    "activity-logs.html",
    "recycle-bin.html",
    "backups.html",
    "health.html",
    "sms.html",
    "access-devices.html",
  ].includes(f)) {
    return "settings.html";
  }
  return activeFile;
}

window.renderSidebar = function (container, role, activeFile) {
  if (!container) return;
  container.innerHTML = "";
  activeFile = normalizeActiveFile(activeFile);
  role = window.canonicalStaffRole(role);

  const allowed = new Set(CONFIG[role] || []);
  const groups = SIDEBAR_GROUPS[role] || SIDEBAR_GROUPS.front_office;
  const warmHrefs = [];

  /** Single group with no section label → flat list without <details>. */
  const flatSingleGroup = groups.length === 1 && !String(groups[0].label || "").trim();

  groups.forEach((group) => {
    const keys = group.keys.filter((k) => allowed.has(k));
    if (keys.length === 0) return;

    const wrap = document.createElement("div");
    wrap.className = flatSingleGroup
      ? "sidebar-group flex flex-col gap-1 mb-0"
      : "mt-1 flex flex-col gap-1";

    if (flatSingleGroup && String(group.label || "").trim()) {
      const head = document.createElement("p");
      head.className = "text-[11px] font-semibold uppercase tracking-wide text-gray-400 px-1 mb-2";
      head.textContent = group.label;
      container.appendChild(head);
    }

    keys.forEach((key) => {
      const btn = document.createElement("button");
      btn.type = "button";
      const tip = NAV_TOOLTIPS[key];
      if (tip) btn.title = tip;
      btn.className =
        "w-full text-left px-3 py-2 text-sm rounded-lg text-[#374151] hover:bg-[#EFF6FF] flex items-center gap-2.5 overflow-hidden";
      const iconHtml = SIDEBAR_ICONS[key] || "";
      btn.innerHTML = `${iconHtml}<span class="min-w-0 flex-1 truncate">${SIDEBAR_LABEL[key] || LABEL[key]}</span>`;
      const href =
        key === "prescriptions" ? "consultations.html?tab=rx" : `${key}.html`;
      warmHrefs.push(href);
      const go = (e) => {
        if (e) {
          if (e.type === "pointerdown" && e.button !== 0) return;
          e.preventDefault();
          e.stopPropagation();
        }
        if (`${key}.html` === activeFile && key !== "prescriptions") return;
        // Paint destination highlight + route loading in main immediately (shell stays).
        container.querySelectorAll("button[data-sidebar-active='1']").forEach((b) => {
          b.dataset.sidebarActive = "0";
          b.className =
            "w-full text-left px-3 py-2 text-sm rounded-lg text-[#374151] hover:bg-[#EFF6FF] flex items-center gap-2.5 overflow-hidden";
        });
        btn.dataset.sidebarActive = "1";
        btn.className =
          "w-full text-left px-3 py-2 text-sm rounded-lg bg-[var(--bp-primary,#0F5CC0)] text-white font-medium flex items-center gap-2.5 overflow-hidden";
        const parentDet = btn.closest("details.sidebar-group");
        if (parentDet) parentDet.open = true;
        const label = SIDEBAR_LABEL[key] || LABEL[key] || "Loading";
        if (typeof window.bayportNavigate === "function") {
          window.bayportNavigate(href, { label });
        } else {
          location.href = href;
        }
      };
      btn.addEventListener("pointerdown", go);
      btn.addEventListener("mouseenter", () => {
        if (typeof window.prefetchBayportModule === "function") window.prefetchBayportModule(href);
      });
      btn.addEventListener("focus", () => {
        if (typeof window.prefetchBayportModule === "function") window.prefetchBayportModule(href);
      });
      if (`${key}.html` === activeFile) {
        btn.dataset.sidebarActive = "1";
        btn.className =
          "w-full text-left px-3 py-2 text-sm rounded-lg bg-[var(--bp-primary,#0F5CC0)] text-white font-medium flex items-center gap-2.5 overflow-hidden";
      }
      wrap.appendChild(btn);
    });

    if (flatSingleGroup) {
      container.appendChild(wrap);
      return;
    }

    const det = document.createElement("details");
    det.className =
      "sidebar-group mb-1 border-b border-gray-100 pb-1 last:border-0 last:pb-0 last:mb-0";
    if (group.open) det.open = true;

    const sum = document.createElement("summary");
    sum.className =
      "cursor-pointer select-none list-none flex items-center justify-between gap-2 px-1 py-1.5 text-[10px] font-medium uppercase tracking-wider text-gray-400 hover:text-gray-500 [&::-webkit-details-marker]:hidden";
    const tit = document.createElement("span");
    tit.textContent = group.label;
    const chev = document.createElement("span");
    chev.className = "text-gray-300 text-xs sidebar-chevron shrink-0";
    chev.textContent = "▼";
    sum.appendChild(tit);
    sum.appendChild(chev);
    if (group.keepClosed) det.dataset.keepClosed = "1";
    det.addEventListener("toggle", () => {
      if (!group.keepClosed && !det.open && det.querySelector("button[data-sidebar-active='1']")) {
        det.open = true;
        return;
      }
      chev.style.transform = det.open ? "rotate(0deg)" : "rotate(-90deg)";
    });
    chev.style.transform = det.open ? "rotate(0deg)" : "rotate(-90deg)";
    det.appendChild(sum);
    det.appendChild(wrap);
    container.appendChild(det);
  });

  // Open the section that contains the current page (so users don't "lose" the highlight)
  container.querySelectorAll("details.sidebar-group").forEach((det) => {
    if (det.dataset.keepClosed === "1") return;
    if (det.querySelector("button[data-sidebar-active='1']")) det.open = true;
  });

  if (typeof window.initBayportSidebar === "function") window.initBayportSidebar();

  // Warm common module HTML after first paint so the next click is already cached.
  const warm = () => {
    warmHrefs.forEach((h) => {
      if (typeof window.prefetchBayportModule === "function") window.prefetchBayportModule(h);
    });
  };
  if (typeof requestIdleCallback === "function") requestIdleCallback(warm, { timeout: 1500 });
  else setTimeout(warm, 400);
};

function bayportBackupNote(text) {
  let el = document.getElementById("bpAutoBackupNote");
  if (!el) {
    el = document.createElement("div");
    el.id = "bpAutoBackupNote";
    el.setAttribute("role", "status");
    el.className = "fixed bottom-5 right-5 z-[80] max-w-sm rounded-lg border border-slate-200 bg-white px-4 py-3 text-sm text-slate-800 shadow-lg";
    document.body.appendChild(el);
  }
  el.textContent = text;
  clearTimeout(el._hide);
  el._hide = setTimeout(() => el.remove(), 7000);
}

/**
 * If the last successful backup is stale, start one in the background for admins.
 * Shows a short status note while it runs. Safe to call on every page load.
 */
window.maybeBayportAutoBackup = async function maybeBayportAutoBackup() {
  try {
    const role = String(typeof window.getRole === "function" ? window.getRole() : "").toLowerCase();
    if (role !== "admin") return;
    if (window.__bayportBackupBusy || window.__bayportAutoBackupTried) return;
    if (!window.Api || !Api.backups || typeof Api.backups.status !== "function") return;

    window.__bayportAutoBackupTried = true;
    const status = await Api.backups.status();
    if (status && status.running) {
      bayportBackupNote("A backup is already running…");
      return;
    }
    if (status && status.ok) return;

    bayportBackupNote("Starting automatic backup…");
    const created = await window.bayportCreateBackup();
    let when = "";
    try {
      const latest = await Api.backups.status();
      when = (latest && (latest.finishedAtDisplay || latest.finishedAt)) || "";
    } catch (_) {
      when = (created && created.finishedAt) || "";
    }
    bayportBackupNote(
      when
        ? "Automatic backup finished · " + when
        : (created && created.message) || "Automatic backup finished."
    );
  } catch (err) {
    const msg = (err && err.message) || "Automatic backup did not finish.";
    if (/already running/i.test(msg)) {
      bayportBackupNote("A backup is already running…");
      return;
    }
    bayportBackupNote(msg);
  }
};

/** Create a server-side backup without downloading it. */
window.bayportCreateBackup = async function bayportCreateBackup() {
  if (window.__bayportBackupBusy) throw new Error("A backup is already running.");
  window.__bayportBackupBusy = true;
  window.dispatchEvent(new CustomEvent("bayport-backup-started"));
  try {
    const created = await Api.backups.create();
    if (!created || !created.ok || !created.id) {
      throw new Error((created && created.message) || "Backup did not finish.");
    }
    window.dispatchEvent(new CustomEvent("bayport-backup-ready", { detail: created }));
    return created;
  } finally {
    window.__bayportBackupBusy = false;
    window.dispatchEvent(new CustomEvent("bayport-backup-finished"));
  }
};

/** Manual create + optional download kept for callers that still need a local copy. */
window.bayportCreateAndDownloadBackup = async function bayportCreateAndDownloadBackup() {
  const created = await window.bayportCreateBackup();
  await Api.backups.download(created.id);
  bayportBackupNote("Backup saved and downloaded.");
  return created;
};

const SIDEBAR_COLLAPSED_KEY = "bayport_sidebar_collapsed";
const MOBILE_NAV_MQ = "(max-width: 767px)";

/** Collapsible app sidebar — shared across all modules; state persists in localStorage. */
window.initBayportSidebar = function initBayportSidebar() {
  const nav = document.getElementById("sidebarNav");
  if (!nav) return;
  const aside = nav.closest("aside");
  if (!aside || aside.dataset.bpSidebarInit === "1") return;
  aside.dataset.bpSidebarInit = "1";
  if (!aside.id) aside.id = "bpSidebar";

  aside.classList.add(
    "bp-sidebar",
    "w-[248px]",
    "shrink-0",
    "bg-white",
    "border-r",
    "border-slate-200",
    "p-5",
    "overflow-hidden",
    "flex",
    "flex-col",
    "min-h-0",
  );
  aside.classList.remove("shadow-soft", "hidden", "md:block", "w-64", "lg:w-72", "p-6");

  aside.querySelectorAll("h2:not(.bp-sidebar-heading)").forEach((h) => h.remove());
  let heading = aside.querySelector(".bp-sidebar-heading");
  if (!heading) {
    heading = document.createElement("h2");
    heading.className =
      "bp-sidebar-heading text-xs font-bold text-slate-400 uppercase tracking-wider mb-3 shrink-0";
    heading.textContent = "Menu";
    aside.insertBefore(heading, nav);
  }
  nav.className = "flex flex-col gap-1 text-sm flex-1 min-h-0 overflow-y-auto";

  if (!document.getElementById("bp-sidebar-styles")) {
    const style = document.createElement("style");
    style.id = "bp-sidebar-styles";
    style.textContent = `
      html:has(#sidebarNav) { height: 100%; overflow: hidden; }
      body:has(#sidebarNav) {
        display: flex;
        flex-direction: column;
        height: 100vh;
        height: 100dvh;
        max-height: 100dvh;
        min-height: 0 !important;
        overflow: hidden;
      }
      body:has(#sidebarNav) > div:has(#sidebarNav) {
        flex: 1 1 auto;
        min-height: 0 !important;
        overflow: hidden;
        align-items: stretch;
      }
      body:has(#sidebarNav) > div:has(#sidebarNav) > * { min-height: 0; }
      aside:has(#sidebarNav) {
        align-self: stretch;
        max-height: 100%;
        overflow: hidden;
      }
      body:has(#sidebarNav) main {
        min-height: 0;
        overflow-y: auto;
        overscroll-behavior: contain;
        padding: 1.5rem !important;
      }
      body:has(#sidebarNav) main:has(> .overflow-y-auto) { padding: 0 !important; }
      body:has(#sidebarNav) main > .overflow-y-auto { padding: 1.5rem !important; }
      body:has(#sidebarNav) main > [class*="max-w-"],
      body:has(#sidebarNav) main > .overflow-y-auto > [class*="max-w-"],
      .adm-dash-container {
        max-width: none !important;
        width: 100% !important;
        margin-left: 0 !important;
        margin-right: 0 !important;
      }
      details.sidebar-group:not([open]) > :not(summary) { display: none !important; }
    `;
    document.head.appendChild(style);
  }

  let hideBtn = aside.querySelector("#bpSidebarHide");
  if (!hideBtn) {
    hideBtn = document.createElement("button");
    hideBtn.type = "button";
    hideBtn.id = "bpSidebarHide";
    hideBtn.className =
      "bp-sidebar-hide mt-auto w-full flex items-center gap-2 text-left text-xs font-medium text-slate-500 hover:text-slate-800 py-2.5 border-t border-slate-100 shrink-0";
    hideBtn.innerHTML = `<svg class="w-4 h-4 shrink-0 opacity-70" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M11 19l-7-7 7-7m8 14l-7-7 7-7"/></svg><span>Hide menu</span>`;
    aside.appendChild(hideBtn);
  }

  let showBtn = document.getElementById("bpSidebarShow");
  if (!showBtn) {
    const header = document.getElementById("bpAppHeader") || document.querySelector("[data-bp-app-header-root]");
    showBtn = document.createElement("button");
    showBtn.type = "button";
    showBtn.id = "bpSidebarShow";
    showBtn.className = "bp-header-show-menu";
    showBtn.setAttribute("aria-label", "Show menu");
    showBtn.title = "Show menu";
    showBtn.innerHTML = `<svg fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M4 6h16M4 12h16M4 18h16"/></svg><span>Menu</span>`;
    if (header) {
      const brand = header.querySelector(".flex.items-center.gap-3.min-w-0.flex-1") || header.firstElementChild;
      if (brand) brand.insertBefore(showBtn, brand.firstChild);
      else header.appendChild(showBtn);
    } else {
      document.body.appendChild(showBtn);
    }
  }

  let backdrop = document.getElementById("bpMobileNavBackdrop");
  if (!backdrop) {
    backdrop = document.createElement("button");
    backdrop.type = "button";
    backdrop.id = "bpMobileNavBackdrop";
    backdrop.className = "bp-mobile-nav-backdrop";
    backdrop.setAttribute("aria-label", "Close menu");
    document.body.appendChild(backdrop);
  }

  const mobileMq = window.matchMedia(MOBILE_NAV_MQ);
  const isMobile = () => mobileMq.matches || window.innerWidth <= 767;

  function setMobileOpen(open) {
    document.documentElement.classList.toggle("bp-mobile-nav-open", open);
    aside.classList.toggle("bp-sidebar--mobile-open", open);
    document.body.style.overflow = open && isMobile() ? "hidden" : "";
    showBtn.hidden = false;
    showBtn.classList.add("bp-sidebar-show--visible");
    showBtn.setAttribute("aria-expanded", open ? "true" : "false");
    hideBtn.setAttribute("aria-expanded", open ? "true" : "false");
    document.documentElement.classList.remove("bp-sidebar-collapsed-pending");
  }

  function setCollapsed(collapsed, persist) {
    if (isMobile()) {
      setMobileOpen(!collapsed);
      return;
    }
    if (persist !== false) localStorage.setItem(SIDEBAR_COLLAPSED_KEY, collapsed ? "1" : "0");
    document.documentElement.classList.remove("bp-mobile-nav-open");
    aside.classList.remove("bp-sidebar--mobile-open");
    document.body.style.overflow = "";
    aside.classList.toggle("bp-sidebar--collapsed", collapsed);
    document.documentElement.classList.toggle("bp-sidebar-collapsed", collapsed);
    showBtn.classList.toggle("bp-sidebar-show--visible", collapsed);
    showBtn.hidden = !collapsed;
    hideBtn.setAttribute("aria-expanded", collapsed ? "false" : "true");
    showBtn.setAttribute("aria-expanded", collapsed ? "true" : "false");
    document.documentElement.classList.remove("bp-sidebar-collapsed-pending");
  }

  hideBtn.onclick = () => setCollapsed(true);
  showBtn.onclick = () => {
    if (isMobile()) {
      setMobileOpen(!document.documentElement.classList.contains("bp-mobile-nav-open"));
      return;
    }
    setCollapsed(false);
  };
  backdrop.onclick = () => setCollapsed(true);

  nav.addEventListener("click", (event) => {
    if (!isMobile()) return;
    if (event.target.closest("button, a")) setMobileOpen(false);
  });

  const syncViewport = () => {
    if (isMobile()) {
      aside.classList.remove("bp-sidebar--collapsed");
      document.documentElement.classList.remove("bp-sidebar-collapsed");
      setMobileOpen(false);
      return;
    }
    setCollapsed(localStorage.getItem(SIDEBAR_COLLAPSED_KEY) === "1", false);
  };

  if (typeof mobileMq.addEventListener === "function") {
    mobileMq.addEventListener("change", syncViewport);
  } else if (typeof mobileMq.addListener === "function") {
    mobileMq.addListener(syncViewport);
  }

  syncViewport();
};

window.ROLE_COPY = ROLE_COPY;

// Used by pet records/profile to turn `/uploads/...` from the backend into a full URL that browsers can load.
const API_ORIGIN_FOR_ASSETS = (() => {
  try {
    if(!window.API_BASE) return "";
    const url = new URL(window.API_BASE, window.location.origin);
    const cleanedPath = url.pathname.replace(/\/api\/?$/, "/");
    const trimmed = cleanedPath.endsWith("/") ? cleanedPath.slice(0, -1) : cleanedPath;
    return `${url.origin}${trimmed}`;
  } catch {
    return (window.API_BASE || "").replace(/\/api\/?$/, "");
  }
})();

window.resolveAssetUrl = function resolveAssetUrl(value){
  if(!value) return "";
  if(/^https?:\/\//i.test(value) || /^data:/i.test(value) || /^blob:/i.test(value)){
    return value;
  }
  if(!API_ORIGIN_FOR_ASSETS){
    return value;
  }
  return value.startsWith("/")
    ? `${API_ORIGIN_FOR_ASSETS}${value}`
    : `${API_ORIGIN_FOR_ASSETS}/${value}`;
};

window.loadProtectedImage = async function loadProtectedImage(img, url) {
  if (!img || !url) return;
  // GET /uploads is public so cross-origin <img> from bayportvc.org / Vercel works
  // without an Authorization CORS round-trip (which was blanking most pet photos).
  if (!String(url).includes("/uploads/")) {
    img.src = url;
    return;
  }
  try {
    img.src = url;
  } catch (_) {
    img.dispatchEvent(new Event("error"));
  }
};

(function installProtectedImages() {
  function hydrate(img) {
    if (!img || img.dataset.bpHydrated) return;
    const url = img.getAttribute("data-protected-src");
    if (!url) return;
    img.dataset.bpHydrated = "1";
    window.loadProtectedImage(img, url).catch(() => img.dispatchEvent(new Event("error")));
  }
  function scan(root) {
    if (!root || root.nodeType !== 1) return;
    if (root.matches && root.matches("img[data-protected-src]")) hydrate(root);
    if (root.querySelectorAll) root.querySelectorAll("img[data-protected-src]").forEach(hydrate);
  }
  const start = () => {
    scan(document.body);
    new MutationObserver((records) => {
      records.forEach((record) => record.addedNodes.forEach((node) => scan(node)));
    }).observe(document.documentElement, { childList: true, subtree: true });
  };
  if (document.body) start();
  else document.addEventListener("DOMContentLoaded", start);
})();

/**
 * Pet photo slot: solid Bayport blue when missing or on image error (no stock photo).
 * @param {string|null|undefined} photoPath
 * @param {string} wrapClass classes on outer wrapper (include size, e.g. w-full h-full rounded-xl)
 * @param {string} imgClass classes on img (e.g. object-cover w-full h-full)
 */
window.renderPetPhotoHtml = function renderPetPhotoHtml(photoPath, wrapClass, imgClass) {
  const trimmed = photoPath && String(photoPath).trim();
  const url = trimmed ? window.resolveAssetUrl(trimmed) : "";
  const fallback =
    `<div data-pet-photo-fallback class="absolute inset-0 bg-[var(--soft-teal)]" aria-hidden="true"></div>`;
  if (!url) {
    return `<div class="${wrapClass} relative overflow-hidden bg-[var(--soft-teal)]" data-pet-photo-wrap>${fallback}</div>`;
  }
  const esc = String(url).replace(/&/g, "&amp;").replace(/"/g, "&quot;");
  const fb = `<div data-pet-photo-fallback class="absolute inset-0 hidden bg-[var(--soft-teal)]" aria-hidden="true"></div>`;
  return `<div class="${wrapClass} relative overflow-hidden bg-[var(--soft-teal)]" data-pet-photo-wrap>${fb}<img data-protected-src="${esc}" class="absolute inset-0 z-10 ${imgClass || "object-cover w-full h-full"}" alt="" decoding="async" onerror="this.remove();var w=this.closest('[data-pet-photo-wrap]');var f=w&&w.querySelector('[data-pet-photo-fallback]');if(f){f.classList.remove('hidden');}"></div>`;
};

/**
 * Simple health check helper used by desktop builds to verify that the
 * Spring Boot backend is reachable. Returns a promise that resolves to
 * a boolean (true if backend reports status=UP, false otherwise).
 */
window.checkBackendHealth = async function checkBackendHealth() {
  try {
    const res = await Api.health.check();
    return !!res && (res.status === "UP" || res.status === "up");
  } catch (err) {
    console && console.error && console.error("Backend health check failed:", err);
    return false;
  }
};

/* ===== Dashboard Quick Actions ===== */
const QA_ICON = {
  calendar: `<svg class="h-6 w-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M8 7V3m8 4V3m-9 8h10M5 21h14a2 2 0 002-2V7a2 2 0 00-2-2H5a2 2 0 00-2 2v12a2 2 0 002 2z"/></svg>`,
  clipboard: `<svg class="h-6 w-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M9 5H7a2 2 0 00-2 2v12a2 2 0 002 2h10a2 2 0 002-2V7a2 2 0 00-2-2h-2M9 5a2 2 0 002 2h2a2 2 0 002-2M9 5a2 2 0 012-2h2a2 2 0 012 2"/></svg>`,
  book: `<svg class="h-6 w-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 6.253v13m0-13C10.832 5.477 9.246 5 7.5 5S4.168 5.477 3 6.253v13C4.168 18.477 5.754 18 7.5 18s3.332.477 4.5 1.253m0-13C13.168 5.477 14.754 5 16.5 5c1.747 0 3.332.477 4.5 1.253v13C19.832 18.477 18.247 18 16.5 18c-1.746 0-3.332.477-4.5 1.253"/></svg>`,
  cube: `<svg class="h-6 w-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M20 7l-8-4-8 4m16 0l-8 4m8-4v10l-8 4m0-10L4 7m8 4v10M4 7v10l8 4"/></svg>`,
  cash: `<svg class="h-6 w-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M17 9V7a2 2 0 00-2-2H5a2 2 0 00-2 2v6a2 2 0 002 2h2m2 4h10a2 2 0 002-2v-6a2 2 0 00-2-2H9a2 2 0 00-2 2v2a2 2 0 002 2z"/></svg>`,
  chart: `<svg class="h-6 w-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M9 19v-6a2 2 0 00-2-2H5a2 2 0 00-2 2v6a2 2 0 002 2h2a2 2 0 002-2zm0 0V9a2 2 0 012-2h2a2 2 0 012 2v10m-6 0a2 2 0 002 2h2a2 2 0 002-2m0 0V5a2 2 0 012-2h2a2 2 0 012 2v14a2 2 0 01-2 2h-2a2 2 0 01-2-2z"/></svg>`,
  users: `<svg class="h-6 w-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 4.354a4 4 0 110 5.292M15 21H3v-1a6 6 0 0112 0v1zm0 0h6v-1a6 6 0 00-9-5.197M13 7a4 4 0 11-8 0 4 4 0 018 0z"/></svg>`,
  bell: `<svg class="h-6 w-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M15 17h5l-1.405-1.405A2.032 2.032 0 0118 14.158V11a6.002 6.002 0 00-4-5.659V5a2 2 0 10-4 0v.341C7.67 6.165 6 8.388 6 11v3.159c0 .538-.214 1.055-.595 1.436L4 17h5m6 0v1a3 3 0 11-6 0v-1m6 0H9"/></svg>`,
  cog: `<svg class="h-6 w-6" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M10.325 4.317c.426-1.756 2.924-1.756 3.35 0a1.724 1.724 0 002.573 1.066c1.543-.94 3.31.826 2.37 2.37a1.724 1.724 0 001.065 2.572c1.756.426 1.756 2.924 0 3.35a1.724 1.724 0 00-1.066 2.573c.94 1.543-.826 3.31-2.37 2.37a1.724 1.724 0 00-2.572 1.065c-.426 1.756-2.924 1.756-3.35 0a1.724 1.724 0 00-2.573-1.066c-1.543.94-3.31-.826-2.37-2.37a1.724 1.724 0 00-1.065-2.572c-1.756-.426-1.756-2.924 0-3.35a1.724 1.724 0 001.066-2.573c-.94-1.543.826-3.31 2.37-2.37.996.608 2.296.07 2.572-1.065z"/><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M15 12a3 3 0 11-6 0 3 3 0 016 0z"/></svg>`
};

window.renderQuickActions = function (el, role) {
  el.innerHTML = "";
  const make = (title, href, iconKey, { primary = false, subtitle = "" } = {}) => {
    const b = document.createElement("button");
    b.type = "button";
    b.title = title;
    const ic = QA_ICON[iconKey] || QA_ICON.clipboard;
    const base =
      "text-left w-full rounded-lg p-5 shadow-soft border flex gap-4 items-start";
    const style = primary
      ? `${base} bg-[var(--soft-teal)] text-white border-[var(--soft-teal)] ring-2 ring-offset-2 ring-[var(--soft-teal)]/30`
      : `${base} bg-[#f7fbfb] hover:bg-[#eef6f6] border-gray-200 text-gray-800`;
    const sub = subtitle ? `<div class="text-xs mt-1 ${primary ? "text-white/85" : "text-gray-500"}">${subtitle}</div>` : "";
    b.className = style;
    b.innerHTML = `<span class="shrink-0 ${primary ? "text-white" : "text-[var(--soft-teal)]"}">${ic}</span><div class="min-w-0"><div class="font-semibold leading-snug">${title}</div>${sub}</div>`;
    b.onclick = () => {
      if (typeof window.bayportNavigate === "function") {
        window.bayportNavigate(href, { label: title });
      } else {
        location.href = href;
      }
    };
    return b;
  };
  const fo = window.isFrontOffice(role);
  const map = {
    admin: [
      make("Start consultation", "consultations.html", "clipboard", { primary: true, subtitle: "Diagnosis and procedures" }),
      make("Create appointment", "appointments.html", "calendar", { subtitle: "Book the next visit" }),
      make("Pet profiles", "pet-records.html", "book"),
      make("Reminders", "reminders.html", "bell", { subtitle: "Pending and due notifications" }),
      make("Billing", "billing.html", "cash", { subtitle: "Invoices & checkout" }),
      make("Reports", "reports.html", "chart"),
      make("Inventory", "inventory.html", "cube"),
      make("Settings", "settings.html", "users", { subtitle: "Users, devices, backups, SMS" })
    ],
    vet: [
      make("Start consultation", "consultations.html", "clipboard", { primary: true, subtitle: "Step-by-step visit workflow" }),
      make("Appointments", "appointments.html", "calendar", { subtitle: "Today and upcoming" }),
      make("Pet profiles", "pet-records.html", "book", { subtitle: "Medical history and reminders" }),
      make("Reminders", "reminders.html", "bell", { subtitle: "Vaccination and follow-up notices" })
    ],
    front_office: [
      make("Create appointment", "appointments.html", "calendar", { primary: true, subtitle: "Book visits and manage queue" }),
      make("Pet profiles", "pet-records.html", "book"),
      make("Billing", "billing.html", "cash", { subtitle: "Invoices & checkout" }),
      make("Inventory", "inventory.html", "cube")
    ],
    receptionist: null,
    pharmacist: null
  };
  const rows = map[role] || map.front_office;
  (rows || []).forEach((btn) => el.appendChild(btn));
};

/* ===== Global Error Handler (helps on desktop builds without DevTools) ===== */
if(!window.__bayport_error_handler_installed){
  window.__bayport_error_handler_installed = true;
  let errorPopupShown = false;

  function showFriendlyError(message) {
    // Avoid spamming the user with repeated popups; show at most once per session.
    if (errorPopupShown) return;
    errorPopupShown = true;
    let msg = message || "Something went wrong in the app. Please try again, and check that the backend is running.";

    try {
      const offline =
        (typeof navigator !== "undefined" && navigator && navigator.onLine === false) ||
        /Failed to fetch|NetworkError|ERR_INTERNET_DISCONNECTED/i.test(msg || "");
      if (offline) {
        msg = "No Internet Connection.";
      }
    } catch (_) {
      // If anything goes wrong while checking connectivity, fall back to the original message.
    }

    if (window.desktopBridge?.notifyError) {
      window.desktopBridge.notifyError(msg);
    } else {
      alert(msg);
    }
  }

  window.addEventListener('error', function(e){
    try{
      const msg = e?.message || 'Unknown script error';
      console && console.error && console.error('GlobalError:', e?.error||e);
      showFriendlyError(msg);
    }catch(_){/* ignore */}
  });

  window.addEventListener('unhandledrejection', function(e){
    try{
      const reason = e && (e.reason?.message || e.reason || '').toString();
      console && console.error && console.error('UnhandledRejection:', e?.reason||e);
      const msg = reason || 'Unknown promise rejection';
      showFriendlyError(msg);
    }catch(_){/* ignore */}
  });
}

/* ===== Domain Constants & Validation ===== */
window.SPECIES_TO_BREEDS = {
  Canine: [
    "Aspin","Labrador","Golden Retriever","German Shepherd","Poodle","Shih Tzu","Pug","Beagle","Husky","Dachshund","Chihuahua","Rottweiler","French Bulldog","Corgi","Border Collie"
  ],
  Feline: [
    "Puspin","Persian","Siamese","Maine Coon","British Shorthair","American Shorthair","Ragdoll","Scottish Fold","Bengal","Sphynx","Russian Blue","Norwegian Forest","Burmese","Abyssinian","Manx"
  ]
};

// Phone numbers must be exactly 11 digits (Philippine mobile-style numbers),
// digits only. This is enforced both here and on the backend.
window.validatePhone = function(phone){
  const cleaned = (phone || "").replace(/\D/g, "");
  return /^\d{11}$/.test(cleaned);
};

window.validateEmail = function(email){
  if(!email) return true;
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email);
};

/* ===== Procedure Catalog & Prices (PHP) — clinic fee schedule ===== */
window.PROCEDURE_CATALOG = {
  'Consultation & Check-up': [
    { name:'Consultation Fee', price:350, medications:'', dosage:'', directions:'' },
    { name:'Consultation After 6:00 PM', price:500, medications:'', dosage:'', directions:'' },
    { name:'Emergency Fee', price:800, medications:'', dosage:'', directions:'' },
    { name:'Confinement 1st Day', price:1200, medications:'', dosage:'', directions:'' },
    { name:'Succeeding Days', price:1000, medications:'', dosage:'', directions:'' }
  ],
  'Vaccine & Deworming': [
    { name:'Feline 4 in 1', price:1000, medications:'Feline 4-in-1 Vaccine', dosage:'as indicated', directions:'Follow schedule' },
    { name:'Canine 5 in 1', price:1000, medications:'Canine 5-in-1 Vaccine', dosage:'as indicated', directions:'Follow schedule' },
    { name:'Canine 6 in 1', price:1000, medications:'Canine 6-in-1 Vaccine', dosage:'as indicated', directions:'Follow schedule' },
    { name:'Canine 8 in 1', price:1200, medications:'Canine 8-in-1 Vaccine', dosage:'as indicated', directions:'Follow schedule' },
    { name:'Kennel Cough Vaccine', price:500, medications:'KC Vaccine', dosage:'as indicated', directions:'Follow schedule' },
    { name:'Anti-Rabies', price:350, medications:'Anti-Rabies Vaccine', dosage:'as indicated', directions:'Annual booster' },
    { name:'Deworming Canine', price:250, medications:'Anthelmintic', dosage:'per kg', directions:'Repeat as advised' },
    { name:'Deworming Feline', price:200, medications:'Anthelmintic', dosage:'per kg', directions:'Repeat as advised' }
  ],
  'Laboratory Tests': [
    { name:'Complete Blood Count (CBC)', price:550 },
    { name:'Comprehensive Blood Chemistry', price:3550 },
    { name:'Chemistry 24 Panel', price:2950 },
    { name:'Chemistry 10 Panel', price:2250 },
    { name:'X-Ray', price:700 },
    { name:'Ultrasound OB', price:800 },
    { name:'Ultrasound', price:800 },
    { name:'Incubator', price:1000, notes:'Per day' },
    { name:'2D ECHO', price:2500 },
    { name:'ECG', price:1500 },
    { name:'PCR Test', price:3500 },
    { name:'Rivalta Test', price:350 },
    { name:'Urinalysis', price:400 },
    { name:'Fecalysis', price:350 },
    { name:'Immunofluorescence Assay Test', price:1300 },
    { name:'Ear Smear Test', price:300 },
    { name:'Oxygen Chamber', price:1500, notes:'Per hour' },
    { name:'Nebulization Treatment', price:250 },
    { name:'Pet iChip Standard', price:500 },
    { name:'Blood Glucose Test', price:250 },
    { name:'Vaginal Smear Test', price:250 },
    { name:'Skin Scrape Test', price:250 },
    { name:'Laser Therapy', price:1500 },
    { name:'Dental Service', price:1500 }
  ],
  'Rapid Tests': [
    { name:'Feline Panleukopenia Virus Drop Test', price:800 },
    { name:'Feline Herpes Virus Drop Test', price:800 },
    { name:'FIV/FeLV Test', price:1100 },
    { name:'Canine Distemper Virus Drop Test', price:800 },
    { name:'Canine Parvo Virus & Corona Virus Drop Test', price:800 },
    { name:'4-in-1 Test', price:1100 },
    { name:'Giardia Drop Test', price:800 }
  ],
  'Surgical Service': [
    { name:'Surgical Procedures', customPrice:true, medications:'', dosage:'', directions:'Quote per case — enter agreed price when saving.' }
  ],
  'Spaying & Castration': [
    { name:'Feline Spaying (Female)', price:8000 },
    { name:'Feline Castration (Male)', price:6000 },
    { name:'Canine Spaying (Female)', price:14000 },
    { name:'Canine Castration (Male)', price:12000 }
  ]
};

/**
 * Clinic fee rows for POS — SKU order must match bayport-backend inventory-services.json generation.
 */
window.buildPosProcedureRows = function buildPosProcedureRows() {
  const cat = window.PROCEDURE_CATALOG || {};
  const rows = [];
  let n = 0;
  for (const [section, items] of Object.entries(cat)) {
    if (!Array.isArray(items)) continue;
    for (const it of items) {
      n++;
      const sku = "SVC-" + String(n).padStart(3, "0");
      rows.push({
        sku,
        section,
        name: it.name,
        customPrice: !!it.customPrice,
        unitPrice: it.customPrice ? null : Number(it.price ?? 0),
        notes: it.notes || "",
      });
    }
  }
  return rows;
};

/* ===== Guard ===== */
window.guard=function(pageKey){
  window.ensureLoggedIn();
  if (pageKey === "prescriptions") pageKey = "consultations";
  const role = window.canonicalStaffRole(window.getRole());
  const allowed=CONFIG[role]||[];
  if(!allowed.includes(pageKey)) location.href="dashboard.html";
};

/* ===== Helpers for Pet Names etc. ===== */
window.petName = async function(id) {
  if (!id) return "Unknown Pet";
  try {
    const pet = await repoGetPet(id);
    return pet ? pet.name : "Unknown Pet";
  } catch (error) {
    console.warn(`Pet ${id} not found:`, error);
    return "Unknown Pet";
  }
};

window.ownerForPet = async function(id) {
  const pet = await repoGetPet(id);
  if(!pet) return "Unknown Owner";
  if (pet.owner) return pet.owner;
  if (pet.ownerId){ const o = await repoGetOwner(pet.ownerId); return o? o.fullName : "Unknown Owner"; }
  return "Unknown Owner";
};

/* ===== Auto-capitalize names, addresses, and proper nouns ===== */
(function initBayportCapitalize() {
  const EXCLUDE_TYPES = new Set(["email", "password", "tel", "number", "date", "datetime-local", "search", "url", "time"]);
  const EXCLUDE_ID = /^(username|edit_username|f_username|f_ownerSearch|petSearch|f_pet_search|f_owner|f_email|edit_email)$/i;
  const INCLUDE_ID = new Set([
    "f_name", "ep_name", "f_ownerName", "f_ownerAddress", "f_breedOther", "f_color",
    "f_lastVaccPlace", "f_lastVaccVet", "ep_breed", "ep_color", "ep_address",
    "ep_lastVaccPlace", "ep_lastVaccVet", "inv_name", "pr_name",
  ]);

  function capSegment(seg) {
    if (!seg || !/[a-zA-Z\u00C0-\u024F]/.test(seg)) return seg;
    return seg.replace(/([a-zA-Z\u00C0-\u024F])([^\s-']*)/g, (_, ch, rest) => ch.toUpperCase() + rest.toLowerCase());
  }

  function capLine(line) {
    return line.replace(/([a-zA-Z\u00C0-\u024F0-9]+(?:[-'][a-zA-Z\u00C0-\u024F0-9]+)*)/g, (word) =>
      word.split(/([-'])/).map((part) => (part === "-" || part === "'" ? part : capSegment(part))).join("")
    );
  }

  window.bayportCapWords = function bayportCapWords(str) {
    if (str == null) return "";
    const s = String(str);
    if (!s.trim()) return s;
    return s.split("\n").map(capLine).join("\n");
  };

  /** Shared inventory service detection (SVC-* SKUs and meaningful service categories). */
  window.bayportIsInventoryService = function bayportIsInventoryService(item) {
    if (!item) return false;
    const sku = String(item.sku || "").trim().toUpperCase();
    if (sku.startsWith("SVC-")) return true;
    const cat = String(item.category || "").trim().toUpperCase();
    if (!cat) return false;
    if (cat === "SERVICE") return true;
    return [
      "CONSULTATION",
      "VACCINATION",
      "LABORATORY TESTS",
      "GROOMING",
      "SURGERY",
      "TREATMENT",
      "DEWORMING",
      "RAPID TESTS",
      "SPAYING & CASTRATION",
      "SURGICAL SERVICE",
      "VACCINE & DEWORMING",
      "CONSULTATION & CHECK-UP",
    ].includes(cat);
  };

  function shouldCapitalize(el) {
    if (!el || el.readOnly || el.disabled) return false;
    const tag = el.tagName;
    if (tag !== "INPUT" && tag !== "TEXTAREA") return false;
    if (EXCLUDE_TYPES.has(String(el.type || "text").toLowerCase())) return false;
    if (el.getAttribute("data-bp-capitalize") === "off") return false;
    if (el.getAttribute("data-bp-capitalize") === "words") return true;
    const df = el.getAttribute("data-field");
    if (df === "owner" || df === "pet") return true;
    const id = el.id || "";
    if (EXCLUDE_ID.test(id)) return false;
    if (INCLUDE_ID.has(id)) return true;
    if (/Address$/i.test(id)) return true;
    if (/(^|_)name$/i.test(id) && !/username|search/i.test(id)) return true;
    if (/ownerName|fullName|petName/i.test(id)) return true;
    return false;
  }

  function applyCapitalize(el) {
    if (!shouldCapitalize(el)) return;
    const next = window.bayportCapWords(el.value);
    if (next === el.value) return;
    el.value = next;
    el.dispatchEvent(new Event("input", { bubbles: true }));
  }

  window.bayportCapitalizeField = applyCapitalize;

  function bindCapitalize(el) {
    if (!el || el.dataset.bpCapBound === "1") return;
    if (!shouldCapitalize(el)) return;
    el.dataset.bpCapBound = "1";
    el.addEventListener("blur", () => applyCapitalize(el));
  }

  function scan(root) {
    if (!root || !root.querySelectorAll) return;
    root.querySelectorAll("input, textarea").forEach(bindCapitalize);
  }

  function boot() {
    scan(document);
    if (!document.body || window.__bayportCapObserver) return;
    window.__bayportCapObserver = new MutationObserver((mutations) => {
      for (const m of mutations) {
        for (const node of m.addedNodes) {
          if (node.nodeType !== 1) continue;
          if (node.matches?.("input, textarea")) bindCapitalize(node);
          scan(node);
        }
      }
    });
    window.__bayportCapObserver.observe(document.body, { childList: true, subtree: true });
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", boot, { once: true });
  else boot();
})();

