"use client";

import React, { useEffect, useRef, useState } from "react";
import { DownloadCloud, RefreshCw, AlertCircle, CheckCircle2, Globe, Bookmark, ShieldCheck } from "lucide-react";
import { apiFetch, getOrCreateVaultToken, rotateVaultToken } from "@/lib/api";
import { ImportJob } from "@/lib/types";
import { LatestSubmissionCard } from "@/components/LatestSubmissionCard";

function stageBadgeColor(status?: string) {
  switch (status) {
    case "COMPLETED":
      return "bg-emerald-500/15 text-emerald-600 dark:text-emerald-400 border-emerald-500/30";
    case "RUNNING":
      return "bg-blue-500/15 text-blue-600 dark:text-blue-400 border-blue-500/30";
    case "INCOMPLETE":
    case "PENDING_EXTENSION":
      return "bg-amber-500/15 text-amber-600 dark:text-amber-400 border-amber-500/30";
    case "FAILED":
      return "bg-red-500/15 text-red-600 dark:text-red-400 border-red-500/30";
    default:
      return "bg-slate-500/10 text-slate-500 border-slate-500/20";
  }
}

function buildDirectSyncBookmarklet(apiBase: string, vaultToken: string): string {
  const cleanBase = apiBase.replace(/\/+$/, "").replace(/'/g, "");
  const cleanTok = vaultToken.replace(/'/g, "");
  const script = `(async()=>{const p=document.createElement('div');p.id='dsav-sync-panel';p.style.cssText='position:fixed;bottom:16px;right:16px;z-index:2147483647;background:#0f172a;color:#f8fafc;padding:14px 16px;border-radius:10px;border:1px solid #334155;font:12px/1.45 -apple-system,BlinkMacSystemFont,sans-serif;box-shadow:0 8px 24px rgba(0,0,0,.45);width:400px';const hdr=document.createElement('div');hdr.style.cssText='display:flex;justify-content:space-between;align-items:center;font-weight:700;margin-bottom:6px';hdr.innerHTML='<span>DSA Vault Sync</span>';const cls=document.createElement('button');cls.textContent='×';cls.style.cssText='background:none;border:none;color:#94a3b8;font-size:16px;cursor:pointer;padding:0 4px';cls.onclick=()=>p.remove();hdr.appendChild(cls);const msg=document.createElement('div');msg.style.cssText='color:#e2e8f0;margin-bottom:6px;font-weight:600';msg.textContent='DSA Vault Sync started';const cnt=document.createElement('div');cnt.style.cssText='color:#94a3b8;font-size:11px;margin-bottom:8px';const logBox=document.createElement('div');logBox.style.cssText='background:#020617;border:1px solid #1e293b;border-radius:6px;padding:8px;max-height:160px;overflow-y:auto;font:11px/1.4 monospace;color:#cbd5e1';p.appendChild(hdr);p.appendChild(msg);p.appendChild(cnt);p.appendChild(logBox);const old=document.getElementById('dsav-sync-panel');if(old)old.remove();(document.body||document.documentElement).appendChild(p);let pr=0,sb=0,jv=0,sk=0,cd=0,st='INIT';const addLog=(line)=>{const d=document.createElement('div');d.textContent=line;logBox.appendChild(d);logBox.scrollTop=logBox.scrollHeight;};const show=(t,isErr)=>{msg.textContent=t;msg.style.color=isErr?'#f87171':'#e2e8f0';cnt.textContent='Stage: '+st+' | Problems: '+pr+' | Accepted: '+sb+' (Java: '+jv+') | Cached: '+sk+' | New Codes: '+cd;};show('DSA Vault Sync started');try{if(!location.hostname.includes('leetcode.com')){throw new Error('Open leetcode.com while signed in, then click this bookmarklet.');}const BASE='${cleanBase}';const TOK='${cleanTok}';const c=document.cookie.match(/csrftoken=([^;]+)/)?.[1]||'';const gql=async(op,q,v)=>{const r=await fetch('https://leetcode.com/graphql',{method:'POST',credentials:'include',headers:{'Content-Type':'application/json','x-csrftoken':c,'Referer':'https://leetcode.com'},body:JSON.stringify({query:q,variables:v})});addLog('GQL '+op+' -> HTTP '+r.status);if(!r.ok)throw new Error('LeetCode '+op+' HTTP '+r.status);const j=await r.json();if(j.errors){const em=j.errors.map(e=>e.message).join('; ');addLog('GQL Errors ('+op+'): '+em);if(!j.data)throw new Error(em);}return j;};const vpost=async(ep,body)=>{const h={'Content-Type':'application/json'};if(TOK)h['X-Vault-Token']=TOK;const r=await fetch(BASE+ep,{method:'POST',headers:h,body:JSON.stringify(body)});const txt=await r.text();addLog('POST '+ep+' -> HTTP '+r.status+' ('+txt.slice(0,80)+')');if(r.status===401)throw new Error('Sync token missing or expired (HTTP 401). Re-drag or re-copy "DSA Vault Sync" from DSA Vault -> Import.');if(!r.ok)throw new Error('Backend '+ep+' HTTP '+r.status+': '+txt.slice(0,140));return JSON.parse(txt);};st='STAGE_A';show('Verifying LeetCode session...');const u=await gql('userStatus','query{userStatus{isSignedIn username}}',{});if(!u?.data?.userStatus?.isSignedIn)throw new Error('Not signed in to leetcode.com.');const uname=u.data.userStatus.username;addLog('Signed in as @'+uname);st='STAGE_B';show('Discovering solved problems...');const probs=[];let skip=0,tot=0;while(true){const q=await gql('questionList','query($c:String,$l:Int,$s:Int,$f:QuestionListFilterInput){problemsetQuestionList:questionList(categorySlug:$c,limit:$l,skip:$s,filters:$f){total:totalNum questions:data{questionFrontendId title titleSlug difficulty topicTags{name}}}}',{c:'',s:skip,l:50,f:{status:'AC'}});const ql=q?.data?.problemsetQuestionList;if(!ql)break;tot=ql.total||tot;const arr=ql.questions||[];for(const x of arr)probs.push({leetcodeId:x.questionFrontendId?+x.questionFrontendId:null,title:x.title,titleSlug:x.titleSlug,difficulty:x.difficulty||'UNKNOWN',topicTags:(x.topicTags||[]).map(t=>t.name)});pr=probs.length;show('Discovered '+pr+'/'+(tot||pr)+' problems...');if(arr.length<50||probs.length>=tot)break;skip+=50;await new Promise(r=>setTimeout(r,250));}let jobId=null;for(let i=0;i<probs.length;i+=50){const j=await vpost('/api/v1/import/extension-problems',{username:uname,importJobId:jobId,profileTotalSolved:tot||probs.length,problems:probs.slice(i,i+50)});jobId=j.id;}let ex=new Set();try{const h={};if(TOK)h['X-Vault-Token']=TOK;const er=await fetch(BASE+'/api/v1/import/existing-submission-ids',{headers:h});addLog('GET existing-submission-ids -> HTTP '+er.status);if(er.ok){const ej=await er.json();ex=new Set(ej.submissionIds||[]);addLog('Already cached in DB: '+ex.size+' submissions');}}catch(ce){addLog('Cache check failed: '+ce.message);}st='STAGE_C';show('Scanning historical submissions...');const acc=new Map();let off=0,lk=null,hn=true;while(hn){const d=await gql('submissionList','query($o:Int!,$l:Int!,$k:String){submissionList(offset:$o,limit:$l,lastKey:$k){lastKey hasNext submissions{id title titleSlug statusDisplay lang runtime memory timestamp}}}',{o:off,l:20,k:lk});const s=d?.data?.submissionList;if(!s)break;for(const x of s.submissions||[]){if(x.statusDisplay==='Accepted')acc.set(String(x.id),x);}sb=acc.size;jv=Array.from(acc.values()).filter(x=>x.lang==='java').length;show('Found '+sb+' accepted (Java: '+jv+')...');hn=!!s.hasNext;lk=s.lastKey;off+=20;await new Promise(r=>setTimeout(r,300));}const allAcc=Array.from(acc.values());const list=allAcc.filter(x=>!ex.has(String(x.id))).sort((a,b)=>(a.lang==='java'?-1:1)-(b.lang==='java'?-1:1));sk=allAcc.length-list.length;addLog('Accepted='+allAcc.length+', Cached='+sk+', ToExtract='+list.length);st='STAGE_D';const batch=[];for(let i=0;i<list.length;i++){const x=list[i];show('Extracting '+x.id+' ('+x.title+' ['+x.lang+'])...');const d=await gql('submissionDetails('+x.id+')','query($id:Int!){submissionDetails(submissionId:$id){code runtime memory lang{name} question{questionFrontendId title titleSlug difficulty topicTags{name}}}}',{id:+x.id});const det=d?.data?.submissionDetails;const len=det?.code?det.code.length:0;addLog('Sub #'+x.id+' ['+x.lang+'] code='+Boolean(len)+' len='+len);if(det?.code){batch.push({leetcodeId:det.question?.questionFrontendId?+det.question.questionFrontendId:null,title:det.question?.title||x.title,titleSlug:det.question?.titleSlug||x.titleSlug,difficulty:det.question?.difficulty||'UNKNOWN',leetcodeSubmissionId:String(x.id),language:det.lang?.name||x.lang,status:'Accepted',runtime:det.runtime||x.runtime,memory:det.memory||x.memory,sourceCode:det.code,submittedAtEpochSeconds:+x.timestamp||null,topicTags:(det.question?.topicTags||[]).map(t=>t.name)});cd++;}if(batch.length>=15){st='STAGE_E';show('Uploading batch...');const j=await vpost('/api/v1/import/extension-batch',{username:uname,importJobId:jobId,finalBatch:false,totalSubmissionsDiscovered:allAcc.length,totalAcceptedSubmissions:allAcc.length,totalJavaSubmissions:jv,skippedExistingCount:sk,submissions:batch.splice(0,15)});jobId=j.id;st='STAGE_D';}await new Promise(r=>setTimeout(r,300));}st='STAGE_E';show('Finalizing import...');await vpost('/api/v1/import/extension-batch',{username:uname,importJobId:jobId,finalBatch:true,totalSubmissionsDiscovered:allAcc.length,totalAcceptedSubmissions:allAcc.length,totalJavaSubmissions:jv,skippedExistingCount:sk,submissions:batch});st='COMPLETED';show('Sync complete! '+pr+' problems, '+sb+' accepted ('+jv+' Java), '+cd+' new codes, '+sk+' already in DB.');}catch(e){st='FAILED';addLog('FATAL: '+(e?.message||e));show('Error: '+(e?.message||e),true);}})();`;
  return `javascript:${encodeURIComponent(script)}`;
}

export default function ImportPage() {
  const [usernameOrUrl, setUsernameOrUrl] = useState("");
  const [activeJob, setActiveJob] = useState<ImportJob | null>(null);
  const [history, setHistory] = useState<ImportJob[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [extensionReady, setExtensionReady] = useState(false);
  const [vaultToken, setVaultToken] = useState("");
  const [copiedBm, setCopiedBm] = useState(false);
  const bookmarkletRef = useRef<HTMLAnchorElement | null>(null);
  const [extProgress, setExtProgress] = useState<{
    running?: boolean;
    stage?: string;
    message?: string;
    problemsDiscovered?: number;
    submissionsDiscovered?: number;
    codesExtracted?: number;
    error?: string | null;
  } | null>(null);

  const loadHistory = async () => {
    try {
      const jobs = await apiFetch<ImportJob[]>("/api/v1/import/jobs");
      setHistory(jobs);
      if (!activeJob && jobs.length > 0) setActiveJob(jobs[0]);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Failed to load import history");
    }
  };

  useEffect(() => {
    loadHistory();
    getOrCreateVaultToken().then(setVaultToken).catch(() => {});

    const onMessage = (event: MessageEvent) => {
      if (event.source !== window || !event.data) return;
      if (event.data.type === "DSA_VAULT_EXTENSION_READY") {
        setExtensionReady(true);
      }
      if (event.data.type === "DSA_VAULT_SYNC_PROGRESS") {
        setExtProgress(event.data.state);
        if (event.data.state && !event.data.state.running) {
          loadHistory();
        }
      }
    };
    window.addEventListener("message", onMessage);
    window.postMessage({ type: "DSA_VAULT_PING_EXTENSION" }, "*");
    return () => window.removeEventListener("message", onMessage);
  }, []);

  useEffect(() => {
    if (!activeJob || (activeJob.status !== "RUNNING" && activeJob.pendingAnalyses === 0)) return;
    const timer = setInterval(async () => {
      try {
        const updated = await apiFetch<ImportJob>(`/api/v1/import/jobs/${activeJob.id}`);
        setActiveJob(updated);
      } catch {
        // ignore transient poll error
      }
    }, 3000);
    return () => clearInterval(timer);
  }, [activeJob]);

  const triggerExtensionSync = () => {
    const apiBase = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";
  const bookmarkletHref = buildDirectSyncBookmarklet(apiBase, vaultToken);

  // Set javascript: href via DOM ref so React 19 does not block/neutralize it
  useEffect(() => {
    if (bookmarkletRef.current) {
      bookmarkletRef.current.setAttribute("href", bookmarkletHref);
    }
  }, [bookmarkletHref]);
    window.postMessage(
      {
        type: "DSA_VAULT_REQUEST_SYNC",
        payload: { vaultUrl: apiBase, vaultToken, langMode: "java_priority" },
      },
      "*"
    );
  };

  const handleProfileImport = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setLoading(true);
    try {
      const job = await apiFetch<ImportJob>("/api/v1/import/profile", {
        method: "POST",
        body: JSON.stringify({ usernameOrUrl }),
      });
      setActiveJob(job);
      await loadHistory();
      if (extensionReady) {
        triggerExtensionSync();
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : "Profile import failed");
    } finally {
      setLoading(false);
    }
  };

  const handleRetry = async (jobId: string) => {
    try {
      const updated = await apiFetch<ImportJob>(`/api/v1/import/jobs/${jobId}/retry`, { method: "POST" });
      setActiveJob(updated);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Retry failed");
    }
  };

  const prepareBookmarkletToken = async () => {
    try {
      const tok = await rotateVaultToken();
      setVaultToken(tok);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Failed to prepare sync token");
    }
  };

  const isPartialCount =
    activeJob &&
    activeJob.profileTotalSolved > 0 &&
    activeJob.problemsImported < activeJob.profileTotalSolved;

  const apiBase = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";
  const bookmarkletHref = buildDirectSyncBookmarklet(apiBase, vaultToken);

  // Set javascript: href via DOM ref so React 19 does not block/neutralize it
  useEffect(() => {
    if (bookmarkletRef.current) {
      bookmarkletRef.current.setAttribute("href", bookmarkletHref);
    }
  }, [bookmarkletHref]);

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight">Import LeetCode Profile &amp; Solutions</h1>
        <p className="text-sm text-slate-500 mt-1">
          Verify your public profile, connect your authenticated LeetCode browser session for full historical Java source code, or upload an export file.
        </p>
      </div>

      {error && (
        <div className="p-4 rounded-lg border border-red-500/30 bg-red-500/10 text-sm text-red-500 flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          {error}
        </div>
      )}

      <LatestSubmissionCard onSynced={loadHistory} />

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* Step 1: Public Profile Import */}
        <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-6 space-y-4">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <DownloadCloud className="w-5 h-5 text-blue-500" />
              <h2 className="text-base font-semibold">1. Public Profile Import (Stage A)</h2>
            </div>
            <span className="text-[11px] px-2 py-0.5 rounded bg-slate-100 dark:bg-slate-800 text-slate-500">
              Public Stats Only
            </span>
          </div>
          <p className="text-xs text-slate-500 leading-relaxed">
            Verifies your LeetCode username, retrieves total solved counts, and discovers up to ~20 recent public submissions. (Public endpoints do not expose private historical source code.)
          </p>
          <form onSubmit={handleProfileImport} className="flex gap-2">
            <input
              type="text"
              required
              value={usernameOrUrl}
              onChange={(e) => setUsernameOrUrl(e.target.value)}
              placeholder="https://leetcode.com/u/HYGywBxlEf/"
              className="flex-1 px-3 py-2 rounded-md border border-slate-300 dark:border-slate-700 bg-transparent text-sm"
            />
            <button
              type="submit"
              disabled={loading}
              className="px-4 py-2 rounded-md bg-blue-600 hover:bg-blue-700 text-white text-sm font-medium disabled:opacity-50"
            >
              {loading ? "Verifying..." : "Import Profile"}
            </button>
          </form>
        </div>

        {/* Step 2: Authenticated Full Historical Import */}
        <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-6 space-y-4">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <ShieldCheck className="w-5 h-5 text-emerald-500" />
              <h2 className="text-base font-semibold">2. Authenticated Full Import (Stages B–E)</h2>
            </div>
            <span
              className={`px-2 py-0.5 rounded-full text-[11px] font-medium ${
                extensionReady
                  ? "bg-emerald-500/15 text-emerald-600 dark:text-emerald-400"
                  : "bg-slate-100 dark:bg-slate-800 text-slate-500"
              }`}
            >
              {extensionReady ? "Extension Connected ✓" : "Bookmarklet / Extension"}
            </span>
          </div>
          <p className="text-xs text-slate-500 leading-relaxed">
            Extracts all solved problems, historical accepted submissions, and Java source codes directly inside your browser. Your <code>LEETCODE_SESSION</code> cookie never leaves your browser.
          </p>
          <div className="flex flex-wrap items-center gap-2">
            {extensionReady && (
              <button
                type="button"
                onClick={triggerExtensionSync}
                disabled={Boolean(extProgress?.running)}
                className="px-3.5 py-2 rounded-md bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-medium disabled:opacity-50"
              >
                {extProgress?.running ? "Syncing..." : "Auto-Sync Full History"}
              </button>
            )}
            <a
              ref={bookmarkletRef}
              href="#drag-to-bookmarks"
              onClick={(e) => {
                e.preventDefault();
                alert("Drag this button to your Chrome Bookmarks Bar (Ctrl+Shift+B), then open leetcode.com and click it there.");
              }}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-md border border-blue-500/40 bg-blue-500/10 text-blue-600 dark:text-blue-400 text-xs font-medium cursor-grab"
              title="Drag this button to your Bookmarks Bar, open leetcode.com, and click it"
            >
              <Bookmark className="w-3.5 h-3.5" />
              DSA Vault Sync (Drag to Bookmarks)
            </a>
            <button
              type="button"
              onClick={() => {
                navigator.clipboard.writeText(bookmarkletHref);
                setCopiedBm(true);
                setTimeout(() => setCopiedBm(false), 2000);
              }}
              className="px-3 py-2 rounded-md border border-slate-300 dark:border-slate-700 text-xs hover:bg-slate-100 dark:hover:bg-slate-800"
            >
              {copiedBm ? "Copied URL ✓" : "Copy Bookmarklet URL"}
            </button>
            <button
              type="button"
              onClick={prepareBookmarkletToken}
              className="px-3 py-2 rounded-md border border-slate-300 dark:border-slate-700 text-xs hover:bg-slate-100 dark:hover:bg-slate-800"
            >
              {vaultToken ? "Sync Token Ready ✓ (Rotate)" : "Attach Auth Token"}
            </button>
          </div>
          {extProgress && (
            <div className="p-3 rounded-md bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 text-xs space-y-1">
              <div className="font-medium">
                Browser Sync ({extProgress.stage || "IDLE"}): {extProgress.message}
              </div>
              <div className="text-slate-500">
                Problems: {extProgress.problemsDiscovered ?? 0} • Accepted: {extProgress.submissionsDiscovered ?? 0} • Codes Extracted: {extProgress.codesExtracted ?? 0}
              </div>
            </div>
          )}
        </div>
      </div>

      {/* Live Staged Import Progress */}
      {activeJob && (
        <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-6 space-y-5">
          <div className="flex items-center justify-between">
            <div>
              <h2 className="text-base font-semibold">Live Staged Import Progress</h2>
              {isPartialCount && (
                <p className="text-xs text-amber-500 mt-0.5">
                  Public import only: {activeJob.problemsImported} of {activeJob.profileTotalSolved} solved problems imported. Use Authenticated Full Import above to extract all problems and Java source codes.
                </p>
              )}
            </div>
            <div className="flex items-center gap-2">
              {(activeJob.analysesFailed > 0 || activeJob.pendingAnalyses > 0) && (
                <button
                  onClick={() => handleRetry(activeJob.id)}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md border border-slate-300 dark:border-slate-700 text-xs font-medium hover:bg-slate-100 dark:hover:bg-slate-800"
                >
                  <RefreshCw className="w-3.5 h-3.5" /> Retry Failed / Resume AI
                </button>
              )}
              <span className={`px-2.5 py-1 rounded-full text-xs font-medium border ${stageBadgeColor(activeJob.status)}`}>
                {activeJob.status}
              </span>
            </div>
          </div>

          {activeJob.stages && (
            <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-2 text-xs">
              {[
                { label: "Stage A: Profile", status: activeJob.stages.stageA },
                { label: "Stage B: All Problems", status: activeJob.stages.stageB },
                { label: "Stage C: Submissions", status: activeJob.stages.stageC },
                { label: "Stage D: Source Code", status: activeJob.stages.stageD },
                { label: "Stage E: DB Persist", status: activeJob.stages.stageE },
                { label: "Stage F: AI Analysis", status: activeJob.stages.stageF },
              ].map((st) => (
                <div key={st.label} className={`p-2.5 rounded-md border ${stageBadgeColor(st.status)}`}>
                  <div className="font-medium truncate">{st.label}</div>
                  <div className="text-[11px] mt-0.5 opacity-90">{st.status}</div>
                </div>
              ))}
            </div>
          )}

          <div className="grid grid-cols-2 sm:grid-cols-5 gap-3 text-center">
            <div className="p-3 rounded-md bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
              <div className="text-sm font-semibold flex items-center justify-center gap-1">
                {activeJob.profileVerified && <CheckCircle2 className="w-4 h-4 text-emerald-500" />}
                {activeJob.profileVerified ? `${activeJob.profileTotalSolved} Solved` : "Pending"}
              </div>
              <div className="text-[11px] text-slate-500 mt-1">Profile Verified</div>
            </div>
            <div className="p-3 rounded-md bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
              <div className="text-lg font-semibold tabular-nums">
                {activeJob.problemsImported}
                {activeJob.profileTotalSolved > 0 ? ` / ${activeJob.profileTotalSolved}` : ""}
              </div>
              <div className="text-[11px] text-slate-500">Problems Imported</div>
            </div>
            <div className="p-3 rounded-md bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
              <div className="text-lg font-semibold tabular-nums">{activeJob.submissionsDiscovered}</div>
              <div className="text-[11px] text-slate-500">Historical Submissions</div>
            </div>
            <div className="p-3 rounded-md bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
              <div className="text-lg font-semibold tabular-nums">{activeJob.acceptedSubmissions}</div>
              <div className="text-[11px] text-slate-500">Accepted</div>
            </div>
            <div className="p-3 rounded-md bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
              <div className="text-lg font-semibold tabular-nums">{activeJob.javaSubmissions}</div>
              <div className="text-[11px] text-slate-500">Java Submissions</div>
            </div>
            <div className="p-3 rounded-md bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
              <div className="text-lg font-semibold tabular-nums">{activeJob.codesExtracted}</div>
              <div className="text-[11px] text-slate-500">Codes Extracted</div>
            </div>
            <div className="p-3 rounded-md bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
              <div className="text-lg font-semibold tabular-nums text-emerald-500">{activeJob.analysesCompleted}</div>
              <div className="text-[11px] text-slate-500">AI Completed</div>
            </div>
            <div className="p-3 rounded-md bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
              <div className="text-lg font-semibold tabular-nums text-red-500">{activeJob.analysesFailed}</div>
              <div className="text-[11px] text-slate-500">Failed Records</div>
            </div>
            <div className="p-3 rounded-md bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
              <div className="text-lg font-semibold tabular-nums text-amber-500">{activeJob.pendingAnalyses}</div>
              <div className="text-[11px] text-slate-500">Pending AI</div>
            </div>
          </div>

          {activeJob.errorMessage && (
            <div className="p-3 rounded-md bg-red-500/10 border border-red-500/30 text-xs text-red-600 dark:text-red-400">
              <strong>Failure Reason:</strong> {activeJob.errorMessage}
            </div>
          )}

          {activeJob.guidanceMessage && (
            <div className="p-3 rounded-md bg-amber-500/10 border border-amber-500/30 text-xs text-amber-700 dark:text-amber-300">
              {activeJob.guidanceMessage}
            </div>
          )}
        </div>
      )}

      {/* Import History */}
      <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 overflow-hidden">
        <div className="px-5 py-3.5 border-b border-slate-200 dark:border-slate-800 text-sm font-semibold">
          Import History
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-xs text-left">
            <thead className="bg-slate-50 dark:bg-slate-900 text-slate-500">
              <tr>
                <th className="px-4 py-2.5">Source</th>
                <th className="px-4 py-2.5">Username</th>
                <th className="px-4 py-2.5">Problems</th>
                <th className="px-4 py-2.5">Submissions</th>
                <th className="px-4 py-2.5">Java</th>
                <th className="px-4 py-2.5">Codes</th>
                <th className="px-4 py-2.5">Status</th>
                <th className="px-4 py-2.5">Started</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
              {history.map((h) => (
                <tr key={h.id} onClick={() => setActiveJob(h)} className="cursor-pointer hover:bg-slate-50 dark:hover:bg-slate-800/40">
                  <td className="px-4 py-2.5 font-medium">{h.sourceType}</td>
                  <td className="px-4 py-2.5">{h.leetcodeUsername || "—"}</td>
                  <td className="px-4 py-2.5 tabular-nums">{h.problemsImported}{h.profileTotalSolved > 0 ? ` / ${h.profileTotalSolved}` : ""}</td>
                  <td className="px-4 py-2.5 tabular-nums">{h.submissionsDiscovered}</td>
                  <td className="px-4 py-2.5 tabular-nums">{h.javaSubmissions}</td>
                  <td className="px-4 py-2.5 tabular-nums">{h.codesExtracted}</td>
                  <td className="px-4 py-2.5">{h.status}</td>
                  <td className="px-4 py-2.5 text-slate-500">{new Date(h.startedAt).toLocaleString()}</td>
                </tr>
              ))}
              {history.length === 0 && (
                <tr>
                  <td colSpan={8} className="px-4 py-6 text-center text-slate-500">No imports yet.</td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
