package com.dsavault.service;

import com.dsavault.dto.ImportDto.ExtractedSubmissionDto;
import com.dsavault.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
public class FileImportParser {

    private final ObjectMapper objectMapper;

    public FileImportParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public List<ExtractedSubmissionDto> parse(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Uploaded file is empty");
        }
        String name = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase() : "";
        try {
            byte[] bytes = file.getBytes();
            if (name.endsWith(".json")) {
                return parseJsonBytes(bytes);
            } else if (name.endsWith(".csv")) {
                return parseCsvBytes(bytes);
            } else if (name.endsWith(".zip")) {
                return parseZipBytes(bytes);
            } else {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Unsupported file format. Upload .json, .csv, or .zip");
            }
        } catch (ApiException e) {
            throw e;
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Failed to read uploaded file: " + e.getMessage());
        }
    }

    private List<ExtractedSubmissionDto> parseJsonBytes(byte[] bytes) throws IOException {
        JsonNode root = objectMapper.readTree(bytes);
        JsonNode arrayNode = root.isArray() ? root : root.path("submissions");
        if (!arrayNode.isArray()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "JSON must be an array of submissions or { \"submissions\": [...] }");
        }
        List<ExtractedSubmissionDto> results = new ArrayList<>();
        for (JsonNode node : arrayNode) {
            String titleSlug = textOrNull(node, "titleSlug", "slug", "title_slug");
            String title = textOrNull(node, "title", "questionTitle", "name");
            if (titleSlug == null && title != null) {
                titleSlug = toSlug(title);
            }
            if (title == null && titleSlug != null) {
                title = titleSlug;
            }
            if (titleSlug == null) continue;

            String subId = textOrNull(node, "leetcodeSubmissionId", "submissionId", "id");
            if (subId == null) {
                subId = "file-" + titleSlug + "-" + results.size();
            }

            List<String> tags = new ArrayList<>();
            JsonNode tagsNode = node.path("topicTags");
            if (tagsNode.isArray()) {
                for (JsonNode t : tagsNode) {
                    if (t.isTextual()) tags.add(t.asText());
                    else if (t.has("name")) tags.add(t.path("name").asText());
                }
            }

            Integer lcId = node.hasNonNull("leetcodeId") ? Integer.valueOf(node.path("leetcodeId").asInt())
                    : (node.hasNonNull("questionFrontendId") ? Integer.valueOf(node.path("questionFrontendId").asInt()) : null);

            Long ts = node.hasNonNull("submittedAtEpochSeconds") ? Long.valueOf(node.path("submittedAtEpochSeconds").asLong())
                    : (node.hasNonNull("timestamp") ? Long.valueOf(node.path("timestamp").asLong()) : null);

            String url = textOrNull(node, "url");
            if (url == null) url = "https://leetcode.com/problems/" + titleSlug + "/";

            results.add(new ExtractedSubmissionDto(
                    lcId,
                    title,
                    titleSlug,
                    url,
                    textOrNull(node, "difficulty") != null ? textOrNull(node, "difficulty") : "UNKNOWN",
                    subId,
                    textOrNull(node, "language", "lang") != null ? textOrNull(node, "language", "lang") : "java",
                    textOrNull(node, "status") != null ? textOrNull(node, "status") : "Accepted",
                    textOrNull(node, "runtime"),
                    textOrNull(node, "memory"),
                    textOrNull(node, "sourceCode", "code"),
                    ts,
                    tags
            ));
        }
        return results;
    }

    private List<ExtractedSubmissionDto> parseCsvBytes(byte[] bytes) throws IOException {
        List<ExtractedSubmissionDto> results = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null) return results;
            List<String> headers = parseCsvLine(headerLine).stream().map(String::trim).map(String::toLowerCase).toList();

            String line;
            int rowIdx = 0;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                List<String> cols = parseCsvLine(line);
                rowIdx++;
                String title = getCol(headers, cols, "title", "problem");
                String slug = getCol(headers, cols, "titleslug", "title_slug", "slug");
                if (slug == null && title != null) slug = toSlug(title);
                if (title == null && slug != null) title = slug;
                if (slug == null) continue;

                String subId = getCol(headers, cols, "leetcodesubmissionid", "submissionid", "id");
                if (subId == null) subId = "csv-" + slug + "-" + rowIdx;

                String tsRaw = getCol(headers, cols, "timestamp", "submittedat");
                Long ts = null;
                if (tsRaw != null && tsRaw.matches("\\d+")) {
                    ts = Long.parseLong(tsRaw);
                } else if (tsRaw != null) {
                    try { ts = Instant.parse(tsRaw).getEpochSecond(); } catch (Exception ignored) {}
                }

                results.add(new ExtractedSubmissionDto(
                        parseIntOrNull(getCol(headers, cols, "leetcodeid", "questionid")),
                        title,
                        slug,
                        "https://leetcode.com/problems/" + slug + "/",
                        defaultIfNull(getCol(headers, cols, "difficulty"), "UNKNOWN"),
                        subId,
                        defaultIfNull(getCol(headers, cols, "language", "lang"), "java"),
                        defaultIfNull(getCol(headers, cols, "status"), "Accepted"),
                        getCol(headers, cols, "runtime"),
                        getCol(headers, cols, "memory"),
                        getCol(headers, cols, "sourcecode", "code"),
                        ts,
                        List.of()
                ));
            }
        }
        return results;
    }

    private List<ExtractedSubmissionDto> parseZipBytes(byte[] bytes) throws IOException {
        List<ExtractedSubmissionDto> results = new ArrayList<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                String name = entry.getName().toLowerCase();
                byte[] entryBytes = zis.readAllBytes();
                if (name.endsWith(".json")) {
                    results.addAll(parseJsonBytes(entryBytes));
                } else if (name.endsWith(".csv")) {
                    results.addAll(parseCsvBytes(entryBytes));
                } else if (name.endsWith(".java") || name.endsWith(".py") || name.endsWith(".cpp") || name.endsWith(".js")) {
                    String baseName = entry.getName().substring(entry.getName().lastIndexOf('/') + 1);
                    String slug = toSlug(baseName.replaceFirst("\\.[^.]+$", ""));
                    String lang = name.endsWith(".java") ? "java"
                            : name.endsWith(".py") ? "python3"
                            : name.endsWith(".cpp") ? "cpp" : "javascript";
                    results.add(new ExtractedSubmissionDto(
                            null, slug.replace("-", " "), slug,
                            "https://leetcode.com/problems/" + slug + "/",
                            "UNKNOWN",
                            "zip-" + slug + "-" + results.size(),
                            lang, "Accepted", null, null,
                            new String(entryBytes, StandardCharsets.UTF_8),
                            null, List.of()
                    ));
                }
            }
        }
        return results;
    }

    private static List<String> parseCsvLine(String line) {
        List<String> cols = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == ',' && !inQuotes) {
                cols.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        cols.add(current.toString());
        return cols;
    }

    private static String getCol(List<String> headers, List<String> cols, String... names) {
        for (String name : names) {
            int idx = headers.indexOf(name);
            if (idx >= 0 && idx < cols.size()) {
                String val = cols.get(idx).trim();
                if (!val.isEmpty()) return val;
            }
        }
        return null;
    }

    private static String textOrNull(JsonNode node, String... keys) {
        for (String k : keys) {
            if (node.hasNonNull(k)) {
                String v = node.path(k).asText();
                if (!v.isBlank()) return v;
            }
        }
        return null;
    }

    private static Integer parseIntOrNull(String s) {
        if (s == null || s.isBlank()) return null;
        try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return null; }
    }

    private static String defaultIfNull(String v, String def) {
        return v == null || v.isBlank() ? def : v;
    }

    private static String toSlug(String raw) {
        return raw.trim().toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
    }
}
