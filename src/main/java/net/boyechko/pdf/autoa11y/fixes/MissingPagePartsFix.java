// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.PdfString;
import com.itextpdf.kernel.pdf.tagging.IStructureNode;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import com.itextpdf.kernel.pdf.tagging.PdfStructTreeRoot;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Format;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.document.StructTree;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueMsg;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Organizes direct Document children into page-level Part containers. */
public class MissingPagePartsFix implements IssueFix {
    private static final Logger logger = LoggerFactory.getLogger(MissingPagePartsFix.class);

    private int partsCreated = 0;
    private int elementsMoved = 0;

    @Override
    public List<PdfStructElem> touchedElements() {
        return List.of();
    }

    @Override
    public void apply(DocContext ctx) throws Exception {
        if (ctx.doc().getNumberOfPages() < 2) {
            return;
        }

        PdfStructTreeRoot root = ctx.doc().getStructTreeRoot();
        if (root == null) {
            return;
        }

        PdfStructElem documentElem = StructTree.findFirstChild(root, PdfName.Document);
        if (documentElem == null) {
            return;
        }

        Map<Integer, PdfStructElem> pageParts = createPartsForAllPages(ctx, documentElem);
        moveContentToParts(ctx, documentElem, pageParts);
    }

    private Map<Integer, PdfStructElem> createPartsForAllPages(
            DocContext ctx, PdfStructElem documentElem) {
        Map<Integer, PdfStructElem> pageParts = new HashMap<>();
        PdfDocument doc = ctx.doc();

        for (int pageNum = 1; pageNum <= doc.getNumberOfPages(); pageNum++) {
            PdfPage page = doc.getPage(pageNum);
            PdfStructElem partElem = findPartForPage(documentElem, page);
            if (partElem == null) {
                partElem = new PdfStructElem(doc, PdfName.Part, page);
                partElem.getPdfObject().put(PdfName.Pg, page.getPdfObject());
                partElem.put(PdfName.T, new PdfString("p. " + pageNum));
                documentElem.addKid(partElem);
                partsCreated++;
                logger.debug("Created Part element {}", Format.elem(partElem, ctx));
            }
            pageParts.put(pageNum, partElem);
        }
        return pageParts;
    }

    private void moveContentToParts(
            DocContext ctx, PdfStructElem documentElem, Map<Integer, PdfStructElem> pageParts) {
        List<PdfStructElem> elementsToMove = new ArrayList<>();
        List<IStructureNode> kids = documentElem.getKids();
        if (kids == null) {
            return;
        }

        for (IStructureNode kid : kids) {
            if (kid instanceof PdfStructElem elem && !PdfName.Part.equals(elem.getRole())) {
                elementsToMove.add(elem);
            }
        }

        for (PdfStructElem elem : elementsToMove) {
            int pageNum = Tag.of(elem).page();
            if (pageNum > 0 && pageParts.containsKey(pageNum)) {
                PdfStructElem targetPart = pageParts.get(pageNum);
                Tag.of(elem).moveTo(Tag.of(targetPart));
                elementsMoved++;
                logger.debug(
                        "Moved {} into Part {}",
                        Format.elem(elem, ctx),
                        Format.elem(targetPart, ctx));
            } else {
                logger.debug(
                        "Element {} has no page association, leaving under Document",
                        Format.elem(elem, ctx));
            }
        }
    }

    public static PdfStructElem findPartForPage(PdfStructElem documentElem, PdfPage page) {
        List<IStructureNode> kids = documentElem.getKids();
        if (kids == null) {
            return null;
        }

        for (IStructureNode kid : kids) {
            if (!(kid instanceof PdfStructElem elem) || !PdfName.Part.equals(elem.getRole())) {
                continue;
            }

            PdfDictionary pg = elem.getPdfObject().getAsDictionary(PdfName.Pg);
            if (pg != null && StructTree.isSamePage(pg, page)) {
                return elem;
            }
        }
        return null;
    }

    @Override
    public String describe() {
        StringBuilder sb = new StringBuilder("Normalized page Parts");
        if (partsCreated > 0 || elementsMoved > 0) {
            sb.append(": ");
            if (partsCreated > 0) {
                sb.append("created ").append(partsCreated).append(" Part(s)");
            }
            if (partsCreated > 0 && elementsMoved > 0) {
                sb.append(", ");
            }
            if (elementsMoved > 0) {
                sb.append("moved ").append(elementsMoved).append(" element(s)");
            }
        }
        return sb.toString();
    }

    @Override
    public String describe(DocContext ctx) {
        return describe();
    }

    @Override
    public IssueMsg describeLocated(DocContext ctx) {
        return new IssueMsg(describe(ctx), Locus.none());
    }

    @Override
    public String groupLabel() {
        return "page-level Part elements created";
    }

    @Override
    public int resolvedItemCount() {
        return elementsMoved;
    }
}
