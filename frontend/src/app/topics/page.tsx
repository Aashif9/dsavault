"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { Tags, FileDown, ArrowRight } from "lucide-react";
import { apiFetch, downloadPdf } from "@/lib/api";
import { DashboardData, TopicMeta } from "@/lib/types";
import { CardsSkeleton } from "@/components/LoadingSkeleton";

export default function TopicsPage() {
  const [topics, setTopics] = useState<TopicMeta[]>([]);
  const [counts, setCounts] = useState<Record<string, number>>({});
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    Promise.all([
      apiFetch<TopicMeta[]>("/api/v1/topics").then(setTopics).catch(() => {}),
      apiFetch<DashboardData>("/api/v1/dashboard")
        .then((d) => {
          const map: Record<string, number> = {};
          d.topicDistribution.forEach((t) => { map[t.slug] = t.count; });
          setCounts(map);
        })
        .catch(() => {}),
    ]).finally(() => setLoading(false));
  }, []);

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight">Topics</h1>
          <p className="text-sm text-slate-500 mt-1">
            Browse your solved problems organized by 30 canonical DSA topics.
          </p>
        </div>
        <button
          onClick={() => downloadPdf({ mode: "JAVA_CODE_COLLECTION" })}
          className="inline-flex items-center gap-1.5 px-3 py-2 rounded-md border border-slate-300 dark:border-slate-700 text-xs font-medium hover:bg-slate-100 dark:hover:bg-slate-800"
        >
          <FileDown className="w-4 h-4" />
          Export Java Code Collection PDF
        </button>
      </div>

      {loading ? (
        <CardsSkeleton count={6} />
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
        {topics.map((t) => {
          const count = counts[t.slug] || 0;
          return (
            <div
              key={t.id}
              className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5 flex flex-col justify-between space-y-4"
            >
              <div className="space-y-2">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2">
                    <Tags className="w-4 h-4 text-blue-500" />
                    <h2 className="font-semibold text-sm">{t.name}</h2>
                  </div>
                  <span className="px-2 py-0.5 rounded-full text-xs bg-slate-100 dark:bg-slate-800 tabular-nums">
                    {count}
                  </span>
                </div>
                <p className="text-xs text-slate-500 leading-relaxed">{t.description}</p>
              </div>
              <div className="flex items-center justify-between pt-2 border-t border-slate-100 dark:border-slate-800 text-xs">
                <Link
                  href={`/problems?topic=${t.slug}`}
                  className="text-blue-600 dark:text-blue-400 hover:underline inline-flex items-center gap-1"
                >
                  View Problems <ArrowRight className="w-3 h-3" />
                </Link>
                {count > 0 && (
                  <button
                    onClick={() => downloadPdf({ mode: "TOPIC_WISE", topicSlug: t.slug })}
                    className="text-slate-500 hover:text-slate-800 dark:hover:text-slate-200 inline-flex items-center gap-1"
                  >
                    <FileDown className="w-3.5 h-3.5" /> PDF
                  </button>
                )}
              </div>
            </div>
          );
        })}
        </div>
      )}
    </div>
  );
}
