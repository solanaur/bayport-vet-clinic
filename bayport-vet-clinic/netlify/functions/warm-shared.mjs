/** Shared Render warm ping used by scheduled keep-warm and HTTP warm-api. */

export function resolveHealthUrl() {
  const raw = (process.env.BAYPORT_API_BASE || "https://bayport-api.onrender.com/api").trim();
  const base = raw.replace(/\/+$/, "");
  if (!base) {
    return "https://bayport-api.onrender.com/api/health";
  }
  return base.endsWith("/health") ? base : `${base}/health`;
}

export async function warmUpstream() {
  const url = resolveHealthUrl();
  const started = Date.now();
  try {
    const res = await fetch(url, {
      method: "GET",
      cache: "no-store",
      signal: AbortSignal.timeout(20000),
    });
    let databaseConnected = null;
    try {
      const body = await res.json();
      if (typeof body?.databaseConnected === "boolean") {
        databaseConnected = body.databaseConnected;
      }
    } catch {
      // non-JSON is fine for liveness
    }
    return {
      ok: res.ok,
      status: res.status,
      url,
      databaseConnected,
      ms: Date.now() - started,
      at: new Date().toISOString(),
    };
  } catch (err) {
    return {
      ok: false,
      status: 0,
      url,
      error: err?.message || "upstream unreachable",
      ms: Date.now() - started,
      at: new Date().toISOString(),
    };
  }
}
