// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.PdfUAConformance;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.WriterProperties;
import java.nio.file.Path;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueSev;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import org.junit.jupiter.api.Test;

class PdfUaConformanceCheckTest extends PdfTestBase {

    private final PdfUaConformanceCheck rule = new PdfUaConformanceCheck();

    @Test
    void warnsAboutPdfUaClaimWithoutOfferingFix() throws Exception {
        Path pdfPath = createPdfClaimingUa();

        try (PdfDocument doc = new PdfDocument(new PdfReader(pdfPath.toString()))) {
            DocContext ctx = new DocContext(doc);
            IssueList issues = rule.findIssues(ctx);

            assertEquals(1, issues.size(), "Should detect PDF/UA claim");
            Issue issue = issues.get(0);
            assertEquals(IssueType.FALSE_PDFUA_CONFORMANCE, issue.type());
            assertEquals(IssueSev.WARNING, issue.severity());
            assertNull(issue.fix(), "Should leave the claim for manual review");
        }
    }

    @Test
    void passesWhenNoClaim() throws Exception {
        Path pdfPath = testOutputPath("no_claim.pdf");
        try (PdfDocument doc = new PdfDocument(new PdfWriter(pdfPath.toString()))) {
            doc.addNewPage();
        }

        try (PdfDocument doc = new PdfDocument(new PdfReader(pdfPath.toString()))) {
            DocContext ctx = new DocContext(doc);
            IssueList issues = rule.findIssues(ctx);
            assertTrue(issues.isEmpty(), "Should pass when no PDF/UA claim");
        }
    }

    private Path createPdfClaimingUa() throws Exception {
        Path pdfPath = testOutputPath("claims_ua.pdf");
        WriterProperties props = new WriterProperties();
        props.addPdfUaXmpMetadata(PdfUAConformance.PDF_UA_1);
        try (PdfDocument doc = new PdfDocument(new PdfWriter(pdfPath.toString(), props))) {
            doc.addNewPage();
        }
        return pdfPath;
    }
}
