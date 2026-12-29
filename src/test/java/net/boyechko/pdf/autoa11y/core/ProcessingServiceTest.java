// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.core;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfNumber;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.kernel.pdf.tagging.PdfMcrNumber;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import com.itextpdf.kernel.pdf.tagging.PdfStructTreeRoot;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.ListItem;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.file.PdfCustodian;
import net.boyechko.pdf.autoa11y.issue.*;
import net.boyechko.pdf.autoa11y.validation.Check;
import net.boyechko.pdf.autoa11y.validation.StructTreeCheck;
import net.boyechko.pdf.autoa11y.validation.Visit;
import org.junit.jupiter.api.Test;

/** Test suite for ProcessingService. */
public class ProcessingServiceTest extends PdfTestBase {
    @Test
    void validPdfIsProcessedSuccessfully() throws Exception {
        createProcessingService(TAGGED_BASELINE_PDF).remediate();
    }

    @Test
    void reportOnlyValidatesTagsWithoutModification() throws Exception {
        IssueList issues = createProcessingService(TAGGED_BASELINE_PDF).analyze();
        assertNotNull(issues, "Report-only mode should return issues list");
    }

    @Test
    void untaggedPdfReportsNoStructTree() throws Exception {
        Path inputPath = createUntaggedPdf();
        IssueList issues = createProcessingService(inputPath).analyze();
        assertNotNull(issues, "Should return issues list");
        assertTrue(
                issues.stream().anyMatch(i -> i.type() == IssueType.NO_STRUCT_TREE),
                "Should have NO_STRUCT_TREE issue");
    }

    @Test
    void documentLevelIssuesAreDetectedAndFixed() throws Exception {
        Path testPdf = testOutputPath();
        try (PdfWriter writer = new PdfWriter(testPdf.toString());
                PdfDocument pdfDoc = new PdfDocument(writer);
                Document layoutDoc = new Document(pdfDoc)) {
            pdfDoc.setTagged();
            layoutDoc.add(new Paragraph("Document Issues Test").setFontSize(18));
            layoutDoc.add(
                    new Paragraph(
                            "This PDF has content but may be missing "
                                    + "document-level accessibility properties."));
        }
        ProcessingResult result = createProcessingService(testPdf).remediate();

        assertNotNull(result, "Should return a result");
        assertNotNull(result.detectedIssues(), "Should have detected issues");
        assertNotNull(result.appliedFixes(), "Should have applied fixes");
    }

    @Test
    void tagStructureIssuesAreDetected() throws Exception {
        Path testPdf = testOutputPath();
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testPdf.toString()))) {
            pdfDoc.setTagged();
            PdfPage firstPage = pdfDoc.addNewPage();
            PdfStructTreeRoot structTreeRoot = pdfDoc.getStructTreeRoot();
            PdfStructElem documentElem = new PdfStructElem(pdfDoc, PdfName.Document);
            structTreeRoot.addKid(documentElem);

            PdfStructElem list = new PdfStructElem(pdfDoc, PdfName.L, firstPage);
            documentElem.addKid(list);
            list.addKid(new PdfStructElem(pdfDoc, PdfName.P, firstPage));
            list.addKid(new PdfStructElem(pdfDoc, PdfName.P, firstPage));
        }
        IssueList issues = createProcessingService(testPdf).analyze();
        assertNotNull(issues, "Should return issues list");
        assertTrue(
                issues.stream().anyMatch(i -> isListStructureIssue(i.type())),
                "Should detect at least one list-structure validation issue");
    }

    @Test
    void completeIssueResolutionWorkflow() throws Exception {
        Path testPdf = testOutputPath();
        try (PdfWriter writer = new PdfWriter(testPdf.toString());
                PdfDocument pdfDoc = new PdfDocument(writer);
                Document layoutDoc = new Document(pdfDoc)) {
            pdfDoc.setTagged();
            layoutDoc.add(new Paragraph("Multiple Issues Test Document").setFontSize(16));
            layoutDoc.add(
                    new Paragraph(
                            "This document contains various elements that may "
                                    + "have accessibility issues."));

            Table table = new Table(3);
            table.addCell("Column 1");
            table.addCell("Column 2");
            table.addCell("Column 3");
            table.addCell("Value A");
            table.addCell("Value B");
            table.addCell("Value C");
            layoutDoc.add(table);

            com.itextpdf.layout.element.List list = new com.itextpdf.layout.element.List();
            list.add(new ListItem("First item"));
            list.add(new ListItem("Second item"));
            list.add(new ListItem("Third item"));
            layoutDoc.add(list);

            layoutDoc.add(
                    new Paragraph("Additional content to test various accessibility " + "rules."));
        }
        ProcessingResult result = createProcessingService(testPdf).remediate();
        saveRemediatedPdf(result);

        assertNotNull(result.detectedIssues(), "Should have detected issues");
        assertNotNull(result.appliedFixes(), "Should have applied fixes");
        assertNotNull(result.remainingIssues(), "Should have remaining issues");

        assertTrue(
                result.issuesRemaining() <= result.issuesDetected(),
                "Remaining issues should not exceed detected issues");
    }

    @Test
    void remediatedFigureWithTextIssueIsNotReportedAsRemaining() throws Exception {
        Path inputPath = createFigureWithTextPdf();
        ProcessingResult result = createProcessingService(inputPath).remediate();
        saveRemediatedPdf(result);

        assertTrue(
                result.detectedIssues().stream()
                        .anyMatch(i -> i.type() == IssueType.FIGURE_WITH_TEXT),
                "Detected issues should include FIGURE_WITH_TEXT");
        assertTrue(
                result.appliedFixes().stream()
                        .anyMatch(i -> i.type() == IssueType.FIGURE_WITH_TEXT),
                "Applied fixes should include FIGURE_WITH_TEXT");
        assertTrue(
                result.remainingIssues().stream()
                        .noneMatch(i -> i.type() == IssueType.FIGURE_WITH_TEXT),
                "Remaining issues should not include FIGURE_WITH_TEXT");
    }

    @Test
    void skipChecksExcludesDocumentLevelCheck() throws Exception {
        Path testPdf = testOutputPath();
        try (PdfWriter writer = new PdfWriter(testPdf.toString());
                PdfDocument pdfDoc = new PdfDocument(writer);
                Document layoutDoc = new Document(pdfDoc)) {
            pdfDoc.setTagged();
            layoutDoc.add(new Paragraph("Skip check test").setFontSize(16));
        }
        // Without skipping, DefaultLanguageCheck would normally run and potentially
        // find an issue. Skipping it should prevent that issue from appearing.
        ProcessingService service =
                new ProcessingService.ProcessingServiceBuilder()
                        .withPdfCustodian(new PdfCustodian(testPdf, null))
                        .withListener(new NoOpProcessingListener())
                        .skipChecks(java.util.Set.of("DefaultLanguageCheck"))
                        .build();
        IssueList issues = service.analyze();
        assertTrue(
                issues.stream().noneMatch(i -> i.type() == IssueType.LANGUAGE_NOT_SET),
                "Skipped document check should produce no issues");
    }

    @Test
    void skipChecksRemovesNamesFromOrderedChecks() throws Exception {
        ProcessingService service =
                new ProcessingService.ProcessingServiceBuilder()
                        .withPdfCustodian(new PdfCustodian(createFigureWithTextPdf(), null))
                        .withListener(new NoOpProcessingListener())
                        .withChecks(List.of("DefaultLanguageCheck", "TabOrderCheck"))
                        .skipChecks(
                                java.util.Set.of("DefaultLanguageCheck", "StructTreeOrderCheck"))
                        .build();

        ProcessingResult result = service.remediate();

        assertEquals(
                List.of("TabOrderCheck"),
                result.checkOutcomes().stream().map(CheckOutcome::check).toList());
    }

    @Test
    void includeChecksAppendsToOrderedChecksInDefaultOrder() throws Exception {
        ProcessingService service =
                new ProcessingService.ProcessingServiceBuilder()
                        .withPdfCustodian(new PdfCustodian(createFigureWithTextPdf(), null))
                        .withListener(new NoOpProcessingListener())
                        .withChecks(List.of("DefaultLanguageCheck"))
                        .includeChecks(
                                java.util.Set.of(
                                        "TaggedPdfCheck", "TabOrderCheck", "DefaultLanguageCheck"))
                        .build();

        ProcessingResult result = service.remediate();

        assertEquals(
                List.of("DefaultLanguageCheck", "TabOrderCheck", "TaggedPdfCheck"),
                result.checkOutcomes().stream().map(CheckOutcome::check).toList());
    }

    @Test
    void onlyChecksOverridesOrderedChecks() throws Exception {
        ProcessingService service =
                new ProcessingService.ProcessingServiceBuilder()
                        .withPdfCustodian(new PdfCustodian(createFigureWithTextPdf(), null))
                        .withListener(new NoOpProcessingListener())
                        .withChecks(List.of("DefaultLanguageCheck"))
                        .onlyChecks(java.util.Set.of("TabOrderCheck"))
                        .build();

        ProcessingResult result = service.remediate();

        assertEquals(
                List.of("TabOrderCheck"),
                result.checkOutcomes().stream().map(CheckOutcome::check).toList());
    }

    @Test
    void rejectsUnknownSkipCheckWithOrderedChecks() {
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        new ProcessingService.ProcessingServiceBuilder()
                                .withPdfCustodian(new PdfCustodian(TAGGED_BASELINE_PDF, null))
                                .withListener(new NoOpProcessingListener())
                                .withChecks(List.of("TabOrderCheck"))
                                .skipChecks(java.util.Set.of("NoSuchCheck"))
                                .build());
    }

    @Test
    void rejectsSkipCheckWhenDependentCheckStillIncluded() {
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        new ProcessingService.ProcessingServiceBuilder()
                                .withPdfCustodian(new PdfCustodian(TAGGED_BASELINE_PDF, null))
                                .withListener(new NoOpProcessingListener())
                                .withChecks(java.util.List.of("MissingPagePartsCheck"))
                                .skipChecks(java.util.Set.of("NeedlessNestingCheck"))
                                .build(),
                "Skipping NeedlessNestingCheck should fail because MissingPagePartsCheck depends on it");
    }

    @Test
    void issuesDoNotAccumulateAcrossAnalyzeRuns() throws Exception {
        Path inputPath = createFigureWithTextPdf();
        ProcessingService service = createProcessingService(inputPath);

        IssueList firstRun = service.analyze();
        IssueList secondRun = service.analyze();

        assertEquals(
                firstRun.size(), secondRun.size(), "Issue count should stay stable across runs");
    }

    @Test
    void checkOutcomesKeepDetectionOrderAndRolesAtDetection() throws Exception {
        Path inputPath = createFigureWithTextPdf();
        ProcessingService service =
                new ProcessingService.ProcessingServiceBuilder()
                        .withPdfCustodian(new PdfCustodian(inputPath, null))
                        .withListener(new NoOpProcessingListener())
                        .withChecks(List.of())
                        .injectCheck(RetaggingCheck::new)
                        .build();

        ProcessingResult result = service.remediate();

        assertEquals(1, result.checkOutcomes().size());
        CheckOutcome check = result.checkOutcomes().getFirst();
        assertEquals("RetaggingCheck", check.check());
        List<Issue> issues = check.issues();
        assertEquals(List.of("later", "earlier"), issues.stream().map(Issue::message).toList());
        assertEquals(
                List.of("Figure", "Figure"), issues.stream().map(i -> i.where().role()).toList());
        assertEquals(
                List.of("H1", "P"), issues.stream().map(i -> i.resolution().message()).toList());
        assertNotNull(issues.getFirst().where().objNum());
        assertEquals(issues.getFirst().where().objNum(), issues.getLast().where().objNum());
    }

    @Test
    void checkOutcomesIncludeAllOutcomesAndChecksWithNoIssues() throws Exception {
        ProcessingService service =
                new ProcessingService.ProcessingServiceBuilder()
                        .withPdfCustodian(new PdfCustodian(createFigureWithTextPdf(), null))
                        .withListener(new NoOpProcessingListener())
                        .withChecks(List.of())
                        .injectCheck(OutcomeCheck::new)
                        .injectCheck(EmptyCheck::new)
                        .build();

        ProcessingResult result = service.remediate();

        assertEquals(2, result.checkOutcomes().size());
        List<Issue> issues = result.checkOutcomes().getFirst().issues();
        assertEquals(
                List.of(
                        IssueStatus.RESOLVED,
                        IssueStatus.SKIPPED,
                        IssueStatus.FAILED,
                        IssueStatus.UNRESOLVED),
                issues.stream().map(Issue::status).toList());
        assertTrue(result.checkOutcomes().getLast().issues().isEmpty());
    }

    @Test
    void runWhoseOnlyFixIsPartialKeepsItsChanges() throws Exception {
        ProcessingResult result =
                new ProcessingService.ProcessingServiceBuilder()
                        .withPdfCustodian(new PdfCustodian(createFigureWithTextPdf(), null))
                        .withListener(new NoOpProcessingListener())
                        .withChecks(List.of())
                        .injectCheck(PartialFixCheck::new)
                        .build()
                        .remediate();

        assertEquals(0, result.issuesResolved());
        assertTrue(result.dirty(), "a partial fix still changed the document");
        assertTrue(isStamped(result.tempOutputFile()));
    }

    // ── Helpers ──────────────────────────────────────────────────────

    private static class EmptyCheck extends StructTreeCheck {
        @Override
        public String name() {
            return "Empty";
        }

        @Override
        public String description() {
            return "Finds no issues";
        }

        @Override
        public IssueList getIssues() {
            return new IssueList();
        }
    }

    /** Emits one issue per remediation outcome on the first Figure. */
    private static class OutcomeCheck extends StructTreeCheck {
        private final IssueList issues = new IssueList();

        @Override
        public String name() {
            return "Outcomes";
        }

        @Override
        public String description() {
            return "Exercises remediation outcomes";
        }

        @Override
        public IssueList getIssues() {
            return issues;
        }

        @Override
        public boolean enterElement(Visit visit) {
            if (!PdfName.Figure.equals(visit.node().getRole())) {
                return true;
            }
            IssueFix skipped = new RetaggingFix(visit.node(), PdfName.H2, 10);
            IssueFix successful =
                    new IssueFix() {
                        @Override
                        public void apply(DocContext ctx) {
                            visit.node().setRole(PdfName.P);
                        }

                        @Override
                        public List<PdfStructElem> touchedElements() {
                            return List.of();
                        }

                        @Override
                        public boolean invalidates(IssueFix other) {
                            return other == skipped;
                        }
                    };
            IssueFix failed =
                    new IssueFix() {
                        @Override
                        public int priority() {
                            return 20;
                        }

                        @Override
                        public void apply(DocContext ctx) {
                            throw new IllegalStateException("Cannot apply");
                        }

                        @Override
                        public List<PdfStructElem> touchedElements() {
                            return List.of();
                        }
                    };
            for (IssueFix fix : Arrays.asList(successful, skipped, failed, null)) {
                issues.add(
                        new Issue(
                                IssueType.FIGURE_WITH_TEXT,
                                IssueSev.WARNING,
                                visit.locus(),
                                "Detected figure issue",
                                fix));
            }
            return true;
        }
    }

    /** Retags the first Figure with a fix that leaves its issue partly unresolved. */
    private static class PartialFixCheck extends StructTreeCheck {
        private final IssueList issues = new IssueList();

        @Override
        public String name() {
            return "Partial";
        }

        @Override
        public String description() {
            return "Partly fixes a figure";
        }

        @Override
        public IssueList getIssues() {
            return issues;
        }

        @Override
        public boolean enterElement(Visit visit) {
            if (PdfName.Figure.equals(visit.node().getRole())) {
                issues.add(
                        new Issue(
                                IssueType.FIGURE_WITH_TEXT,
                                IssueSev.WARNING,
                                visit.locus(),
                                "partly fixable",
                                new IssueFix() {
                                    @Override
                                    public void apply(DocContext ctx) {
                                        visit.node().setRole(PdfName.P);
                                    }

                                    @Override
                                    public List<PdfStructElem> touchedElements() {
                                        return List.of();
                                    }

                                    @Override
                                    public boolean isPartial() {
                                        return true;
                                    }
                                }));
            }
            return true;
        }
    }

    private static class RetaggingCheck extends StructTreeCheck {
        private final IssueList issues = new IssueList();

        @Override
        public String name() {
            return "Retagging";
        }

        @Override
        public String description() {
            return "Retags a figure twice";
        }

        @Override
        public boolean enterElement(Visit visit) {
            if (PdfName.Figure.equals(visit.node().getRole())) {
                Locus where = visit.locus();
                issues.add(
                        new Issue(
                                IssueType.FIGURE_WITH_TEXT,
                                IssueSev.WARNING,
                                where,
                                "later",
                                new RetaggingFix(visit.node(), PdfName.H1, 20)));
                issues.add(
                        new Issue(
                                IssueType.FIGURE_WITH_TEXT,
                                IssueSev.WARNING,
                                where,
                                "earlier",
                                new RetaggingFix(visit.node(), PdfName.P, 10)));
            }
            return true;
        }

        @Override
        public IssueList getIssues() {
            return issues;
        }
    }

    private record RetaggingFix(PdfStructElem element, PdfName role, int priority)
            implements IssueFix {
        @Override
        public void apply(DocContext ctx) {
            element.setRole(role);
        }

        @Override
        public List<PdfStructElem> touchedElements() {
            return List.of(element);
        }

        @Override
        public String describe() {
            return role.getValue();
        }
    }

    private Path createUntaggedPdf() throws Exception {
        Path output = testOutputPath("untagged.pdf");
        try (PdfDocument doc = new PdfDocument(new PdfWriter(output.toString()))) {
            doc.addNewPage();
        }
        return output;
    }

    private ProcessingService createProcessingService(Path testPdf) {
        return new ProcessingService.ProcessingServiceBuilder()
                .withPdfCustodian(new PdfCustodian(testPdf, null))
                .withListener(new NoOpProcessingListener())
                .build();
    }

    /** Creates a PDF with a Figure element containing text (low-level structure API). */
    private Path createFigureWithTextPdf() throws Exception {
        Path outputPath = testOutputPath();

        try (PdfDocument pdfDoc =
                new PdfDocument(new com.itextpdf.kernel.pdf.PdfWriter(outputPath.toString()))) {
            pdfDoc.setTagged();
            PdfPage page = pdfDoc.addNewPage();
            PdfStructTreeRoot root = pdfDoc.getStructTreeRoot();
            PdfStructElem documentElem = new PdfStructElem(pdfDoc, PdfName.Document);
            root.addKid(documentElem);
            PdfStructElem figure = new PdfStructElem(pdfDoc, PdfName.Figure, page);
            documentElem.addKid(figure);

            PdfMcrNumber mcr = new PdfMcrNumber(page, figure);
            figure.addKid(mcr);

            PdfDictionary props = new PdfDictionary();
            props.put(PdfName.MCID, new PdfNumber(mcr.getMcid()));
            PdfCanvas canvas = new PdfCanvas(page);
            canvas.beginMarkedContent(PdfName.Figure, props);
            PdfFont font = PdfFontFactory.createFont(StandardFonts.HELVETICA);
            canvas.beginText();
            canvas.setFontAndSize(font, 24);
            canvas.moveText(100, 750);
            canvas.showText("Figure text that should trigger remediation");
            canvas.endText();
            canvas.endMarkedContent();
        }

        return outputPath;
    }

    private static boolean isListStructureIssue(IssueType issueType) {
        return issueType == IssueType.TAG_WRONG_CHILD
                || issueType == IssueType.TAG_WRONG_CHILD_COUNT
                || issueType == IssueType.TAG_WRONG_CHILD_PATTERN;
    }

    @Test
    void remediatedDocumentIsStamped() throws Exception {
        ProcessingResult result = createProcessingService(TAGGED_BASELINE_PDF).remediate();

        assertTrue(result.issuesResolved() > 0);
        assertTrue(isStamped(result.tempOutputFile()));
    }

    @Test
    void unknownCheckNameIsRejected() {
        ProcessingService.ProcessingServiceBuilder builder =
                new ProcessingService.ProcessingServiceBuilder()
                        .withPdfCustodian(new PdfCustodian(TAGGED_BASELINE_PDF, null))
                        .withListener(new NoOpProcessingListener())
                        .onlyChecks(java.util.Set.of("NoSuchCheck"));

        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void unknownSkippedCheckNameIsRejected() {
        ProcessingService.ProcessingServiceBuilder builder =
                new ProcessingService.ProcessingServiceBuilder()
                        .withPdfCustodian(new PdfCustodian(TAGGED_BASELINE_PDF, null))
                        .withListener(new NoOpProcessingListener())
                        .skipChecks(java.util.Set.of("NoSuchCheck"));

        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void knownCheckNamesAreAccepted() {
        new ProcessingService.ProcessingServiceBuilder()
                .withPdfCustodian(new PdfCustodian(TAGGED_BASELINE_PDF, null))
                .withListener(new NoOpProcessingListener())
                .onlyChecks(java.util.Set.of("MistaggedListCheck"))
                .includeChecks(java.util.Set.of("NeedlessNestingCheck"))
                .build();
    }

    @Test
    void onlyChecksRunInTheGivenOrder() throws Exception {
        // Listed in the reverse of their ProcessingDefaults order
        List<String> requested = List.of("ScribbledInstructionCheck", "UnscopedTableHeaderCheck");
        List<String> started = new ArrayList<>();

        new ProcessingService.ProcessingServiceBuilder()
                .withPdfCustodian(new PdfCustodian(TAGGED_BASELINE_PDF, null))
                .withListener(
                        new NoOpProcessingListener() {
                            @Override
                            public void onCheckStart(Check check) {
                                started.add(check.getClass().getSimpleName());
                            }
                        })
                .onlyChecks(new LinkedHashSet<>(requested))
                .build()
                .analyze();

        assertEquals(requested, started);
    }

    @Test
    void runThatChangesNothingIsNotStamped() throws Exception {
        ProcessingResult result =
                new ProcessingService.ProcessingServiceBuilder()
                        .withPdfCustodian(new PdfCustodian(TAGGED_BASELINE_PDF, null))
                        .withListener(new NoOpProcessingListener())
                        .withChecks(List.of())
                        .build()
                        .remediate();

        assertEquals(0, result.issuesResolved());
        assertFalse(result.dirty());
        assertFalse(isStamped(result.tempOutputFile()));
    }

    /** Whether the tool recorded a modification on the document it wrote. */
    private static boolean isStamped(Path pdf) throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfReader(pdf.toString()))) {
            String creator = doc.getDocumentInfo().getCreator();
            return creator != null && creator.contains("modified using PDF-AutoA11y");
        }
    }
}
