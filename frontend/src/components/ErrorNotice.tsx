"use client";

import React from "react";
import { AlertCircle, Clock, Info, RefreshCw } from "lucide-react";
import { formatFriendlyError } from "@/lib/formatError";

interface ErrorNoticeProps {
  message?: string | null;
  title?: string;
  onRetry?: () => void;
  retryLabel?: string;
}

export function ErrorNotice({ message, title, onRetry, retryLabel = "Try again" }: ErrorNoticeProps) {
  const formatted = formatFriendlyError(message);
  const displayTitle = title || formatted.title;

  const toneStyles =
    formatted.tone === "amber"
      ? "border-amber-200 dark:border-amber-800/60 bg-amber-50/70 dark:bg-amber-950/20 text-amber-900 dark:text-amber-200"
      : formatted.tone === "slate"
        ? "border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-900/60 text-slate-800 dark:text-slate-200"
        : "border-rose-200 dark:border-rose-900/50 bg-rose-50/60 dark:bg-rose-950/20 text-rose-900 dark:text-rose-200";

  const Icon = formatted.tone === "amber" ? Clock : formatted.tone === "slate" ? Info : AlertCircle;

  return (
    <div className={`rounded-lg border p-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 ${toneStyles}`}>
      <div className="flex items-start gap-3">
        <Icon className="w-4 h-4 mt-0.5 shrink-0 opacity-80" />
        <div className="space-y-0.5 text-xs">
          <p className="font-semibold text-sm">{displayTitle}</p>
          <p className="opacity-85 leading-relaxed">{formatted.detail}</p>
        </div>
      </div>
      {onRetry && (
        <button
          type="button"
          onClick={onRetry}
          className="inline-flex items-center justify-center gap-1.5 px-3 py-1.5 rounded-md border border-current/20 bg-white/70 dark:bg-slate-900/60 text-xs font-medium hover:bg-white dark:hover:bg-slate-900 shrink-0"
        >
          <RefreshCw className="w-3.5 h-3.5" />
          {retryLabel}
        </button>
      )}
    </div>
  );
}
