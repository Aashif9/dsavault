"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { DownloadCloud, ArrowRight, RotateCcw, Sparkles, CheckCircle2, Clock, RefreshCw } from "lucide-react";
import { apiFetch, retryPendingAiAnalyses } from "@/lib/api";
import { DashboardData } from "@/lib/types";
import { LatestSubmissionCard } from "@/components/LatestSubmissionCard";
import { DashboardSkeleton } from "@/components/LoadingSkeleton";
import { ErrorNotice } from "@/components/ErrorNotice";

export default function DashboardPage() {
  const [data, setData] = useState<DashboardData | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [retryingAi, setRetryingAi] = useState(false);

  const loadDashboard = () =>
    apiFetch<DashboardData>("/api/v1/dashboard")
      .then(setData)
      .catch((e) => setError(e.message));

  useEffect(() => {
    loadDashboard().finally(() => setLoading(false));
  }, []);

  const handleRetryAi = async () => {
    setRetryingAi(true);
    try {
      await retryPendingAiAnalyses();
      await loadDashboard();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Failed to retry AI analyses");
    } finally {
      setRetryingAi(false);
    }
  };

  if (loading) {
    return <DashboardSkeleton />;
  }

  if (error || !data) {
    return (
      <ErrorNotice
        message={error || "Unable to load dashboard"}
        onRetry={() => {
          setError(null);
          setLoading(true);
          loadDashboard().finally(() => setLoading(false));
        }}
      />
    );
  }

  const stats = [
    { label: "Total Imported Problems", value: data.totalImportedProblems },
    { label: "Total Accepted Solutions", value: data.totalAcceptedSolutions },
    { label: "Total Unique Problems", value: data.totalUniqueProblems },
    { label: "Analyzed Problems", value: data.totalAnalyzedProblems },
    { label: "Pending AI Analyses", value: data.pendingAiAnalyses },
    { label: "Identified DSA Patterns", value: data.identifiedDsaPatterns },
    { label: "Requiring Revision", value: data.problemsRequiringRevision },
  ];

  const maxTopic = Math.max(1, ...data.topicDistribution.map((t) => t.count));

  return (
    <div className="space-y-8">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight">Dashboard</h1>
          <p className="text-sm text-slate-500 mt-1">
            {data.connectedUsername
              ? `Synced LeetCode profile: @${data.connectedUsername}`
              : "Import your LeetCode profile to build your personal revision vault."}
          </p>
        </div>
        <div className="flex flex-col sm:flex-row sm:flex-wrap items-stretch sm:items-center gap-2 shrink-0">
          {(data.pendingAiAnalyses > 0 || data.failedAiAnalyses > 0) && (
            <button
              type="button"
              onClick={handleRetryAi}
              disabled={retryingAi}
              className="inline-flex items-center justify-center gap-2 px-3.5 py-2.5 rounded-md border border-slate-300 dark:border-slate-700 text-sm font-medium hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-50"
            >
              <RefreshCw className={`w-4 h-4 ${retryingAi ? "animate-spin" : ""}`} />
              {retryingAi ? "Retrying..." : "Retry AI"}
            </button>
          )}
          <Link
            href="/import"
            className="inline-flex items-center justify-center gap-2 px-4 py-2.5 rounded-md bg-blue-600 hover:bg-blue-700 text-white text-sm font-medium shrink-0"
          >
            <DownloadCloud className="w-4 h-4" />
            Import LeetCode Profile
          </Link>
        </div>
      </div>

      {/* Extract Latest Submission (Incremental 1-Click) */}
      <LatestSubmissionCard onSynced={() => apiFetch<DashboardData>("/api/v1/dashboard").then(setData).catch(() => {})} />

      {/* Key Metrics */}
      <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-7 gap-3">
        {stats.map((s) => (
          <div
            key={s.label}
            className="p-4 rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60"
          >
            <div className="text-2xl font-semibold tabular-nums">{s.value}</div>
            <div className="text-xs text-slate-500 mt-1 leading-snug">{s.label}</div>
          </div>
        ))}
      </div>

      {/* Topic Distribution Chart + Recent Activity */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div className="lg:col-span-2 rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5">
          <div className="flex items-center justify-between mb-4">
            <h2 className="text-sm font-semibold">Topic-Wise Distribution</h2>
            <Link href="/topics" className="text-xs text-blue-600 dark:text-blue-400 hover:underline inline-flex items-center gap-1">
              View all topics <ArrowRight className="w-3 h-3" />
            </Link>
          </div>
          {data.topicDistribution.length === 0 ? (
            <p className="text-sm text-slate-500 py-8 text-center">
              No topic data yet. Import problems and run AI analysis to populate topic distribution.
            </p>
          ) : (
            <div className="space-y-3">
              {data.topicDistribution.slice(0, 12).map((t) => (
                <div key={t.slug} className="space-y-1">
                  <div className="flex justify-between text-xs">
                    <span className="font-medium">{t.name}</span>
                    <span className="text-slate-500 tabular-nums">{t.count}</span>
                  </div>
                  <div className="h-2 rounded-full bg-slate-100 dark:bg-slate-800 overflow-hidden">
                    <div
                      className="h-full rounded-full bg-blue-600 dark:bg-blue-500"
                      style={{ width: `${Math.round((t.count / maxTopic) * 100)}%` }}
                    />
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="space-y-6">
          {/* Recently Imported */}
          <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5">
            <div className="flex items-center gap-2 mb-3">
              <Sparkles className="w-4 h-4 text-blue-500" />
              <h2 className="text-sm font-semibold">Recently Imported</h2>
            </div>
            {data.recentlyImported.length === 0 ? (
              <p className="text-xs text-slate-500">No problems imported yet.</p>
            ) : (
              <ul className="space-y-2.5">
                {data.recentlyImported.map((p) => (
                  <li key={p.id} className="flex items-center justify-between text-xs">
                    <Link href={`/problems/${p.id}`} className="font-medium hover:text-blue-500 truncate pr-2">
                      {p.leetcodeId ? `${p.leetcodeId}. ` : ""}{p.title}
                    </Link>
                    <span className="text-slate-500 shrink-0">{p.difficulty}</span>
                  </li>
                ))}
              </ul>
            )}
          </div>

          {/* Recently Revised */}
          <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5">
            <div className="flex items-center gap-2 mb-3">
              <RotateCcw className="w-4 h-4 text-emerald-500" />
              <h2 className="text-sm font-semibold">Recently Revised</h2>
            </div>
            {data.recentlyRevised.length === 0 ? (
              <p className="text-xs text-slate-500">No revisions logged yet.</p>
            ) : (
              <ul className="space-y-2.5">
                {data.recentlyRevised.map((p) => (
                  <li key={p.id} className="flex items-center justify-between text-xs">
                    <Link href={`/problems/${p.id}`} className="font-medium hover:text-blue-500 truncate pr-2">
                      {p.title}
                    </Link>
                    <span className="inline-flex items-center gap-1 text-emerald-600 dark:text-emerald-400 shrink-0">
                      {p.revisionStatus === "MASTERED" ? <CheckCircle2 className="w-3 h-3" /> : <Clock className="w-3 h-3" />}
                      {p.revisionStatus.replace("_", " ")}
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
