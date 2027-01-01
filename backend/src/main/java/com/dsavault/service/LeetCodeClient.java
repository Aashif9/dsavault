package com.dsavault.service;

import com.dsavault.dto.ImportDto.ExtractedSubmissionDto;
import com.dsavault.dto.ImportDto.PublicProfileInfo;
import com.dsavault.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class LeetCodeClient {

    private static final Logger log = LoggerFactory.getLogger(LeetCodeClient.class);
    private static final Pattern PROFILE_URL_PATTERN =
            Pattern.compile("(?:https?://)?(?:www\\.)?leetcode\\.com/(?:u/)?([A-Za-z0-9_-]+)/?", Pattern.CASE_INSENSITIVE);

    private final RestClient restClient;
    private final String graphqlUrl;

    public LeetCodeClient(@Value("${app.leetcode.graphql-url}") String graphqlUrl) {
        this.graphqlUrl = graphqlUrl;
        this.restClient = RestClient.builder()
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader("Referer", "https://leetcode.com")
                .defaultHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) DSA-Vault/1.0")
                .build();
    }

    public String extractUsername(String usernameOrUrl) {
        if (usernameOrUrl == null || usernameOrUrl.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "LeetCode username or profile URL is required");
        }
        String trimmed = usernameOrUrl.trim();
        if (trimmed.contains("leetcode.com")) {
            Matcher matcher = PROFILE_URL_PATTERN.matcher(trimmed);
            if (matcher.find()) {
                return matcher.group(1);
            }
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid LeetCode profile URL");
        }
        if (!trimmed.matches("^[A-Za-z0-9_-]{2,64}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid LeetCode username format");
        }
        return trimmed;
    }

    public PublicProfileInfo fetchPublicProfile(String username) {
        String query = """
                query getUserProfile($username: String!) {
                  matchedUser(username: $username) {
                    username
                    submitStats: submitStatsGlobal {
                      acSubmissionNum {
                        difficulty
                        count
                        submissions
                      }
                    }
                  }
                  recentAcSubmissionList(username: $username, limit: 50) {
                    id
                    title
                    titleSlug
                    timestamp
                  }
                }
                """;

        Map<String, Object> payload = Map.of(
                "operationName", "getUserProfile",
                "variables", Map.of("username", username),
                "query", query
        );

        JsonNode root;
        try {
            root = restClient.post()
                    .uri(graphqlUrl)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (Exception e) {
            log.warn("LeetCode GraphQL request failed for {}: {}", username, e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY,
                    "Unable to reach LeetCode GraphQL API. You can still import via the Chrome Extension or JSON/CSV/ZIP upload.");
        }

        if (root == null || root.path("data").path("matchedUser").isMissingNode() || root.path("data").path("matchedUser").isNull()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "LeetCode user '" + username + "' was not found");
        }

        JsonNode matchedUser = root.path("data").path("matchedUser");
        String resolvedUsername = matchedUser.path("username").asText(username);

        int total = 0, easy = 0, medium = 0, hard = 0, totalAcSubs = 0;
        for (JsonNode item : matchedUser.path("submitStats").path("acSubmissionNum")) {
            String diff = item.path("difficulty").asText();
            int count = item.path("count").asInt(0);
            int subs = item.path("submissions").asInt(0);
            switch (diff) {
                case "All" -> { total = count; totalAcSubs = subs; }
                case "Easy" -> easy = count;
                case "Medium" -> medium = count;
                case "Hard" -> hard = count;
            }
        }

        List<ExtractedSubmissionDto> recent = new ArrayList<>();
        for (JsonNode sub : root.path("data").path("recentAcSubmissionList")) {
            String slug = sub.path("titleSlug").asText();
            String subId = sub.path("id").asText();
            long ts = sub.path("timestamp").asLong(0L);
            recent.add(new ExtractedSubmissionDto(
                    null,
                    sub.path("title").asText(slug),
                    slug,
                    "https://leetcode.com/problems/" + slug + "/",
                    "UNKNOWN",
                    subId,
                    "java",
                    "Accepted",
                    null,
                    null,
                    null, // Public endpoint does NOT expose source code
                    ts > 0 ? ts : null,
                    List.of()
            ));
        }

        return new PublicProfileInfo(
                resolvedUsername,
                "https://leetcode.com/u/" + resolvedUsername + "/",
                total, easy, medium, hard, totalAcSubs,
                recent
        );
    }
}
