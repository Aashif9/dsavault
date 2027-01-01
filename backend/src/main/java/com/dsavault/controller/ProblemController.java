package com.dsavault.controller;

import com.dsavault.domain.entity.Topic;
import com.dsavault.domain.entity.User;
import com.dsavault.dto.ProblemDto.*;
import com.dsavault.repository.TopicRepository;
import com.dsavault.service.ProblemService;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class ProblemController {

    private final ProblemService problemService;
    private final TopicRepository topicRepository;

    public ProblemController(ProblemService problemService, TopicRepository topicRepository) {
        this.problemService = problemService;
        this.topicRepository = topicRepository;
    }

    @GetMapping("/problems")
    public ResponseEntity<Page<ProblemSummaryDto>> listProblems(
            @AuthenticationPrincipal User user,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String topic,
            @RequestParam(required = false) String difficulty,
            @RequestParam(required = false) String approach,
            @RequestParam(required = false) String analysisStatus,
            @RequestParam(required = false) String revisionStatus,
            @RequestParam(required = false) Boolean difficultOnly,
            @RequestParam(required = false) Boolean dueOnly,
            @RequestParam(defaultValue = "latest") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(problemService.listProblems(
                user, search, topic, difficulty, approach, analysisStatus,
                revisionStatus, difficultOnly, dueOnly, sortBy, sortDir, page, size));
    }

    @GetMapping("/problems/{id}")
    public ResponseEntity<ProblemDetailDto> getProblem(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id) {
        return ResponseEntity.ok(problemService.getProblemDetail(user, id));
    }

    @PatchMapping("/problems/{id}/revision")
    public ResponseEntity<ProblemDetailDto> updateRevision(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id,
            @RequestBody UpdateRevisionRequest request) {
        return ResponseEntity.ok(problemService.updateRevision(user, id, request));
    }

    @PutMapping("/problems/{id}/notes")
    public ResponseEntity<Void> updateNotes(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id,
            @RequestBody UpdateNotesRequest request) {
        problemService.updateNotes(user, id, request);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/problems/{id}/primary-submission/{submissionId}")
    public ResponseEntity<ProblemDetailDto> setPrimarySubmission(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id,
            @PathVariable UUID submissionId) {
        return ResponseEntity.ok(problemService.setPrimarySubmission(user, id, submissionId));
    }

    @PutMapping("/problems/{id}/topics")
    public ResponseEntity<ProblemDetailDto> updateTopics(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id,
            @RequestBody UpdateTopicsRequest request) {
        return ResponseEntity.ok(problemService.updateTopics(user, id, request));
    }

    @PatchMapping("/problems/{id}/analysis")
    public ResponseEntity<CodeAnalysisDto> updateAnalysis(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id,
            @RequestBody UpdateAnalysisRequest request) {
        return ResponseEntity.ok(problemService.updateAnalysis(user, id, request));
    }

    @PostMapping("/problems/{id}/analyze")
    public ResponseEntity<CodeAnalysisDto> triggerAnalysis(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "true") boolean force) {
        return ResponseEntity.ok(problemService.triggerAnalysis(user, id, force));
    }

    @GetMapping("/topics")
    public ResponseEntity<List<Topic>> listTopics() {
        return ResponseEntity.ok(topicRepository.findAll());
    }

    @GetMapping("/approaches")
    public ResponseEntity<List<ApproachGroupDto>> listApproaches(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(problemService.getApproachGroups(user));
    }

    @GetMapping("/collections")
    public ResponseEntity<List<RevisionCollectionDto>> listCollections(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(problemService.listCollections(user));
    }

    @PostMapping("/collections")
    public ResponseEntity<RevisionCollectionDto> createCollection(
            @AuthenticationPrincipal User user,
            @RequestBody CreateCollectionRequest request) {
        return ResponseEntity.ok(problemService.createCollection(user, request));
    }

    @PostMapping("/collections/{collectionId}/problems/{problemId}")
    public ResponseEntity<RevisionCollectionDto> addProblemToCollection(
            @AuthenticationPrincipal User user,
            @PathVariable UUID collectionId,
            @PathVariable UUID problemId) {
        return ResponseEntity.ok(problemService.addProblemToCollection(user, collectionId, problemId));
    }

    @DeleteMapping("/collections/{collectionId}/problems/{problemId}")
    public ResponseEntity<RevisionCollectionDto> removeProblemFromCollection(
            @AuthenticationPrincipal User user,
            @PathVariable UUID collectionId,
            @PathVariable UUID problemId) {
        return ResponseEntity.ok(problemService.removeProblemFromCollection(user, collectionId, problemId));
    }
}
