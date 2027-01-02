"use client";

import React, { useEffect, useRef, useState } from "react";
import { useParams } from "next/navigation";
import Link from "next/link";
import { ExternalLink, Bookmark, AlertTriangle, Sparkles, Save, FileDown, RefreshCw, Square } from "lucide-react";
import { apiFetch, downloadPdf, stopPendingAiAnalyses } from "@/lib/api";
import { ProblemDetail } from "@/lib/types";
import { CodeViewer } from "@/components/CodeViewer";
import { ErrorNotice } from "@/components/ErrorNotice";

function formatAnalysisText(text: string | null | undefined): string {
  if (!text) return "";
  return text
    .replace(/\$\$([\s\S]*?)\$\$/g, "$1")
    .replace(/\$([^$\n]+?)\$/g, "$1");
}

function parseSteps(text: string): string[] {
  const cleaned = formatAnalysisText(text).trim();
  if (!cleaned) return [];
  const rawLines = cleaned.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
  const steps: string[] = [];
  for (const line of rawLines) {
    const parts = line.split(/(?<=\S)\s+(?=(?:\(\d+\)|\d+\.)\s+)/).map((p) => p.trim()).filter(Boolean);
    steps.push(...parts);
  }
  return steps;
}

export default function ProblemDetailPage() {
  const { id } = useParams<{ id: string }>();
  const [problem, setProblem] = useState<ProblemDetail | null>(null);
  const [notes, setNotes] = useState("");
  const [savingNotes, setSavingNotes] = useState(false);
  const [analyzing, setAnalyzing] = useState(false);
  const analyzeAbortRef = useRef<AbortController | null>(null);
  const [selectedSubId, setSelectedSubId] = useState<string | null>(null);
  const [editingIntuition, setEditingIntuition] = useState(false);
  const [intuitionDraft, setIntuitionDraft] = useState("");

  const load = async () => {
    const data = await apiFetch<ProblemDetail>(`/api/v1/problems/${id}`);
    setProblem(data);
    setNotes(data.personalNotes || "");
    setIntuitionDraft(data.analysis?.intuition || "");
    setSelectedSubId(data.primarySubmissionId || data.submissions[0]?.id || null);
  };

  useEffect(() => {
    if (id) load().catch(() => {});
  }, [id]);

  if (!problem) {
    return <div className="text-sm text-slate-500">Loading problem revision view...</div>;
  }

  const activeSub = problem.submissions.find((s) => s.id === selectedSubId) || problem.submissions[0] || null;
  const a = problem.analysis;

  const handleRevisionUpdate = async (patch: Record<string, unknown>) => {
    const updated = await apiFetch<ProblemDetail>(`/api/v1/problems/${id}/revision`, {
      method: "PATCH",
      body: JSON.stringify(patch),
    });
    setProblem(updated);
  };

  const handleSaveNotes = async () => {
    setSavingNotes(true);
    try {
      await apiFetch(`/api/v1/problems/${id}/notes`, {
        method: "PUT",
        body: JSON.stringify({ content: notes }),
      });
    } finally {
      setSavingNotes(false);
    }
  };

  const handleRegenerate = async () => {
    analyzeAbortRef.current?.abort();
    const controller = new AbortController();
    analyzeAbortRef.current = controller;
    const timeoutId = setTimeout(() => controller.abort(), 75000);
    setAnalyzing(true);
    try {
      await apiFetch(`/api/v1/problems/${id}/analyze?force=true`, {
        method: "POST",
        signal: controller.signal,
      });
      await load();
    } catch (e) {
      if (e instanceof Error && e.name === "AbortError") {
        await load().catch(() => {});
      } else {
        alert(e instanceof Error ? e.message : "AI analysis failed");
      }
    } finally {
      clearTimeout(timeoutId);
      if (analyzeAbortRef.current === controller) {
        analyzeAbortRef.current = null;
      }
      setAnalyzing(false);
    }
  };

  const handleSaveIntuition = async () => {
    await apiFetch(`/api/v1/problems/${id}/analysis`, {
      method: "PATCH",
      body: JSON.stringify({ intuition: intuitionDraft }),
    });
    setEditingIntuition(false);
    await load();
  };

  const handleSetPrimary = async (subId: string) => {
    const updated = await apiFetch<ProblemDetail>(`/api/v1/problems/${id}/primary-submission/${subId}`, {
      method: "PUT",
    });
    setProblem(updated);
  };

  return (
    <div className="space-y-8 max-w-5xl">
      {/* TOP HEADER */}
      <div className="flex flex-col md:flex-row md:items-start md:justify-between gap-4 border-b border-slate-200 dark:border-slate-800 pb-6">
        <div className="space-y-2">
          <div className="flex items-center gap-2 text-xs text-slate-500">
            <span>{problem.leetcodeId ? `${problem.leetcodeId}` : "Problem"}</span>
            <span>•</span>
            <span className="font-medium">{problem.difficulty}</span>
            {activeSub?.submittedAt && (
              <>
                <span>•</span>
                <span>Submitted {new Date(activeSub.submittedAt).toLocaleDateString()}</span>
              </>
            )}
          </div>
          <h1 className="text-2xl font-semibold tracking-tight">{problem.title}</h1>
          <div className="flex flex-wrap items-center gap-2 pt-1">
            {problem.topics.map((t) => (
              <span key={t.id} className="px-2 py-0.5 rounded bg-slate-100 dark:bg-slate-800 text-xs">
                {t.name}
              </span>
            ))}
            <a
              href={problem.url}
              target="_blank"
              rel="noreferrer"
              className="inline-flex items-center gap-1 text-xs text-blue-600 dark:text-blue-400 hover:underline ml-1"
            >
              Open on LeetCode <ExternalLink className="w-3 h-3" />
            </a>
          </div>
        </div>

        <div className="grid grid-cols-2 sm:flex sm:flex-wrap gap-2">
          <button
            onClick={() => handleRevisionUpdate({ bookmarked: !problem.bookmarked })}
            className={`inline-flex items-center justify-center gap-1.5 px-3 py-2 sm:py-1.5 rounded-md border text-xs font-medium ${
              problem.bookmarked
                ? "border-amber-500/50 bg-amber-500/10 text-amber-500"
                : "border-slate-300 dark:border-slate-700"
            }`}
          >
            <Bookmark className="w-3.5 h-3.5" />
            {problem.bookmarked ? "Bookmarked" : "Bookmark"}
          </button>
          <button
            onClick={() => handleRevisionUpdate({ difficult: !problem.difficult })}
            className={`inline-flex items-center justify-center gap-1.5 px-3 py-2 sm:py-1.5 rounded-md border text-xs font-medium ${
              problem.difficult
                ? "border-red-500/50 bg-red-500/10 text-red-500"
                : "border-slate-300 dark:border-slate-700"
            }`}
          >
            <AlertTriangle className="w-3.5 h-3.5" />
            {problem.difficult ? "Marked Difficult" : "Mark Difficult"}
          </button>
          <button
            onClick={handleRegenerate}
            disabled={analyzing}
            className="inline-flex items-center justify-center gap-1.5 px-3 py-2 sm:py-1.5 rounded-md border border-slate-300 dark:border-slate-700 text-xs font-medium hover:bg-slate-100 dark:hover:bg-slate-800"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${analyzing ? "animate-spin" : ""}`} />
            {analyzing ? "Analyzing..." : "Regenerate AI"}
          </button>
          {(analyzing || a?.status === "PROCESSING" || a?.status === "PENDING") && (
            <button
              onClick={async () => {
                analyzeAbortRef.current?.abort();
                await stopPendingAiAnalyses().catch(() => {});
                setAnalyzing(false);
                await load();
              }}
              className="inline-flex items-center justify-center gap-1.5 px-3 py-2 sm:py-1.5 rounded-md border border-red-300 dark:border-red-800 text-xs font-medium text-red-600 dark:text-red-400 hover:bg-red-50 dark:hover:bg-red-950/40"
            >
              <Square className="w-3.5 h-3.5" />
              Stop AI
            </button>
          )}
          <button
            onClick={() => downloadPdf({ mode: "SELECTED_PROBLEMS", problemIds: [problem.id] })}
            className="inline-flex items-center justify-center gap-1.5 px-3 py-2 sm:py-1.5 rounded-md bg-blue-600 hover:bg-blue-700 text-white text-xs font-medium"
          >
            <FileDown className="w-3.5 h-3.5" />
            Export PDF
          </button>
        </div>
      </div>

      {a?.status === "FAILED" && (
        <ErrorNotice
          message={a.errorMessage}
          onRetry={handleRegenerate}
          retryLabel="Retry AI"
        />
      )}

      {/* SECTION 1: INTUITION */}
      <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5 space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="text-sm font-semibold uppercase tracking-wider text-slate-500">1. Intuition</h2>
          {a && (
            <button
              onClick={() => setEditingIntuition(!editingIntuition)}
              className="text-xs text-blue-600 dark:text-blue-400 hover:underline"
            >
              {editingIntuition ? "Cancel" : "Edit"}
            </button>
          )}
        </div>
        {editingIntuition ? (
          <div className="space-y-2">
            <textarea
              rows={4}
              value={intuitionDraft}
              onChange={(e) => setIntuitionDraft(e.target.value)}
              className="w-full p-3 rounded-md border border-slate-300 dark:border-slate-700 bg-transparent text-sm"
            />
            <button onClick={handleSaveIntuition} className="px-3 py-1.5 rounded bg-blue-600 text-white text-xs">
              Save Intuition
            </button>
          </div>
        ) : (
          <p className="text-sm leading-relaxed text-slate-700 dark:text-slate-300 whitespace-pre-line">
            {formatAnalysisText(a?.intuition) || "AI analysis has not been generated yet. Click 'Regenerate AI' above."}
          </p>
        )}
      </section>

      {/* SECTION 2: DETECTED APPROACH */}
      {a && (
        <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5 space-y-3">
          <h2 className="text-sm font-semibold uppercase tracking-wider text-slate-500">2. Detected Approach</h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-4 gap-4 text-sm">
            <div><div className="text-xs text-slate-500">Primary Algorithm</div><div className="font-medium mt-0.5">{a.detectedApproach || "—"}</div></div>
            <div><div className="text-xs text-slate-500">DSA Pattern</div><div className="font-medium mt-0.5">{a.dsaPattern || "—"}</div></div>
            <div><div className="text-xs text-slate-500">Secondary Technique</div><div className="font-medium mt-0.5">{a.secondaryTechnique || "—"}</div></div>
            <div><div className="text-xs text-slate-500">Data Structures</div><div className="font-medium mt-0.5">{a.dataStructuresUsed || "—"}</div></div>
          </div>
        </section>
      )}

      {/* SECTION 3: STEP-BY-STEP EXPLANATION */}
      {a?.stepByStep && (
        <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5 space-y-2.5">
          <h2 className="text-sm font-semibold uppercase tracking-wider text-slate-500">3. Step-by-Step Execution</h2>
          <ol className="space-y-2 text-sm leading-relaxed text-slate-700 dark:text-slate-300">
            {parseSteps(a.stepByStep).map((step, idx) => {
              const match = step.match(/^(\d+\.)\s*(.*)$/);
              return (
                <li key={idx} className="flex gap-2">
                  {match ? (
                    <>
                      <span className="font-mono text-xs font-semibold text-slate-500 dark:text-slate-400 pt-0.5 shrink-0 min-w-[1.5rem]">
                        {match[1]}
                      </span>
                      <span>{match[2]}</span>
                    </>
                  ) : (
                    <span>{step}</span>
                  )}
                </li>
              );
            })}
          </ol>
          {a.whyItWorks && (
            <div className="pt-3 border-t border-slate-200 dark:border-slate-800">
              <div className="text-xs font-semibold text-slate-500 mb-1">Why This Approach Works</div>
              <p className="text-sm text-slate-700 dark:text-slate-300 whitespace-pre-line">{formatAnalysisText(a.whyItWorks)}</p>
            </div>
          )}
        </section>
      )}

      {/* SECTION 4: ORIGINAL JAVA CODE & SUBMISSION COMPARISON */}
      <section className="space-y-3">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
          <h2 className="text-sm font-semibold uppercase tracking-wider text-slate-500">
            4. Original Submitted Code ({problem.submissions.length} submission{problem.submissions.length === 1 ? "" : "s"})
          </h2>
          {problem.submissions.length > 1 && (
            <div className="flex flex-wrap gap-2 items-center">
              <select
                value={activeSub?.id || ""}
                onChange={(e) => setSelectedSubId(e.target.value)}
                className="w-full sm:w-auto px-2.5 py-2 sm:py-1.5 rounded border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 text-xs"
              >
                {problem.submissions.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.language.toUpperCase()} • {s.runtime || "N/A"} • {s.id === problem.primarySubmissionId ? "Primary" : s.leetcodeSubmissionId}
                  </option>
                ))}
              </select>
              {activeSub && activeSub.id !== problem.primarySubmissionId && (
                <button
                  onClick={() => handleSetPrimary(activeSub.id)}
                  className="px-2.5 py-1.5 rounded border border-slate-300 dark:border-slate-700 text-xs hover:bg-slate-100 dark:hover:bg-slate-800"
                >
                  Set as Primary
                </button>
              )}
            </div>
          )}
        </div>
        <CodeViewer code={activeSub?.sourceCode || null} language={activeSub?.language || "java"} />
      </section>

      {/* SECTION 5: COMPLEXITY ANALYSIS */}
      {a && (
        <section className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5 space-y-1.5">
            <div className="text-xs font-semibold uppercase text-slate-500">5A. Time Complexity</div>
            <div className="text-lg font-mono font-semibold text-blue-600 dark:text-blue-400">{formatAnalysisText(a.timeComplexity) || "—"}</div>
            <p className="text-xs text-slate-600 dark:text-slate-400">{formatAnalysisText(a.timeComplexityExplanation)}</p>
          </div>
          <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5 space-y-1.5">
            <div className="text-xs font-semibold uppercase text-slate-500">5B. Space Complexity</div>
            <div className="text-lg font-mono font-semibold text-emerald-600 dark:text-emerald-400">{formatAnalysisText(a.spaceComplexity) || "—"}</div>
            <p className="text-xs text-slate-600 dark:text-slate-400">{formatAnalysisText(a.spaceComplexityExplanation)}</p>
          </div>
        </section>
      )}

      {/* SECTION 6 & 7: EDGE CASES, MISTAKES & IMPROVEMENTS */}
      {a && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5 space-y-2">
            <h2 className="text-sm font-semibold uppercase tracking-wider text-slate-500">6. Edge Cases</h2>
            <p className="text-sm whitespace-pre-line text-slate-700 dark:text-slate-300">{formatAnalysisText(a.edgeCases) || "—"}</p>
          </section>
          <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5 space-y-2">
            <h2 className="text-sm font-semibold uppercase tracking-wider text-slate-500">7. Common Mistakes & Improvements</h2>
            <p className="text-sm whitespace-pre-line text-slate-700 dark:text-slate-300">{formatAnalysisText(a.commonMistakes) || "—"}</p>
            {(a.isOptimal !== undefined && a.isOptimal !== null || a.optimizedApproach) && (() => {
              const isOptimalSolution =
                a.isOptimal === true ||
                (a.isOptimal == null &&
                  /^(this (code|solution|approach) is )?(already )?optimal\.?$/i.test((a.optimizedApproach || "").trim()));

              if (isOptimalSolution) {
                return (
                  <div className="pt-3 border-t border-slate-200 dark:border-slate-800 flex items-center gap-2">
                    <span className="text-xs font-semibold uppercase tracking-wider text-slate-500">Optimization:</span>
                    <span className="inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border border-emerald-500/20">
                      Optimal
                    </span>
                  </div>
                );
              }

              if (!a.optimizedApproach) return null;

              return (
                <div className="pt-3 border-t border-slate-200 dark:border-slate-800 space-y-2">
                  <div className="text-xs font-semibold uppercase tracking-wider text-amber-600 dark:text-amber-400">
                    Optimal Approach
                  </div>
                  <div className="space-y-2 text-sm leading-relaxed text-slate-700 dark:text-slate-300">
                    {parseSteps(a.optimizedApproach).map((item, idx) => {
                      const numMatch = item.match(/^(\(\d+\)|\d+\.)\s*(.*)$/);
                      const marker = numMatch ? numMatch[1] : null;
                      const body = numMatch ? numMatch[2] : item;
                      const labelMatch = body.match(/^([^:]{3,60}:)\s*(.*)$/);
                      return (
                        <div key={idx} className="flex gap-2">
                          {marker && (
                            <span className="font-mono text-xs font-semibold text-amber-600 dark:text-amber-400 pt-0.5 shrink-0 min-w-[1.75rem]">
                              {marker}
                            </span>
                          )}
                          <span>
                            {labelMatch ? (
                              <>
                                <strong className="font-semibold text-slate-900 dark:text-slate-100">{labelMatch[1]}</strong>{" "}
                                {labelMatch[2]}
                              </>
                            ) : (
                              body
                            )}
                          </span>
                        </div>
                      );
                    })}
                  </div>
                </div>
              );
            })()}
          </section>
        </div>
      )}

      {/* SECTION 8: RELATED QUESTIONS */}
      <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5 space-y-3">
        <h2 className="text-sm font-semibold uppercase tracking-wider text-slate-500">8. Related Questions</h2>
        {problem.relatedProblems.length === 0 ? (
          <p className="text-xs text-slate-500">No related imported problems detected for this pattern yet.</p>
        ) : (
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
            {problem.relatedProblems.map((rp) => (
              <Link
                key={rp.id}
                href={`/problems/${rp.id}`}
                className="p-3 rounded-md border border-slate-200 dark:border-slate-800 hover:border-blue-500/50 flex items-center justify-between text-xs"
              >
                <span className="font-medium">{rp.leetcodeId ? `${rp.leetcodeId}. ` : ""}{rp.title}</span>
                <span className="text-slate-500">{rp.timeComplexity || rp.difficulty}</span>
              </Link>
            ))}
          </div>
        )}
      </section>

      {/* SECTION 9: PERSONAL NOTES */}
      <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5 space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="text-sm font-semibold uppercase tracking-wider text-slate-500">9. Personal Notes</h2>
          <button
            onClick={handleSaveNotes}
            disabled={savingNotes}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded bg-blue-600 hover:bg-blue-700 text-white text-xs font-medium"
          >
            <Save className="w-3.5 h-3.5" />
            {savingNotes ? "Saving..." : "Save Notes"}
          </button>
        </div>
        <textarea
          rows={4}
          value={notes}
          onChange={(e) => setNotes(e.target.value)}
          placeholder="Add your own reminders, tricky invariants, or interview follow-ups..."
          className="w-full p-3 rounded-md border border-slate-300 dark:border-slate-700 bg-transparent text-sm"
        />
      </section>

      {/* SECTION 10: REVISION STATUS */}
      <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-4 sm:p-5 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-1">
          <h2 className="text-sm font-semibold uppercase tracking-wider text-slate-500">10. Revision Status & Spaced Repetition</h2>
          <span className="text-xs text-slate-500">
            Revisions: {problem.revisionCount} {problem.nextRevisionAt ? `• Next due: ${new Date(problem.nextRevisionAt).toLocaleDateString()}` : ""}
          </span>
        </div>
        <div className="flex flex-wrap gap-2">
          {["NOT_REVISED", "NEED_REVISION", "UNDERSTOOD", "DIFFICULT", "MASTERED"].map((status) => (
            <button
              key={status}
              onClick={() => handleRevisionUpdate({ revisionStatus: status })}
              className={`px-3 py-1.5 rounded-md text-xs font-medium border transition-colors ${
                problem.revisionStatus === status
                  ? "bg-blue-600 border-blue-600 text-white"
                  : "border-slate-300 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800"
              }`}
            >
              {status.replace("_", " ")}
            </button>
          ))}
        </div>
      </section>
    </div>
  );
}
