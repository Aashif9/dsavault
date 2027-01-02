"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import {
  LayoutDashboard,
  ListChecks,
  GitBranch,
  Tags,
  RotateCcw,
  BarChart3,
  DownloadCloud,
  Settings,
  Sun,
  Moon,
  LogOut,
  Menu,
  X,
  Code2,
} from "lucide-react";
import { useTheme } from "./ThemeProvider";
import { AuthGateSplash } from "./LoadingSkeleton";
import { ErrorNotice } from "./ErrorNotice";
import { apiFetch, clearToken } from "@/lib/api";

const NAV_ITEMS = [
  { href: "/", label: "Dashboard", icon: LayoutDashboard },
  { href: "/problems", label: "All Problems", icon: ListChecks },
  { href: "/approaches", label: "Approaches", icon: GitBranch },
  { href: "/topics", label: "Topics", icon: Tags },
  { href: "/revision", label: "Revision", icon: RotateCcw },
  { href: "/analytics", label: "Analytics", icon: BarChart3 },
  { href: "/import", label: "Import", icon: DownloadCloud },
  { href: "/settings", label: "Settings", icon: Settings },
];

const AUTH_PATHS = ["/login", "/register", "/forgot-password", "/reset-password"];

interface CurrentUser {
  id: string;
  fullName: string;
  username: string;
  email: string;
  role: string;
}

export function AppShell({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const router = useRouter();
  const { theme, toggleTheme } = useTheme();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [authEnabled, setAuthEnabled] = useState(false);
  const [currentUser, setCurrentUser] = useState<CurrentUser | null>(null);
  const [authState, setAuthState] = useState<"checking" | "ready" | "error">("checking");
  const [connError, setConnError] = useState<string | null>(null);

  const isAuthPage = AUTH_PATHS.some((p) => pathname.startsWith(p));

  const verifySession = React.useCallback(async () => {
    if (isAuthPage) {
      setAuthState("ready");
      return;
    }
    setAuthState("checking");
    setConnError(null);
    try {
      const r = await apiFetch<{ authEnabled: boolean }>("/api/v1/auth/mode");
      setAuthEnabled(r.authEnabled);
      if (r.authEnabled) {
        try {
          const me = await apiFetch<CurrentUser>("/api/v1/me");
          setCurrentUser(me);
          setAuthState("ready");
        } catch {
          router.replace("/login");
        }
      } else {
        setAuthState("ready");
      }
    } catch (e) {
      setConnError(e instanceof Error ? e.message : "Unable to reach DSA Vault server");
      setAuthState("error");
    }
  }, [isAuthPage, router]);

  useEffect(() => {
    verifySession();
  }, [verifySession]);

  if (isAuthPage) {
    return <>{children}</>;
  }

  if (authState === "checking") {
    return <AuthGateSplash />;
  }

  if (authState === "error") {
    return (
      <div className="min-h-screen flex items-center justify-center bg-slate-50 dark:bg-slate-950 p-6">
        <div className="w-full max-w-md">
          <ErrorNotice message={connError} onRetry={verifySession} retryLabel="Retry Connection" />
        </div>
      </div>
    );
  }

  const handleLogout = async () => {
    try {
      await apiFetch("/api/v1/auth/logout", { method: "POST" }, false);
    } catch {
      // ignore network error on logout
    }
    clearToken();
    setCurrentUser(null);
    router.push("/login");
  };

  return (
    <div className="min-h-screen flex bg-white dark:bg-slate-950 text-slate-900 dark:text-slate-100">
      {/* Desktop Sidebar */}
      <aside className="hidden md:flex md:w-60 md:flex-col border-r border-slate-200 dark:border-slate-800 bg-slate-50/70 dark:bg-slate-900/50">
        <div className="h-14 flex items-center gap-2.5 px-5 border-b border-slate-200 dark:border-slate-800">
          <Code2 className="w-5 h-5 text-blue-600 dark:text-blue-400" />
          <span className="font-semibold tracking-tight text-sm">DSA Vault</span>
        </div>
        <nav className="flex-1 p-3 space-y-1">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const active = item.href === "/" ? pathname === "/" : pathname.startsWith(item.href);
            return (
              <Link
                key={item.href}
                href={item.href}
                className={`flex items-center gap-3 px-3 py-2 rounded-md text-sm font-medium transition-colors ${
                  active
                    ? "bg-blue-600/10 text-blue-700 dark:bg-blue-500/15 dark:text-blue-400"
                    : "text-slate-600 dark:text-slate-400 hover:bg-slate-200/60 dark:hover:bg-slate-800/60 hover:text-slate-900 dark:hover:text-slate-100"
                }`}
              >
                <Icon className="w-4 h-4 shrink-0" />
                {item.label}
              </Link>
            );
          })}
        </nav>
        <div className="p-3 border-t border-slate-200 dark:border-slate-800 space-y-2">
          {authEnabled && currentUser && (
            <div className="px-2.5 py-1.5 rounded-md bg-slate-100/80 dark:bg-slate-800/60">
              <p className="text-xs font-medium text-slate-900 dark:text-slate-100 truncate">
                {currentUser.fullName}
              </p>
              <p className="text-[11px] text-slate-500 truncate">@{currentUser.username}</p>
            </div>
          )}
          <div className="flex items-center justify-between">
          <button
            onClick={toggleTheme}
            className="inline-flex items-center gap-2 px-2.5 py-1.5 rounded-md text-xs text-slate-600 dark:text-slate-400 hover:bg-slate-200/60 dark:hover:bg-slate-800"
            title="Toggle theme"
          >
            {theme === "dark" ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
            {theme === "dark" ? "Light" : "Dark"}
          </button>
          {authEnabled ? (
            <button
              onClick={handleLogout}
              className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-md text-xs text-slate-600 dark:text-slate-400 hover:text-red-600 dark:hover:text-red-400"
            >
              <LogOut className="w-3.5 h-3.5" />
              Sign out
            </button>
          ) : (
            <span className="text-[11px] text-slate-500 px-2">Local Vault</span>
          )}
          </div>
        </div>
      </aside>

      {/* Mobile Header + Drawer */}
      <div className="flex-1 flex flex-col min-w-0">
        <header className="md:hidden sticky top-0 z-40 h-14 flex items-center justify-between px-4 border-b border-slate-200 dark:border-slate-800 bg-white/95 dark:bg-slate-950/95 backdrop-blur-md">
          <Link href="/" className="flex items-center gap-2" onClick={() => setMobileOpen(false)}>
            <Code2 className="w-5 h-5 text-blue-600 dark:text-blue-400" />
            <span className="font-semibold text-sm">DSA Vault</span>
          </Link>
          <button
            type="button"
            onClick={() => setMobileOpen(!mobileOpen)}
            aria-label={mobileOpen ? "Close navigation menu" : "Open navigation menu"}
            className="p-2 -mr-2 rounded-md text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800"
          >
            {mobileOpen ? <X className="w-5 h-5" /> : <Menu className="w-5 h-5" />}
          </button>
        </header>
        {mobileOpen && (
          <div className="md:hidden fixed inset-x-0 top-14 bottom-0 z-50 flex flex-col justify-between bg-white dark:bg-slate-950 border-t border-slate-200 dark:border-slate-800 p-4 overflow-y-auto">
            <nav className="space-y-1">
              {NAV_ITEMS.map((item) => {
                const Icon = item.icon;
                const active = item.href === "/" ? pathname === "/" : pathname.startsWith(item.href);
                return (
                  <Link
                    key={item.href}
                    href={item.href}
                    onClick={() => setMobileOpen(false)}
                    className={`flex items-center gap-3 px-3 py-2.5 rounded-md text-sm font-medium transition-colors ${
                      active
                        ? "bg-blue-600/10 text-blue-700 dark:bg-blue-500/15 dark:text-blue-400"
                        : "text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800/60"
                    }`}
                  >
                    <Icon className="w-4 h-4 shrink-0" />
                    {item.label}
                  </Link>
                );
              })}
            </nav>
            <div className="pt-4 mt-4 border-t border-slate-200 dark:border-slate-800 space-y-3">
              {authEnabled && currentUser && (
                <div className="px-3 py-2 rounded-md bg-slate-100 dark:bg-slate-900">
                  <p className="text-xs font-medium text-slate-900 dark:text-slate-100 truncate">
                    {currentUser.fullName}
                  </p>
                  <p className="text-[11px] text-slate-500 truncate">@{currentUser.username}</p>
                </div>
              )}
              <div className="flex items-center justify-between gap-2">
                <button
                  type="button"
                  onClick={toggleTheme}
                  className="inline-flex items-center gap-2 px-3 py-2 rounded-md border border-slate-200 dark:border-slate-800 text-xs font-medium text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800"
                >
                  {theme === "dark" ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
                  {theme === "dark" ? "Light Mode" : "Dark Mode"}
                </button>
                {authEnabled ? (
                  <button
                    type="button"
                    onClick={() => {
                      setMobileOpen(false);
                      handleLogout();
                    }}
                    className="inline-flex items-center gap-1.5 px-3 py-2 rounded-md border border-red-500/30 text-xs font-medium text-red-600 dark:text-red-400 hover:bg-red-500/10"
                  >
                    <LogOut className="w-3.5 h-3.5" />
                    Sign out
                  </button>
                ) : (
                  <span className="text-[11px] text-slate-500 px-2">Local Vault</span>
                )}
              </div>
            </div>
          </div>
        )}
        <main className="flex-1 p-4 sm:p-6 md:p-8 max-w-7xl w-full mx-auto">{children}</main>
      </div>
    </div>
  );
}
