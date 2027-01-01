const vaultUrlInput = document.getElementById("vaultUrl");
const vaultTokenInput = document.getElementById("vaultToken");
const langModeSelect = document.getElementById("langMode");
const latestBtn = document.getElementById("latestBtn");
const syncBtn = document.getElementById("syncBtn");
const cancelBtn = document.getElementById("cancelBtn");
const downloadBtn = document.getElementById("downloadBtn");
const statusBox = document.getElementById("status");
const stProblems = document.getElementById("stProblems");
const stSubs = document.getElementById("stSubs");
const stCodes = document.getElementById("stCodes");

chrome.storage.local.get(["vaultUrl", "vaultToken", "langMode", "syncState"], (res) => {
  vaultUrlInput.value = res.vaultUrl || "http://localhost:8080";
  vaultTokenInput.value = res.vaultToken || "";
  langModeSelect.value = res.langMode || "java_priority";
  if (res.syncState) renderState(res.syncState);
});

chrome.storage.onChanged.addListener((changes) => {
  if (changes.syncState?.newValue) {
    renderState(changes.syncState.newValue);
  }
});

function renderState(state) {
  stProblems.textContent = state.problemsDiscovered ?? 0;
  stSubs.textContent = state.submissionsDiscovered ?? 0;
  stCodes.textContent = state.codesExtracted ?? 0;
  statusBox.textContent = state.message || "Ready.";
  syncBtn.disabled = Boolean(state.running);
  if (latestBtn) latestBtn.disabled = Boolean(state.running);
  cancelBtn.style.display = state.running ? "block" : "none";
}

if (latestBtn) {
  latestBtn.addEventListener("click", () => {
    const vaultUrl = vaultUrlInput.value.trim().replace(/\/+$/, "");
    const vaultToken = vaultTokenInput.value.trim();
    if (!vaultUrl) {
      statusBox.textContent = "Please enter your DSA Vault Backend URL.";
      return;
    }
    chrome.storage.local.set({ vaultUrl, vaultToken });
    chrome.runtime.sendMessage({
      type: "EXTRACT_LATEST_SUBMISSION",
      payload: { vaultUrl, vaultToken }
    });
  });
}

syncBtn.addEventListener("click", () => {
  const vaultUrl = vaultUrlInput.value.trim().replace(/\/+$/, "");
  const vaultToken = vaultTokenInput.value.trim();
  const langMode = langModeSelect.value;

  if (!vaultUrl) {
    statusBox.textContent = "Please enter your DSA Vault Backend URL.";
    return;
  }

  chrome.storage.local.set({ vaultUrl, vaultToken, langMode });
  chrome.runtime.sendMessage({
    type: "START_SYNC",
    payload: { vaultUrl, vaultToken, langMode, downloadOnly: false }
  });
});

cancelBtn.addEventListener("click", () => {
  chrome.runtime.sendMessage({ type: "CANCEL_SYNC" });
});

downloadBtn.addEventListener("click", async () => {
  const { lastBackup } = await chrome.storage.local.get("lastBackup");
  if (lastBackup?.submissions?.length) {
    const blob = new Blob([JSON.stringify(lastBackup, null, 2)], { type: "application/json" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `leetcode-backup-${Date.now()}.json`;
    a.click();
    URL.revokeObjectURL(url);
    return;
  }
  const vaultUrl = vaultUrlInput.value.trim().replace(/\/+$/, "");
  const langMode = langModeSelect.value;
  chrome.runtime.sendMessage({
    type: "START_SYNC",
    payload: { vaultUrl, vaultToken: "", langMode, downloadOnly: true }
  });
});
