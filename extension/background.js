const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

let cancelRequested = false;

async function updateSyncState(patch) {
  const prev = (await chrome.storage.local.get("syncState")).syncState || {};
  const next = { ...prev, ...patch, updatedAt: Date.now() };
  await chrome.storage.local.set({ syncState: next });
  return next;
}

async function getCsrfToken() {
  const cookie = await chrome.cookies.get({ url: "https://leetcode.com", name: "csrftoken" });
  return cookie ? cookie.value : "";
}

async function lcGraphQL(query, variables, csrf) {
  for (let attempt = 1; attempt <= 4; attempt++) {
    const res = await fetch("https://leetcode.com/graphql", {
      method: "POST",
      credentials: "include",
      headers: {
        "Content-Type": "application/json",
        "x-csrftoken": csrf,
        "Referer": "https://leetcode.com"
      },
      body: JSON.stringify({ query, variables })
    });
    if (res.status === 429 || res.status >= 500) {
      await sleep(1500 * attempt);
      continue;
    }
    if (!res.ok) {
      throw new Error(`LeetCode GraphQL HTTP ${res.status}`);
    }
    const json = await res.json();
    if (json.errors && !json.data) {
      throw new Error(json.errors.map((e) => e.message).join("; "));
    }
    return json;
  }
  throw new Error("LeetCode GraphQL rate-limited or unavailable after retries.");
}

const USER_STATUS_QUERY = `
query globalData {
  userStatus {
    isSignedIn
    username
  }
}`;

const SOLVED_PROBLEMS_QUERY = `
query problemsetQuestionList($categorySlug: String, $limit: Int, $skip: Int, $filters: QuestionListFilterInput) {
  problemsetQuestionList: questionList(
    categorySlug: $categorySlug
    limit: $limit
    skip: $skip
    filters: $filters
  ) {
    total: totalNum
    questions: data {
      questionFrontendId
      title
      titleSlug
      difficulty
      topicTags { name }
    }
  }
}`;

const SUBMISSIONS_QUERY = `
query submissionList($offset: Int!, $limit: Int!, $lastKey: String) {
  submissionList(offset: $offset, limit: $limit, lastKey: $lastKey) {
    lastKey
    hasNext
    submissions {
      id
      title
      titleSlug
      statusDisplay
      lang
      runtime
      memory
      timestamp
    }
  }
}`;

const QUESTION_SUBMISSIONS_QUERY = `
query submissionList($questionSlug: String!, $offset: Int!, $limit: Int!) {
  questionSubmissionList(questionSlug: $questionSlug, offset: $offset, limit: $limit) {
    hasNext
    submissions {
      id
      title
      titleSlug
      statusDisplay
      lang
      runtime
      memory
      timestamp
    }
  }
}`;

const DETAILS_QUERY = `
query submissionDetails($submissionId: Int!) {
  submissionDetails(submissionId: $submissionId) {
    code
    runtime
    memory
    lang { name }
    question {
      questionFrontendId
      title
      titleSlug
      difficulty
      topicTags { name }
    }
  }
}`;

async function vaultFetch(vaultUrl, vaultToken, path, options = {}) {
  const headers = { ...(options.headers || {}) };
  if (vaultToken) headers["X-Vault-Token"] = vaultToken;
  if (options.body && !headers["Content-Type"]) {
    headers["Content-Type"] = "application/json";
  }
  const res = await fetch(`${vaultUrl}${path}`, { ...options, headers });
  if (!res.ok) {
    const txt = await res.text();
    throw new Error(`DSA Vault (${res.status}): ${txt}`);
  }
  return res.json();
}

async function runFullSync({ vaultUrl, vaultToken, langMode, downloadOnly }) {
  cancelRequested = false;
  await updateSyncState({
    running: true,
    stage: "STAGE_A",
    message: "Checking LeetCode login session...",
    problemsDiscovered: 0,
    submissionsDiscovered: 0,
    codesExtracted: 0,
    error: null
  });

  try {
    const csrf = await getCsrfToken();
    if (!csrf) {
      throw new Error("No LeetCode csrftoken found. Please log in to leetcode.com in Chrome first.");
    }

    // STAGE A: Verify signed-in user
    const userRes = await lcGraphQL(USER_STATUS_QUERY, {}, csrf);
    const userStatus = userRes?.data?.userStatus;
    if (!userStatus || !userStatus.isSignedIn) {
      throw new Error("You are not signed in to leetcode.com. Please sign in and retry.");
    }
    const lcUsername = userStatus.username;

    // STAGE B: Complete solved-problem discovery
    await updateSyncState({ stage: "STAGE_B", message: `Discovering all solved problems for @${lcUsername}...` });
    const solvedProblems = [];
    let skip = 0;
    const pageLimit = 50;
    let totalSolved = 0;

    while (true) {
      if (cancelRequested) throw new Error("Sync cancelled by user.");
      const qData = await lcGraphQL(
        SOLVED_PROBLEMS_QUERY,
        { categorySlug: "", skip, limit: pageLimit, filters: { status: "AC" } },
        csrf
      );
      const list = qData?.data?.problemsetQuestionList;
      if (!list) break;
      totalSolved = list.total || totalSolved;
      const batch = list.questions || [];
      for (const q of batch) {
        solvedProblems.push({
          leetcodeId: q.questionFrontendId ? Number(q.questionFrontendId) : null,
          title: q.title,
          titleSlug: q.titleSlug,
          url: `https://leetcode.com/problems/${q.titleSlug}/`,
          difficulty: q.difficulty || "UNKNOWN",
          topicTags: (q.topicTags || []).map((t) => t.name)
        });
      }
      await updateSyncState({
        problemsDiscovered: solvedProblems.length,
        message: `Stage B: Discovered ${solvedProblems.length}/${totalSolved || solvedProblems.length} solved problems...`
      });
      if (batch.length < pageLimit || solvedProblems.length >= totalSolved) break;
      skip += pageLimit;
      await sleep(300);
    }

    let importJobId = null;
    if (!downloadOnly && solvedProblems.length > 0) {
      for (let i = 0; i < solvedProblems.length; i += 50) {
        const job = await vaultFetch(vaultUrl, vaultToken, "/api/v1/import/extension-problems", {
          method: "POST",
          body: JSON.stringify({
            username: lcUsername,
            importJobId,
            profileTotalSolved: totalSolved || solvedProblems.length,
            problems: solvedProblems.slice(i, i + 50)
          })
        });
        importJobId = job.id;
      }
    }

    // Fetch already-extracted submission IDs to avoid redundant requests
    let existingIds = new Set();
    if (!downloadOnly) {
      try {
        const existingRes = await vaultFetch(vaultUrl, vaultToken, "/api/v1/import/existing-submission-ids");
        existingIds = new Set(existingRes.submissionIds || []);
      } catch {
        // Continue without skip cache if unavailable
      }
    }

    // STAGE C: Authenticated historical submission discovery
    await updateSyncState({ stage: "STAGE_C", message: "Scanning historical submission list..." });
    const acceptedMap = new Map();
    let offset = 0;
    let lastKey = null;
    let hasNext = true;

    while (hasNext) {
      if (cancelRequested) throw new Error("Sync cancelled by user.");
      const sData = await lcGraphQL(SUBMISSIONS_QUERY, { offset, limit: 20, lastKey }, csrf);
      const subList = sData?.data?.submissionList;
      if (!subList) break;

      for (const s of subList.submissions || []) {
        if (s.statusDisplay === "Accepted") {
          if (langMode === "java_only" && s.lang !== "java") continue;
          acceptedMap.set(String(s.id), s);
        }
      }
      hasNext = Boolean(subList.hasNext);
      lastKey = subList.lastKey || null;
      offset += 20;
      await updateSyncState({
        submissionsDiscovered: acceptedMap.size,
        message: `Stage C: Found ${acceptedMap.size} accepted submissions...`
      });
      await sleep(350);
    }

    // Per-problem fallback if global submissionList missed older solved problems
    const slugsWithSubmissions = new Set(Array.from(acceptedMap.values()).map((s) => s.titleSlug));
    const missingSlugs = solvedProblems.map((p) => p.titleSlug).filter((slug) => !slugsWithSubmissions.has(slug));
    for (let i = 0; i < missingSlugs.length; i++) {
      if (cancelRequested) throw new Error("Sync cancelled by user.");
      const slug = missingSlugs[i];
      try {
        const qSubs = await lcGraphQL(QUESTION_SUBMISSIONS_QUERY, { questionSlug: slug, offset: 0, limit: 20 }, csrf);
        for (const s of qSubs?.data?.questionSubmissionList?.submissions || []) {
          if (s.statusDisplay === "Accepted") {
            if (langMode === "java_only" && s.lang !== "java") continue;
            acceptedMap.set(String(s.id), { ...s, titleSlug: slug });
          }
        }
      } catch {
        // continue with remaining slugs
      }
      await sleep(250);
    }

    // Prioritize Java first, then other languages
    const allAccepted = Array.from(acceptedMap.values()).sort((a, b) => {
      if (a.lang === "java" && b.lang !== "java") return -1;
      if (a.lang !== "java" && b.lang === "java") return 1;
      return Number(b.timestamp || 0) - Number(a.timestamp || 0);
    });

    const toExtract = allAccepted.filter((s) => !existingIds.has(String(s.id)));

    // STAGE D: Source-code extraction
    await updateSyncState({
      stage: "STAGE_D",
      submissionsDiscovered: allAccepted.length,
      message: `Stage D: Extracting source code for ${toExtract.length} submissions (${existingIds.size} already cached)...`
    });

    const problemMetaMap = new Map(solvedProblems.map((p) => [p.titleSlug, p]));
    const extractedBatch = [];
    let totalExtracted = 0;

    for (let i = 0; i < toExtract.length; i++) {
      if (cancelRequested) throw new Error("Sync cancelled by user.");
      const s = toExtract[i];
      try {
        const det = await lcGraphQL(DETAILS_QUERY, { submissionId: Number(s.id) }, csrf);
        const d = det?.data?.submissionDetails;
        if (d && d.code) {
          const meta = problemMetaMap.get(s.titleSlug);
          extractedBatch.push({
            leetcodeId: d.question?.questionFrontendId ? Number(d.question.questionFrontendId) : (meta?.leetcodeId || null),
            title: d.question?.title || s.title || meta?.title || s.titleSlug,
            titleSlug: d.question?.titleSlug || s.titleSlug,
            url: `https://leetcode.com/problems/${s.titleSlug}/`,
            difficulty: d.question?.difficulty || meta?.difficulty || "UNKNOWN",
            leetcodeSubmissionId: String(s.id),
            language: d.lang?.name || s.lang || "java",
            status: "Accepted",
            runtime: d.runtime || s.runtime || null,
            memory: d.memory || s.memory || null,
            sourceCode: d.code,
            submittedAtEpochSeconds: Number(s.timestamp) || null,
            topicTags: (d.question?.topicTags || []).map((t) => t.name)
          });
          totalExtracted++;
        }
      } catch (e) {
        console.warn("Failed to extract submission", s.id, e);
      }

      await updateSyncState({
        codesExtracted: totalExtracted,
        message: `Stage D: Extracted ${totalExtracted}/${toExtract.length} (${s.title || s.titleSlug})...`
      });

      // STAGE E: Incremental batch upload every 15 submissions
      if (!downloadOnly && extractedBatch.length >= 15) {
        const chunk = extractedBatch.splice(0, 15);
        const job = await vaultFetch(vaultUrl, vaultToken, "/api/v1/import/extension-batch", {
          method: "POST",
          body: JSON.stringify({
            username: lcUsername,
            importJobId,
            finalBatch: false,
            totalSubmissionsDiscovered: allAccepted.length,
            submissions: chunk
          })
        });
        importJobId = job.id;
      }

      await sleep(320);
    }

    if (downloadOnly) {
      await chrome.storage.local.set({ lastBackup: { username: lcUsername, submissions: extractedBatch } });
      await updateSyncState({
        running: false,
        stage: "COMPLETED",
        message: `Prepared JSON backup with ${extractedBatch.length} submissions.`
      });
      return;
    }

    if (extractedBatch.length > 0 || importJobId) {
      const payloadSubs = extractedBatch.length > 0 ? extractedBatch : [];
      if (payloadSubs.length > 0) {
        const job = await vaultFetch(vaultUrl, vaultToken, "/api/v1/import/extension-batch", {
          method: "POST",
          body: JSON.stringify({
            username: lcUsername,
            importJobId,
            finalBatch: true,
            totalSubmissionsDiscovered: allAccepted.length,
            submissions: payloadSubs
          })
        });
        importJobId = job.id;
      }
    }

    await updateSyncState({
      running: false,
      stage: "COMPLETED",
      message: `Sync complete for @${lcUsername}: ${solvedProblems.length} solved problems, ${allAccepted.length} accepted submissions, ${totalExtracted} new source codes extracted.`
    });
  } catch (err) {
    await updateSyncState({
      running: false,
      stage: "FAILED",
      error: err.message,
      message: `Error: ${err.message}`
    });
  }
}

async function extractLatestSubmission({ vaultUrl, vaultToken }) {
  await updateSyncState({
    running: true,
    stage: "LATEST_EXTRACT",
    message: "Fetching latest accepted submission from LeetCode...",
    latestResult: null,
    error: null
  });

  try {
    const csrf = await getCsrfToken();
    if (!csrf) {
      throw new Error("No LeetCode csrftoken found. Please sign in to leetcode.com in Chrome.");
    }

    const userRes = await lcGraphQL(USER_STATUS_QUERY, {}, csrf);
    const userStatus = userRes?.data?.userStatus;
    if (!userStatus || !userStatus.isSignedIn) {
      throw new Error("You are not signed in to leetcode.com. Please sign in and retry.");
    }
    const lcUsername = userStatus.username;

    // Fetch ONLY the first page (no historical pagination)
    const sData = await lcGraphQL(SUBMISSIONS_QUERY, { offset: 0, limit: 20, lastKey: null }, csrf);
    const recent = sData?.data?.submissionList?.submissions || [];
    const accepted = recent.filter((s) => s.statusDisplay === "Accepted");
    if (accepted.length === 0) {
      throw new Error("No recent accepted submissions found in your LeetCode history.");
    }

    // Prioritize Java if the latest accepted submissions include Java; otherwise take the very latest accepted submission
    const latestJava = accepted.find((s) => s.lang === "java");
    const target = latestJava || accepted[0];

    const det = await lcGraphQL(DETAILS_QUERY, { submissionId: Number(target.id) }, csrf);
    const d = det?.data?.submissionDetails;
    if (!d || !d.code) {
      throw new Error(`Could not retrieve source code for submission ${target.id} (${target.title}).`);
    }

    const payload = {
      username: lcUsername,
      analyzeWithAi: false,
      submission: {
        leetcodeId: d.question?.questionFrontendId ? Number(d.question.questionFrontendId) : null,
        title: d.question?.title || target.title,
        titleSlug: d.question?.titleSlug || target.titleSlug,
        url: `https://leetcode.com/problems/${target.titleSlug}/`,
        difficulty: d.question?.difficulty || "UNKNOWN",
        leetcodeSubmissionId: String(target.id),
        language: d.lang?.name || target.lang || "java",
        status: "Accepted",
        runtime: d.runtime || target.runtime || null,
        memory: d.memory || target.memory || null,
        sourceCode: d.code,
        submittedAtEpochSeconds: Number(target.timestamp) || null,
        topicTags: (d.question?.topicTags || []).map((t) => t.name)
      }
    };

    const result = await vaultFetch(vaultUrl, vaultToken, "/api/v1/import/latest-submission", {
      method: "POST",
      body: JSON.stringify(payload)
    });

    await updateSyncState({
      running: false,
      stage: "COMPLETED",
      latestResult: result,
      message: `${result.message} (${result.title})`
    });
  } catch (err) {
    await updateSyncState({
      running: false,
      stage: "FAILED",
      error: err.message,
      message: `Error: ${err.message}`
    });
  }
}

chrome.runtime.onMessage.addListener((msg, _sender, sendResponse) => {
  if (msg.type === "START_SYNC") {
    runFullSync(msg.payload);
    sendResponse({ started: true });
  } else if (msg.type === "EXTRACT_LATEST_SUBMISSION") {
    extractLatestSubmission(msg.payload);
    sendResponse({ started: true });
  } else if (msg.type === "CANCEL_SYNC") {
    cancelRequested = true;
    sendResponse({ cancelling: true });
  }
  return true;
});
