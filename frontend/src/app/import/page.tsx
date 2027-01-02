"use client";

import React, { useEffect, useRef, useState } from "react";
import { Bookmark, Check, Copy, Play } from "lucide-react";
import { getOrCreateVaultToken } from "@/lib/api";

/**
 * Configure the demonstration video URL here (e.g., "/demo/import-walkthrough.mp4"
 * placed in frontend/public/demo/, or an external MP4/WebM/embed URL).
 * Leave empty ("") to show the video placeholder.
 */
const DEMO_VIDEO_URL: string = "/demo/import-walkthrough.mp4";

function buildDirectSyncBookmarklet(apiBase: string, vaultToken: string): string {
  const cleanBase = apiBase.replace(/\/+$/, "").replace(/'/g, "");
  const cleanTok = vaultToken.replace(/'/g, "");
  const script = `(async()=>{const p=document.createElement('div');p.id='dsav-sync-panel';p.style.cssText='position:fixed;bottom:16px;right:16px;z-index:2147483647;background:#0f172a;color:#f8fafc;padding:14px 16px;border-radius:10px;border:1px solid #334155;font:12px/1.45 -apple-system,BlinkMacSystemFont,sans-serif;box-shadow:0 8px 24px rgba(0,0,0,.45);width:400px';const hdr=document.createElement('div');hdr.style.cssText='display:flex;justify-content:space-between;align-items:center;font-weight:700;margin-bottom:6px';hdr.innerHTML='<span>DSA Vault Sync</span>';const cls=document.createElement('button');cls.textContent='×';cls.style.cssText='background:none;border:none;color:#94a3b8;font-size:16px;cursor:pointer;padding:0 4px';cls.onclick=()=>p.remove();hdr.appendChild(cls);const msg=document.createElement('div');msg.style.cssText='color:#e2e8f0;margin-bottom:6px;font-weight:600';msg.textContent='DSA Vault Sync started';const cnt=document.createElement('div');cnt.style.cssText='color:#94a3b8;font-size:11px;margin-bottom:8px';const logBox=document.createElement('div');logBox.style.cssText='background:#020617;border:1px solid #1e293b;border-radius:6px;padding:8px;max-height:160px;overflow-y:auto;font:11px/1.4 monospace;color:#cbd5e1';p.appendChild(hdr);p.appendChild(msg);p.appendChild(cnt);p.appendChild(logBox);const old=document.getElementById('dsav-sync-panel');if(old)old.remove();(document.body||document.documentElement).appendChild(p);let pr=0,sb=0,jv=0,sk=0,cd=0,st='INIT';const addLog=(line)=>{const d=document.createElement('div');d.textContent=line;logBox.appendChild(d);logBox.scrollTop=logBox.scrollHeight;};const show=(t,isErr)=>{msg.textContent=t;msg.style.color=isErr?'#f87171':'#e2e8f0';cnt.textContent='Stage: '+st+' | Problems: '+pr+' | Accepted: '+sb+' (Java: '+jv+') | Cached: '+sk+' | New Codes: '+cd;};show('DSA Vault Sync started');try{if(!location.hostname.includes('leetcode.com')){throw new Error('Open leetcode.com while signed in, then click this bookmarklet.');}const BASE='${cleanBase}';const TOK='${cleanTok}';const c=document.cookie.match(/csrftoken=([^;]+)/)?.[1]||'';const gql=async(op,q,v)=>{const r=await fetch('https://leetcode.com/graphql',{method:'POST',credentials:'include',headers:{'Content-Type':'application/json','x-csrftoken':c,'Referer':'https://leetcode.com'},body:JSON.stringify({query:q,variables:v})});addLog('GQL '+op+' -> HTTP '+r.status);if(!r.ok)throw new Error('LeetCode '+op+' HTTP '+r.status);const j=await r.json();if(j.errors){const em=j.errors.map(e=>e.message).join('; ');addLog('GQL Errors ('+op+'): '+em);if(!j.data)throw new Error(em);}return j;};const vpost=async(ep,body)=>{const h={'Content-Type':'application/json'};if(TOK)h['X-Vault-Token']=TOK;const r=await fetch(BASE+ep,{method:'POST',headers:h,body:JSON.stringify(body)});const txt=await r.text();addLog('POST '+ep+' -> HTTP '+r.status+' ('+txt.slice(0,80)+')');if(r.status===401)throw new Error('Sync token missing or expired (HTTP 401). Re-drag or re-copy "DSA Vault Sync" from DSA Vault -> Import.');if(!r.ok)throw new Error('Backend '+ep+' HTTP '+r.status+': '+txt.slice(0,140));return JSON.parse(txt);};st='STAGE_A';show('Verifying LeetCode session...');const u=await gql('userStatus','query{userStatus{isSignedIn username}}',{});if(!u?.data?.userStatus?.isSignedIn)throw new Error('Not signed in to leetcode.com.');const uname=u.data.userStatus.username;addLog('Signed in as @'+uname);st='STAGE_B';show('Discovering solved problems...');const probs=[];let skip=0,tot=0;while(true){const q=await gql('questionList','query($c:String,$l:Int,$s:Int,$f:QuestionListFilterInput){problemsetQuestionList:questionList(categorySlug:$c,limit:$l,skip:$s,filters:$f){total:totalNum questions:data{questionFrontendId title titleSlug difficulty topicTags{name}}}}',{c:'',s:skip,l:50,f:{status:'AC'}});const ql=q?.data?.problemsetQuestionList;if(!ql)break;tot=ql.total||tot;const arr=ql.questions||[];for(const x of arr)probs.push({leetcodeId:x.questionFrontendId?+x.questionFrontendId:null,title:x.title,titleSlug:x.titleSlug,difficulty:x.difficulty||'UNKNOWN',topicTags:(x.topicTags||[]).map(t=>t.name)});pr=probs.length;show('Discovered '+pr+'/'+(tot||pr)+' problems...');if(arr.length<50||probs.length>=tot)break;skip+=50;await new Promise(r=>setTimeout(r,250));}let jobId=null;for(let i=0;i<probs.length;i+=50){const j=await vpost('/api/v1/import/extension-problems',{username:uname,importJobId:jobId,profileTotalSolved:tot||probs.length,problems:probs.slice(i,i+50)});jobId=j.id;}let ex=new Set();try{const h={};if(TOK)h['X-Vault-Token']=TOK;const er=await fetch(BASE+'/api/v1/import/existing-submission-ids',{headers:h});addLog('GET existing-submission-ids -> HTTP '+er.status);if(er.ok){const ej=await er.json();ex=new Set(ej.submissionIds||[]);addLog('Already cached in DB: '+ex.size+' submissions');}}catch(ce){addLog('Cache check failed: '+ce.message);}st='STAGE_C';show('Scanning historical submissions...');const acc=new Map();let off=0,lk=null,hn=true;while(hn){const d=await gql('submissionList','query($o:Int!,$l:Int!,$k:String){submissionList(offset:$o,limit:$l,lastKey:$k){lastKey hasNext submissions{id title titleSlug statusDisplay lang runtime memory timestamp}}}',{o:off,l:20,k:lk});const s=d?.data?.submissionList;if(!s)break;for(const x of s.submissions||[]){if(x.statusDisplay==='Accepted')acc.set(String(x.id),x);}sb=acc.size;jv=Array.from(acc.values()).filter(x=>x.lang==='java').length;show('Found '+sb+' accepted (Java: '+jv+')...');hn=!!s.hasNext;lk=s.lastKey;off+=20;await new Promise(r=>setTimeout(r,300));}const allAcc=Array.from(acc.values());const list=allAcc.filter(x=>!ex.has(String(x.id))).sort((a,b)=>(a.lang==='java'?-1:1)-(b.lang==='java'?-1:1));sk=allAcc.length-list.length;addLog('Accepted='+allAcc.length+', Cached='+sk+', ToExtract='+list.length);st='STAGE_D';const batch=[];for(let i=0;i<list.length;i++){const x=list[i];show('Extracting '+x.id+' ('+x.title+' ['+x.lang+'])...');const d=await gql('submissionDetails('+x.id+')','query($id:Int!){submissionDetails(submissionId:$id){code runtime memory lang{name} question{questionFrontendId title titleSlug difficulty topicTags{name}}}}',{id:+x.id});const det=d?.data?.submissionDetails;const len=det?.code?det.code.length:0;addLog('Sub #'+x.id+' ['+x.lang+'] code='+Boolean(len)+' len='+len);if(det?.code){batch.push({leetcodeId:det.question?.questionFrontendId?+det.question.questionFrontendId:null,title:det.question?.title||x.title,titleSlug:det.question?.titleSlug||x.titleSlug,difficulty:det.question?.difficulty||'UNKNOWN',leetcodeSubmissionId:String(x.id),language:det.lang?.name||x.lang,status:'Accepted',runtime:det.runtime||x.runtime,memory:det.memory||x.memory,sourceCode:det.code,submittedAtEpochSeconds:+x.timestamp||null,topicTags:(det.question?.topicTags||[]).map(t=>t.name)});cd++;}if(batch.length>=15){st='STAGE_E';show('Uploading batch...');const j=await vpost('/api/v1/import/extension-batch',{username:uname,importJobId:jobId,finalBatch:false,totalSubmissionsDiscovered:allAcc.length,totalAcceptedSubmissions:allAcc.length,totalJavaSubmissions:jv,skippedExistingCount:sk,submissions:batch.splice(0,15)});jobId=j.id;st='STAGE_D';}await new Promise(r=>setTimeout(r,300));}st='STAGE_E';show('Finalizing import...');await vpost('/api/v1/import/extension-batch',{username:uname,importJobId:jobId,finalBatch:true,totalSubmissionsDiscovered:allAcc.length,totalAcceptedSubmissions:allAcc.length,totalJavaSubmissions:jv,skippedExistingCount:sk,submissions:batch});st='COMPLETED';show('Sync complete! '+pr+' problems, '+sb+' accepted ('+jv+' Java), '+cd+' new codes, '+sk+' already in DB.');}catch(e){st='FAILED';addLog('FATAL: '+(e?.message||e));show('Error: '+(e?.message||e),true);}})();`;
  return `javascript:${encodeURIComponent(script)}`;
}

function isEmbedUrl(url: string): boolean {
  return /youtube\.com\/embed\/|player\.vimeo\.com\/|loom\.com\/embed\//i.test(url);
}

export default function ImportPage() {
  const [vaultToken, setVaultToken] = useState("");
  const [copiedBm, setCopiedBm] = useState(false);
  const bookmarkletRef = useRef<HTMLAnchorElement | null>(null);
  const videoRef = useRef<HTMLVideoElement | null>(null);

  useEffect(() => {
    getOrCreateVaultToken().then(setVaultToken).catch(() => { });
  }, []);

  const apiBase = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";
  const bookmarkletHref = buildDirectSyncBookmarklet(apiBase, vaultToken);

  // Set javascript: href via DOM ref so React 19 does not block/neutralize it
  useEffect(() => {
    if (bookmarkletRef.current) {
      bookmarkletRef.current.setAttribute("href", bookmarkletHref);
    }
  }, [bookmarkletHref]);

  const handleCopyBookmarklet = () => {
    navigator.clipboard.writeText(bookmarkletHref);
    setCopiedBm(true);
    setTimeout(() => setCopiedBm(false), 2000);
  };

  const videoUrl = DEMO_VIDEO_URL.trim();

  return (
    <div className="max-w-3xl space-y-8">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight">Import LeetCode Solutions</h1>
        <p className="text-sm text-slate-500 dark:text-slate-400 mt-1">
          Import your LeetCode problems and historical accepted Java solutions into DSA Vault.
        </p>
      </div>

      {/* DSA Vault Sync Bookmarklet */}
      <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-4 sm:p-6 space-y-4">
        <div className="space-y-1">
          <h2 className="text-base font-semibold">DSA Vault Sync Bookmarklet</h2>
          <p className="text-sm text-slate-500 dark:text-slate-400">
            Drag this button to your browser&apos;s bookmarks bar, open LeetCode while signed in, and click it to start importing.
          </p>
        </div>

        <div className="flex flex-col sm:flex-row sm:flex-wrap items-stretch sm:items-center gap-3">
          <a
            ref={bookmarkletRef}
            href="#drag-to-bookmarks"
            draggable
            onClick={(e) => {
              e.preventDefault();
              alert("Drag this button to your browser Bookmarks Bar (Ctrl+Shift+B), then open leetcode.com and click it there.");
            }}
            className="inline-flex items-center justify-center gap-2 px-4 py-2.5 rounded-md bg-blue-600 hover:bg-blue-700 text-white text-sm font-medium shadow-sm cursor-grab active:cursor-grabbing select-none transition-colors"
            title="Drag this button to your Bookmarks Bar, open leetcode.com, and click it"
          >
            <Bookmark className="w-4 h-4 shrink-0" />
            DSA Vault Sync
          </a>

          <button
            type="button"
            onClick={handleCopyBookmarklet}
            className="inline-flex items-center justify-center gap-2 px-3.5 py-2.5 rounded-md border border-slate-300 dark:border-slate-700 text-sm font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors"
          >
            {copiedBm ? (
              <>
                <Check className="w-4 h-4 text-emerald-500" />
                Copied
              </>
            ) : (
              <>
                <Copy className="w-4 h-4" />
                Copy Bookmarklet
              </>
            )}
          </button>
        </div>
      </section>

      {/* Demonstration Video */}
      <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/60 p-4 sm:p-6 space-y-3">
        <h2 className="text-base font-semibold">How to Import</h2>

        <div className="relative aspect-video w-full overflow-hidden rounded-lg border border-slate-200 dark:border-slate-800 bg-slate-100 dark:bg-slate-950">
          {videoUrl ? (
            isEmbedUrl(videoUrl) ? (
              <iframe
                src={videoUrl}
                title="DSA Vault Sync Demonstration"
                className="w-full h-full border-0"
                allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
                allowFullScreen
              />
            ) : (
              <video
                ref={videoRef}
                src={videoUrl}
                autoPlay
                loop
                muted
                playsInline
                preload="auto"
                onLoadedMetadata={(e) => {
                  e.currentTarget.playbackRate = 1.5;
                }}
                onPlay={(e) => {
                  e.currentTarget.playbackRate = 1.5;
                }}
                className="w-full h-full object-contain bg-black"
              />
            )
          ) : (
            <div className="w-full h-full flex flex-col items-center justify-center gap-3 p-6 text-center bg-gradient-to-br from-slate-100 via-slate-50 to-slate-200/70 dark:from-slate-900 dark:via-slate-950 dark:to-slate-900">
              <div className="w-14 h-14 rounded-full bg-blue-600/90 text-white flex items-center justify-center shadow-lg">
                <Play className="w-6 h-6 fill-current ml-0.5" />
              </div>
              <div className="space-y-1 max-w-md">
                <p className="text-sm font-medium text-slate-800 dark:text-slate-200">
                  Demonstration Video Placeholder
                </p>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Shows signing in to LeetCode, dragging DSA Vault Sync to the bookmarks bar, and clicking it on LeetCode to start importing.
                </p>
              </div>
            </div>
          )}
        </div>
      </section>
    </div>
  );
}
