"use client";

import React, { useState } from "react";
import { Check, Copy } from "lucide-react";

const JAVA_KEYWORDS = new Set([
  "public", "private", "protected", "class", "interface", "extends", "implements",
  "static", "final", "void", "return", "if", "else", "for", "while", "do", "switch",
  "case", "default", "break", "continue", "new", "try", "catch", "finally", "throw",
  "throws", "import", "package", "this", "super", "null", "true", "false", "int",
  "long", "double", "float", "boolean", "char", "byte", "short", "var", "instanceof"
]);

function highlightJavaLine(line: string): React.ReactNode {
  const commentIdx = line.indexOf("//");
  const codePart = commentIdx >= 0 ? line.slice(0, commentIdx) : line;
  const commentPart = commentIdx >= 0 ? line.slice(commentIdx) : "";

  const tokens = codePart.split(/(\b[A-Za-z_][A-Za-z0-9_]*\b|"[^"]*"|\d+)/g);
  return (
    <>
      {tokens.map((tok, i) => {
        if (!tok) return null;
        if (tok.startsWith('"') && tok.endsWith('"')) {
          return <span key={i} className="text-emerald-600 dark:text-emerald-400">{tok}</span>;
        }
        if (/^\d+$/.test(tok)) {
          return <span key={i} className="text-amber-600 dark:text-amber-400">{tok}</span>;
        }
        if (JAVA_KEYWORDS.has(tok)) {
          return <span key={i} className="text-blue-600 dark:text-blue-400 font-medium">{tok}</span>;
        }
        if (/^[A-Z][A-Za-z0-9_]*$/.test(tok)) {
          return <span key={i} className="text-cyan-700 dark:text-cyan-300">{tok}</span>;
        }
        return <span key={i}>{tok}</span>;
      })}
      {commentPart && <span className="text-slate-400 dark:text-slate-500 italic">{commentPart}</span>}
    </>
  );
}

export function CodeViewer({ code, language = "java" }: { code: string | null; language?: string }) {
  const [copied, setCopied] = useState(false);

  if (!code) {
    return (
      <div className="rounded-lg border border-dashed border-slate-300 dark:border-slate-700 p-6 text-sm text-slate-500">
        No source code extracted for this submission yet. Use the Chrome Extension or Import page to extract code.
      </div>
    );
  }

  const lines = code.split("\n");

  const handleCopy = () => {
    navigator.clipboard.writeText(code);
    setCopied(true);
    setTimeout(() => setCopied(false), 1500);
  };

  return (
    <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950 overflow-hidden">
      <div className="flex items-center justify-between px-4 py-2 border-b border-slate-200 dark:border-slate-800 bg-slate-100/70 dark:bg-slate-900/70 text-xs text-slate-600 dark:text-slate-400">
        <span className="font-mono uppercase">{language}</span>
        <button
          onClick={handleCopy}
          className="inline-flex items-center gap-1.5 px-2 py-1 rounded hover:bg-slate-200 dark:hover:bg-slate-800 transition-colors"
        >
          {copied ? <Check className="w-3.5 h-3.5 text-emerald-500" /> : <Copy className="w-3.5 h-3.5" />}
          {copied ? "Copied" : "Copy"}
        </button>
      </div>
      <div className="overflow-x-auto p-3 sm:p-4 font-mono text-xs sm:text-[13px] leading-6">
        <table className="w-full border-collapse">
          <tbody>
            {lines.map((line, idx) => (
              <tr key={idx} className="hover:bg-slate-200/40 dark:hover:bg-slate-900/60">
                <td className="select-none pr-3 sm:pr-4 text-right text-slate-400 dark:text-slate-600 w-8 sm:w-10 align-top">
                  {idx + 1}
                </td>
                <td className="whitespace-pre text-slate-800 dark:text-slate-200">
                  {language.toLowerCase() === "java" ? highlightJavaLine(line) : line}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
