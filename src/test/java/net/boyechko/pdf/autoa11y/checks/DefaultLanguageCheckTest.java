// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfString;
import com.itextpdf.kernel.pdf.PdfWriter;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueSev;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import org.junit.jupiter.api.Test;

class DefaultLanguageCheckTest extends PdfTestBase {

    @Test
    void warnsWithoutFixWhenDocumentLanguageNotSet() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.addNewPage();

            IssueList issues = new DefaultLanguageCheck().findIssues(new DocContext(doc));

            assertEquals(1, issues.size());
            Issue issue = issues.get(0);
            assertEquals(IssueType.LANGUAGE_NOT_SET, issue.type());
            assertEquals(IssueSev.WARNING, issue.severity());
            assertNull(issue.fix(), "Language should be left for manual review");
        }
    }

    @Test
    void reportsDocumentLanguageForReviewWhenSet() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.addNewPage();
            doc.getCatalog().setLang(new PdfString("FR-ca"));

            IssueList issues = new DefaultLanguageCheck().findIssues(new DocContext(doc));

            assertEquals(1, issues.size());
            Issue issue = issues.get(0);
            assertEquals(IssueType.DOCUMENT_LANGUAGE, issue.type());
            assertEquals(IssueSev.WARNING, issue.severity());
            assertNull(issue.fix());
            assertTrue(issue.message().contains("fr-CA"), "Should name the language");
        }
    }
}
