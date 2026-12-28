// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes.instruction;

import static java.util.stream.Collectors.joining;
import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.document.Content;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.MarkedContent;
import net.boyechko.pdf.autoa11y.document.StructTree;
import net.boyechko.pdf.autoa11y.document.Tag;
import org.junit.jupiter.api.Test;

class SplitLinesInstructionTest extends PdfTestBase {

    /**
     * Catalog pages whose page-2 MCID 16 lumps a nine-line ELCBUS listing into one P, and whose
     * page-2 MCID 15 P holds six lines in two MCRs straddling the page 2-3 boundary.
     */
    private static final Path CATALOG_PDF = Path.of("src/test/resources/catalog_038-044.pdf");

    @Test
    void bareSplitGivesEachLineItsOwnMcrInTheElement() throws Exception {
        try (PdfDocument doc = openForStamping(CATALOG_PDF)) {
            DocContext ctx = new DocContext(doc);
            PdfStructElem p = elementOwningMcid(doc, 2, 16);
            Tag parent = Tag.of(p).parent();
            int siblingCount = parent.kids().size();

            new ScribbledInstructionFix(p, "!SPLIT_LINES 9").apply(ctx);

            List<MarkedContent> mcrs = Tag.of(p).markedContent();
            assertEquals(9, mcrs.size(), "one MCR per line");
            assertEquals(9, Tag.of(p).kids().size(), "no new structure under the element");
            assertEquals(siblingCount, parent.kids().size(), "no new siblings");
            Map<Integer, Content.McidContent> page2 = Content.extractContentForPage(doc.getPage(2));
            assertTrue(mcrText(mcrs.get(0), page2).startsWith("ELCBUS 300"));
            assertTrue(mcrText(mcrs.get(1), page2).startsWith("ELCBUS 301"));
            assertTrue(mcrText(mcrs.get(8), page2).startsWith("ELCBUS 382"));
        }
    }

    @Test
    void bareSplitKeepsReadingOrderAcrossSeveralMcrs() throws Exception {
        try (PdfDocument doc = openForStamping(CATALOG_PDF)) {
            DocContext ctx = new DocContext(doc);
            PdfStructElem p = elementOwningMcid(doc, 2, 15);

            new ScribbledInstructionFix(p, "!SPLIT_LINES 1,1,1,1,2").apply(ctx);

            List<MarkedContent> mcrs = Tag.of(p).markedContent();
            assertEquals(List.of(2, 2, 3, 3, 3), mcrs.stream().map(MarkedContent::page).toList());
            Map<Integer, Content.McidContent> page2 = Content.extractContentForPage(doc.getPage(2));
            Map<Integer, Content.McidContent> page3 = Content.extractContentForPage(doc.getPage(3));
            assertTrue(mcrText(mcrs.get(1), page2).startsWith("B BUS/ELCBUS 483"));
            assertTrue(mcrText(mcrs.get(2), page3).startsWith("B BUS 441"));
            assertTrue(mcrText(mcrs.get(4), page3).startsWith("B BUS/ELCBUS 497"));
        }
    }

    @Test
    void elementsOwnRoleSplitsLinesIntoSiblings() throws Exception {
        try (PdfDocument doc = openForStamping(CATALOG_PDF)) {
            DocContext ctx = new DocContext(doc);
            PdfStructElem p = elementOwningMcid(doc, 2, 16);
            Tag parent = Tag.of(p).parent();
            int index = parent.kids().indexOf(Tag.of(p));

            new ScribbledInstructionFix(p, "!SPLIT_LINES P 9").apply(ctx);

            List<Tag> siblings = parent.children().subList(index, index + 9);
            assertTrue(siblings.stream().allMatch(tag -> "P".equals(tag.role())));
            assertTrue(ctx.pages().text(siblings.get(0).elem()).strip().startsWith("ELCBUS 300"));
            assertTrue(ctx.pages().text(siblings.get(8).elem()).strip().startsWith("ELCBUS 382"));
        }
    }

    @Test
    void chainWrapsEachLineInNewChildren() throws Exception {
        try (PdfDocument doc = openForStamping(CATALOG_PDF)) {
            DocContext ctx = new DocContext(doc);
            PdfStructElem list = elementOwningMcid(doc, 2, 16);
            list.setRole(PdfName.L);

            new ScribbledInstructionFix(list, "!SPLIT_LINES LI>LBody>P 9").apply(ctx);

            List<Tag> items = Tag.of(list).children();
            assertEquals(9, items.size());
            assertEquals(9, Tag.of(list).kids().size(), "no MCRs left directly under the L");
            for (Tag li : items) {
                assertEquals("LI", li.role());
                Tag lBody = li.children().getFirst();
                assertEquals("LBody", lBody.role());
                assertEquals("P", lBody.children().getFirst().role());
            }
            assertTrue(ctx.pages().text(items.get(0).elem()).strip().startsWith("ELCBUS 300"));
            assertTrue(ctx.pages().text(items.get(8).elem()).strip().startsWith("ELCBUS 382"));
        }
    }

    @Test
    void otherSingleRoleWrapsEachLineInAChild() throws Exception {
        try (PdfDocument doc = openForStamping(CATALOG_PDF)) {
            DocContext ctx = new DocContext(doc);
            PdfStructElem p = elementOwningMcid(doc, 2, 16);

            new ScribbledInstructionFix(p, "!SPLIT_LINES Span 1,1,2,1x5").apply(ctx);

            List<Tag> spans = Tag.of(p).children();
            assertEquals(8, spans.size());
            assertTrue(spans.stream().allMatch(tag -> "Span".equals(tag.role())));
            assertEquals(8, Tag.of(p).kids().size(), "every MCR moved into a Span");
        }
    }

    private PdfDocument openForStamping(Path input) throws Exception {
        return new PdfDocument(new PdfReader(input.toString()), new PdfWriter(testOutputStream()));
    }

    /** Finds the struct element owning the MCR with the given MCID on the given page. */
    private static PdfStructElem elementOwningMcid(PdfDocument doc, int pageNum, int mcid) {
        PdfStructElem document = StructTree.findDocument(doc.getStructTreeRoot());
        return Tag.of(document).descendantMarkedContent().stream()
                .filter(marked -> marked.mcid() == mcid && marked.page() == pageNum)
                .map(marked -> marked.parent().elem())
                .findFirst()
                .orElseThrow();
    }

    /** Joins the raw text spans of one MCR, stripped. */
    private static String mcrText(MarkedContent mcr, Map<Integer, Content.McidContent> content) {
        return content.get(mcr.mcid()).spans().stream()
                .map(Content.TextSpan::text)
                .collect(joining())
                .strip();
    }
}
