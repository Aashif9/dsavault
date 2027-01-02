"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { GitBranch, FileDown } from "lucide-react";
import { apiFetch, downloadPdf } from "@/lib/api";
import { ApproachGroup } from "@/lib/types";
import { CardsSkeleton } from "@/components/LoadingSkeleton";

export default function ApproachesPage() {
  const [groups, setGroups] = useState<ApproachGroup[]>([]);
  const [selected, setSelected] = useState<ApproachGroup | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    apiFetch<ApproachGroup[]>("/api/v1/approaches")
      .then((res) => {
        setGroups(res);
        if (res.length > 0) setSelected(res[0]);
      })
      .catch(() => {})
      .finally(() => setLoading(false));
  }, []);

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight">Approaches & DSA Patterns</h1>
        <p className="text-sm text-slate-500 mt-1">
          Problems grouped by the actual algorithm and pattern detected in your submitted Java code.
        </p>
      </div>

      {loading ? (
        <CardsSkeleton count={6} />
      ) : groups.length === 0 ? (
        <div className="rounded-lg border border-slate-200 dark:border-slate-800 p-8 text-center text-sm text-slate-500">
          No analyzed patterns yet. Import your submissions and run AI analysis to group problems by approach.
        </div>
      ) : (
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
          <div className="flex lg:flex-col overflow-x-auto lg:overflow-visible gap-2 pb-2 lg:pb-0">
            {groups.map((g) => (
              <button
                key={g.patternName}
                onClick={() => setSelected(g)}
                className={`shrink-0 lg:w-full text-left p-3 sm:p-3.5 rounded-lg border transition-colors flex items-center justify-between gap-3 ${
                  selected?.patternName === g.patternName
                    ? "border-blue-500 bg-blue-500/10"
                    : "border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 hover:border-slate-400"
                }`}
              >
                <div className="flex items-center gap-2">
                  <GitBranch className="w-4 h-4 text-blue-500 shrink-0" />
                  <span className="text-xs sm:text-sm font-medium whitespace-nowrap lg:whitespace-normal">{g.patternName}</span>
                </div>
                <span className="text-xs px-2 py-0.5 rounded-full bg-slate-100 dark:bg-slate-800 tabular-nums">
                  {g.problemCount}
                </span>
              </button>
            ))}
          </div>

          {selected && (
            <div className="lg:col-span-2 rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-4 sm:p-6 space-y-5">
              <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-3">
                <div>
                  <h2 className="text-xl font-semibold">{selected.patternName}</h2>
                  <p className="text-sm text-slate-500 mt-1">{selected.description}</p>
                </div>
                <button
                  onClick={() => downloadPdf({ mode: "APPROACH_WISE", patternName: selected.patternName })}
                  className="w-full sm:w-auto inline-flex items-center justify-center gap-1.5 px-3 py-2 rounded-md bg-blue-600 hover:bg-blue-700 text-white text-xs font-medium shrink-0"
                >
                  <FileDown className="w-4 h-4" />
                  Pattern PDF
                </button>
              </div>

              <div className="grid grid-cols-1 md:grid-cols-2 gap-4 text-xs">
                <div className="p-3.5 rounded-md bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
                  <div className="font-semibold text-slate-500 uppercase mb-1">When to Use</div>
                  <p className="text-slate-700 dark:text-slate-300 leading-relaxed">{selected.whenToUse}</p>
                </div>
                <div className="p-3.5 rounded-md bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
                  <div className="font-semibold text-slate-500 uppercase mb-1">How to Recognize</div>
                  <p className="text-slate-700 dark:text-slate-300 leading-relaxed">{selected.howToRecognize}</p>
                </div>
              </div>

              <div>
                <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500 mb-3">
                  Matching Problems ({selected.problems.length})
                </h3>
                <div className="divide-y divide-slate-200 dark:divide-slate-800 border border-slate-200 dark:border-slate-800 rounded-md">
                  {selected.problems.map((p) => (
                    <Link
                      key={p.id}
                      href={`/problems/${p.id}`}
                      className="flex items-center justify-between px-4 py-3 text-xs hover:bg-slate-50 dark:hover:bg-slate-800/40"
                    >
                      <div>
                        <span className="font-medium">{p.leetcodeId ? `${p.leetcodeId}. ` : ""}{p.title}</span>
                        {p.detectedApproach && (
                          <span className="text-slate-500 ml-2">— {p.detectedApproach}</span>
                        )}
                      </div>
                      <span className="text-slate-500">{p.difficulty}</span>
                    </Link>
                  ))}
                </div>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
