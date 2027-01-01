package com.dsavault.service;

import java.util.*;

public final class TopicNormalizer {

    private static final Map<String, String> ALIAS_TO_SLUG = Map.ofEntries(
            Map.entry("array", "arrays"),
            Map.entry("arrays", "arrays"),
            Map.entry("string", "strings"),
            Map.entry("strings", "strings"),
            Map.entry("hash", "hashing"),
            Map.entry("hashing", "hashing"),
            Map.entry("hash table", "hashing"),
            Map.entry("hashmap", "hashing"),
            Map.entry("hashset", "hashing"),
            Map.entry("two pointer", "two-pointers"),
            Map.entry("two pointers", "two-pointers"),
            Map.entry("sliding window", "sliding-window"),
            Map.entry("prefix sum", "prefix-sum"),
            Map.entry("binary search", "binary-search"),
            Map.entry("sort", "sorting"),
            Map.entry("sorting", "sorting"),
            Map.entry("linked list", "linked-lists"),
            Map.entry("linked lists", "linked-lists"),
            Map.entry("stack", "stacks"),
            Map.entry("stacks", "stacks"),
            Map.entry("queue", "queues"),
            Map.entry("queues", "queues"),
            Map.entry("recursion", "recursion"),
            Map.entry("recursive", "recursion"),
            Map.entry("backtracking", "backtracking"),
            Map.entry("tree", "trees"),
            Map.entry("trees", "trees"),
            Map.entry("binary tree", "trees"),
            Map.entry("binary search tree", "binary-search-trees"),
            Map.entry("binary search trees", "binary-search-trees"),
            Map.entry("bst", "binary-search-trees"),
            Map.entry("heap", "heaps"),
            Map.entry("heaps", "heaps"),
            Map.entry("priority queue", "heaps"),
            Map.entry("heap (priority queue)", "heaps"),
            Map.entry("graph", "graphs"),
            Map.entry("graphs", "graphs"),
            Map.entry("bfs", "bfs"),
            Map.entry("breadth-first search", "bfs"),
            Map.entry("breadth first search", "bfs"),
            Map.entry("dfs", "dfs"),
            Map.entry("depth-first search", "dfs"),
            Map.entry("depth first search", "dfs"),
            Map.entry("greedy", "greedy"),
            Map.entry("dp", "dynamic-programming"),
            Map.entry("dynamic programming", "dynamic-programming"),
            Map.entry("memoization", "dynamic-programming"),
            Map.entry("trie", "tries"),
            Map.entry("tries", "tries"),
            Map.entry("bit manipulation", "bit-manipulation"),
            Map.entry("bitwise", "bit-manipulation"),
            Map.entry("union find", "union-find"),
            Map.entry("union-find", "union-find"),
            Map.entry("disjoint set", "union-find"),
            Map.entry("dsu", "union-find"),
            Map.entry("monotonic stack", "monotonic-stack"),
            Map.entry("topological sort", "topological-sorting"),
            Map.entry("topological sorting", "topological-sorting"),
            Map.entry("shortest path", "shortest-path"),
            Map.entry("dijkstra", "shortest-path"),
            Map.entry("interval", "intervals"),
            Map.entry("intervals", "intervals"),
            Map.entry("matrix", "matrix"),
            Map.entry("2d grid", "matrix"),
            Map.entry("math", "mathematics"),
            Map.entry("mathematics", "mathematics"),
            Map.entry("number theory", "mathematics")
    );

    private static final Map<String, String> SLUG_TO_CANONICAL_NAME = Map.ofEntries(
            Map.entry("arrays", "Arrays"),
            Map.entry("strings", "Strings"),
            Map.entry("hashing", "Hashing"),
            Map.entry("two-pointers", "Two Pointers"),
            Map.entry("sliding-window", "Sliding Window"),
            Map.entry("prefix-sum", "Prefix Sum"),
            Map.entry("binary-search", "Binary Search"),
            Map.entry("sorting", "Sorting"),
            Map.entry("linked-lists", "Linked Lists"),
            Map.entry("stacks", "Stacks"),
            Map.entry("queues", "Queues"),
            Map.entry("recursion", "Recursion"),
            Map.entry("backtracking", "Backtracking"),
            Map.entry("trees", "Trees"),
            Map.entry("binary-search-trees", "Binary Search Trees"),
            Map.entry("heaps", "Heaps"),
            Map.entry("graphs", "Graphs"),
            Map.entry("bfs", "BFS"),
            Map.entry("dfs", "DFS"),
            Map.entry("greedy", "Greedy"),
            Map.entry("dynamic-programming", "Dynamic Programming"),
            Map.entry("tries", "Tries"),
            Map.entry("bit-manipulation", "Bit Manipulation"),
            Map.entry("union-find", "Union Find"),
            Map.entry("monotonic-stack", "Monotonic Stack"),
            Map.entry("topological-sorting", "Topological Sorting"),
            Map.entry("shortest-path", "Shortest Path"),
            Map.entry("intervals", "Intervals"),
            Map.entry("matrix", "Matrix"),
            Map.entry("mathematics", "Mathematics")
    );

    private TopicNormalizer() {}

    public static Optional<String> toCanonicalSlug(String raw) {
        if (raw == null || raw.isBlank()) return Optional.empty();
        String key = raw.trim().toLowerCase().replaceAll("\\s+", " ");
        if (ALIAS_TO_SLUG.containsKey(key)) {
            return Optional.of(ALIAS_TO_SLUG.get(key));
        }
        String hyphenated = key.replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (SLUG_TO_CANONICAL_NAME.containsKey(hyphenated)) {
            return Optional.of(hyphenated);
        }
        return Optional.empty();
    }

    public static String normalizeDisplayName(String raw) {
        if (raw == null || raw.isBlank()) return "General";
        return toCanonicalSlug(raw)
                .map(SLUG_TO_CANONICAL_NAME::get)
                .orElse(raw.trim());
    }

    public static Set<String> detectSlugsFromCodeAndTitle(String title, String sourceCode) {
        Set<String> slugs = new LinkedHashSet<>();
        String code = sourceCode != null ? sourceCode : "";
        String t = title != null ? title.toLowerCase() : "";

        if (code.contains("TreeNode") || t.contains("binary tree") || t.contains("tree")) {
            slugs.add("trees");
        }
        if (t.contains("binary search tree") || t.contains("bst")) {
            slugs.add("binary-search-trees");
            slugs.add("trees");
        }
        if (code.contains("ListNode") || t.contains("linked list")) {
            slugs.add("linked-lists");
        }
        if (code.contains("PriorityQueue")) {
            slugs.add("heaps");
        }
        if (code.contains("HashMap") || code.contains("HashSet")) {
            slugs.add("hashing");
        }
        if (code.contains("ArrayDeque") || code.contains("Stack<")) {
            if (code.contains("offer(") || code.contains("poll(")) slugs.add("queues");
            if (code.contains("push(") || code.contains("pop(") || code.contains("Stack<")) slugs.add("stacks");
        }
        return slugs;
    }
}
