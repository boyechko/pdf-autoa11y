// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.kernel.geom.Rectangle;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.annot.PdfTextAnnotation;
import com.itextpdf.kernel.pdf.canvas.CanvasTag;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.kernel.pdf.tagging.PdfMcrNumber;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.List;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Tag;
import org.junit.jupiter.api.Test;

class TagAnnotationFixTest extends PdfTestBase {
    @Test
    void noteAboveNearestElementIsTaggedBeforeIt() throws Exception {
        try (PdfDocument pdfDoc = newTaggedDocument()) {
            PdfStructElem document = addElem(pdfDoc, null, PdfName.Document);
            PdfStructElem sect = addElem(pdfDoc, document, PdfName.Sect);
            addContent(pdfDoc, addElem(pdfDoc, sect, PdfName.Figure), 600);
            addContent(pdfDoc, addElem(pdfDoc, sect, PdfName.H1), 500);

            TagAnnotationFix fix = tagNoteAt(pdfDoc, 700);

            assertEquals(List.of("P", "Figure", "H1"), childRoles(sect));
            Tag annot = Tag.of(sect).children().getFirst().children().getFirst();
            assertEquals("Annot", annot.role());
            assertEquals(1, annot.objectRefs().size());
            assertFalse(fix.isPartial());
        }
    }

    @Test
    void noteBelowNearestElementIsTaggedAfterIt() throws Exception {
        try (PdfDocument pdfDoc = newTaggedDocument()) {
            PdfStructElem document = addElem(pdfDoc, null, PdfName.Document);
            addContent(pdfDoc, addElem(pdfDoc, document, PdfName.H1), 700);
            addContent(pdfDoc, addElem(pdfDoc, document, PdfName.P), 300);

            tagNoteAt(pdfDoc, 650);

            assertEquals(List.of("H1", "P", "P"), childRoles(document));
            assertEquals(1, Tag.of(document).children().get(1).children().size());
        }
    }

    @Test
    void noteBesideListItemIsTaggedOutsideTheList() throws Exception {
        try (PdfDocument pdfDoc = newTaggedDocument()) {
            PdfStructElem document = addElem(pdfDoc, null, PdfName.Document);
            PdfStructElem list = addElem(pdfDoc, document, PdfName.L);
            PdfStructElem item = addElem(pdfDoc, list, PdfName.LI);
            addContent(pdfDoc, addElem(pdfDoc, item, PdfName.LBody), 600);

            tagNoteAt(pdfDoc, 640);

            assertEquals(List.of("P", "L"), childRoles(document));
        }
    }

    @Test
    void noteOnPageWithoutTaggedContentNeedsManualReview() throws Exception {
        try (PdfDocument pdfDoc = newTaggedDocument()) {
            PdfStructElem document = addElem(pdfDoc, null, PdfName.Document);

            TagAnnotationFix fix = tagNoteAt(pdfDoc, 700);

            assertEquals(List.of("P"), childRoles(document));
            assertTrue(fix.isPartial());
        }
    }

    @Test
    void reapplyingDoesNotTagTwice() throws Exception {
        try (PdfDocument pdfDoc = newTaggedDocument()) {
            PdfStructElem document = addElem(pdfDoc, null, PdfName.Document);
            addContent(pdfDoc, addElem(pdfDoc, document, PdfName.H1), 600);

            tagNoteAt(pdfDoc, 700).apply(new DocContext(pdfDoc));

            assertEquals(List.of("P", "H1"), childRoles(document));
        }
    }

    private PdfDocument newTaggedDocument() {
        PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()));
        pdfDoc.setTagged();
        pdfDoc.addNewPage();
        return pdfDoc;
    }

    /** Adds an element under the parent, or at the top of the tree when the parent is null. */
    private static PdfStructElem addElem(PdfDocument pdfDoc, PdfStructElem parent, PdfName role) {
        PdfStructElem elem = new PdfStructElem(pdfDoc, role, pdfDoc.getPage(1));
        return parent == null ? pdfDoc.getStructTreeRoot().addKid(elem) : parent.addKid(elem);
    }

    /** Draws a 12pt-high box with its bottom edge at {@code y}, marked as the element's content. */
    private static void addContent(PdfDocument pdfDoc, PdfStructElem elem, float y) {
        PdfPage page = pdfDoc.getPage(1);
        PdfMcrNumber mcr = new PdfMcrNumber(page, elem);
        elem.addKid(mcr);
        new PdfCanvas(page)
                .openTag(new CanvasTag(elem.getRole(), mcr.getMcid()))
                .rectangle(100, y, 80, 12)
                .fill()
                .closeTag();
    }

    private static TagAnnotationFix tagNoteAt(PdfDocument pdfDoc, float y) throws Exception {
        PdfTextAnnotation note = new PdfTextAnnotation(new Rectangle(40, y, 18, 18));
        pdfDoc.getPage(1).addAnnotation(-1, note, false);
        TagAnnotationFix fix = new TagAnnotationFix(note.getPdfObject(), 1);
        fix.apply(new DocContext(pdfDoc));
        return fix;
    }

    private static List<String> childRoles(PdfStructElem elem) {
        return Tag.of(elem).children().stream().map(Tag::role).toList();
    }
}
