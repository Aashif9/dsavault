package com.dsavault.service;

import com.dsavault.domain.entity.*;
import com.dsavault.exception.ApiException;
import com.dsavault.repository.*;
import com.lowagie.text.*;
import com.lowagie.text.Font;
import com.lowagie.text.pdf.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;

@Service
public class PdfExportService {

    public enum ExportMode {
        COMPLETE_HANDBOOK,
        TOPIC_WISE,
        APPROACH_WISE,
        SELECTED_PROBLEMS,
        JAVA_CODE_COLLECTION,
        SHORT_REVISION_NOTES
    }

    public record PdfExportRequest(
            ExportMode mode,
            String topicSlug,
            String patternName,
            List<UUID> problemIds
    ) {}

    private static final Font TITLE_FONT = new Font(Font.HELVETICA, 26, Font.BOLD, new Color(15, 23, 42));
    private static final Font SUBTITLE_FONT = new Font(Font.HELVETICA, 13, Font.NORMAL, new Color(71, 85, 105));
    private static final Font H1_FONT = new Font(Font.HELVETICA, 16, Font.BOLD, new Color(15, 23, 42));
    private static final Font H2_FONT = new Font(Font.HELVETICA, 12, Font.BOLD, new Color(30, 64, 175));
    private static final Font LABEL_FONT = new Font(Font.HELVETICA, 10, Font.BOLD, new Color(51, 65, 85));
    private static final Font BODY_FONT = new Font(Font.HELVETICA, 10, Font.NORMAL, new Color(30, 41, 59));
    private static final Font LINK_FONT = new Font(Font.HELVETICA, 9, Font.UNDERLINE, new Color(37, 99, 235));
    private static final Font CODE_FONT = new Font(Font.COURIER, 8.5f, Font.NORMAL, new Color(15, 23, 42));
    private static final Font FOOTER_FONT = new Font(Font.HELVETICA, 8, Font.NORMAL, new Color(100, 116, 139));

    private final ProblemRepository problemRepository;
    private final SubmissionRepository submissionRepository;
    private final CodeAnalysisRepository codeAnalysisRepository;
    private final ProblemTopicRepository problemTopicRepository;
    private final LeetCodeProfileRepository profileRepository;
    private final ExportJobRepository exportJobRepository;

    public PdfExportService(
            ProblemRepository problemRepository,
            SubmissionRepository submissionRepository,
            CodeAnalysisRepository codeAnalysisRepository,
            ProblemTopicRepository problemTopicRepository,
            LeetCodeProfileRepository profileRepository,
            ExportJobRepository exportJobRepository) {
        this.problemRepository = problemRepository;
        this.submissionRepository = submissionRepository;
        this.codeAnalysisRepository = codeAnalysisRepository;
        this.problemTopicRepository = problemTopicRepository;
        this.profileRepository = profileRepository;
        this.exportJobRepository = exportJobRepository;
    }

    public byte[] generatePdf(User user, PdfExportRequest req) {
        ExportMode mode = req.mode() != null ? req.mode() : ExportMode.COMPLETE_HANDBOOK;
        List<Problem> problems = resolveProblems(user, req, mode);
        if (problems.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "No problems match the selected export criteria");
        }

        String lcUsername = profileRepository.findByUserIdOrderByUpdatedAtDesc(user.getId()).stream()
                .findFirst().map(LeetCodeProfile::getUsername).orElse(user.getDisplayName());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 42, 42, 50, 50);
        PdfWriter writer = PdfWriter.getInstance(doc, out);
        writer.setPageEvent(new FooterPageEvent());
        doc.open();

        // 1. Cover Page
        addCoverPage(doc, lcUsername, mode, problems.size());
        doc.newPage();

        // 2. Table of Contents
        addTableOfContents(doc, problems);
        doc.newPage();

        // 3. Problem Chapters
        for (int i = 0; i < problems.size(); i++) {
            Problem p = problems.get(i);
            writeProblemSection(doc, p, i + 1, mode);
            if (i < problems.size() - 1) {
                doc.newPage();
            }
        }

        doc.close();

        ExportJob job = new ExportJob();
        job.setUser(user);
        job.setExportType(mode.name());
        job.setProblemCount(problems.size());
        job.setFilterSummary(req.topicSlug() != null ? "topic=" + req.topicSlug()
                : (req.patternName() != null ? "pattern=" + req.patternName() : "all"));
        exportJobRepository.save(job);

        return out.toByteArray();
    }

    private List<Problem> resolveProblems(User user, PdfExportRequest req, ExportMode mode) {
        List<Problem> all = problemRepository.findByUserId(user.getId());
        if (mode == ExportMode.SELECTED_PROBLEMS && req.problemIds() != null && !req.problemIds().isEmpty()) {
            Set<UUID> ids = new HashSet<>(req.problemIds());
            return all.stream().filter(p -> ids.contains(p.getId())).toList();
        }
        if (mode == ExportMode.TOPIC_WISE && req.topicSlug() != null && !req.topicSlug().isBlank()) {
            Set<UUID> topicIds = new HashSet<>(
                    problemTopicRepository.findProblemIdsByUserAndTopicSlug(user.getId(), req.topicSlug().trim().toLowerCase()));
            return all.stream().filter(p -> topicIds.contains(p.getId())).toList();
        }
        if (mode == ExportMode.APPROACH_WISE && req.patternName() != null && !req.patternName().isBlank()) {
            String target = req.patternName().trim().toLowerCase();
            return all.stream().filter(p -> {
                Optional<CodeAnalysis> ca = codeAnalysisRepository.findFirstByProblemIdOrderByUpdatedAtDesc(p.getId());
                return ca.isPresent() && ca.get().getDsaPattern() != null
                        && ca.get().getDsaPattern().toLowerCase().contains(target);
            }).toList();
        }
        all.sort(Comparator.comparing(Problem::getTitle, String.CASE_INSENSITIVE_ORDER));
        return all;
    }

    private void addCoverPage(Document doc, String username, ExportMode mode, int count) {
        doc.add(new Paragraph("\n\n\n\n"));
        Paragraph title = new Paragraph("DSA VAULT", TITLE_FONT);
        title.setAlignment(Element.ALIGN_CENTER);
        doc.add(title);

        Paragraph sub = new Paragraph("Personal LeetCode Revision Handbook", SUBTITLE_FONT);
        sub.setAlignment(Element.ALIGN_CENTER);
        sub.setSpacingBefore(8);
        doc.add(sub);

        doc.add(new Paragraph("\n\n"));
        PdfPTable meta = new PdfPTable(2);
        meta.setWidthPercentage(65);
        meta.setHorizontalAlignment(Element.ALIGN_CENTER);
        addMetaRow(meta, "LeetCode Profile", username);
        addMetaRow(meta, "Export Mode", mode.name().replace('_', ' '));
        addMetaRow(meta, "Problems Included", String.valueOf(count));
        addMetaRow(meta, "Generated (UTC)", DateTimeFormatter.ISO_LOCAL_DATE.format(java.time.Instant.now().atZone(ZoneOffset.UTC)));
        doc.add(meta);
    }

    private void addMetaRow(PdfPTable table, String key, String value) {
        PdfPCell kCell = new PdfPCell(new Phrase(key, LABEL_FONT));
        kCell.setPadding(8);
        kCell.setBackgroundColor(new Color(241, 245, 249));
        kCell.setBorderColor(new Color(203, 213, 225));
        table.addCell(kCell);

        PdfPCell vCell = new PdfPCell(new Phrase(value, BODY_FONT));
        vCell.setPadding(8);
        vCell.setBorderColor(new Color(203, 213, 225));
        table.addCell(vCell);
    }

    private void addTableOfContents(Document doc, List<Problem> problems) {
        Paragraph tocTitle = new Paragraph("Table of Contents", H1_FONT);
        tocTitle.setSpacingAfter(12);
        doc.add(tocTitle);

        for (int i = 0; i < problems.size(); i++) {
            Problem p = problems.get(i);
            String prefix = (i + 1) + ". " + (p.getLeetcodeId() != null ? p.getLeetcodeId() + ". " : "") + p.getTitle();
            Paragraph entry = new Paragraph(prefix + "  [" + p.getDifficulty() + "]", BODY_FONT);
            entry.setSpacingAfter(3);
            doc.add(entry);
        }
    }

    private void writeProblemSection(Document doc, Problem p, int index, ExportMode mode) {
        String heading = index + ". " + (p.getLeetcodeId() != null ? p.getLeetcodeId() + ". " : "") + p.getTitle();
        Paragraph title = new Paragraph(heading, H1_FONT);
        title.setSpacingAfter(4);
        doc.add(title);

        Anchor link = new Anchor(p.getUrl(), LINK_FONT);
        link.setReference(p.getUrl());
        Paragraph linkPara = new Paragraph();
        linkPara.add(link);
        linkPara.setSpacingAfter(6);
        doc.add(linkPara);

        List<String> topicNames = problemTopicRepository.findByProblemId(p.getId()).stream()
                .map(pt -> pt.getTopic().getName()).toList();
        doc.add(new Paragraph("Difficulty: " + p.getDifficulty() + "   |   Topics: "
                + (topicNames.isEmpty() ? "Uncategorized" : String.join(", ", topicNames)), LABEL_FONT));

        List<Submission> subs = submissionRepository.findByProblemIdOrderBySubmittedAtDesc(p.getId());
        Submission primary = p.getPrimarySubmissionId() != null
                ? subs.stream().filter(s -> s.getId().equals(p.getPrimarySubmissionId())).findFirst().orElse(subs.isEmpty() ? null : subs.get(0))
                : (subs.isEmpty() ? null : subs.get(0));

        CodeAnalysis analysis = primary != null
                ? codeAnalysisRepository.findFirstBySubmissionIdOrderByAnalysisVersionDesc(primary.getId()).orElse(null)
                : codeAnalysisRepository.findFirstByProblemIdOrderByUpdatedAtDesc(p.getId()).orElse(null);

        if (mode == ExportMode.SHORT_REVISION_NOTES && analysis != null) {
            addSection(doc, "Pattern & Complexity",
                    "Pattern: " + safe(analysis.getDsaPattern()) + " | Approach: " + safe(analysis.getDetectedApproach())
                            + "\nTime: " + safe(analysis.getTimeComplexity()) + " | Space: " + safe(analysis.getSpaceComplexity()));
            addSection(doc, "Quick Revision Summary", safe(analysis.getRevisionSummary()));
            addSection(doc, "Common Mistakes", safe(analysis.getCommonMistakes()));
            return;
        }

        if (analysis != null && mode != ExportMode.JAVA_CODE_COLLECTION) {
            addSection(doc, "Detected Approach & Pattern",
                    safe(analysis.getDetectedApproach()) + " (" + safe(analysis.getDsaPattern()) + ")");
            addSection(doc, "Intuition", safe(analysis.getIntuition()));
            addSection(doc, "Step-by-Step Execution", safe(analysis.getStepByStep()));
            addSection(doc, "Complexity Analysis",
                    "Time: " + safe(analysis.getTimeComplexity()) + " — " + safe(analysis.getTimeComplexityExplanation())
                            + "\nSpace: " + safe(analysis.getSpaceComplexity()) + " — " + safe(analysis.getSpaceComplexityExplanation()));
            addSection(doc, "Common Mistakes", safe(analysis.getCommonMistakes()));
            addSection(doc, "Quick Revision Summary", safe(analysis.getRevisionSummary()));
        }

        if (primary != null && primary.getSourceCode() != null && !primary.getSourceCode().isBlank()) {
            Paragraph codeHeader = new Paragraph("Submitted Implementation (" + primary.getLanguage() + ")", H2_FONT);
            codeHeader.setSpacingBefore(10);
            codeHeader.setSpacingAfter(4);
            doc.add(codeHeader);

            PdfPTable codeBox = new PdfPTable(1);
            codeBox.setWidthPercentage(100);
            PdfPCell cell = new PdfPCell(new Phrase(primary.getSourceCode(), CODE_FONT));
            cell.setBackgroundColor(new Color(248, 250, 252));
            cell.setBorderColor(new Color(203, 213, 225));
            cell.setPadding(8);
            codeBox.addCell(cell);
            doc.add(codeBox);
        }
    }

    private void addSection(Document doc, String title, String content) {
        if (content == null || content.isBlank()) return;
        Paragraph h = new Paragraph(title, H2_FONT);
        h.setSpacingBefore(8);
        h.setSpacingAfter(2);
        doc.add(h);
        Paragraph p = new Paragraph(content, BODY_FONT);
        p.setLeading(14f);
        doc.add(p);
    }

    private String safe(String s) {
        return s != null && !s.isBlank() ? s : "—";
    }

    private static class FooterPageEvent extends PdfPageEventHelper {
        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            Phrase footer = new Phrase("DSA Vault Revision Handbook  —  Page " + writer.getPageNumber(), FOOTER_FONT);
            ColumnText.showTextAligned(
                    writer.getDirectContent(),
                    Element.ALIGN_CENTER,
                    footer,
                    (document.right() + document.left()) / 2,
                    document.bottom() - 20,
                    0
            );
        }
    }
}
