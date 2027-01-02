"use client";

import React, { useEffect, useState } from "react";
import { Key, Save, Copy, Check, RefreshCw, Square } from "lucide-react";
import { apiFetch, retryPendingAiAnalyses, stopPendingAiAnalyses } from "@/lib/api";
import { DashboardData, UserProfile } from "@/lib/types";

export default function SettingsPage() {
  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [models, setModels] = useState<string[]>([]);
  const [displayName, setDisplayName] = useState("");
  const [preferredAiModel, setPreferredAiModel] = useState("gemini-3.5-flash-lite");
  const [geminiApiKey, setGeminiApiKey] = useState("");
  const [generatedToken, setGeneratedToken] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);
  const [saving, setSaving] = useState(false);
  const [savedMsg, setSavedMsg] = useState<string | null>(null);
  const [saveError, setSaveError] = useState<string | null>(null);
  const [authEnabled, setAuthEnabled] = useState(false);
  const [pendingAiCount, setPendingAiCount] = useState(0);
  const [retryingAi, setRetryingAi] = useState(false);
  const [stoppingAi, setStoppingAi] = useState(false);
  const [retryMsg, setRetryMsg] = useState<{ text: string; isError: boolean } | null>(null);

  const refreshPendingCount = () => {
    apiFetch<DashboardData>("/api/v1/dashboard")
      .then((d) => setPendingAiCount((d.pendingAiAnalyses || 0) + (d.failedAiAnalyses || 0)))
      .catch(() => {});
  };

  useEffect(() => {
    apiFetch<{ authEnabled: boolean }>("/api/v1/auth/mode").then((r) => setAuthEnabled(r.authEnabled)).catch(() => {});
    apiFetch<UserProfile>("/api/v1/me").then((u) => {
      setProfile(u);
      setDisplayName(u.displayName);
      setPreferredAiModel(u.preferredAiModel);
    });
    apiFetch<{ models: string[] }>("/api/v1/me/ai-models").then((r) => setModels(r.models)).catch(() => {});
    refreshPendingCount();
  }, []);

  const retryPendingAi = async () => {
    setRetryingAi(true);
    setRetryMsg(null);
    try {
      const res = await retryPendingAiAnalyses();
      setRetryMsg({ text: res.message, isError: false });
      refreshPendingCount();
    } catch (e) {
      setRetryMsg({
        text: e instanceof Error ? e.message : "Failed to retry AI analyses",
        isError: true,
      });
    } finally {
      setRetryingAi(false);
    }
  };

  const stopPendingAi = async () => {
    setStoppingAi(true);
    setRetryMsg(null);
    try {
      const res = await stopPendingAiAnalyses();
      setRetryMsg({ text: res.message, isError: false });
      refreshPendingCount();
    } catch (e) {
      setRetryMsg({
        text: e instanceof Error ? e.message : "Failed to stop AI queue",
        isError: true,
      });
    } finally {
      setStoppingAi(false);
    }
  };

  const saveSettings = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setSavedMsg(null);
    setSaveError(null);
    try {
      const updated = await apiFetch<UserProfile>("/api/v1/me/settings", {
        method: "PATCH",
        body: JSON.stringify({
          displayName,
          preferredAiModel,
          ...(geminiApiKey.trim() ? { geminiApiKey: geminiApiKey.trim() } : {}),
        }),
      });
      setProfile(updated);
      setGeminiApiKey("");
      setSavedMsg("Settings saved.");
      setTimeout(() => setSavedMsg(null), 5000);
    } catch (err) {
      setSaveError(err instanceof Error ? err.message : "Failed to save settings");
    } finally {
      setSaving(false);
    }
  };

  const generateToken = async () => {
    const res = await apiFetch<{ apiToken: string; prefix: string }>("/api/v1/me/extension-token", {
      method: "POST",
    });
    setGeneratedToken(res.apiToken);
    if (profile) setProfile({ ...profile, apiTokenPrefix: res.prefix });
  };

  const copyToken = () => {
    if (!generatedToken) return;
    navigator.clipboard.writeText(generatedToken);
    setCopied(true);
    setTimeout(() => setCopied(false), 1500);
  };

  return (
    <div className="space-y-8 max-w-2xl">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight">Settings</h1>
        <p className="text-sm text-slate-500 mt-1">
          Configure your Gemini AI model preference and Chrome Extension authentication token.
        </p>
      </div>

      <form onSubmit={saveSettings} className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-4 sm:p-6 space-y-4">
        <h2 className="text-sm font-semibold">Profile & AI Configuration</h2>
        <div>
          <label className="block text-xs text-slate-500 mb-1">Display Name</label>
          <input
            type="text"
            value={displayName}
            onChange={(e) => setDisplayName(e.target.value)}
            className="w-full px-3 py-2 rounded-md border border-slate-300 dark:border-slate-700 bg-transparent text-sm"
          />
        </div>
        <div>
          <label className="block text-xs text-slate-500 mb-1">Gemini AI Model</label>
          <select
            value={preferredAiModel}
            onChange={(e) => setPreferredAiModel(e.target.value)}
            className="w-full px-3 py-2 rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 text-sm"
          >
            {(models.length > 0 ? models : ["gemini-3.8-flash", "gemini-2.5-flash"]).map((m) => (
              <option key={m} value={m}>{m}</option>
            ))}
          </select>
        </div>
        <div>
          <label className="block text-xs text-slate-500 mb-1">
            Gemini API Key {profile?.hasGeminiApiKey ? "(Configured ✓ — enter new key to replace)" : "(Not set)"}
          </label>
          <input
            type="password"
            value={geminiApiKey}
            onChange={(e) => setGeminiApiKey(e.target.value)}
            placeholder={profile?.hasGeminiApiKey ? "••••••••••••••••" : "AIza..."}
            className="w-full px-3 py-2 rounded-md border border-slate-300 dark:border-slate-700 bg-transparent text-sm"
          />
          <p className="text-[11px] text-slate-500 mt-1">
            Stored locally in your vault database (or set <code>GEMINI_API_KEY</code> env var). Get a key from Google AI Studio.
          </p>
        </div>
        <div className="flex flex-col sm:flex-row sm:flex-wrap items-stretch sm:items-center gap-3">
          <button
            type="submit"
            disabled={saving}
            className="inline-flex items-center justify-center gap-1.5 px-4 py-2.5 sm:py-2 rounded-md bg-blue-600 hover:bg-blue-700 text-white text-xs font-medium disabled:opacity-50"
          >
            <Save className="w-3.5 h-3.5" /> {saving ? "Saving..." : "Save Settings"}
          </button>
          {(profile?.hasGeminiApiKey || pendingAiCount > 0) && (
            <>
              <button
                type="button"
                onClick={retryPendingAi}
                disabled={retryingAi || stoppingAi}
                className="inline-flex items-center justify-center gap-1.5 px-4 py-2.5 sm:py-2 rounded-md border border-slate-300 dark:border-slate-700 text-xs font-medium hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-50"
              >
                <RefreshCw className={`w-3.5 h-3.5 ${retryingAi ? "animate-spin" : ""}`} />
                {retryingAi ? "Retrying..." : "Retry AI"}
              </button>
              <button
                type="button"
                onClick={stopPendingAi}
                disabled={stoppingAi}
                className="inline-flex items-center justify-center gap-1.5 px-4 py-2.5 sm:py-2 rounded-md border border-red-300 dark:border-red-800 text-xs font-medium text-red-600 dark:text-red-400 hover:bg-red-50 dark:hover:bg-red-950/40 disabled:opacity-50"
              >
                <Square className="w-3.5 h-3.5" />
                {stoppingAi ? "Stopping..." : "Stop AI Queue"}
              </button>
            </>
          )}
          {savedMsg && <span className="text-xs text-emerald-500">{savedMsg}</span>}
          {saveError && <span className="text-xs text-red-500">{saveError}</span>}
          {retryMsg && (
            <span className={`text-xs ${retryMsg.isError ? "text-red-500" : "text-emerald-500"}`}>
              {retryMsg.text}
            </span>
          )}
        </div>
      </form>

      {authEnabled && (
        <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-6 space-y-4">
          <div className="flex items-center gap-2">
            <Key className="w-4 h-4 text-amber-500" />
            <h2 className="text-sm font-semibold">Chrome Extension Token (X-Vault-Token)</h2>
          </div>
          <p className="text-xs text-slate-500">
            Used by the DSA Vault Chrome Extension to upload extracted submissions securely without sharing your password.
            {profile?.apiTokenPrefix && ` Active token prefix: ${profile.apiTokenPrefix}...`}
          </p>
          <button
            onClick={generateToken}
            className="px-4 py-2 rounded-md border border-slate-300 dark:border-slate-700 text-xs font-medium hover:bg-slate-100 dark:hover:bg-slate-800"
          >
            {profile?.apiTokenPrefix ? "Rotate Extension Token" : "Generate Extension Token"}
          </button>
          {generatedToken && (
            <div className="p-3 rounded-md bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 flex items-center justify-between gap-2">
              <code className="text-xs font-mono break-all">{generatedToken}</code>
              <button onClick={copyToken} className="p-1.5 rounded hover:bg-slate-200 dark:hover:bg-slate-800 shrink-0">
                {copied ? <Check className="w-4 h-4 text-emerald-500" /> : <Copy className="w-4 h-4" />}
              </button>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
