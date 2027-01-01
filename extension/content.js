// Bridge between DSA Vault web app (/import) and the extension background service worker.
window.postMessage({ type: "DSA_VAULT_EXTENSION_READY", version: "1.2.0" }, "*");

window.addEventListener("message", (event) => {
  if (event.source !== window || !event.data) return;

  if (event.data.type === "DSA_VAULT_PING_EXTENSION") {
    window.postMessage({ type: "DSA_VAULT_EXTENSION_READY", version: "1.2.0" }, "*");
  }

  if (event.data.type === "DSA_VAULT_REQUEST_SYNC") {
    const payload = event.data.payload || {};
    chrome.runtime.sendMessage({
      type: "START_SYNC",
      payload: {
        vaultUrl: (payload.vaultUrl || "http://localhost:8080").replace(/\/+$/, ""),
        vaultToken: payload.vaultToken || "",
        langMode: payload.langMode || "java_priority",
        downloadOnly: false
      }
    });
  }

  if (event.data.type === "DSA_VAULT_EXTRACT_LATEST") {
    const payload = event.data.payload || {};
    chrome.runtime.sendMessage({
      type: "EXTRACT_LATEST_SUBMISSION",
      payload: {
        vaultUrl: (payload.vaultUrl || "http://localhost:8080").replace(/\/+$/, ""),
        vaultToken: payload.vaultToken || ""
      }
    });
  }

  if (event.data.type === "DSA_VAULT_CANCEL_SYNC") {
    chrome.runtime.sendMessage({ type: "CANCEL_SYNC" });
  }
});

chrome.storage.onChanged.addListener((changes) => {
  if (changes.syncState?.newValue) {
    window.postMessage(
      { type: "DSA_VAULT_SYNC_PROGRESS", state: changes.syncState.newValue },
      "*"
    );
  }
});
