// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.kernel.geom.Rectangle;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfNumber;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.PdfString;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.action.PdfAction;
import com.itextpdf.kernel.pdf.annot.PdfAnnotation;
import com.itextpdf.kernel.pdf.annot.PdfLinkAnnotation;
import com.itextpdf.kernel.pdf.annot.PdfPopupAnnotation;
import com.itextpdf.kernel.pdf.annot.PdfTextAnnotation;
import com.itextpdf.kernel.pdf.annot.PdfWidgetAnnotation;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.fixes.TagAnnotationFix;
import net.boyechko.pdf.autoa11y.fixes.TagLinkFix;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import org.junit.jupiter.api.Test;

class UnmarkedAnnotationCheckTest extends PdfTestBase {
    private static final Rectangle RECT = new Rectangle(100, 100, 18, 18);

    @Test
    void untaggedLinkGetsLinkFix() throws Exception {
        IssueList issues =
                issuesFor(
                        new PdfLinkAnnotation(RECT)
                                .setAction(PdfAction.createURI("https://example.com")));
        assertEquals(1, issues.size());
        assertEquals(IssueType.UNMARKED_ANNOTATION, issues.get(0).type());
        assertInstanceOf(TagLinkFix.class, issues.get(0).fix());
    }

    @Test
    void untaggedStickyNoteGetsAnnotationFix() throws Exception {
        IssueList issues =
                issuesFor(new PdfTextAnnotation(RECT).setContents(new PdfString("Print both")));
        assertEquals(1, issues.size());
        assertEquals(IssueType.UNMARKED_ANNOTATION, issues.get(0).type());
        assertInstanceOf(TagAnnotationFix.class, issues.get(0).fix());
    }

    @Test
    void popupIsNotReported() throws Exception {
        assertTrue(issuesFor(new PdfPopupAnnotation(RECT)).isEmpty());
    }

    @Test
    void widgetIsNotReported() throws Exception {
        assertTrue(issuesFor(new PdfWidgetAnnotation(RECT)).isEmpty());
    }

    @Test
    void hiddenAnnotationIsNotReported() throws Exception {
        assertTrue(issuesFor(new PdfTextAnnotation(RECT).setFlag(PdfAnnotation.HIDDEN)).isEmpty());
    }

    @Test
    void taggedAnnotationIsNotReported() throws Exception {
        assertTrue(
                issuesFor(new PdfTextAnnotation(RECT).put(PdfName.StructParent, new PdfNumber(0)))
                        .isEmpty());
    }

    private IssueList issuesFor(PdfAnnotation annotation) throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            pdfDoc.setTagged();
            PdfPage page = pdfDoc.addNewPage();
            page.addAnnotation(-1, annotation, false);
            return new UnmarkedAnnotationCheck().findIssues(new DocContext(pdfDoc));
        }
    }
}
