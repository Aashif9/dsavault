const API_BASE = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";

const AUTH_ROUTES = ["/login", "/register", "/forgot-password", "/reset-password"];

export function getToken(): string | null {
  if (typeof window === "undefined") return null;
  return localStorage.getItem("dsavault_token");
}

export function setToken(token: string) {
  if (typeof window !== "undefined") {
    localStorage.setItem("dsavault_token", token);
  }
}

export function clearToken() {
  if (typeof window !== "undefined") {
    localStorage.removeItem("dsavault_token");
  }
}

export async function getOrCreateVaultToken(): Promise<string> {
  if (typeof window !== "undefined") {
    const cached = localStorage.getItem("dsav_vault_token");
    if (cached && cached.startsWith("dsav_")) {
      try {
        const me = await apiFetch<{ apiTokenPrefix?: string | null }>("/api/v1/me");
        if (me?.apiTokenPrefix && cached.startsWith(me.apiTokenPrefix)) {
          return cached;
        }
      } catch {
        // Fall through to mint if /me fails or prefix differs
      }
    }
  }
  const res = await apiFetch<{ apiToken: string }>("/api/v1/me/extension-token", { method: "POST" });
  if (typeof window !== "undefined" && res?.apiToken) {
    localStorage.setItem("dsav_vault_token", res.apiToken);
  }
  return res.apiToken;
}

export async function rotateVaultToken(): Promise<string> {
  const res = await apiFetch<{ apiToken: string }>("/api/v1/me/extension-token", { method: "POST" });
  if (typeof window !== "undefined" && res?.apiToken) {
    localStorage.setItem("dsav_vault_token", res.apiToken);
  }
  return res.apiToken;
}

function isOnAuthRoute(): boolean {
  if (typeof window === "undefined") return false;
  return AUTH_ROUTES.some((r) => window.location.pathname.startsWith(r));
}

function redirectToLogin() {
  clearToken();
  if (typeof window !== "undefined" && !isOnAuthRoute()) {
    window.location.href = "/login";
  }
}

let refreshInFlight: Promise<boolean> | null = null;

async function tryRefreshSession(): Promise<boolean> {
  if (refreshInFlight) return refreshInFlight;
  refreshInFlight = (async () => {
    try {
      const res = await fetch(`${API_BASE}/api/v1/auth/refresh`, {
        method: "POST",
        credentials: "include",
        headers: { "Content-Type": "application/json" },
      });
      if (!res.ok) return false;
      const data = await res.json().catch(() => null);
      if (data?.token) {
        setToken(data.token);
      }
      return true;
    } catch {
      return false;
    } finally {
      refreshInFlight = null;
    }
  })();
  return refreshInFlight;
}

export async function apiFetch<T>(path: string, init: RequestInit = {}, allowRefresh = true): Promise<T> {
  const token = getToken();
  const headers = new Headers(init.headers || {});
  if (token && !headers.has("Authorization")) {
    headers.set("Authorization", `Bearer ${token}`);
  }
  if (!(init.body instanceof FormData) && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }

  let res: Response;
  try {
    res = await fetch(`${API_BASE}${path}`, {
      ...init,
      headers,
      credentials: "include",
    });
  } catch {
    throw new Error(`Cannot reach DSA Vault backend at ${API_BASE}. Make sure the Spring Boot server is running.`);
  }

  if (res.status === 401 && allowRefresh && !path.startsWith("/api/v1/auth/")) {
    const refreshed = await tryRefreshSession();
    if (refreshed) {
      return apiFetch<T>(path, init, false);
    }
    redirectToLogin();
    throw new Error("Authentication required");
  }

  if (!res.ok) {
    if (res.status === 401 && !path.startsWith("/api/v1/auth/")) {
      redirectToLogin();
      throw new Error("Authentication required");
    }
    const text = await res.text();
    let msg = text || `HTTP ${res.status}`;
    try {
      const json = JSON.parse(text);
      if (json.fields && typeof json.fields === "object") {
        const firstFieldMsg = Object.values(json.fields)[0];
        if (typeof firstFieldMsg === "string" && firstFieldMsg) {
          msg = firstFieldMsg;
        } else if (json.message) {
          msg = json.message;
        }
      } else if (json.message) {
        msg = json.message;
      }
    } catch {
      // non-JSON error body
    }
    throw new Error(msg);
  }
  if (res.status === 204) return undefined as T;
  return res.json();
}

export async function downloadPdf(payload: {
  mode: string;
  topicSlug?: string;
  patternName?: string;
  problemIds?: string[];
}) {
  const doFetch = async () => {
    const token = getToken();
    return fetch(`${API_BASE}/api/v1/export/pdf`, {
      method: "POST",
      credentials: "include",
      headers: {
        "Content-Type": "application/json",
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
      body: JSON.stringify(payload),
    });
  };

  let res = await doFetch();
  if (res.status === 401) {
    const refreshed = await tryRefreshSession();
    if (refreshed) {
      res = await doFetch();
    }
  }
  if (!res.ok) {
    if (res.status === 401) {
      redirectToLogin();
      throw new Error("Authentication required");
    }
    const text = await res.text();
    throw new Error(text || "Failed to generate PDF");
  }
  const blob = await res.blob();
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = `dsa-vault-${payload.mode.toLowerCase()}.pdf`;
  a.click();
  URL.revokeObjectURL(url);
}

export async function retryPendingAiAnalyses(): Promise<{ queuedCount: number; message: string }> {
  try {
    return await apiFetch<{ queuedCount: number; message: string }>("/api/v1/import/retry-pending-ai", {
      method: "POST",
    });
  } catch (err) {
    const msg = err instanceof Error ? err.message : "";
    // Fallback for backends that have not been restarted/redeployed with /retry-pending-ai
    if (msg.includes("No static resource") || msg.includes("404") || msg.includes("Not Found")) {
      const jobs = await apiFetch<{ id: string }[]>("/api/v1/import/jobs");
      if (jobs.length > 0) {
        const res = await apiFetch<{ guidanceMessage?: string; pendingAnalyses?: number }>(
          `/api/v1/import/jobs/${jobs[0].id}/retry`,
          { method: "POST" }
        );
        return {
          queuedCount: res.pendingAnalyses ?? 1,
          message: res.guidanceMessage || "Queued pending/failed analyses for Gemini processing.",
        };
      }
    }
    throw err;
  }
}

export async function stopPendingAiAnalyses(): Promise<{ stoppedCount: number; message: string }> {
  return apiFetch<{ stoppedCount: number; message: string }>("/api/v1/import/stop-pending-ai", {
    method: "POST",
  });
}
