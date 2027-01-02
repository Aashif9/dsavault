"use client";

import React, { Suspense, useEffect, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { Search, FileDown, ChevronLeft, ChevronRight, Bookmark } from "lucide-react";
import { apiFetch, downloadPdf } from "@/lib/api";
import { PageResponse, ProblemSummary, TopicMeta } from "@/lib/types";
import { ErrorNotice } from "@/components/ErrorNotice";
import { TableRowsSkeleton } from "@/components/LoadingSkeleton";

function AllProblemsContent() {
  const searchParams = useSearchParams();
  const topicParam = searchParams.get("topic") || "";
  const [data, setData] = useState<PageResponse<ProblemSummary> | null>(null);
  const [topics, setTopics] = useState<TopicMeta[]>([]);
  const [search, setSearch] = useState("");
  const [topic, setTopic] = useState(topicParam);
  const [difficulty, setDifficulty] = useState("");
  const [approach, setApproach] = useState("");
  const [analysisStatus, setAnalysisStatus] = useState("");
  const [sortBy, setSortBy] = useState("latest");
  const [page, setPage] = useState(0);
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [exporting, setExporting] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setTopic(topicParam);
    setPage(0);
  }, [topicParam]);

  useEffect(() => {
    apiFetch<TopicMeta[]>("/api/v1/topics").then(setTopics).catch(() => {});
  }, []);

  useEffect(() => {
    const params = new URLSearchParams({ page: String(page), size: "20", sortBy, sortDir: "desc" });
    if (search) params.set("search", search);
    if (topic) params.set("topic", topic);
    if (difficulty) params.set("difficulty", difficulty);
    if (approach) params.set("approach", approach);
    if (analysisStatus) params.set("analysisStatus", analysisStatus);

    setLoading(true);
    apiFetch<PageResponse<ProblemSummary>>(`/api/v1/problems?${params.toString()}`)
      .then((res) => { setError(null); setData(res); })
      .catch((e) => setError(e instanceof Error ? e.message : "Failed to load problems"))
      .finally(() => setLoading(false));
  }, [search, topic, difficulty, approach, analysisStatus, sortBy, page]);

  const toggleSelect = (id: string) => {
    setSelectedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  };

  const handleExportPdf = async (mode: string) => {
    setExporting(true);
    try {
      await downloadPdf({
        mode,
        topicSlug: topic || undefined,
        problemIds: mode === "SELECTED_PROBLEMS" ? selectedIds : undefined,
      });
    } catch (e) {
      alert(e instanceof Error ? e.message : "Export failed");
    } finally {
      setExporting(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight">All Problems</h1>
          <p className="text-sm text-slate-500 mt-1">
            Search, filter, and open any imported LeetCode problem for revision.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          {selectedIds.length > 0 && (
            <button
              onClick={() => handleExportPdf("SELECTED_PROBLEMS")}
              disabled={exporting}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-md bg-blue-600 hover:bg-blue-700 text-white text-xs font-medium"
            >
              <FileDown className="w-4 h-4" />
              Export Selected ({selectedIds.length})
            </button>
          )}
          <button
            onClick={() => handleExportPdf("COMPLETE_HANDBOOK")}
            disabled={exporting}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-md border border-slate-300 dark:border-slate-700 text-xs font-medium hover:bg-slate-100 dark:hover:bg-slate-800"
          >
            <FileDown className="w-4 h-4" />
            Export Handbook PDF
          </button>
        </div>
      </div>

      {error && <ErrorNotice message={error} />}

      {/* Filters */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-6 gap-3">
        <div className="lg:col-span-2 relative">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-2.5" />
          <input
            type="text"
            value={search}
            onChange={(e) => { setSearch(e.target.value); setPage(0); }}
            placeholder="Search by title or LeetCode ID..."
            className="w-full pl-9 pr-3 py-2 rounded-md border border-slate-300 dark:border-slate-700 bg-transparent text-xs"
          />
        </div>
        <select
          value={topic}
          onChange={(e) => { setTopic(e.target.value); setPage(0); }}
          className="px-3 py-2 rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 text-xs"
        >
          <option value="">All Topics</option>
          {topics.map((t) => (
            <option key={t.id} value={t.slug}>{t.name}</option>
          ))}
        </select>
        <select
          value={difficulty}
          onChange={(e) => { setDifficulty(e.target.value); setPage(0); }}
          className="px-3 py-2 rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 text-xs"
        >
          <option value="">All Difficulties</option>
          <option value="EASY">Easy</option>
          <option value="MEDIUM">Medium</option>
          <option value="HARD">Hard</option>
        </select>
        <input
          type="text"
          value={approach}
          onChange={(e) => { setApproach(e.target.value); setPage(0); }}
          placeholder="Filter by approach/pattern"
          className="px-3 py-2 rounded-md border border-slate-300 dark:border-slate-700 bg-transparent text-xs"
        />
        <select
          value={sortBy}
          onChange={(e) => setSortBy(e.target.value)}
          className="px-3 py-2 rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 text-xs"
        >
          <option value="latest">Sort: Latest Submission</option>
          <option value="difficulty">Sort: Difficulty</option>
          <option value="revisionDate">Sort: Revision Date</option>
          <option value="title">Sort: Title</option>
        </select>
      </div>

      {/* Mobile Card List */}
      <div className="md:hidden rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 divide-y divide-slate-200 dark:divide-slate-800">
        {(data?.content || []).map((p) => (
          <div key={p.id} className="p-4 space-y-2.5">
            <div className="flex items-start justify-between gap-2">
              <div className="flex items-start gap-2.5 min-w-0">
                <input
                  type="checkbox"
                  checked={selectedIds.includes(p.id)}
                  onChange={() => toggleSelect(p.id)}
                  className="mt-1 shrink-0"
                />
                <div className="min-w-0">
                  <Link href={`/problems/${p.id}`} className="text-sm font-medium hover:text-blue-500 inline-flex items-center gap-1.5 flex-wrap">
                    {p.bookmarked && <Bookmark className="w-3.5 h-3.5 text-amber-500 fill-amber-500 shrink-0" />}
                    <span>{p.leetcodeId ? `${p.leetcodeId}. ` : ""}{p.title}</span>
                  </Link>
                  <div className="text-xs text-slate-500 mt-0.5 truncate">
                    {p.detectedApproach || p.dsaPattern || "No pattern detected"}
                  </div>
                </div>
              </div>
              <span className={`text-xs font-medium shrink-0 ${
                p.difficulty === "EASY" ? "text-emerald-500"
                  : p.difficulty === "MEDIUM" ? "text-amber-500"
                  : p.difficulty === "HARD" ? "text-red-500" : "text-slate-400"
              }`}>
                {p.difficulty}
              </span>
            </div>
            {p.topics.length > 0 && (
              <div className="flex flex-wrap gap-1.5 pl-6">
                {p.topics.slice(0, 3).map((t) => (
                  <span key={t.id} className="px-2 py-0.5 rounded bg-slate-100 dark:bg-slate-800 text-[11px]">
                    {t.name}
                  </span>
                ))}
              </div>
            )}
            <div className="flex flex-wrap items-center justify-between gap-2 pl-6 text-[11px] text-slate-500">
              <div className="flex items-center gap-2">
                <span className="uppercase font-mono">{p.primaryLanguage}</span>
                <span>•</span>
                <span>AI: {p.analysisStatus}</span>
              </div>
              <span>{p.revisionStatus.replace("_", " ")}</span>
            </div>
          </div>
        ))}
        {loading ? (
          <TableRowsSkeleton rows={5} />
        ) : (!data || data.content.length === 0) ? (
          <div className="px-4 py-10 text-center text-xs text-slate-500">
            No problems match your filters. Import your LeetCode profile to get started.
          </div>
        ) : null}
      </div>

      {/* Desktop Table */}
      <div className="hidden md:block rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-xs text-left">
            <thead className="bg-slate-50 dark:bg-slate-900 text-slate-500 border-b border-slate-200 dark:border-slate-800">
              <tr>
                <th className="px-3 py-3 w-8"></th>
                <th className="px-3 py-3">ID</th>
                <th className="px-3 py-3">Problem</th>
                <th className="px-3 py-3">Difficulty</th>
                <th className="px-3 py-3">Topics</th>
                <th className="px-3 py-3">Detected Approach</th>
                <th className="px-3 py-3">Lang</th>
                <th className="px-3 py-3">AI Status</th>
                <th className="px-3 py-3">Revision</th>
                <th className="px-3 py-3">Last Revised</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
              {(data?.content || []).map((p) => (
                <tr key={p.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/40">
                  <td className="px-3 py-3">
                    <input
                      type="checkbox"
                      checked={selectedIds.includes(p.id)}
                      onChange={() => toggleSelect(p.id)}
                    />
                  </td>
                  <td className="px-3 py-3 text-slate-500 tabular-nums">{p.leetcodeId ?? "—"}</td>
                  <td className="px-3 py-3 font-medium">
                    <Link href={`/problems/${p.id}`} className="hover:text-blue-500 inline-flex items-center gap-1.5">
                      {p.bookmarked && <Bookmark className="w-3 h-3 text-amber-500 fill-amber-500" />}
                      {p.title}
                    </Link>
                  </td>
                  <td className="px-3 py-3">
                    <span className={`font-medium ${
                      p.difficulty === "EASY" ? "text-emerald-500"
                        : p.difficulty === "MEDIUM" ? "text-amber-500"
                        : p.difficulty === "HARD" ? "text-red-500" : "text-slate-400"
                    }`}>
                      {p.difficulty}
                    </span>
                  </td>
                  <td className="px-3 py-3">
                    <div className="flex flex-wrap gap-1">
                      {p.topics.slice(0, 2).map((t) => (
                        <span key={t.id} className="px-1.5 py-0.5 rounded bg-slate-100 dark:bg-slate-800 text-[11px]">
                          {t.name}
                        </span>
                      ))}
                    </div>
                  </td>
                  <td className="px-3 py-3 text-slate-600 dark:text-slate-300">
                    {p.detectedApproach || p.dsaPattern || "—"}
                  </td>
                  <td className="px-3 py-3 uppercase font-mono text-[11px]">{p.primaryLanguage}</td>
                  <td className="px-3 py-3">
                    <span className="px-2 py-0.5 rounded-full text-[11px] bg-slate-100 dark:bg-slate-800">
                      {p.analysisStatus}
                    </span>
                  </td>
                  <td className="px-3 py-3">{p.revisionStatus.replace("_", " ")}</td>
                  <td className="px-3 py-3 text-slate-500">
                    {p.lastRevisedAt ? new Date(p.lastRevisedAt).toLocaleDateString() : "—"}
                  </td>
                </tr>
              ))}
              {loading ? (
                <tr>
                  <td colSpan={10}>
                    <TableRowsSkeleton rows={6} />
                  </td>
                </tr>
              ) : (!data || data.content.length === 0) ? (
                <tr>
                  <td colSpan={10} className="px-4 py-10 text-center text-slate-500">
                    No problems match your filters. Import your LeetCode profile to get started.
                  </td>
                </tr>
              ) : null}
            </tbody>
          </table>
        </div>
      </div>

      {/* Pagination */}
      {data && data.totalPages > 1 && (
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 text-xs text-slate-500">
          <span>
            Page {data.number + 1} of {data.totalPages} ({data.totalElements} problems)
          </span>
          <div className="flex gap-2">
            <button
              disabled={page === 0}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
              className="flex-1 sm:flex-none inline-flex items-center justify-center gap-1 px-3 py-2 sm:py-1.5 rounded border border-slate-300 dark:border-slate-700 disabled:opacity-40"
            >
              <ChevronLeft className="w-3.5 h-3.5" /> Prev
            </button>
            <button
              disabled={page + 1 >= data.totalPages}
              onClick={() => setPage((p) => p + 1)}
              className="flex-1 sm:flex-none inline-flex items-center justify-center gap-1 px-3 py-2 sm:py-1.5 rounded border border-slate-300 dark:border-slate-700 disabled:opacity-40"
            >
              Next <ChevronRight className="w-3.5 h-3.5" />
            </button>
          </div>
        </div>
      )}
    </div>
  );
}

export default function AllProblemsPage() {
  return (
    <Suspense fallback={<div className="space-y-6"><TableRowsSkeleton /></div>}>
      <AllProblemsContent />
    </Suspense>
  );
}
