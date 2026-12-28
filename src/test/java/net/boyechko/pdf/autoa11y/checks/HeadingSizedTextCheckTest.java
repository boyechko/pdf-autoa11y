// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import static org.junit.jupiter.api.Assertions.*;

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
import com.itextpdf.kernel.pdf.tagging.PdfMcrNumber;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.io.IOException;
import java.nio.file.Path;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import org.junit.jupiter.api.Test;

class HeadingSizedTextCheckTest extends PdfTestBase {

    @Test
    void largeParagraphsAreRankedBySizeWhenNothingIsTagged() throws Exception {
        Path pdfFile = testOutputPath("largeParagraphsAreRankedBySizeWhenNothingIsTagged.pdf");
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(pdfFile.toString()))) {
            pdfDoc.setTagged();
            PdfPage page = pdfDoc.addNewPage();
            PdfStructElem docElem = newDocument(pdfDoc);

            addText(pdfDoc, page, docElem, PdfName.P, 24, "Title", 740);
            addText(pdfDoc, page, docElem, PdfName.P, 18, "Section", 710);
            addBodyText(pdfDoc, page, docElem);
        }

        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            IssueList issues = new HeadingSizedTextCheck().findIssues(new DocContext(pdfDoc));

            assertEquals(2, issues.size());
            assertEquals("H1", proposedLevel(issues, "Title"));
            assertEquals("H2", proposedLevel(issues, "Section"));
        }
    }

    @Test
    void uniformTextIsNotFlagged() throws Exception {
        Path pdfFile = testOutputPath("uniformTextIsNotFlagged.pdf");
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(pdfFile.toString()))) {
            pdfDoc.setTagged();
            PdfPage page = pdfDoc.addNewPage();
            PdfStructElem docElem = newDocument(pdfDoc);

            addBodyText(pdfDoc, page, docElem);
        }

        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            IssueList issues = new HeadingSizedTextCheck().findIssues(new DocContext(pdfDoc));

            assertTrue(issues.isEmpty());
        }
    }

    @Test
    void existingHeadingsAreNeverFlagged() throws Exception {
        Path pdfFile = testOutputPath("existingHeadingsAreNeverFlagged.pdf");
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(pdfFile.toString()))) {
            pdfDoc.setTagged();
            PdfPage page = pdfDoc.addNewPage();
            PdfStructElem docElem = newDocument(pdfDoc);

            // Sizes contradict the tags, but the tags are trusted.
            addText(pdfDoc, page, docElem, PdfName.H1, 14, "Title", 740);
            addText(pdfDoc, page, docElem, PdfName.H2, 24, "Section", 710);
            addText(pdfDoc, page, docElem, PdfName.H4, 18, "Subsection", 680);
            addBodyText(pdfDoc, page, docElem);
        }

        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            IssueList issues = new HeadingSizedTextCheck().findIssues(new DocContext(pdfDoc));

            assertTrue(issues.isEmpty());
        }
    }

    @Test
    void paragraphTakesTheLevelOfHeadingsTaggedAtItsSize() throws Exception {
        Path pdfFile = testOutputPath("paragraphTakesTheLevelOfHeadingsTaggedAtItsSize.pdf");
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(pdfFile.toString()))) {
            pdfDoc.setTagged();
            PdfPage page = pdfDoc.addNewPage();
            PdfStructElem docElem = newDocument(pdfDoc);

            // By size alone, 16pt would rank second and become an H2.
            addText(pdfDoc, page, docElem, PdfName.H1, 24, "Title", 740);
            addText(pdfDoc, page, docElem, PdfName.H2, 10, "Section", 710);
            addText(pdfDoc, page, docElem, PdfName.H3, 16, "Subsection", 680);
            addText(pdfDoc, page, docElem, PdfName.P, 16, "Untagged Subsection", 650);
            addBodyText(pdfDoc, page, docElem);
        }

        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            IssueList issues = new HeadingSizedTextCheck().findIssues(new DocContext(pdfDoc));

            assertEquals(1, issues.size());
            assertEquals("H3", proposedLevel(issues, "Untagged Subsection"));
        }
    }

    @Test
    void paragraphNeverBecomesASecondH1() throws Exception {
        Path pdfFile = testOutputPath("paragraphNeverBecomesASecondH1.pdf");
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(pdfFile.toString()))) {
            pdfDoc.setTagged();
            PdfPage page = pdfDoc.addNewPage();
            PdfStructElem docElem = newDocument(pdfDoc);

            // The H1 is set at body size, below the size of the untagged text.
            addText(pdfDoc, page, docElem, PdfName.H1, 10, "Title", 740);
            addText(pdfDoc, page, docElem, PdfName.P, 24, "Section", 710);
            addText(pdfDoc, page, docElem, PdfName.P, 24, "Another Section", 680);
            addBodyText(pdfDoc, page, docElem);
        }

        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            IssueList issues = new HeadingSizedTextCheck().findIssues(new DocContext(pdfDoc));

            assertEquals("H2", proposedLevel(issues, "Section"));
            assertEquals("H2", proposedLevel(issues, "Another Section"));
        }
    }

    @Test
    void proposedLevelDoesNotSkipALevel() throws Exception {
        Path pdfFile = testOutputPath("proposedLevelDoesNotSkipALevel.pdf");
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(pdfFile.toString()))) {
            pdfDoc.setTagged();
            PdfPage page = pdfDoc.addNewPage();
            PdfStructElem docElem = newDocument(pdfDoc);

            // The 14pt text ranks fourth but directly follows an H2.
            addText(pdfDoc, page, docElem, PdfName.P, 24, "Title", 740);
            addText(pdfDoc, page, docElem, PdfName.P, 20, "Section", 710);
            addText(pdfDoc, page, docElem, PdfName.P, 14, "Small", 680);
            addText(pdfDoc, page, docElem, PdfName.P, 12, "Smaller", 650);
            addText(pdfDoc, page, docElem, PdfName.P, 16, "Medium", 620);
            addBodyText(pdfDoc, page, docElem);
        }

        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            IssueList issues = new HeadingSizedTextCheck().findIssues(new DocContext(pdfDoc));

            assertEquals("H3", proposedLevel(issues, "Small"));
            assertEquals("H4", proposedLevel(issues, "Smaller"));
        }
    }

    @Test
    void textBeforeAnyHeadingIsReportedWithoutAFix() throws Exception {
        Path pdfFile = testOutputPath("textBeforeAnyHeadingIsReportedWithoutAFix.pdf");
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(pdfFile.toString()))) {
            pdfDoc.setTagged();
            PdfPage page = pdfDoc.addNewPage();
            PdfStructElem docElem = newDocument(pdfDoc);

            addText(pdfDoc, page, docElem, PdfName.P, 16, "Department Name", 740);
            addText(pdfDoc, page, docElem, PdfName.H1, 24, "Title", 710);
            addBodyText(pdfDoc, page, docElem);
        }

        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            IssueList issues = new HeadingSizedTextCheck().findIssues(new DocContext(pdfDoc));

            assertEquals(1, issues.size());
            assertNull(issues.getFirst().fix());
        }
    }

    @Test
    void onlyParagraphsUnderGroupingElementsAreConsidered() throws Exception {
        Path pdfFile = testOutputPath("onlyParagraphsUnderGroupingElementsAreConsidered.pdf");
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(pdfFile.toString()))) {
            pdfDoc.setTagged();
            PdfPage page = pdfDoc.addNewPage();
            PdfStructElem docElem = newDocument(pdfDoc);
            addText(pdfDoc, page, docElem, PdfName.H1, 24, "Title", 740);
            PdfStructElem sect = docElem.addKid(new PdfStructElem(pdfDoc, PdfName.Sect));
            PdfStructElem list = docElem.addKid(new PdfStructElem(pdfDoc, PdfName.L));
            PdfStructElem item = list.addKid(new PdfStructElem(pdfDoc, PdfName.LI));
            PdfStructElem itemBody = item.addKid(new PdfStructElem(pdfDoc, PdfName.LBody));

            addText(pdfDoc, page, itemBody, PdfName.P, 18, "List Item", 710);
            addText(pdfDoc, page, sect, PdfName.P, 18, "Section", 680);
            addBodyText(pdfDoc, page, docElem);
        }

        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            IssueList issues = new HeadingSizedTextCheck().findIssues(new DocContext(pdfDoc));

            assertEquals(1, issues.size(), "the paragraph in the list item is left alone");
            assertEquals("H2", proposedLevel(issues, "Section"));
        }
    }

    // == Helpers =========================================================

    /** Returns the level the fix proposes for the paragraph holding exactly the given text. */
    private static String proposedLevel(IssueList issues, String text) {
        Issue issue =
                issues.stream()
                        .filter(i -> i.message().contains("\"" + text + "\""))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("no issue for \"" + text + "\""));
        String description = issue.fix().describe();
        return description.substring(description.lastIndexOf(' ') + 1);
    }

    private static PdfStructElem newDocument(PdfDocument pdfDoc) {
        PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
        pdfDoc.getStructTreeRoot().addKid(document);
        return document;
    }

    /** Adds enough 10pt paragraphs to make 10pt the body size. */
    private static void addBodyText(PdfDocument pdfDoc, PdfPage page, PdfStructElem parent)
            throws IOException {
        for (int i = 0; i < 8; i++) {
            String text = "Body text paragraph " + i + " with enough content to dominate.";
            addText(pdfDoc, page, parent, PdfName.P, 10, text, 560 - i * 18);
        }
    }

    private static void addText(
            PdfDocument pdfDoc,
            PdfPage page,
            PdfStructElem parent,
            PdfName role,
            float fontSize,
            String text,
            float yPos)
            throws IOException {
        PdfStructElem elem = new PdfStructElem(pdfDoc, role, page);
        parent.addKid(elem);
        PdfMcrNumber mcr = new PdfMcrNumber(page, elem);
        elem.addKid(mcr);

        PdfDictionary props = new PdfDictionary();
        props.put(PdfName.MCID, new PdfNumber(mcr.getMcid()));
        new PdfCanvas(page)
                .beginMarkedContent(role, props)
                .beginText()
                .setFontAndSize(PdfFontFactory.createFont(StandardFonts.HELVETICA), fontSize)
                .moveText(72, yPos)
                .showText(text)
                .endText()
                .endMarkedContent();
    }
}
