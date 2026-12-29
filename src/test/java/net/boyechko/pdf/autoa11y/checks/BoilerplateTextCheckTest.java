// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Paragraph;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.DocValue.Scribble;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import net.boyechko.pdf.autoa11y.validation.StructTreeWalker;
import org.junit.jupiter.api.Test;

class BoilerplateTextCheckTest extends PdfTestBase {

    @Test
    void defaultConstructorLoadsBuiltInPatterns() throws Exception {
        Path pdfFile =
                createTextPdf(
                        "BoilerplateTextCheckTest-builtin.pdf",
                        "This is a normal paragraph.",
                        "https://example.com/path/to/page [1/5/2024 9:00:00 PM]");
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            IssueList issues = walk(pdfDoc, new BoilerplateTextCheck());
            assertEquals(1, issues.size(), "Built-in patterns should detect footer URL+timestamp");
            assertEquals(IssueType.MISTAGGED_ARTIFACT, issues.get(0).type());
        }
    }

    @Test
    void emptyRulesListDetectsNothing() throws Exception {
        Path pdfFile =
                createTextPdf(
                        "BoilerplateTextCheckTest-empty-rules.pdf",
                        "https://example.com/path/to/page [1/5/2024 9:00:00 PM]");
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            IssueList issues = walk(pdfDoc, new BoilerplateTextCheck(List.of()));
            assertEquals(0, issues.size(), "Empty rules list means no text artifacting");
        }
    }

    @Test
    void detectsTextPatternFromCustomPatternMap() throws Exception {
        Map<String, String> patterns =
                Map.of("confidential-footer", "^\\s*CONFIDENTIAL\\s+FOOTER\\s*$");
        Path pdfFile =
                createTextPdf(
                        "BoilerplateTextCheckTest-custom-pattern.pdf",
                        "Regular body text.",
                        "CONFIDENTIAL FOOTER");
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            IssueList issues = walk(pdfDoc, new BoilerplateTextCheck(patterns));
            assertEquals(1, issues.size(), "Custom text pattern should be flagged");
            assertEquals(IssueType.MISTAGGED_ARTIFACT, issues.get(0).type());
        }
    }

    @Test
    void fixScribblesArtifactInstructionInsteadOfArtifacting() throws Exception {
        Path inputFile =
                createTextPdf("BoilerplateTextCheckTest-scribble.pdf", "Page 3 of 10", "Body.");
        try (PdfDocument pdfDoc =
                new PdfDocument(
                        new PdfReader(inputFile.toString()),
                        new PdfWriter(
                                testOutputStream("BoilerplateTextCheckTest-scribbled.pdf")))) {
            DocContext ctx = new DocContext(pdfDoc);
            IssueList issues = walk(pdfDoc, new BoilerplateTextCheck());
            assertEquals(1, issues.size());

            issues.get(0).fix().apply(ctx);
            issues.get(0).fix().apply(ctx);

            PdfStructElem p = firstParagraph(pdfDoc);
            assertEquals(PdfName.P, p.getRole(), "The element stays tagged until the next run");
            Scribble scribble = Tag.of(p).scribble();
            assertTrue(scribble.toolAuthored(), "Marked instruction should be tool-authored");
            assertEquals("!ARTIFACT", scribble.body());
        }
    }

    private static IssueList walk(PdfDocument pdfDoc, BoilerplateTextCheck check) {
        StructTreeWalker walker = new StructTreeWalker();
        walker.addVisitor(check);
        return walker.walk(pdfDoc.getStructTreeRoot(), new DocContext(pdfDoc));
    }

    private static PdfStructElem firstParagraph(PdfDocument pdfDoc) {
        return (PdfStructElem) pdfDoc.getStructTreeRoot().getKids().get(0).getKids().get(0);
    }

    private Path createTextPdf(String filename, String... lines) throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream(filename)))) {
            pdfDoc.setTagged();
            Document doc = new Document(pdfDoc);
            for (String line : lines) {
                doc.add(new Paragraph(line));
            }
            doc.close();
        }
        return testOutputPath(filename);
    }
}
