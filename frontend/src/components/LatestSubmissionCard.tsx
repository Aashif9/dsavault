"use client";

import React, { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { Zap, Sparkles, CheckCircle2, AlertCircle, Bookmark, RefreshCw } from "lucide-react";
import { apiFetch, getOrCreateVaultToken } from "@/lib/api";
import { LatestSubmissionResult } from "@/lib/types";

function buildLatestOnlyBookmarklet(apiBase: string, vaultToken: string): string {
  const cleanBase = apiBase.replace(/\/+$/, "").replace(/'/g, "");
  const cleanTok = vaultToken.replace(/'/g, "");
  const script = `(async()=>{const p=document.createElement('div');p.id='dsav-latest-panel';p.style.cssText='position:fixed;bottom:20px;right:20px;z-index:2147483647;background:#0f172a;color:#f8fafc;padding:12px 16px;border-radius:10px;border:1px solid #334155;font:12px/1.5 sans-serif;box-shadow:0 8px 24px rgba(0,0,0,.45);width:320px';const old=document.getElementById('dsav-latest-panel');if(old)old.remove();(document.body||document.documentElement).appendChild(p);p.textContent='DSA Vault: Extracting latest accepted submission...';try{if(!location.hostname.includes('leetcode.com'))throw new Error('Open leetcode.com while signed in.');const TOK='${cleanTok}';const c=document.cookie.match(/csrftoken=([^;]+)/)?.[1]||'';const gql=async(q,v)=>{const r=await fetch('https://leetcode.com/graphql',{method:'POST',credentials:'include',headers:{'Content-Type':'application/json','x-csrftoken':c},body:JSON.stringify({query:q,variables:v})});if(!r.ok)throw new Error('LeetCode HTTP '+r.status);return r.json();};const u=await gql('query{userStatus{isSignedIn username}}',{});if(!u?.data?.userStatus?.isSignedIn)throw new Error('Not signed in to leetcode.com.');const s=await gql('query{submissionList(offset:0,limit:20){submissions{id title titleSlug statusDisplay lang runtime memory timestamp}}}',{});const acc=(s?.data?.submissionList?.submissions||[]).filter(x=>x.statusDisplay==='Accepted');if(!acc.length)throw new Error('No recent accepted submissions found.');const t=acc.find(x=>x.lang==='java')||acc[0];const d=await gql('query($id:Int!){submissionDetails(submissionId:$id){code runtime memory lang{name} question{questionFrontendId title titleSlug difficulty topicTags{name}}}}',{id:+t.id});const det=d?.data?.submissionDetails;if(!det?.code)throw new Error('Could not read source code.');const h={'Content-Type':'application/json'};if(TOK)h['X-Vault-Token']=TOK;const r=await fetch('${cleanBase}/api/v1/import/latest-submission',{method:'POST',headers:h,body:JSON.stringify({username:u.data.userStatus.username,analyzeWithAi:false,submission:{leetcodeId:det.question?.questionFrontendId?+det.question.questionFrontendId:null,title:det.question?.title||t.title,titleSlug:det.question?.titleSlug||t.titleSlug,difficulty:det.question?.difficulty||'UNKNOWN',leetcodeSubmissionId:String(t.id),language:det.lang?.name||t.lang,status:'Accepted',runtime:det.runtime||t.runtime,memory:det.memory||t.memory,sourceCode:det.code,submittedAtEpochSeconds:+t.timestamp||null,topicTags:(det.question?.topicTags||[]).map(x=>x.name)}})});if(r.status===401)throw new Error('Sync token missing/expired (HTTP 401). Re-drag Latest Bookmarklet from DSA Vault.');if(!r.ok)throw new Error('Backend HTTP '+r.status);const res=await r.json();p.textContent='DSA Vault: '+res.message+' ('+res.title+')';}catch(e){p.style.color='#f87171';p.textContent='DSA Vault Error: '+(e?.message||e);}setTimeout(()=>p.remove(),7000);})();`;
  return `javascript:${encodeURIComponent(script)}`;
}

export function LatestSubmissionCard({ onSynced }: { onSynced?: () => void }) {
  const [latest, setLatest] = useState<LatestSubmissionResult | null>(null);
  const [extensionReady, setExtensionReady] = useState(false);
  const [extracting, setExtracting] = useState(false);
  const [analyzing, setAnalyzing] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [vaultToken, setVaultToken] = useState("");
  const bmRef = useRef<HTMLAnchorElement | null>(null);

  const apiBase = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";
  const bmHref = buildLatestOnlyBookmarklet(apiBase, vaultToken);

  const loadStatus = async () => {
    try {
      const res = await apiFetch<LatestSubmissionResult | undefined>("/api/v1/import/latest-submission/status");
      if (res) setLatest(res);
    } catch {
      // ignore if none yet
    }
  };

  useEffect(() => {
    if (bmRef.current) {
      bmRef.current.setAttribute("href", bmHref);
    }
  }, [bmHref]);

  useEffect(() => {
    loadStatus();
    getOrCreateVaultToken().then(setVaultToken).catch(() => {});

    const onMessage = (event: MessageEvent) => {
      if (event.source !== window || !event.data) return;
      if (event.data.type === "DSA_VAULT_EXTENSION_READY") {
        setExtensionReady(true);
      }
      if (event.data.type === "DSA_VAULT_SYNC_PROGRESS") {
        const st = event.data.state;
        if (!st) return;
        setExtracting(Boolean(st.running));
        if (st.error) {
          setError(st.error);
        }
        if (st.latestResult) {
          setError(null);
          setLatest(st.latestResult);
          onSynced?.();
        }
      }
    };
    window.addEventListener("message", onMessage);
    window.postMessage({ type: "DSA_VAULT_PING_EXTENSION" }, "*");
    return () => window.removeEventListener("message", onMessage);
  }, [bmHref]);

  const handleExtractLatest = () => {
    setError(null);
    if (!extensionReady) {
      setError("Extension not detected in this tab. Drag 'Extract Latest (Bookmarklet)' to your Bookmarks Bar and click it on leetcode.com, or reload the extension.");
      return;
    }
    setExtracting(true);
    window.postMessage(
      {
        type: "DSA_VAULT_EXTRACT_LATEST",
        payload: { vaultUrl: apiBase },
      },
      "*"
    );
  };

  const handleAnalyzeWithAi = async () => {
    if (!latest?.problemId) return;
    setAnalyzing(true);
    setError(null);
    try {
      await apiFetch(`/api/v1/problems/${latest.problemId}/analyze?force=false`, { method: "POST" });
      await loadStatus();
      onSynced?.();
    } catch (e) {
      setError(e instanceof Error ? e.message : "AI analysis failed");
    } finally {
      setAnalyzing(false);
    }
  };

  return (
    <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-5 space-y-4">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div>
          <div className="flex items-center gap-2">
            <Zap className="w-4 h-4 text-blue-600 dark:text-blue-400" />
            <h2 className="text-sm font-semibold">Extract Latest Submission</h2>
          </div>
          <p className="text-xs text-slate-500 mt-0.5">
            Fetches only your newest accepted submission without re-running the full historical import.
          </p>
        </div>
        <div className="flex flex-col sm:flex-row sm:flex-wrap items-stretch sm:items-center gap-2">
          <button
            type="button"
            onClick={handleExtractLatest}
            disabled={extracting}
            className="inline-flex items-center justify-center gap-1.5 px-3.5 py-2.5 sm:py-2 rounded-md bg-blue-600 hover:bg-blue-700 text-white text-xs font-medium disabled:opacity-50"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${extracting ? "animate-spin" : ""}`} />
            {extracting ? "Extracting..." : "Extract Latest Submission"}
          </button>
          <a
            ref={bmRef}
            href="#extract-latest"
            onClick={(e) => {
              e.preventDefault();
              if (!vaultToken) {
                alert("Still preparing your sync token—wait a second and drag again.");
                return;
              }
              alert("Drag this button to your Bookmarks Bar, open leetcode.com, and click it.");
            }}
            className={`inline-flex items-center justify-center gap-1.5 px-3 py-2.5 sm:py-2 rounded-md border border-slate-300 dark:border-slate-700 text-xs font-medium cursor-grab hover:bg-slate-100 dark:hover:bg-slate-800 ${!vaultToken ? "opacity-60" : ""}`}
          >
            <Bookmark className="w-3.5 h-3.5" />
            {vaultToken ? "Latest Bookmarklet" : "Preparing Bookmarklet..."}
          </a>
        </div>
      </div>

      {error && (
        <div className="p-3 rounded-md bg-red-500/10 border border-red-500/30 text-xs text-red-600 dark:text-red-400 flex items-center justify-between gap-2">
          <span className="flex items-center gap-1.5"><AlertCircle className="w-4 h-4 shrink-0" /> {error}</span>
          <button onClick={handleExtractLatest} className="underline shrink-0">Retry</button>
        </div>
      )}

      {latest && (
        <div className="grid grid-cols-1 md:grid-cols-4 gap-3 pt-2 border-t border-slate-200 dark:border-slate-800 text-xs">
          <div>
            <div className="text-slate-500">Last Synchronized</div>
            <Link href={`/problems/${latest.problemId}`} className="font-medium hover:text-blue-600 dark:hover:text-blue-400">
              {latest.leetcodeId ? `${latest.leetcodeId}. ` : ""}{latest.title}
            </Link>
            <div className="text-[11px] text-slate-500 uppercase mt-0.5">
              {latest.language} • {latest.leetcodeSubmissionId}
            </div>
          </div>
          <div>
            <div className="text-slate-500">Sync Time</div>
            <div className="font-medium mt-0.5">
              {latest.synchronizedAt ? new Date(latest.synchronizedAt).toLocaleString() : "—"}
            </div>
          </div>
          <div>
            <div className="text-slate-500">Status &amp; Source</div>
            <div className="font-medium mt-0.5 flex items-center gap-1">
              <CheckCircle2 className="w-3.5 h-3.5 text-emerald-500" />
              {latest.duplicateDetected ? "Already synchronized" : latest.status}
            </div>
            <div className="text-[11px] text-slate-500">
              Code: {latest.hasSourceCode ? "Available ✓" : "Missing"}
            </div>
          </div>
          <div className="flex items-center justify-start md:justify-end gap-2">
            <Link
              href={`/problems/${latest.problemId}`}
              className="px-2.5 py-1.5 rounded border border-slate-300 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800"
            >
              Save Code Only
            </Link>
            <button
              type="button"
              onClick={handleAnalyzeWithAi}
              disabled={analyzing || !latest.hasSourceCode || latest.analysisStatus === "COMPLETED"}
              className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded bg-emerald-600 hover:bg-emerald-700 text-white disabled:opacity-50"
            >
              <Sparkles className="w-3.5 h-3.5" />
              {analyzing ? "Analyzing..." : latest.analysisStatus === "COMPLETED" ? "Analyzed ✓" : "Analyse with AI"}
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
