// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfNumber;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.kernel.pdf.tagging.PdfMcr;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import org.junit.jupiter.api.Test;

class IrregularTocCheckTest extends PdfTestBase {

    /** Catalog pages opening with a regular TOC whose entries each have their own TOCI. */
    private static final Path REGULAR_TOC_PDF = Path.of("src/test/resources/catalog_250-252.pdf");

    private static final String LONG_ENTRY = "Dropping all courses for the quarter and more";

    /**
     * Draws a regular TOC with one TOCI per entry, each line of an entry as its own marked content
     * in the entry's P, and runs the check on the saved file, whose content streams text extraction
     * can read.
     */
    private IssueList checkToc(List<List<String>> entries) throws Exception {
        return checkToc(entries, false);
    }

    /** As {@link #checkToc(List)}, optionally adding each entry's lines to its P bottom-up. */
    private IssueList checkToc(List<List<String>> entries, boolean reverseKids) throws Exception {
        Path pdfFile = testOutputPath();
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(pdfFile.toString()))) {
            pdfDoc.setTagged();
            PdfPage page = pdfDoc.addNewPage();
            PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
            pdfDoc.getStructTreeRoot().addKid(document);
            PdfStructElem toc = new PdfStructElem(pdfDoc, PdfName.TOC);
            document.addKid(toc);

            PdfCanvas canvas = new PdfCanvas(page);
            float y = 700;
            for (List<String> lines : entries) {
                PdfStructElem toci = new PdfStructElem(pdfDoc, PdfName.TOCI);
                toc.addKid(toci);
                PdfStructElem p = new PdfStructElem(pdfDoc, PdfName.P);
                toci.addKid(p);
                List<PdfMcr> mcrs = new ArrayList<>();
                for (String line : lines) {
                    mcrs.add(Tag.of(p).addMarkedContent(page).mcr());
                }
                if (reverseKids) {
                    // Struct order runs bottom-up while the page reads top-down
                    mcrs = mcrs.reversed();
                }
                for (int i = 0; i < lines.size(); i++) {
                    drawLine(canvas, mcrs.get(i), lines.get(i), y);
                    y -= 14;
                }
                y -= 14;
            }
        }
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            return new IrregularTocCheck().findIssues(new DocContext(pdfDoc));
        }
    }

    private static void drawLine(PdfCanvas canvas, PdfMcr mcr, String text, float y)
            throws Exception {
        PdfDictionary props = new PdfDictionary();
        props.put(PdfName.MCID, new PdfNumber(mcr.getMcid()));
        canvas.beginMarkedContent(PdfName.P, props)
                .beginText()
                .setFontAndSize(PdfFontFactory.createFont(StandardFonts.HELVETICA), 12)
                .moveText(72, y)
                .showText(text)
                .endText()
                .endMarkedContent();
    }

    @Test
    void reportsTwoEntriesFusedIntoOneToci() throws Exception {
        IssueList issues =
                checkToc(
                        List.of(
                                List.of("Unrestricted drop period", "Late course drop period"),
                                List.of(LONG_ENTRY)));

        assertEquals(1, issues.size());
        assertEquals(IssueType.TOCI_FUSED, issues.get(0).type());
    }

    @Test
    void leavesWrappedEntryAlone() throws Exception {
        IssueList issues =
                checkToc(List.of(List.of(LONG_ENTRY, "wrapped tail"), List.of("Short entry")));

        assertTrue(issues.isEmpty());
    }

    @Test
    void leavesWrappedEntryWithKidsOutOfOrderAlone() throws Exception {
        IssueList issues =
                checkToc(
                        List.of(List.of(LONG_ENTRY, "wrapped tail"), List.of("Short entry")), true);

        assertTrue(issues.isEmpty());
    }

    @Test
    void leavesSingleLineEntriesAlone() throws Exception {
        IssueList issues = checkToc(List.of(List.of("Short entry"), List.of(LONG_ENTRY)));

        assertTrue(issues.isEmpty());
    }

    @Test
    void leavesCatalogTocWithSeparateEntriesAlone() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(REGULAR_TOC_PDF.toString()))) {
            IssueList issues = new IrregularTocCheck().findIssues(new DocContext(pdfDoc));

            assertTrue(issues.isEmpty());
        }
    }
}
