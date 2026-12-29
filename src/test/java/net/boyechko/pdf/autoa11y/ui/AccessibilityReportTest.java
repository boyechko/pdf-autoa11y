// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.ui;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.boyechko.pdf.autoa11y.core.ProcessingResult;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueMsg;
import net.boyechko.pdf.autoa11y.issue.IssueSev;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AccessibilityReportTest {

    @TempDir Path tempDir;

    @Test
    void noIssuesProducesCleanReport() throws IOException {
        ProcessingResult result = resultWith(new IssueList());
        String report = generateReport(result);

        assertContains(report, "Issues detected:  0");
        assertContains(report, "Issues resolved:  0");
        assertContains(report, "Issues remaining: 0");
        assertContains(report, "No accessibility issues were detected.");
        assertNotContains(report, "[RESOLVED]");
        assertNotContains(report, "[REMAINING]");
    }

    @Test
    void resolvedIssuesShowResolutionNotes() throws IOException {
        IssueList issues = new IssueList();
        Issue langIssue =
                new Issue(IssueType.LANGUAGE_NOT_SET, IssueSev.ERROR, "Document language not set");
        langIssue.markResolved(new IssueMsg("Set document language to \"en\"", langIssue.where()));
        issues.add(langIssue);

        ProcessingResult result = resultWith(issues);
        String report = generateReport(result);

        assertContains(report, "[RESOLVED] 1 document default language not set");
        assertContains(report, "  -> Set document language to \"en\"");
        assertContains(report, "Issues detected:  1");
        assertContains(report, "Issues resolved:  1");
        assertContains(report, "Issues remaining: 0");
    }

    @Test
    void remainingIssuesShowMessagesWithLocation() throws IOException {
        IssueList issues = new IssueList();
        issues.add(
                new Issue(
                        IssueType.FIGURE_MISSING_ALT,
                        IssueSev.ERROR,
                        Locus.atPage(3),
                        "Figure missing alt text"));
        issues.add(
                new Issue(
                        IssueType.FIGURE_MISSING_ALT,
                        IssueSev.ERROR,
                        Locus.atPage(7),
                        "Figure missing alt text"));

        ProcessingResult result = resultWith(issues);
        String report = generateReport(result);

        assertContains(report, "[REMAINING] 2 images missing alt text");
        assertContains(report, "  - Figure missing alt text (p. 3)");
        assertContains(report, "  - Figure missing alt text (p. 7)");
        assertContains(report, "Issues remaining: 2");
    }

    @Test
    void remainingPartlyFixedIssueSaysWhatWasRepaired() throws IOException {
        Issue issue =
                new Issue(
                        IssueType.LIST_MISTAGGED,
                        IssueSev.WARNING,
                        Locus.atPage(2),
                        "8 loose items");
        issue.markPartial(new IssueMsg("Split lumped items", Locus.atPage(2)));
        IssueList issues = new IssueList();
        issues.add(issue);

        String report = generateReport(resultWith(issues));

        assertContains(report, "Split lumped items");
    }

    @Test
    void mixedResolvedAndRemainingGroupedCorrectly() throws IOException {
        IssueList issues = new IssueList();

        Issue resolved =
                new Issue(IssueType.TAG_WRONG_CHILD, IssueSev.WARNING, "Wrong child in Document");
        resolved.markResolved(new IssueMsg("Wrapped in Sect", resolved.where()));
        issues.add(resolved);

        Issue remaining =
                new Issue(IssueType.TAG_WRONG_CHILD, IssueSev.WARNING, "Wrong child in Table");
        issues.add(remaining);

        ProcessingResult result = resultWith(issues);
        String report = generateReport(result);

        assertContains(report, "[RESOLVED] 1 tags with wrong children");
        assertContains(report, "  -> Wrapped in Sect");
        assertContains(report, "[REMAINING] 1 tags with wrong children");
        assertContains(report, "  - Wrong child in Table");
    }

    @Test
    void headerContainsInputAndOutputPaths() throws IOException {
        ProcessingResult result = resultWith(new IssueList());
        String report = generateReport(result);

        assertContains(report, "PDF Accessibility Remediation Report");
        assertContains(report, "Input:    /input/test.pdf");
        assertContains(report, "Output:   /output/test_autoa11y.pdf");
        assertContains(report, "Date:");
    }

    @Test
    void resolvedGroupsUseFixResolvedItemCount() throws IOException {
        IssueList issues = new IssueList();

        Issue needlessNesting =
                new Issue(
                        IssueType.NEEDLESS_NESTING,
                        IssueSev.WARNING,
                        "Found grouping wrappers",
                        new FixedCountIssueFix(49));
        needlessNesting.markResolved(
                new IssueMsg("Flattened 49 grouping element(s)", Locus.none()));
        issues.add(needlessNesting);

        Issue pageParts =
                new Issue(
                        IssueType.PAGE_PARTS_NOT_NORMALIZED,
                        IssueSev.WARNING,
                        "Direct Document children should be grouped into page-level Part elements",
                        new FixedCountIssueFix(9675));
        pageParts.markResolved(
                new IssueMsg(
                        "Normalized page Parts: created 653 Part(s), moved 9675 element(s)",
                        Locus.none()));
        issues.add(pageParts);

        ProcessingResult result = resultWith(issues);
        String report = generateReport(result);

        assertContains(report, " 653 Part(s)");
        assertContains(report, " 49 grouping");
        assertContains(report, " 9675 element(s)");
    }

    @Test
    void summaryIncludesResolvedBreakdownLines() throws IOException {
        IssueList issues = new IssueList();

        Issue langIssue =
                new Issue(IssueType.LANGUAGE_NOT_SET, IssueSev.ERROR, "Document language not set");
        langIssue.markResolved(new IssueMsg("Set document language to \"en\"", Locus.none()));
        issues.add(langIssue);

        Issue nestingIssue =
                new Issue(
                        IssueType.NEEDLESS_NESTING,
                        IssueSev.WARNING,
                        "Found grouping wrappers",
                        new FixedCountIssueFix(49));
        nestingIssue.markResolved(new IssueMsg("Flattened 49 grouping element(s)", Locus.none()));
        issues.add(nestingIssue);

        ProcessingResult result = resultWith(issues);
        String report = generateReport(result);

        assertContains(report, "Resolved Breakdown");
        assertContains(report, IssueType.LANGUAGE_NOT_SET.groupLabel());
        assertContains(report, " 49 ");
        assertContains(report, IssueType.NEEDLESS_NESTING.groupLabel());
        assertTrue(
                report.indexOf("Resolved Breakdown") < report.indexOf("Issues\n"),
                "Resolved Breakdown should appear in summary before detailed section");
    }

    private ProcessingResult resultWith(IssueList issues) {
        return new ProcessingResult(
                issues,
                issues.getResolvedIssues(),
                issues.getRemainingIssues(),
                null,
                false,
                List.of());
    }

    private String generateReport(ProcessingResult result) throws IOException {
        Path reportPath = tempDir.resolve("test.report.txt");
        AccessibilityReport.write(
                result,
                Path.of("/input/test.pdf"),
                Path.of("/output/test_autoa11y.pdf"),
                reportPath);
        return Files.readString(reportPath);
    }

    private void assertContains(String text, String expected) {
        assertTrue(
                text.contains(expected),
                "Expected report to contain: \"" + expected + "\"\nActual:\n" + text);
    }

    private void assertNotContains(String text, String unexpected) {
        assertFalse(
                text.contains(unexpected),
                "Expected report NOT to contain: \"" + unexpected + "\"\nActual:\n" + text);
    }

    private static final class FixedCountIssueFix implements IssueFix {
        private final int resolvedItemCount;

        private FixedCountIssueFix(int resolvedItemCount) {
            this.resolvedItemCount = resolvedItemCount;
        }

        @Override
        public void apply(DocContext ctx) {
            // No-op for reporting tests.
        }

        @Override
        public List<PdfStructElem> touchedElements() {
            return List.of();
        }

        @Override
        public int resolvedItemCount() {
            return resolvedItemCount;
        }
    }
}
