// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.itextpdf.kernel.geom.Rectangle;
import com.itextpdf.kernel.pdf.PdfArray;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfNumber;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.action.PdfAction;
import com.itextpdf.kernel.pdf.annot.PdfLinkAnnotation;
import com.itextpdf.kernel.pdf.tagging.PdfObjRef;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import com.itextpdf.kernel.pdf.tagging.PdfStructTreeRoot;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.DocValue.Scribble;
import net.boyechko.pdf.autoa11y.document.Link;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import net.boyechko.pdf.autoa11y.validation.StructTreeWalker;
import org.junit.jupiter.api.Test;

class InvalidLinkUriCheckTest extends PdfTestBase {

    @Test
    void flagsLinkWithInvalidUri() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            PdfStructElem link = buildLinkWithUri(pdfDoc, "https://practice.10");

            IssueList issues = runCheck(pdfDoc);

            assertEquals(1, issues.size(), "Expected one invalid-URI issue");
            Issue issue = issues.get(0);
            assertEquals(IssueType.INVALID_LINK_URI, issue.type());

            Scribble scribble = Tag.of(link).scribble();
            assertFalse(scribble.isEmpty(), "Expected a scribble on the Link element");
            assertTrue(scribble.toolAuthored(), "Scribble should read as tool-authored");
            assertTrue(
                    scribble.body().startsWith(InvalidLinkUriCheck.CHECK_SCRIBBLE_PREFIX),
                    "Scribble should open with the check's tag");
            assertTrue(
                    scribble.body().contains("https://practice.10"),
                    "Scribble should include offending URI");
        }
    }

    @Test
    void ignoresLinkWithValidUri() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            buildLinkWithUri(pdfDoc, "https://example.com/page");

            IssueList issues = runCheck(pdfDoc);

            assertEquals(0, issues.size(), "Valid URI should produce no issues");
        }
    }

    @Test
    void ignoresLinkWithoutUriAction() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            pdfDoc.setTagged();
            PdfPage page = pdfDoc.addNewPage();

            PdfStructTreeRoot root = pdfDoc.getStructTreeRoot();
            PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
            root.addKid(document);
            PdfStructElem p = new PdfStructElem(pdfDoc, PdfName.P, page);
            document.addKid(p);

            // Link annotation with no /A action at all.
            PdfLinkAnnotation annot = new PdfLinkAnnotation(new Rectangle(100, 700, 60, 14));
            page.addAnnotation(-1, annot, false);

            PdfStructElem linkElem = new PdfStructElem(pdfDoc, PdfName.Link, page);
            p.addKid(linkElem);
            int spi = pdfDoc.getNextStructParentIndex();
            linkElem.addKid(new PdfObjRef(annot, linkElem, spi));

            IssueList issues = runCheck(pdfDoc);

            assertEquals(
                    0, issues.size(), "Links with no URI action are out of this check's scope");
        }
    }

    @Test
    void ignoresLinkWithInternalDestination() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            pdfDoc.setTagged();
            PdfPage page = pdfDoc.addNewPage();

            PdfStructTreeRoot root = pdfDoc.getStructTreeRoot();
            PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
            root.addKid(document);
            PdfStructElem p = new PdfStructElem(pdfDoc, PdfName.P, page);
            document.addKid(p);

            // Link annotation with an explicit /Dest [page /XYZ x y zoom] — typical TOC link.
            PdfLinkAnnotation annot = new PdfLinkAnnotation(new Rectangle(100, 700, 60, 14));
            PdfArray dest = new PdfArray();
            dest.add(page.getPdfObject());
            dest.add(PdfName.XYZ);
            dest.add(new PdfNumber(100));
            dest.add(new PdfNumber(700));
            dest.add(new PdfNumber(0));
            annot.getPdfObject().put(PdfName.Dest, dest);
            page.addAnnotation(-1, annot, false);

            PdfStructElem linkElem = new PdfStructElem(pdfDoc, PdfName.Link, page);
            p.addKid(linkElem);
            int spi = pdfDoc.getNextStructParentIndex();
            linkElem.addKid(new PdfObjRef(annot, linkElem, spi));

            IssueList issues = runCheck(pdfDoc);

            assertEquals(0, issues.size(), "Internal-destination Links should not be flagged");
        }
    }

    @Test
    void scribblingAnInvalidUriChangesDoc() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            buildLinkWithUri(pdfDoc, "https://practice.10");
            InvalidLinkUriCheck check = new InvalidLinkUriCheck();

            check.findIssues(new DocContext(pdfDoc));

            assertTrue(check.hasChangedDoc());
        }
    }

    @Test
    void clearingStaleScribbleChangesDoc() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            PdfStructElem link = buildLinkWithUri(pdfDoc, "https://example.com/page");
            Tag.of(link).stamp(InvalidLinkUriCheck.CHECK_SCRIBBLE_PREFIX + " stale");
            InvalidLinkUriCheck check = new InvalidLinkUriCheck();

            check.findIssues(new DocContext(pdfDoc));

            assertTrue(check.hasChangedDoc());
        }
    }

    @Test
    void validUriLeavesDocUnchanged() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            buildLinkWithUri(pdfDoc, "https://example.com/page");
            InvalidLinkUriCheck check = new InvalidLinkUriCheck();

            check.findIssues(new DocContext(pdfDoc));

            assertFalse(check.hasChangedDoc());
        }
    }

    @Test
    void uriWithSpaceIsFixedByPercentEncoding() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            PdfStructElem link =
                    buildLinkWithUri(pdfDoc, "https://example.edu/#/courses/B ACCT510");

            IssueList issues = runCheck(pdfDoc);

            assertEquals(1, issues.size(), "Expected one invalid-URI issue");
            assertNotNull(issues.get(0).fix(), "Encodable URI should come with a fix");
            assertTrue(Tag.of(link).scribble().isEmpty(), "Fixable URI needs no reviewer scribble");

            issues.get(0).fix().apply(new DocContext(pdfDoc));

            String fixed = Link.getUri(Tag.of(link).objectRefs().getFirst().referencedObject());
            assertEquals("https://example.edu/#/courses/B%20ACCT510", fixed);
            assertEquals(0, runCheck(pdfDoc).size(), "Fixed URI should no longer be flagged");
        }
    }

    @Test
    void unencodableInvalidUriHasNoFix() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            buildLinkWithUri(pdfDoc, "https://practice.10");

            IssueList issues = runCheck(pdfDoc);

            assertNull(issues.get(0).fix(), "Encoding cannot repair a bad domain");
        }
    }

    private PdfStructElem buildLinkWithUri(PdfDocument pdfDoc, String uri) {
        pdfDoc.setTagged();
        PdfPage page = pdfDoc.addNewPage();

        PdfStructTreeRoot root = pdfDoc.getStructTreeRoot();
        PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
        root.addKid(document);
        PdfStructElem p = new PdfStructElem(pdfDoc, PdfName.P, page);
        document.addKid(p);

        PdfLinkAnnotation annot =
                new PdfLinkAnnotation(new Rectangle(100, 700, 60, 14))
                        .setAction(PdfAction.createURI(uri));
        page.addAnnotation(-1, annot, false);

        PdfStructElem linkElem = new PdfStructElem(pdfDoc, PdfName.Link, page);
        p.addKid(linkElem);
        int spi = pdfDoc.getNextStructParentIndex();
        linkElem.addKid(new PdfObjRef(annot, linkElem, spi));
        return linkElem;
    }

    private IssueList runCheck(PdfDocument pdfDoc) {
        DocContext ctx = new DocContext(pdfDoc);
        StructTreeWalker walker = new StructTreeWalker();
        walker.addVisitor(new InvalidLinkUriCheck());
        return walker.walk(pdfDoc.getStructTreeRoot(), ctx);
    }
}
