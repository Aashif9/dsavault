"use client";

import React, { useEffect, useMemo, useState } from "react";
import Link from "next/link";
import {
  RotateCcw,
  FileDown,
  FolderPlus,
  Shuffle,
  Eye,
  EyeOff,
  CheckCircle2,
  Clock,
  Sparkles,
  Plus,
  Trash2,
  ExternalLink,
} from "lucide-react";
import { apiFetch, downloadPdf } from "@/lib/api";
import { PageResponse, ProblemDetail, ProblemSummary, RevisionCollection } from "@/lib/types";
import { CodeViewer } from "@/components/CodeViewer";

type FilterKey = "not_revised" | "due" | "need_revision" | "difficult" | "mastered" | "all";

export default function RevisionPage() {
  const [filter, setFilter] = useState<FilterKey>("not_revised");
  const [allProblems, setAllProblems] = useState<ProblemSummary[]>([]);
  const [collections, setCollections] = useState<RevisionCollection[]>([]);
  const [selectedCollectionId, setSelectedCollectionId] = useState<string | null>(null);
  const [newCollectionName, setNewCollectionName] = useState("");

  // Active Recall Flashcard Mode
  const [flashcardOpen, setFlashcardOpen] = useState(false);
  const [flashIndex, setFlashIndex] = useState(0);
  const [flashDetail, setFlashDetail] = useState<ProblemDetail | null>(null);
  const [revealed, setRevealed] = useState(false);
  const [elapsedSec, setElapsedSec] = useState(0);

  const loadAll = async () => {
    try {
      const [p0, p1, cols] = await Promise.all([
        apiFetch<PageResponse<ProblemSummary>>("/api/v1/problems?page=0&size=100"),
        apiFetch<PageResponse<ProblemSummary>>("/api/v1/problems?page=1&size=100"),
        apiFetch<RevisionCollection[]>("/api/v1/collections"),
      ]);
      setAllProblems([...p0.content, ...p1.content]);
      setCollections(cols);
    } catch {
      // ignore
    }
  };

  useEffect(() => {
    loadAll();
  }, []);

  const nowMs = Date.now();
  const counts = useMemo(() => {
    const due = allProblems.filter((p) => p.nextRevisionAt && new Date(p.nextRevisionAt).getTime() <= nowMs).length;
    const notRevised = allProblems.filter((p) => p.revisionStatus === "NOT_REVISED").length;
    const needRev = allProblems.filter((p) => p.revisionStatus === "NEED_REVISION").length;
    const difficult = allProblems.filter((p) => p.difficult || p.revisionStatus === "DIFFICULT").length;
    const mastered = allProblems.filter((p) => p.revisionStatus === "MASTERED" || p.revisionStatus === "UNDERSTOOD").length;
    return { due, notRevised, needRev, difficult, mastered, all: allProblems.length };
  }, [allProblems, nowMs]);

  const activeCollection = collections.find((c) => c.id === selectedCollectionId) || null;

  const filteredProblems = useMemo(() => {
    let base = allProblems;
    if (activeCollection) {
      const idSet = new Set(activeCollection.problemIds);
      return base.filter((p) => idSet.has(p.id));
    }
    switch (filter) {
      case "due":
        return base.filter((p) => p.nextRevisionAt && new Date(p.nextRevisionAt).getTime() <= nowMs);
      case "not_revised":
        return base.filter((p) => p.revisionStatus === "NOT_REVISED");
      case "need_revision":
        return base.filter((p) => p.revisionStatus === "NEED_REVISION");
      case "difficult":
        return base.filter((p) => p.difficult || p.revisionStatus === "DIFFICULT");
      case "mastered":
        return base.filter((p) => p.revisionStatus === "MASTERED" || p.revisionStatus === "UNDERSTOOD");
      default:
        return base;
    }
  }, [allProblems, filter, activeCollection, nowMs]);

  // Stopwatch in flashcard mode
  useEffect(() => {
    if (!flashcardOpen || revealed) return;
    const t = setInterval(() => setElapsedSec((s) => s + 1), 1000);
    return () => clearInterval(t);
  }, [flashcardOpen, revealed]);

  // Load detail for current flashcard problem
  const currentFlashProblem = filteredProblems[flashIndex] || null;
  useEffect(() => {
    if (!flashcardOpen || !currentFlashProblem) return;
    setRevealed(false);
    setElapsedSec(0);
    setFlashDetail(null);
    apiFetch<ProblemDetail>(`/api/v1/problems/${currentFlashProblem.id}`)
      .then(setFlashDetail)
      .catch(() => {});
  }, [flashcardOpen, currentFlashProblem?.id]);

  const handleQuickStatus = async (problemId: string, status: string) => {
    await apiFetch(`/api/v1/problems/${problemId}/revision`, {
      method: "PATCH",
      body: JSON.stringify({ revisionStatus: status }),
    });
    await loadAll();
    if (flashcardOpen && flashIndex + 1 < filteredProblems.length) {
      setFlashIndex((i) => i + 1);
    } else if (flashcardOpen) {
      setFlashIndex(0);
    }
  };

  const handleRandomPick = () => {
    if (filteredProblems.length === 0) return;
    const idx = Math.floor(Math.random() * filteredProblems.length);
    setFlashIndex(idx);
    setFlashcardOpen(true);
  };

  const createCollection = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newCollectionName.trim()) return;
    const created = await apiFetch<RevisionCollection>("/api/v1/collections", {
      method: "POST",
      body: JSON.stringify({ name: newCollectionName, description: "Custom revision set", problemIds: [] }),
    });
    setCollections((prev) => [created, ...prev]);
    setNewCollectionName("");
  };

  const addToCollection = async (collectionId: string, problemId: string) => {
    if (!collectionId) return;
    const updated = await apiFetch<RevisionCollection>(`/api/v1/collections/${collectionId}/problems/${problemId}`, {
      method: "POST",
    });
    setCollections((prev) => prev.map((c) => (c.id === collectionId ? updated : c)));
  };

  const removeFromCollection = async (collectionId: string, problemId: string) => {
    const updated = await apiFetch<RevisionCollection>(`/api/v1/collections/${collectionId}/problems/${problemId}`, {
      method: "DELETE",
    });
    setCollections((prev) => prev.map((c) => (c.id === collectionId ? updated : c)));
  };

  const masteryPct = counts.all > 0 ? Math.round((counts.mastered / counts.all) * 100) : 0;

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight">Revision Studio</h1>
          <p className="text-sm text-slate-500 mt-1">
            Active-recall flashcards, spaced repetition (1d → 3d → 7d → 14d → 30d), and custom revision sets.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            onClick={() => {
              setFlashIndex(0);
              setFlashcardOpen(!flashcardOpen);
            }}
            disabled={filteredProblems.length === 0}
            className="flex-1 sm:flex-none inline-flex items-center justify-center gap-1.5 px-3.5 py-2.5 sm:py-2 rounded-md bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-medium disabled:opacity-50"
          >
            <Sparkles className="w-4 h-4" />
            {flashcardOpen ? "Exit Active Recall" : "Start Active Recall"}
          </button>
          <button
            onClick={handleRandomPick}
            disabled={filteredProblems.length === 0}
            className="flex-1 sm:flex-none inline-flex items-center justify-center gap-1.5 px-3 py-2.5 sm:py-2 rounded-md border border-slate-300 dark:border-slate-700 text-xs font-medium hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-50"
          >
            <Shuffle className="w-3.5 h-3.5" />
            Random Pick
          </button>
          <button
            onClick={() => downloadPdf({ mode: "SHORT_REVISION_NOTES" })}
            className="w-full sm:w-auto inline-flex items-center justify-center gap-1.5 px-3 py-2.5 sm:py-2 rounded-md bg-blue-600 hover:bg-blue-700 text-white text-xs font-medium"
          >
            <FileDown className="w-4 h-4" />
            Revision Notes PDF
          </button>
        </div>
      </div>

      {/* Mastery Progress Bar */}
      <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-4 space-y-2">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-1 text-xs">
          <span className="font-medium">
            Vault Mastery: {counts.mastered} / {counts.all} problems ({masteryPct}%)
          </span>
          <span className="text-slate-500">
            Due now: {counts.due} • Difficult: {counts.difficult}
          </span>
        </div>
        <div className="h-2 rounded-full bg-slate-100 dark:bg-slate-800 overflow-hidden">
          <div className="h-full bg-emerald-500 transition-all" style={{ width: `${masteryPct}%` }} />
        </div>
      </div>

      {/* Active Recall Flashcard Mode */}
      {flashcardOpen && currentFlashProblem && (
        <div className="rounded-xl border-2 border-blue-500/40 bg-white dark:bg-slate-900 p-4 sm:p-6 space-y-5 shadow-sm">
          <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-3">
            <div className="space-y-1">
              <div className="flex flex-wrap items-center gap-2 text-xs text-slate-500">
                <span>Card {flashIndex + 1} of {filteredProblems.length}</span>
                <span>•</span>
                <span className="font-medium">{currentFlashProblem.difficulty}</span>
                <span>•</span>
                <span className="inline-flex items-center gap-1"><Clock className="w-3.5 h-3.5" /> {elapsedSec}s</span>
              </div>
              <div className="flex flex-wrap items-center gap-2 sm:gap-3">
                <h2 className="text-lg sm:text-xl font-semibold">
                  {currentFlashProblem.leetcodeId ? `${currentFlashProblem.leetcodeId}. ` : ""}
                  {currentFlashProblem.title}
                </h2>
                <a
                  href={currentFlashProblem.url}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1 text-xs text-blue-600 dark:text-blue-400 hover:underline"
                >
                  Open on LeetCode <ExternalLink className="w-3.5 h-3.5" />
                </a>
                <Link
                  href={`/problems/${currentFlashProblem.id}`}
                  className="text-xs text-slate-500 hover:text-slate-800 dark:hover:text-slate-200 hover:underline"
                >
                  Full Revision Page →
                </Link>
              </div>
              <div className="flex flex-wrap gap-1.5 pt-1">
                {currentFlashProblem.topics.map((t) => (
                  <span key={t.id} className="px-2 py-0.5 rounded bg-slate-100 dark:bg-slate-800 text-[11px]">
                    {t.name}
                  </span>
                ))}
              </div>
            </div>
            <button
              onClick={() => setRevealed(!revealed)}
              className="w-full sm:w-auto inline-flex items-center justify-center gap-1.5 px-3.5 py-2.5 sm:py-2 rounded-md border border-slate-300 dark:border-slate-700 text-xs font-medium hover:bg-slate-100 dark:hover:bg-slate-800 shrink-0"
            >
              {revealed ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
              {revealed ? "Hide Solution" : "Reveal Approach & Code"}
            </button>
          </div>

          {flashDetail?.analysis?.problemUnderstanding && (
            <div className="p-3.5 rounded-lg bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 text-xs space-y-1">
              <div className="font-semibold text-slate-500 uppercase">Problem Statement Summary</div>
              <p className="text-slate-700 dark:text-slate-300 leading-relaxed">
                {flashDetail.analysis.problemUnderstanding}
              </p>
            </div>
          )}

          {!revealed ? (
            <div className="p-6 rounded-lg border border-dashed border-slate-300 dark:border-slate-700 text-center text-xs text-slate-500">
              Try recalling the data structure, algorithm, edge cases, and time/space complexity before revealing your solution.
            </div>
          ) : (
            <div className="space-y-4">
              {flashDetail?.analysis && (
                <div className="grid grid-cols-1 md:grid-cols-2 gap-4 text-xs">
                  <div className="p-3.5 rounded-md bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 space-y-1">
                    <div className="font-semibold text-slate-500 uppercase">Approach &amp; Intuition</div>
                    <div className="font-medium text-blue-600 dark:text-blue-400">
                      {flashDetail.analysis.detectedApproach} ({flashDetail.analysis.dsaPattern})
                    </div>
                    <p className="text-slate-600 dark:text-slate-300 leading-relaxed">
                      {flashDetail.analysis.revisionSummary || flashDetail.analysis.intuition}
                    </p>
                  </div>
                  <div className="p-3.5 rounded-md bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 space-y-1">
                    <div className="font-semibold text-slate-500 uppercase">Complexity &amp; Mistakes</div>
                    <div className="font-mono font-medium">
                      Time: {flashDetail.analysis.timeComplexity} | Space: {flashDetail.analysis.spaceComplexity}
                    </div>
                    <p className="text-slate-600 dark:text-slate-300 leading-relaxed">
                      {flashDetail.analysis.commonMistakes}
                    </p>
                  </div>
                </div>
              )}
              <CodeViewer
                code={flashDetail?.submissions?.[0]?.sourceCode || null}
                language={flashDetail?.submissions?.[0]?.language || "java"}
              />
            </div>
          )}

          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 pt-3 border-t border-slate-200 dark:border-slate-800">
            <span className="text-xs text-slate-500">Rate recall to schedule next spaced-repetition date:</span>
            <div className="grid grid-cols-2 sm:flex sm:flex-wrap gap-2">
              {[
                { status: "NEED_REVISION", label: "Again (1d)", cls: "border-amber-500/40 text-amber-600 dark:text-amber-400" },
                { status: "DIFFICULT", label: "Difficult (1d)", cls: "border-red-500/40 text-red-600 dark:text-red-400" },
                { status: "UNDERSTOOD", label: "Good (3–14d)", cls: "border-blue-500/40 text-blue-600 dark:text-blue-400" },
                { status: "MASTERED", label: "Mastered (30d)", cls: "border-emerald-500/40 text-emerald-600 dark:text-emerald-400" },
              ].map((btn) => (
                <button
                  key={btn.status}
                  onClick={() => handleQuickStatus(currentFlashProblem.id, btn.status)}
                  className={`px-3 py-2 sm:py-1.5 rounded-md border text-xs font-medium text-center hover:bg-slate-100 dark:hover:bg-slate-800 ${btn.cls}`}
                >
                  {btn.label}
                </button>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* Filter Tabs */}
      <div className="flex overflow-x-auto sm:flex-wrap items-center gap-2 pb-1 sm:pb-0">
        {[
          { key: "not_revised", label: `Not Revised (${counts.notRevised})` },
          { key: "due", label: `Due Now (${counts.due})` },
          { key: "need_revision", label: `Need Revision (${counts.needRev})` },
          { key: "difficult", label: `Difficult (${counts.difficult})` },
          { key: "mastered", label: `Mastered / Understood (${counts.mastered})` },
          { key: "all", label: `All (${counts.all})` },
        ].map((tab) => (
          <button
            key={tab.key}
            onClick={() => {
              setSelectedCollectionId(null);
              setFilter(tab.key as FilterKey);
              setFlashIndex(0);
            }}
            className={`shrink-0 px-3 py-2 sm:py-1.5 rounded-md text-xs font-medium border ${
              !activeCollection && filter === tab.key
                ? "bg-blue-600 border-blue-600 text-white"
                : "border-slate-300 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800"
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {/* Queue + Custom Collections */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div className="lg:col-span-2 rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 divide-y divide-slate-200 dark:divide-slate-800">
          {activeCollection && (
            <div className="px-4 py-2.5 bg-blue-500/10 text-xs flex items-center justify-between">
              <span className="font-medium">Viewing Collection: {activeCollection.name}</span>
              <button onClick={() => setSelectedCollectionId(null)} className="text-blue-600 dark:text-blue-400 underline">
                Clear filter
              </button>
            </div>
          )}
          {filteredProblems.length === 0 ? (
            <div className="p-8 text-center text-sm text-slate-500">
              No problems in this filter. Switch tabs above or start an Active Recall session.
            </div>
          ) : (
            filteredProblems.map((p) => (
              <div key={p.id} className="p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div className="min-w-0">
                  <Link href={`/problems/${p.id}`} className="text-sm font-medium hover:text-blue-600 dark:hover:text-blue-400">
                    {p.leetcodeId ? `${p.leetcodeId}. ` : ""}{p.title}
                  </Link>
                  <div className="text-xs text-slate-500 mt-0.5 truncate">
                    {p.dsaPattern || p.detectedApproach || "Ready"} • {p.difficulty} • {p.revisionStatus.replace("_", " ")}
                  </div>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  {collections.length > 0 && !activeCollection && (
                    <select
                      defaultValue=""
                      onChange={(e) => {
                        addToCollection(e.target.value, p.id);
                        e.target.value = "";
                      }}
                      className="px-2 py-1 rounded border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 text-[11px]"
                    >
                      <option value="" disabled>+ Collection</option>
                      {collections.map((c) => (
                        <option key={c.id} value={c.id}>{c.name}</option>
                      ))}
                    </select>
                  )}
                  {activeCollection && (
                    <button
                      onClick={() => removeFromCollection(activeCollection.id, p.id)}
                      className="p-1.5 rounded border border-slate-300 dark:border-slate-700 text-slate-500 hover:text-red-500"
                      title="Remove from collection"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  )}
                  <button
                    onClick={() => handleQuickStatus(p.id, "MASTERED")}
                    className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded border border-emerald-500/40 text-emerald-600 dark:text-emerald-400 text-xs hover:bg-emerald-500/10"
                    title="Mark Mastered"
                  >
                    <CheckCircle2 className="w-3.5 h-3.5" />
                  </button>
                  <Link
                    href={`/problems/${p.id}`}
                    className="inline-flex items-center gap-1 px-3 py-1.5 rounded border border-slate-300 dark:border-slate-700 text-xs hover:bg-slate-100 dark:hover:bg-slate-800"
                  >
                    <RotateCcw className="w-3.5 h-3.5" /> Revise
                  </Link>
                </div>
              </div>
            ))
          )}
        </div>

        <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5 space-y-4 h-fit">
          <div className="flex items-center gap-2">
            <FolderPlus className="w-4 h-4 text-blue-500" />
            <h2 className="text-sm font-semibold">Custom Collections</h2>
          </div>
          <p className="text-xs text-slate-500">
            Create sets and use <strong>+ Collection</strong> on any problem row to organize focused sprints.
          </p>
          <form onSubmit={createCollection} className="flex gap-2">
            <input
              type="text"
              value={newCollectionName}
              onChange={(e) => setNewCollectionName(e.target.value)}
              placeholder="e.g. Blind 75 Graphs"
              className="flex-1 px-3 py-1.5 rounded border border-slate-300 dark:border-slate-700 bg-transparent text-xs"
            />
            <button type="submit" className="inline-flex items-center gap-1 px-3 py-1.5 rounded bg-blue-600 text-white text-xs font-medium">
              <Plus className="w-3.5 h-3.5" /> Add
            </button>
          </form>
          <ul className="space-y-2 text-xs">
            {collections.map((c) => (
              <li
                key={c.id}
                onClick={() => setSelectedCollectionId(selectedCollectionId === c.id ? null : c.id)}
                className={`p-2.5 rounded border flex justify-between cursor-pointer transition-colors ${
                  selectedCollectionId === c.id
                    ? "bg-blue-500/10 border-blue-500/50"
                    : "bg-slate-50 dark:bg-slate-950 border-slate-200 dark:border-slate-800 hover:border-slate-400"
                }`}
              >
                <span className="font-medium">{c.name}</span>
                <span className="text-slate-500">{c.problemCount} problems</span>
              </li>
            ))}
            {collections.length === 0 && <li className="text-slate-500">No custom collections yet.</li>}
          </ul>
        </div>
      </div>
    </div>
  );
}
