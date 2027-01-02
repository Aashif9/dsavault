"use client";

import React from "react";
import { Code2 } from "lucide-react";

export function AuthGateSplash({ message = "Verifying your session..." }: { message?: string }) {
  return (
    <div className="min-h-screen flex flex-col items-center justify-center bg-slate-50 dark:bg-slate-950 p-6">
      <div className="flex flex-col items-center gap-4 text-center">
        <div className="w-12 h-12 rounded-xl bg-blue-600/10 dark:bg-blue-500/15 border border-blue-600/20 flex items-center justify-center animate-pulse">
          <Code2 className="w-6 h-6 text-blue-600 dark:text-blue-400" />
        </div>
        <div className="space-y-1">
          <p className="text-sm font-semibold text-slate-900 dark:text-slate-100">DSA Vault</p>
          <p className="text-xs text-slate-500">{message}</p>
        </div>
        <div className="w-36 h-1 rounded-full bg-slate-200 dark:bg-slate-800 overflow-hidden">
          <div className="h-full w-1/2 rounded-full bg-blue-600 dark:bg-blue-400 animate-[pulse_1.2s_ease-in-out_infinite]" />
        </div>
      </div>
    </div>
  );
}

export function DashboardSkeleton() {
  return (
    <div className="space-y-8 animate-pulse">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div className="space-y-2">
          <div className="h-7 w-36 rounded-md bg-slate-200 dark:bg-slate-800" />
          <div className="h-4 w-64 rounded-md bg-slate-100 dark:bg-slate-800/70" />
        </div>
        <div className="h-9 w-44 rounded-md bg-slate-200 dark:bg-slate-800" />
      </div>

      <div className="h-28 rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-100/70 dark:bg-slate-900/50" />

      <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-4 gap-4">
        {Array.from({ length: 7 }).map((_, i) => (
          <div key={i} className="rounded-lg border border-slate-200 dark:border-slate-800 p-4 space-y-2.5 bg-white dark:bg-slate-900/60">
            <div className="h-3 w-24 rounded bg-slate-200 dark:bg-slate-800" />
            <div className="h-7 w-14 rounded bg-slate-200 dark:bg-slate-800" />
          </div>
        ))}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div className="lg:col-span-2 h-64 rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-100/60 dark:bg-slate-900/50" />
        <div className="h-64 rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-100/60 dark:bg-slate-900/50" />
      </div>
    </div>
  );
}

export function TableRowsSkeleton({ rows = 6 }: { rows?: number }) {
  return (
    <div className="p-4 space-y-3 animate-pulse">
      {Array.from({ length: rows }).map((_, i) => (
        <div key={i} className="flex items-center gap-4 py-2 border-b border-slate-100 dark:border-slate-800/60 last:border-0">
          <div className="h-4 w-4 rounded bg-slate-200 dark:bg-slate-800 shrink-0" />
          <div className="h-4 w-10 rounded bg-slate-200 dark:bg-slate-800 shrink-0" />
          <div className="h-4 flex-1 max-w-xs rounded bg-slate-200 dark:bg-slate-800" />
          <div className="h-4 w-16 rounded bg-slate-100 dark:bg-slate-800/70 hidden sm:block" />
          <div className="h-4 w-24 rounded bg-slate-100 dark:bg-slate-800/70 hidden md:block" />
          <div className="h-5 w-20 rounded-full bg-slate-200 dark:bg-slate-800 shrink-0" />
        </div>
      ))}
    </div>
  );
}

export function CardsSkeleton({ count = 6 }: { count?: number }) {
  return (
    <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4 animate-pulse">
      {Array.from({ length: count }).map((_, i) => (
        <div key={i} className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5 space-y-3">
          <div className="flex items-center justify-between">
            <div className="h-4 w-32 rounded bg-slate-200 dark:bg-slate-800" />
            <div className="h-5 w-8 rounded-full bg-slate-200 dark:bg-slate-800" />
          </div>
          <div className="h-3 w-full rounded bg-slate-100 dark:bg-slate-800/70" />
          <div className="h-3 w-2/3 rounded bg-slate-100 dark:bg-slate-800/70" />
        </div>
      ))}
    </div>
  );
}

export function AnalyticsSkeleton() {
  return (
    <div className="space-y-8 animate-pulse">
      <div className="space-y-2">
        <div className="h-7 w-48 rounded-md bg-slate-200 dark:bg-slate-800" />
        <div className="h-4 w-80 rounded-md bg-slate-100 dark:bg-slate-800/70" />
      </div>
      <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
        {Array.from({ length: 4 }).map((_, i) => (
          <div key={i} className="p-5 rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 space-y-2">
            <div className="h-7 w-16 rounded bg-slate-200 dark:bg-slate-800" />
            <div className="h-3 w-28 rounded bg-slate-100 dark:bg-slate-800/70" />
          </div>
        ))}
      </div>
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <div className="h-64 rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-100/60 dark:bg-slate-900/50" />
        <div className="h-64 rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-100/60 dark:bg-slate-900/50" />
      </div>
    </div>
  );
}
