// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.DocValue.Scribble;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import org.junit.jupiter.api.Test;

class SkippedHeadingLevelCheckTest extends PdfTestBase {

    @Test
    void headingThatSkipsALevelIsFlaggedOnce() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            PdfStructElem docElem = newDocument(pdfDoc);
            addKid(pdfDoc, docElem, "H1");
            addKid(pdfDoc, docElem, "H2");
            PdfStructElem skipping = addKid(pdfDoc, docElem, "H4");
            addKid(pdfDoc, docElem, "H4");

            IssueList issues = new SkippedHeadingLevelCheck().findIssues(new DocContext(pdfDoc));

            assertEquals(1, issues.size(), "the H4 after the first one skips nothing");
            assertEquals(Tag.of(skipping).objNum(), objNumOf(issues));
        }
    }

    @Test
    void returningToAHigherLevelIsNotFlagged() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            PdfStructElem docElem = newDocument(pdfDoc);
            addKid(pdfDoc, docElem, "H1");
            addKid(pdfDoc, docElem, "H2");
            addKid(pdfDoc, docElem, "H3");
            addKid(pdfDoc, docElem, "H2");
            addKid(pdfDoc, docElem, "H1");

            IssueList issues = new SkippedHeadingLevelCheck().findIssues(new DocContext(pdfDoc));

            assertTrue(issues.isEmpty());
        }
    }

    @Test
    void eachArtMustOpenWithH1() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            PdfStructElem docElem = newDocument(pdfDoc);
            PdfStructElem first = addKid(pdfDoc, docElem, "Art");
            addKid(pdfDoc, first, "H1");
            PdfStructElem second = addKid(pdfDoc, docElem, "Art");
            PdfStructElem opening = addKid(pdfDoc, second, "H2");

            IssueList issues = new SkippedHeadingLevelCheck().findIssues(new DocContext(pdfDoc));

            assertEquals(1, issues.size());
            assertEquals(Tag.of(opening).objNum(), objNumOf(issues));
        }
    }

    @Test
    void verifiedHeadingStillCountsTowardTheOutline() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            PdfStructElem docElem = newDocument(pdfDoc);
            addKid(pdfDoc, docElem, "H1");
            PdfStructElem verified = addKid(pdfDoc, docElem, "H2");
            Tag.of(verified).scribble(Scribble.user(Scribble.VERIFIED_TOKEN));
            addKid(pdfDoc, docElem, "H3");

            IssueList issues = new SkippedHeadingLevelCheck().findIssues(new DocContext(pdfDoc));

            assertTrue(issues.isEmpty());
        }
    }

    // == Helpers =========================================================

    private static int objNumOf(IssueList issues) {
        return issues.getFirst().where().objNum();
    }

    private static PdfStructElem newDocument(PdfDocument pdfDoc) {
        pdfDoc.setTagged();
        pdfDoc.addNewPage();
        PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
        pdfDoc.getStructTreeRoot().addKid(document);
        return document;
    }

    private static PdfStructElem addKid(PdfDocument pdfDoc, PdfStructElem parent, String role) {
        PdfStructElem kid = new PdfStructElem(pdfDoc, new PdfName(role));
        parent.addKid(kid);
        return kid;
    }
}
