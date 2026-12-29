// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.io.image.ImageData;
import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfNumber;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.PdfString;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.kernel.pdf.tagging.PdfMcrNumber;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import com.itextpdf.kernel.pdf.tagging.PdfStructTreeRoot;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Paragraph;
import java.nio.file.Path;
import java.util.Base64;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.fixes.MistaggedArtifactFix;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import net.boyechko.pdf.autoa11y.validation.StructTreeWalker;
import org.junit.jupiter.api.Test;

class TaggedDecorationCheckTest extends PdfTestBase {
    private static final String ONE_PIXEL_PNG_BASE64 =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO7Z0s0AAAAASUVORK5CYII=";

    @Test
    void fixIsIdempotent() throws Exception {
        Path inputFile = createSpaceOnlySpanPdf("TaggedDecorationCheckTest-idempotent.pdf");
        Path outputFile = testOutputPath("TaggedDecorationCheckTest-fixed.pdf");
        try (PdfDocument pdfDoc =
                new PdfDocument(
                        new PdfReader(inputFile.toString()),
                        new PdfWriter(outputFile.toString()))) {
            DocContext ctx = new DocContext(pdfDoc);
            PdfStructElem span =
                    (PdfStructElem) pdfDoc.getStructTreeRoot().getKids().get(0).getKids().get(0);
            MistaggedArtifactFix fix = new MistaggedArtifactFix(span);

            // Apply fix twice - should not throw
            fix.apply(ctx);
            assertDoesNotThrow(() -> fix.apply(ctx));
        }
    }

    @Test
    void detectsTinyTaggedImageAsDecoration() throws Exception {
        Path pdfFile = createTaggedImagePdf("TaggedDecorationCheckTest-tiny-image.pdf", 12f);
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            StructTreeWalker walker = new StructTreeWalker();
            walker.addVisitor(new TaggedDecorationCheck());

            IssueList issues = walker.walk(pdfDoc.getStructTreeRoot(), new DocContext(pdfDoc));
            assertEquals(
                    1, issues.size(), "Tiny tagged image should be flagged as mistagged artifact");
            assertEquals(IssueType.MISTAGGED_ARTIFACT, issues.get(0).type());
        }
    }

    @Test
    void detectsDecorativeFigureWithoutAltText() throws Exception {
        // 48pt is above the tiny threshold (20pt) but below meaningful (144w × 72h)
        Path pdfFile = createTaggedImagePdf("TaggedDecorationCheckTest-decorative.pdf", 48f);
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            StructTreeWalker walker = new StructTreeWalker();
            walker.addVisitor(new TaggedDecorationCheck());

            IssueList issues = walker.walk(pdfDoc.getStructTreeRoot(), new DocContext(pdfDoc));
            assertEquals(1, issues.size(), "Decorative figure without alt text should be flagged");
            assertEquals(IssueType.MISTAGGED_ARTIFACT, issues.get(0).type());
        }
    }

    @Test
    void doesNotFlagMeaningfulFigureAsDecoration() throws Exception {
        // 200pt × 200pt is above the meaningful thresholds (144w × 72h)
        Path pdfFile = createTaggedImagePdf("TaggedDecorationCheckTest-meaningful.pdf", 200f);
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            StructTreeWalker walker = new StructTreeWalker();
            walker.addVisitor(new TaggedDecorationCheck());

            IssueList issues = walker.walk(pdfDoc.getStructTreeRoot(), new DocContext(pdfDoc));
            assertEquals(0, issues.size(), "Meaningful-size figure should not be auto-artifacted");
        }
    }

    @Test
    void doesNotFlagFigureWithAltText() throws Exception {
        Path pdfFile =
                createTaggedImagePdf("TaggedDecorationCheckTest-with-alt.pdf", 48f, "A photo");
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            StructTreeWalker walker = new StructTreeWalker();
            walker.addVisitor(new TaggedDecorationCheck());

            IssueList issues = walker.walk(pdfDoc.getStructTreeRoot(), new DocContext(pdfDoc));
            assertEquals(0, issues.size(), "Figure with alt text should not be flagged");
        }
    }

    @Test
    void detectsFigureWithPathOnlyAsDecorative() throws Exception {
        Path pdfFile = createTaggedPathPdf("TaggedDecorationCheckTest-path-figure.pdf", 20f);
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            StructTreeWalker walker = new StructTreeWalker();
            walker.addVisitor(new TaggedDecorationCheck());

            IssueList issues = walker.walk(pdfDoc.getStructTreeRoot(), new DocContext(pdfDoc));
            assertEquals(
                    1, issues.size(), "Small path-only Figure should be flagged as decorative");
            assertEquals(IssueType.MISTAGGED_ARTIFACT, issues.get(0).type());
        }
    }

    @Test
    void doesNotFlagLargePathFigureAsDecorative() throws Exception {
        Path pdfFile = createTaggedPathPdf("TaggedDecorationCheckTest-large-path.pdf", 200f);
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            StructTreeWalker walker = new StructTreeWalker();
            walker.addVisitor(new TaggedDecorationCheck());

            IssueList issues = walker.walk(pdfDoc.getStructTreeRoot(), new DocContext(pdfDoc));
            assertEquals(0, issues.size(), "Large path Figure should not be flagged");
        }
    }

    @Test
    void detectsSpaceOnlySpanAsArtifact() throws Exception {
        Path pdfFile = createSpaceOnlySpanPdf("TaggedDecorationCheckTest-space-span.pdf");
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            StructTreeWalker walker = new StructTreeWalker();
            walker.addVisitor(new TaggedDecorationCheck());

            IssueList issues = walker.walk(pdfDoc.getStructTreeRoot(), new DocContext(pdfDoc));
            assertEquals(1, issues.size(), "Space-only Span should be flagged");
            assertEquals(IssueType.MISTAGGED_ARTIFACT, issues.get(0).type());
            assertTrue(issues.get(0).message().contains("Space-only"));
        }
    }

    @Test
    void doesNotFlagSpanWithRealText() throws Exception {
        Path pdfFile = createTextPdf("TaggedDecorationCheckTest-real-span.pdf", "Real content");
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            StructTreeWalker walker = new StructTreeWalker();
            walker.addVisitor(new TaggedDecorationCheck());

            IssueList issues = walker.walk(pdfDoc.getStructTreeRoot(), new DocContext(pdfDoc));
            assertEquals(0, issues.size(), "Span with real text should not be flagged");
        }
    }

    @Test
    void leavesBoilerplateTextToBoilerplateTextCheck() throws Exception {
        Path pdfFile =
                createTextPdf(
                        "TaggedDecorationCheckTest-boilerplate.pdf",
                        "https://example.com/path/to/page [1/5/2024 9:00:00 PM]");
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdfFile.toString()))) {
            StructTreeWalker walker = new StructTreeWalker();
            walker.addVisitor(new TaggedDecorationCheck());

            IssueList issues = walker.walk(pdfDoc.getStructTreeRoot(), new DocContext(pdfDoc));
            assertEquals(0, issues.size(), "Text patterns are not this check's concern");
        }
    }

    /** Creates a tagged PDF with a Span containing a single space-glyph MCR. */
    private Path createSpaceOnlySpanPdf(String filename) throws Exception {
        Path pdfPath = testOutputPath(filename);
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(pdfPath.toString()))) {
            pdfDoc.setTagged();
            PdfPage firstPage = pdfDoc.addNewPage();
            PdfStructTreeRoot root = pdfDoc.getStructTreeRoot();
            PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
            root.addKid(document);

            PdfStructElem span = new PdfStructElem(pdfDoc, PdfName.Span, firstPage);
            document.addKid(span);

            PdfMcrNumber mcr = new PdfMcrNumber(firstPage, span);
            span.addKid(mcr);

            PdfDictionary props = new PdfDictionary();
            props.put(PdfName.MCID, new PdfNumber(mcr.getMcid()));

            PdfFont font = PdfFontFactory.createFont(StandardFonts.HELVETICA);
            PdfCanvas canvas = new PdfCanvas(firstPage);
            canvas.beginMarkedContent(PdfName.Span, props);
            canvas.beginText().setFontAndSize(font, 10).moveText(100, 700).showText(" ").endText();
            canvas.endMarkedContent();
        }
        return pdfPath;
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

    private Path createTaggedPathPdf(String filename, float size) throws Exception {
        Path pdfPath = testOutputPath(filename);
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(pdfPath.toString()))) {
            pdfDoc.setTagged();
            PdfPage firstPage = pdfDoc.addNewPage();
            PdfStructTreeRoot root = pdfDoc.getStructTreeRoot();
            PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
            root.addKid(document);

            PdfStructElem figure = new PdfStructElem(pdfDoc, PdfName.Figure, firstPage);
            document.addKid(figure);

            PdfMcrNumber mcr = new PdfMcrNumber(firstPage, figure);
            figure.addKid(mcr);

            PdfDictionary props = new PdfDictionary();
            props.put(PdfName.MCID, new PdfNumber(mcr.getMcid()));

            PdfCanvas canvas = new PdfCanvas(firstPage);
            canvas.beginMarkedContent(PdfName.Figure, props);
            canvas.rectangle(100, 650, size, size);
            canvas.fill();
            canvas.endMarkedContent();
        }
        return pdfPath;
    }

    private Path createTaggedImagePdf(String filename, float renderedSize) throws Exception {
        return createTaggedImagePdf(filename, renderedSize, null);
    }

    private Path createTaggedImagePdf(String filename, float renderedSize, String altText)
            throws Exception {
        Path pdfPath = testOutputPath(filename);
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(pdfPath.toString()))) {
            pdfDoc.setTagged();
            PdfPage firstPage = pdfDoc.addNewPage();
            PdfStructTreeRoot root = pdfDoc.getStructTreeRoot();
            PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
            root.addKid(document);

            PdfStructElem figure = new PdfStructElem(pdfDoc, PdfName.Figure, firstPage);
            if (altText != null) {
                figure.setAlt(new PdfString(altText));
            }
            document.addKid(figure);

            PdfMcrNumber mcr = new PdfMcrNumber(firstPage, figure);
            figure.addKid(mcr);

            PdfDictionary props = new PdfDictionary();
            props.put(PdfName.MCID, new PdfNumber(mcr.getMcid()));

            ImageData imageData =
                    ImageDataFactory.create(Base64.getDecoder().decode(ONE_PIXEL_PNG_BASE64));
            PdfCanvas canvas = new PdfCanvas(firstPage);
            canvas.beginMarkedContent(PdfName.Figure, props);
            canvas.addImageWithTransformationMatrix(
                    imageData, renderedSize, 0, 0, renderedSize, 100, 650, false);
            canvas.endMarkedContent();
        }
        return pdfPath;
    }
}
