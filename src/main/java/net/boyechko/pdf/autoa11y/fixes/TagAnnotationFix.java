// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import com.itextpdf.kernel.geom.Rectangle;
import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.annot.PdfAnnotation;
import com.itextpdf.kernel.pdf.tagging.PdfObjRef;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Geometry;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.document.MarkedContent;
import net.boyechko.pdf.autoa11y.document.StructTree;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.document.TagSchema;
import net.boyechko.pdf.autoa11y.document.TagType;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueMsg;

/**
 * Tags an annotation other than a link, such as a sticky note, as an Annot in a P of its own. The P
 * goes beside the element whose content is nearest on the page: before it when the annotation sits
 * higher, after it otherwise. With no such element, it ends the Document, left for manual review.
 */
public class TagAnnotationFix implements IssueFix {
    private static final TagSchema schema = TagSchema.loadDefault();

    private final PdfDictionary annotDict;
    private final int pageNum;
    private boolean isMisplaced;

    public TagAnnotationFix(PdfDictionary annotDict, int pageNum) {
        this.annotDict = annotDict;
        this.pageNum = pageNum;
    }

    @Override
    public List<PdfStructElem> touchedElements() {
        return List.of();
    }

    @Override
    public boolean isPartial() {
        return isMisplaced;
    }

    @Override
    public void apply(DocContext ctx) {
        if (annotDict.containsKey(PdfName.StructParent)) {
            return;
        }
        PdfStructElem document = StructTree.findDocument(ctx.doc().getStructTreeRoot());
        if (document == null) {
            throw new IllegalStateException("No Document element found");
        }

        PdfPage page = ctx.doc().getPage(pageNum);
        PdfStructElem paragraph = new PdfStructElem(ctx.doc(), PdfName.P, page);
        place(paragraph, document, ctx);

        PdfStructElem annot = paragraph.addKid(new PdfStructElem(ctx.doc(), PdfName.Annot, page));
        annot.addKid(
                new PdfObjRef(
                        PdfAnnotation.makeAnnotation(annotDict),
                        annot,
                        ctx.doc().getNextStructParentIndex()));
    }

    private void place(PdfStructElem paragraph, PdfStructElem document, DocContext ctx) {
        Rectangle annotBounds = Geometry.getRectBounds(annotDict);
        Tag neighbor = annotBounds == null ? null : nearestTo(annotBounds, document, ctx);
        isMisplaced = neighbor == null;
        if (neighbor == null) {
            document.addKid(paragraph);
        } else if (centerY(annotBounds) >= centerY(ctx.pages().bounds(neighbor.elem(), pageNum))) {
            Tag.of(paragraph).insertBefore(neighbor);
        } else {
            Tag.of(paragraph).insertAfter(neighbor);
        }
    }

    /** The element nearest the annotation that a P can sit beside, or null if the page has none. */
    private Tag nearestTo(Rectangle annotBounds, PdfStructElem document, DocContext ctx) {
        Tag nearest = null;
        double shortest = Double.MAX_VALUE;
        for (MarkedContent content : Tag.of(document).descendantMarkedContent()) {
            if (content.page() != pageNum) {
                continue;
            }
            Rectangle bounds = ctx.pages().bounds(content.mcr());
            if (bounds == null) {
                continue;
            }
            double distance = Geometry.distance(annotBounds, bounds);
            if (distance < shortest) {
                Tag candidate = closestBesideParagraphs(content.parent());
                if (candidate != null) {
                    nearest = candidate;
                    shortest = distance;
                }
            }
        }
        return nearest;
    }

    /** The tag or its closest ancestor whose parent is a grouping element that may hold a P. */
    private static Tag closestBesideParagraphs(Tag tag) {
        for (Tag parent = tag.parent(); parent != null; tag = parent, parent = tag.parent()) {
            if (schema.hasType(parent.role(), TagType.GROUPING)
                    && schema.roles.get(parent.role()).getAllowedChildren().contains("P")) {
                return tag;
            }
        }
        return null;
    }

    private static double centerY(Rectangle rect) {
        return rect.getBottom() + rect.getHeight() / 2.0;
    }

    @Override
    public String describe() {
        PdfName subtype = annotDict.getAsName(PdfName.Subtype);
        return "Created tag for unmarked "
                + (subtype != null ? subtype.getValue() + " " : "")
                + "annotation";
    }

    @Override
    public IssueMsg describeLocated(DocContext ctx) {
        var ref = annotDict.getIndirectReference();
        return new IssueMsg(
                describe(ctx),
                ref != null
                        ? Locus.atObj(ref.getObjNumber(), pageNum, Locus.ObjKind.ANNOT)
                        : Locus.atPage(pageNum));
    }

    @Override
    public IssueMsg describeRemainder(DocContext ctx) {
        return new IssueMsg(
                "No neighboring element found for Annot tag", describeLocated(ctx).where());
    }

    @Override
    public String groupLabel() {
        return "Annot tags created";
    }
}
