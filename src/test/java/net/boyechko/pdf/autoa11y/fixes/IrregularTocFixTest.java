// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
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
}
