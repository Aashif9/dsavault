package com.dsavault.config;

import com.dsavault.domain.entity.*;
import com.dsavault.domain.enums.TopicSource;
import com.dsavault.repository.*;
import com.dsavault.service.TopicNormalizer;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class TopicDataSeeder implements ApplicationRunner {

    private final TopicRepository topicRepository;
    private final ProblemRepository problemRepository;
    private final SubmissionRepository submissionRepository;
    private final CodeAnalysisRepository codeAnalysisRepository;
    private final ProblemTopicRepository problemTopicRepository;

    public TopicDataSeeder(
            TopicRepository topicRepository,
            ProblemRepository problemRepository,
            SubmissionRepository submissionRepository,
            CodeAnalysisRepository codeAnalysisRepository,
            ProblemTopicRepository problemTopicRepository) {
        this.topicRepository = topicRepository;
        this.problemRepository = problemRepository;
        this.submissionRepository = submissionRepository;
        this.codeAnalysisRepository = codeAnalysisRepository;
        this.problemTopicRepository = problemTopicRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<TopicSeed> seeds = List.of(
                new TopicSeed("Arrays", "arrays", "Contiguous memory collections, index manipulation, in-place partitioning, and rotation.", "When input is a sequence requiring index-based access, in-place swaps, or subarray tracking.", "Keywords: subarray, contiguous, rotate, in-place, O(1) space."),
                new TopicSeed("Strings", "strings", "Character manipulation, parsing, palindromes, anagrams, and pattern matching.", "When processing text, substrings, character frequencies, or palindrome properties.", "Keywords: substring, palindrome, anagram, lexicographical, character."),
                new TopicSeed("Hashing", "hashing", "O(1) average lookup using HashMap or HashSet for frequency counting and complement search.", "When you need fast membership checks, frequency maps, or index lookup.", "Keywords: pair sum, frequency, duplicates, distinct elements, grouping."),
                new TopicSeed("Two Pointers", "two-pointers", "Two indices moving toward each other or in the same direction to avoid nested loops.", "On sorted arrays, linked lists, or partitioning tasks.", "Keywords: sorted array, pair, triplet, palindrome, remove duplicates."),
                new TopicSeed("Sliding Window", "sliding-window", "Dynamic or fixed-size window maintaining a valid invariant across a contiguous range.", "When finding longest/shortest/count of contiguous subarrays or substrings.", "Keywords: contiguous subarray, longest substring, at most K, window."),
                new TopicSeed("Prefix Sum", "prefix-sum", "Precomputing cumulative sums (often with HashMap) to answer range or subarray sum queries in O(1).", "When summing subarrays repeatedly or checking subarray sum equals K.", "Keywords: range sum, subarray sum equals K, equilibrium, cumulative."),
                new TopicSeed("Binary Search", "binary-search", "Halving a monotonic search space (on indices or answer range) in O(log N).", "On sorted arrays, rotated arrays, or monotonic feasibility predicates.", "Keywords: sorted, O(log n), minimum capacity, peak, rotated."),
                new TopicSeed("Sorting", "sorting", "Ordering elements to enable greedy choices, two pointers, or interval merging.", "When relative order matters or grouping/merging becomes trivial after sorting.", "Keywords: intervals, k-th element, custom comparator, merge."),
                new TopicSeed("Linked Lists", "linked-lists", "Pointer manipulation, fast/slow pointers, reversal, and dummy head nodes.", "When nodes are linked via next pointers and O(1) splicing is needed.", "Keywords: ListNode, cycle, reverse, merge lists, middle node."),
                new TopicSeed("Stacks", "stacks", "LIFO data structure for nested structures, expression evaluation, and undo history.", "When matching brackets, evaluating expressions, or tracking recent state.", "Keywords: parentheses, valid brackets, nested, RPN, calculator."),
                new TopicSeed("Queues", "queues", "FIFO data structure for level-order processing, buffering, and sliding window max.", "When processing items in arrival order or BFS frontiers.", "Keywords: FIFO, circular queue, recent calls, level order."),
                new TopicSeed("Recursion", "recursion", "Self-referential problem decomposition with base cases and call-stack state.", "When a problem naturally splits into smaller identical subproblems.", "Keywords: divide and conquer, recursive, tree traversal."),
                new TopicSeed("Backtracking", "backtracking", "Exhaustive DFS search over decision trees with pruning and state restoration.", "When generating all combinations, permutations, subsets, or constraint puzzles.", "Keywords: all subsets, permutations, N-Queens, word search, combinations."),
                new TopicSeed("Trees", "trees", "Hierarchical node structures traversed via DFS (pre/in/post-order) or BFS.", "When working with binary trees, LCA, paths, depth, or serialization.", "Keywords: TreeNode, root, leaf, depth, ancestor, diameter."),
                new TopicSeed("Binary Search Trees", "binary-search-trees", "Ordered binary trees where left < node < right enables O(log N) search and sorted inorder.", "When maintaining sorted order dynamically or validating BST invariants.", "Keywords: BST, inorder, kth smallest, successor, validate BST."),
                new TopicSeed("Heaps", "heaps", "Priority queues for O(log N) insertion and O(1) min/max retrieval.", "When repeatedly extracting min/max, top-K elements, or merging K sorted streams.", "Keywords: k-th largest, top K, median stream, priority queue, merge K."),
                new TopicSeed("Graphs", "graphs", "Vertices and edges modeled via adjacency lists for connectivity, cycles, and traversals.", "When entities have arbitrary pairwise relationships or dependencies.", "Keywords: nodes, edges, connected components, clone, bipartite."),
                new TopicSeed("BFS", "bfs", "Breadth-first traversal exploring level by level using a queue.", "When finding shortest path in unweighted graphs or minimum steps/transformations.", "Keywords: shortest path unweighted, minimum steps, level order, grid distance."),
                new TopicSeed("DFS", "dfs", "Depth-first traversal exploring branches fully before backtracking.", "When exploring connected components, cycle detection, or path existence.", "Keywords: islands, flood fill, connected components, path sum."),
                new TopicSeed("Greedy", "greedy", "Making locally optimal choices at each step that lead to a global optimum.", "When exchange arguments or interval scheduling properties hold.", "Keywords: maximum profit, jump game, minimum arrows, activity selection."),
                new TopicSeed("Dynamic Programming", "dynamic-programming", "Overlapping subproblems and optimal substructure solved via memoization or tabulation.", "When counting ways, optimizing min/max over choices, or avoiding exponential recursion.", "Keywords: number of ways, minimum cost, longest subsequence, knapsack."),
                new TopicSeed("Tries", "tries", "Prefix tree storing strings character by character for fast prefix lookup.", "When querying prefixes, autocomplete, or word dictionary matching.", "Keywords: prefix, autocomplete, word search II, dictionary."),
                new TopicSeed("Bit Manipulation", "bit-manipulation", "Bitwise AND, OR, XOR, and shifts for compact state and O(1) math tricks.", "When finding single/missing numbers, subsets as bitmasks, or power-of-two checks.", "Keywords: XOR, single number, bitmask, set bits, power of two."),
                new TopicSeed("Union Find", "union-find", "Disjoint Set Union (DSU) with path compression and union by rank.", "When dynamically merging components or detecting cycles in undirected graphs.", "Keywords: connected components, redundant connection, accounts merge, DSU."),
                new TopicSeed("Monotonic Stack", "monotonic-stack", "Stack maintaining increasing or decreasing order to find next greater/smaller elements in O(N).", "When each element needs its nearest larger/smaller neighbor or histogram bounds.", "Keywords: next greater, daily temperatures, histogram, trapping rain water."),
                new TopicSeed("Topological Sorting", "topological-sorting", "Linear ordering of a DAG via Kahn's BFS in-degree algorithm or DFS post-order.", "When resolving task/course prerequisites or detecting cycles in directed graphs.", "Keywords: prerequisites, dependencies, course schedule, DAG, build order."),
                new TopicSeed("Shortest Path", "shortest-path", "Weighted graph shortest paths using Dijkstra, Bellman-Ford, or Floyd-Warshall.", "When edges have weights/costs/delays and minimum total weight is required.", "Keywords: Dijkstra, network delay, cheapest flights, weighted graph."),
                new TopicSeed("Intervals", "intervals", "Start/end range problems solved by sorting by start or end time.", "When merging overlapping ranges, scheduling meetings, or inserting intervals.", "Keywords: merge intervals, meeting rooms, overlap, start and end."),
                new TopicSeed("Matrix", "matrix", "2D grid traversal, rotation, spiral walks, and prefix sums.", "When input is a 2D array requiring directional neighbors or in-place transforms.", "Keywords: 2D grid, row, column, spiral, rotate image."),
                new TopicSeed("Mathematics", "mathematics", "Number theory, GCD/LCM, modular arithmetic, primes, and combinatorics.", "When problems rely on algebraic invariants, primes, or overflow-safe math.", "Keywords: modulo, prime, GCD, factorial, palindrome number.")
        );

        for (TopicSeed seed : seeds) {
            if (topicRepository.findBySlug(seed.slug()).isEmpty()) {
                Topic t = new Topic();
                t.setName(seed.name());
                t.setSlug(seed.slug());
                t.setDescription(seed.description());
                t.setWhenToUse(seed.whenToUse());
                t.setHowToRecognize(seed.howToRecognize());
                topicRepository.save(t);
            }
        }

        // Backfill canonical topics from existing submissions & analyses
        for (Problem p : problemRepository.findAll()) {
            submissionRepository.findByProblemIdOrderBySubmittedAtDesc(p.getId()).stream().findFirst().ifPresent(sub -> {
                for (String slug : TopicNormalizer.detectSlugsFromCodeAndTitle(p.getTitle(), sub.getSourceCode())) {
                    attachTopicSlug(p, slug);
                }
            });
            codeAnalysisRepository.findFirstByProblemIdOrderByUpdatedAtDesc(p.getId()).ifPresent(ca -> {
                if (ca.getDsaPattern() != null) {
                    String normalized = TopicNormalizer.normalizeDisplayName(ca.getDsaPattern());
                    if (!normalized.equals(ca.getDsaPattern())) {
                        ca.setDsaPattern(normalized);
                        codeAnalysisRepository.save(ca);
                    }
                    TopicNormalizer.toCanonicalSlug(ca.getDsaPattern()).ifPresent(s -> attachTopicSlug(p, s));
                }
                if (ca.getSecondaryTechnique() != null) {
                    TopicNormalizer.toCanonicalSlug(ca.getSecondaryTechnique()).ifPresent(s -> attachTopicSlug(p, s));
                }
            });
        }
    }

    private void attachTopicSlug(Problem p, String slug) {
        topicRepository.findBySlug(slug).ifPresent(topic -> {
            ProblemTopicId id = new ProblemTopicId(p.getId(), topic.getId());
            if (!problemTopicRepository.existsById(id)) {
                problemTopicRepository.save(new ProblemTopic(p, topic, TopicSource.AI));
            }
        });
    }

    private record TopicSeed(String name, String slug, String description, String whenToUse, String howToRecognize) {}
}
