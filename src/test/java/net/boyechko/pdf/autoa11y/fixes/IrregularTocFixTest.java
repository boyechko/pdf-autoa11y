// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfNumber;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.kernel.pdf.tagging.PdfMcr;
import com.itextpdf.kernel.pdf.tagging.PdfMcrNumber;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import com.itextpdf.kernel.pdf.tagging.StandardRoles;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Div;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Text;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.StructTree;
import net.boyechko.pdf.autoa11y.document.Tag;
import org.junit.jupiter.api.Test;

class IrregularTocFixTest extends PdfTestBase {

    @Test
    void paragraphEntryContentGoesIntoTociParagraphWithoutNesting() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()));
                Document layoutDoc = new Document(pdfDoc)) {
            pdfDoc.setTagged();
            Div div = new Div();
            div.getAccessibilityProperties().setRole(StandardRoles.TOC);
            Text text = new Text("Program of Study: Major");
            text.getAccessibilityProperties().setRole(null);
            div.add(new Paragraph(text));
            layoutDoc.add(div);
            layoutDoc.flush();
            PdfStructElem toc =
                    Tag.of(StructTree.findDocument(pdfDoc.getStructTreeRoot()))
                            .children()
                            .get(0)
                            .elem();

            new IrregularTocFix(toc).apply(new DocContext(pdfDoc));

            Tag toci = Tag.of(toc).children().get(0);
            assertEquals("TOCI", toci.role());
            Tag para = toci.children().get(0);
            assertEquals("P", para.role());
            assertTrue(para.children().isEmpty(), "P should hold no nested P");
            assertEquals(1, para.markedContent().size(), "P holds the MCR directly");
        }
    }

    @Test
    void emptyElementDoesNotJoinEntriesOnSeparateLines() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            pdfDoc.setTagged();
            PdfPage page = pdfDoc.addNewPage();
            PdfStructElem toc = new PdfStructElem(pdfDoc, PdfName.TOC);
            pdfDoc.getStructTreeRoot().addKid(toc);
            PdfStructElem upper = toc.addKid(new PdfStructElem(pdfDoc, PdfName.P, page));
            fillMarkedRect(page, upper.addKid(new PdfMcrNumber(page, upper)), 700);
            toc.addKid(new PdfStructElem(pdfDoc, PdfName.P));
            PdfStructElem lower = toc.addKid(new PdfStructElem(pdfDoc, PdfName.P, page));
            fillMarkedRect(page, lower.addKid(new PdfMcrNumber(page, lower)), 680);

            new IrregularTocFix(toc).apply(new DocContext(pdfDoc));

            assertEquals(2, Tag.of(toc).children().size(), "Each line is its own entry");
            for (Tag toci : Tag.of(toc).children()) {
                Tag para = toci.children().get(0);
                assertTrue(para.children().isEmpty(), "Empty P should be dropped, not moved");
                assertEquals(1, para.markedContent().size());
            }
        }
    }

    private static void fillMarkedRect(PdfPage page, PdfMcr mcr, float y) {
        PdfDictionary props = new PdfDictionary();
        props.put(PdfName.MCID, new PdfNumber(mcr.getMcid()));
        new PdfCanvas(page)
                .beginMarkedContent(PdfName.P, props)
                .rectangle(100, y, 200, 10)
                .fill()
                .endMarkedContent();
    }
}
