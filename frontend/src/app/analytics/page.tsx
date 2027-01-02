"use client";

import React, { useEffect, useState } from "react";
import { apiFetch } from "@/lib/api";
import { DashboardData } from "@/lib/types";
import { AnalyticsSkeleton } from "@/components/LoadingSkeleton";

export default function AnalyticsPage() {
  const [data, setData] = useState<DashboardData | null>(null);

  useEffect(() => {
    apiFetch<DashboardData>("/api/v1/dashboard").then(setData).catch(() => {});
  }, []);

  if (!data) {
    return <AnalyticsSkeleton />;
  }

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight">Preparation Analytics</h1>
        <p className="text-sm text-slate-500 mt-1">
          Insights derived from your imported submissions, detected patterns, and revision history.
        </p>
      </div>

      <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
        <div className="p-5 rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60">
          <div className="text-2xl font-semibold tabular-nums">{data.revisionCompletionRate}%</div>
          <div className="text-xs text-slate-500 mt-1">Revision Completion Rate</div>
        </div>
        <div className="p-5 rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60">
          <div className="text-2xl font-semibold tabular-nums">{data.problemsWithMultipleAccepted}</div>
          <div className="text-xs text-slate-500 mt-1">Multi-Submission Problems</div>
        </div>
        <div className="p-5 rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60">
          <div className="text-2xl font-semibold tabular-nums">{data.difficultProblemsCount}</div>
          <div className="text-xs text-slate-500 mt-1">Marked Difficult</div>
        </div>
        <div className="p-5 rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60">
          <div className="text-2xl font-semibold tabular-nums">{data.pendingAiAnalyses + data.failedAiAnalyses}</div>
          <div className="text-xs text-slate-500 mt-1">Without Completed AI Analysis</div>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5 space-y-3">
          <h2 className="text-sm font-semibold">Most Frequently Used Patterns</h2>
          {data.patternFrequency.length === 0 ? (
            <p className="text-xs text-slate-500">No patterns detected yet.</p>
          ) : (
            <div className="space-y-2.5">
              {data.patternFrequency.slice(0, 10).map((p) => (
                <div key={p.pattern} className="flex items-center justify-between text-xs">
                  <span className="font-medium">{p.pattern}</span>
                  <span className="px-2 py-0.5 rounded bg-slate-100 dark:bg-slate-800 tabular-nums">{p.count}</span>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5 space-y-3">
          <h2 className="text-sm font-semibold">Topic Coverage Indicators</h2>
          <p className="text-xs text-slate-500">
            Topics with fewer than 3 imported problems in your vault (indicates import/practice coverage, not skill weakness).
          </p>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
            {data.lowCoverageTopics.map((t) => (
              <div key={t.slug} className="p-2.5 rounded border border-slate-200 dark:border-slate-800 text-xs flex justify-between">
                <span>{t.name}</span>
                <span className="text-slate-500 tabular-nums">{t.count}</span>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
