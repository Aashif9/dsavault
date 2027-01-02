export interface FriendlyError {
  title: string;
  detail: string;
  tone: "amber" | "slate" | "rose";
}

export function formatFriendlyError(raw?: string | null): FriendlyError {
  const msg = (raw || "").trim();
  const lower = msg.toLowerCase();

  if (!msg) {
    return {
      title: "Something went wrong",
      detail: "Please try again in a moment.",
      tone: "slate",
    };
  }

  if (lower.includes("stopped by user")) {
    return {
      title: "Analysis stopped",
      detail: "You stopped this AI analysis. Click Regenerate AI whenever you are ready to run it again.",
      tone: "slate",
    };
  }

  if (lower.includes("503") || lower.includes("unavailable") || lower.includes("high demand")) {
    return {
      title: "AI service is temporarily busy",
      detail: "Google Gemini is experiencing high demand right now. Wait a few seconds and try again, or switch models in Settings.",
      tone: "amber",
    };
  }

  if (lower.includes("429") || lower.includes("quota") || lower.includes("rate limit") || lower.includes("too many requests")) {
    return {
      title: "AI rate limit reached",
      detail: "Your Gemini API quota or per-minute limit was reached. Wait a moment and try again, or check your API key in Settings.",
      tone: "amber",
    };
  }

  if (lower.includes("gemini_api_key") || lower.includes("401") || lower.includes("api key")) {
    return {
      title: "Gemini API key needed",
      detail: "Add or update a valid Gemini API key in Settings to generate AI explanations.",
      tone: "amber",
    };
  }

  if (lower.includes("cannot reach dsa vault backend") || lower.includes("failed to fetch")) {
    return {
      title: "Server unavailable",
      detail: "Could not connect to the DSA Vault backend. Please make sure the server is running and try again.",
      tone: "slate",
    };
  }

  if (lower.includes("authentication required")) {
    return {
      title: "Session expired",
      detail: "Please sign in again to continue.",
      tone: "slate",
    };
  }

  // Strip noisy JSON blobs, HTTP headers, and long technical prefixes
  let clean = msg
    .replace(/Gemini API failed after \d+ attempts:\s*/gi, "")
    .replace(/Gemini API error\s*\([^)]*\):\s*/gi, "")
    .replace(/\{[\s\S]*\}/g, "")
    .replace(/\s+/g, " ")
    .trim();

  if (!clean || clean.length < 6) {
    clean = "The request could not be completed right now. Please try again.";
  } else if (clean.length > 140) {
    clean = clean.slice(0, 137).trimEnd() + "...";
  }

  return {
    title: "Unable to complete request",
    detail: clean,
    tone: "rose",
  };
}
