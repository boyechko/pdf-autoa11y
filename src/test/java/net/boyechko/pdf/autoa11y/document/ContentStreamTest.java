// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.document;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.kernel.pdf.PdfArray;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.PdfStream;
import com.itextpdf.kernel.pdf.PdfWriter;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.ContentStream.SplitPlan;
import org.junit.jupiter.api.Test;

class ContentStreamTest {

    /**
     * A catalog cover page whose page-1 headings lump differently-sized lines into one
     * marked-content block: MCID 15 ("Graduate Programs" at 19.5, "Computing and Software Systems"
     * at 21.75) and MCID 16 (a two-line title wrapped at 15, then "Program Overview" at 12.75).
     */
    private static final Path CATALOG_067 = Path.of("src/test/resources/catalog_067.pdf");

    @Test
    void reportsFontChangeBetweenDifferentlySizedLines() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfReader(CATALOG_067.toString()))) {
            PdfPage page = doc.getPage(1);
            SplitPlan plan = ContentStream.planLineSplit(page, 15);

            assertEquals(1, plan.splitOffsets().size(), "two lines yield one line boundary");
            assertEquals(
                    plan.splitOffsets(),
                    plan.sizeChangeOffsets(),
                    "the two lines differ in size, so the sole boundary is a size change");
        }
    }

    @Test
    void ignoresResourceOnlySizeMatchAcrossLines() throws Exception {
        // Two genuine lines (the baseline drops between them) at the same size but different fonts:
        // a bold heading followed by regular body. A resource-only change is not a size change.
        String content =
                """
                BT
                /P <</MCID 30 >>BDC
                12 0 0 12 50 700 Tm
                /TT0 1 Tf
                (Bold heading line)Tj
                0 -1.5 Td
                /TT1 1 Tf
                (regular next line)Tj
                EMC
                ET
                """;
        try (PdfDocument doc = new PdfDocument(new PdfWriter(new ByteArrayOutputStream()))) {
            PdfPage page = doc.addNewPage();
            PdfStream stream = new PdfStream(content.getBytes(StandardCharsets.ISO_8859_1));
            stream.makeIndirect(doc);
            page.getPdfObject().put(PdfName.Contents, stream);

            SplitPlan plan = ContentStream.planLineSplit(page, 30);

            assertEquals(
                    1, plan.splitOffsets().size(), "the baseline drops, so there are two lines");
            assertEquals(
                    0,
                    plan.sizeChangeOffsets().size(),
                    "but both lines are size 12, so a resource-only change is not split");
        }
    }

    @Test
    void treatsAnInlineFontChangeAsPartOfTheSameLine() throws Exception {
        // One visual line written out of order: a bolded word reached by a horizontal-only Td, and
        // a fragment repositioned via an absolute Tm plus a matrix-scaled Td that nets back to the
        // line's baseline (y ~= 167). None of these moves lowers the baseline, so it is one line.
        String content =
                """
                BT
                /H5 <</MCID 20 >>BDC
                12.75 0 0 12.75 47.497 167.2275 Tm
                (Mathematics Choose )Tj
                /TT0 1 Tf
                10.949 0 Td
                (one)Tj
                /TT1 1 Tf
                12.75 0 0 12.75 58.003 637.4985 Tm
                11.903 -36.884 Td
                ( course: )Tj
                EMC
                ET
                """;
        try (PdfDocument doc = new PdfDocument(new PdfWriter(new ByteArrayOutputStream()))) {
            PdfPage page = doc.addNewPage();
            PdfStream stream = new PdfStream(content.getBytes(StandardCharsets.ISO_8859_1));
            stream.makeIndirect(doc);
            page.getPdfObject().put(PdfName.Contents, stream);

            SplitPlan plan = ContentStream.planLineSplit(page, 20);

            assertEquals(0, plan.splitOffsets().size(), "the fragments share one baseline");
            assertEquals(0, plan.sizeChangeOffsets().size(), "so the inline bold is not a split");
        }
    }

    @Test
    void ignoresSameSizeWrapWhenReportingFontChanges() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfReader(CATALOG_067.toString()))) {
            PdfPage page = doc.getPage(1);
            SplitPlan plan = ContentStream.planLineSplit(page, 16);

            assertEquals(2, plan.splitOffsets().size(), "three lines yield two line boundaries");
            assertEquals(
                    1,
                    plan.sizeChangeOffsets().size(),
                    "only the last line changes size; the same-size wrap is not a size change");
            assertEquals(
                    plan.splitOffsets().get(1),
                    plan.sizeChangeOffsets().get(0),
                    "the size change is the second boundary, not the wrap");
        }
    }

    /**
     * The Word-export shape of a three-line footer: Acrobat's auto-tagger opened the numbered block
     * outside the text object, around the unnumbered block PDFMaker had already put inside it.
     */
    private static final String INERT_NESTED_BLOCK =
            """
            /P <</MCID 52 >>BDC
            BT
            /P <<>>BDC
            /TT1 7 Tf
            43.2 50.88 Td
            (Line one)Tj
            0 -8.5 TD
            (Line two)Tj
            0 -8.5 Td
            (Line three)Tj
            EMC
            ET
            EMC
            """;

    @Test
    void findsLinesInsideAnInertNestedBlock() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(new ByteArrayOutputStream()))) {
            PdfPage page = pageWithContent(doc, INERT_NESTED_BLOCK);

            SplitPlan plan = ContentStream.planLineSplit(page, 52);

            assertEquals(2, plan.splitOffsets().size(), "three lines yield two line boundaries");
        }
    }

    @Test
    void splittingDropsTheInertNestedBlock() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(new ByteArrayOutputStream()))) {
            PdfPage page = pageWithContent(doc, INERT_NESTED_BLOCK);
            SplitPlan plan = ContentStream.planLineSplit(page, 52);

            List<ContentStream.Edit> edits =
                    ContentStream.blockEditsFor(
                            plan, plan.splitOffsets(), segment -> 100 + segment);
            ContentStream.applyEdits(plan.page(), edits);

            String result = new String(page.getContentBytes(), StandardCharsets.ISO_8859_1);
            assertFalse(result.contains("<<>>"), result);
            assertTrue(result.contains("/MCID 101") && result.contains("/MCID 102"), result);
            assertEquals(count(result, "BDC"), count(result, "EMC"), result);
            for (int mcid : List.of(52, 101, 102)) {
                assertTrue(
                        ContentStream.planLineSplit(page, mcid).splitOffsets().isEmpty(),
                        "MCID " + mcid + " now holds one line");
            }
        }
    }

    @Test
    void nestedArtifactStillBlocksTheSplit() throws Exception {
        String content = INERT_NESTED_BLOCK.replace("/P <<>>BDC", "/Artifact BMC");
        try (PdfDocument doc = new PdfDocument(new PdfWriter(new ByteArrayOutputStream()))) {
            PdfPage page = pageWithContent(doc, content);

            SplitPlan plan = ContentStream.planLineSplit(page, 52);

            assertTrue(plan.splitOffsets().isEmpty(), "lines inside an artifact are not split");
        }
    }

    @Test
    void nestedBlockWithPropertiesStillBlocksTheSplit() throws Exception {
        String content = INERT_NESTED_BLOCK.replace("/P <<>>BDC", "/Span <</ActualText (x)>>BDC");
        try (PdfDocument doc = new PdfDocument(new PdfWriter(new ByteArrayOutputStream()))) {
            PdfPage page = pageWithContent(doc, content);

            SplitPlan plan = ContentStream.planLineSplit(page, 52);

            assertTrue(plan.splitOffsets().isEmpty(), "a block with properties is kept whole");
        }
    }

    /**
     * The block preceded by an artifact, cut into content streams the way PDFMaker cuts them: at
     * fixed sizes, mid-dictionary and mid-block, so no stream parses on its own.
     */
    private static final String[] BLOCK_ACROSS_STREAMS = {
        "/Artifact <</Type",
        " /Layout >>BDC\nEMC\n"
                + INERT_NESTED_BLOCK.substring(0, INERT_NESTED_BLOCK.indexOf("0 -8.5 TD")),
        INERT_NESTED_BLOCK.substring(INERT_NESTED_BLOCK.indexOf("0 -8.5 TD"))
    };

    @Test
    void findsBlockInContentSplitAcrossStreams() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(new ByteArrayOutputStream()))) {
            PdfPage page = pageWithContent(doc, BLOCK_ACROSS_STREAMS);

            SplitPlan plan = ContentStream.planLineSplit(page, 52);

            assertEquals(2, plan.splitOffsets().size(), "three lines yield two line boundaries");
        }
    }

    @Test
    void splittingContentAcrossStreamsMergesThem() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(new ByteArrayOutputStream()))) {
            PdfPage page = pageWithContent(doc, BLOCK_ACROSS_STREAMS);
            SplitPlan plan = ContentStream.planLineSplit(page, 52);

            List<ContentStream.Edit> edits =
                    ContentStream.blockEditsFor(
                            plan, plan.splitOffsets(), segment -> 100 + segment);
            ContentStream.applyEdits(plan.page(), edits);

            assertEquals(1, page.getContentStreamCount());
            for (int mcid : List.of(52, 101, 102)) {
                assertTrue(
                        ContentStream.planLineSplit(page, mcid).splitOffsets().isEmpty(),
                        "MCID " + mcid + " now holds one line");
            }
        }
    }

    private static PdfPage pageWithContent(PdfDocument doc, String... streamContents) {
        PdfPage page = doc.addNewPage();
        PdfArray streams = new PdfArray();
        for (String content : streamContents) {
            PdfStream stream = new PdfStream(content.getBytes(StandardCharsets.ISO_8859_1));
            streams.add(stream.makeIndirect(doc));
        }
        page.getPdfObject()
                .put(PdfName.Contents, streams.size() == 1 ? streams.get(0, false) : streams);
        return page;
    }

    private static int count(String text, String token) {
        return text.split(token, -1).length - 1;
    }
}
