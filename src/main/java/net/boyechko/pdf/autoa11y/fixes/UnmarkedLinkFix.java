// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import com.itextpdf.kernel.geom.Rectangle;
import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.annot.PdfAnnotation;
import com.itextpdf.kernel.pdf.tagging.IStructureNode;
import com.itextpdf.kernel.pdf.tagging.PdfMcr;
import com.itextpdf.kernel.pdf.tagging.PdfObjRef;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import com.itextpdf.kernel.pdf.tagging.PdfStructTreeRoot;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Format;
import net.boyechko.pdf.autoa11y.document.Geometry;
import net.boyechko.pdf.autoa11y.document.Link;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.document.StructTree;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.document.TagSchema;
import net.boyechko.pdf.autoa11y.document.TagType;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueMsg;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Creates a Link tag for an annotation, under the element whose content it overlaps best. A Link
 * that ends up directly under a grouping element not meant to hold one is left for manual review.
 */
public class UnmarkedLinkFix implements IssueFix {
    private static final Logger logger = LoggerFactory.getLogger(UnmarkedLinkFix.class);
    private static final TagSchema schema = TagSchema.loadDefault();

    private final PdfDictionary annotDict;
    private final int pageNum;
    private boolean isMisplaced;

    public UnmarkedLinkFix(PdfDictionary annotDict, int pageNum) {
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
    public void apply(DocContext ctx) throws Exception {
        PdfStructTreeRoot root = ctx.doc().getStructTreeRoot();
        PdfStructElem documentElem = StructTree.findFirstChild(root, PdfName.Document);
        if (documentElem == null) {
            throw new IllegalStateException("No Document element found");
        }

        PdfPage page = ctx.doc().getPage(pageNum);
        PdfAnnotation annotation = findMatchingAnnotation(page, annotDict);
        if (annotation == null) {
            logger.debug("Could not find annotation on page {}", pageNum);
            return;
        }

        PdfStructElem parentElem = findBestParentForAnnotation(ctx, documentElem, page, annotation);
        if (parentElem == null) {
            parentElem = documentElem;
        }

        PdfStructElem linkElem = new PdfStructElem(ctx.doc(), PdfName.Link, page);
        parentElem.addKid(linkElem);
        isMisplaced = isUnsuitableGrouping(Tag.of(parentElem).role());

        int structParentIndex = ctx.doc().getNextStructParentIndex();
        PdfObjRef objRef = new PdfObjRef(annotation, linkElem, structParentIndex);
        linkElem.addKid(objRef);

        int annotObjNum =
                annotDict.getIndirectReference() != null
                        ? annotDict.getIndirectReference().getObjNumber()
                        : 0;
        logger.debug("Created Link tag for annotation obj. #{} (p. {})", annotObjNum, pageNum);
    }

    /** Whether the role is a grouping element that the schema does not let hold a Link directly. */
    private static boolean isUnsuitableGrouping(String role) {
        return schema.hasType(role, TagType.GROUPING)
                && !schema.roles.get(role).getAllowedChildren().contains("Link");
    }

    private PdfAnnotation findMatchingAnnotation(PdfPage page, PdfDictionary targetDict) {
        for (PdfAnnotation annot : page.getAnnotations()) {
            PdfDictionary annotPdfObj = annot.getPdfObject();

            if (annotPdfObj == targetDict) {
                return annot;
            }
            if (targetDict.getIndirectReference() != null
                    && targetDict
                            .getIndirectReference()
                            .equals(annotPdfObj.getIndirectReference())) {
                return annot;
            }
        }
        return null;
    }

    private PdfStructElem findBestParentForAnnotation(
            DocContext ctx, PdfStructElem partElem, PdfPage page, PdfAnnotation annotation) {
        Rectangle annotBounds = Geometry.getAnnotationBounds(annotation.getPdfObject());
        if (annotBounds == null) {
            return null;
        }
        double annotArea = Geometry.area(annotBounds);
        if (annotArea <= 0) {
            return null;
        }

        Map<Integer, Rectangle> mcidBounds = ctx.pages().bounds(pageNum);
        if (mcidBounds.isEmpty()) {
            return null;
        }

        Map<PdfStructElem, Rectangle> elemBounds = new HashMap<>();
        Map<PdfStructElem, Integer> elemDepths = new HashMap<>();
        collectBounds(ctx, partElem, page, mcidBounds, elemBounds, elemDepths, 0);
        if (elemBounds.isEmpty()) {
            return null;
        }

        PdfStructElem bestElem = null;
        double bestScore = 0.0;
        int bestDepth = -1;
        double bestArea = Double.MAX_VALUE;

        for (Map.Entry<PdfStructElem, Rectangle> entry : elemBounds.entrySet()) {
            PdfStructElem elem = entry.getKey();
            if (elem == partElem) {
                continue;
            }
            PdfName role = elem.getRole();
            if (role != null) {
                String roleValue = role.getValue();
                if ("Link".equals(roleValue) || "Reference".equals(roleValue)) {
                    continue;
                }
            }

            Rectangle elemRect = entry.getValue();
            Rectangle intersection = elemRect.getIntersection(annotBounds);
            if (intersection == null) {
                continue;
            }
            double intersectionArea = Geometry.area(intersection);
            if (intersectionArea <= 0) {
                continue;
            }

            double score = intersectionArea / annotArea;
            int depth = elemDepths.getOrDefault(elem, 0);
            double elemArea = Geometry.area(elemRect);

            // Prefer higher score, then deeper elements, then smaller area
            if (score > bestScore + 1e-6) {
                bestScore = score;
                bestDepth = depth;
                bestArea = elemArea;
                bestElem = elem;
            } else if (Math.abs(score - bestScore) < 1e-6) {
                if (depth > bestDepth) {
                    bestDepth = depth;
                    bestArea = elemArea;
                    bestElem = elem;
                } else if (depth == bestDepth && elemArea < bestArea) {
                    bestArea = elemArea;
                    bestElem = elem;
                }
            }
        }

        if (bestElem == null || bestScore < 0.3) {
            return null;
        }

        return bestElem;
    }

    // TODO: Move to a utility class or @Content
    private Rectangle collectBounds(
            DocContext ctx,
            PdfStructElem elem,
            PdfPage targetPage,
            Map<Integer, Rectangle> mcidBounds,
            Map<PdfStructElem, Rectangle> elemBounds,
            Map<PdfStructElem, Integer> elemDepths,
            int depth) {
        PdfDictionary elemPg = elem.getPdfObject().getAsDictionary(PdfName.Pg);
        if (elemPg != null && !StructTree.isSamePage(elemPg, targetPage)) {
            return null;
        }

        List<IStructureNode> kids = elem.getKids();
        if (kids == null) {
            return null;
        }

        Rectangle bounds = null;
        for (IStructureNode kid : kids) {
            if (kid == null) {
                continue;
            }
            if (kid instanceof PdfMcr mcr) {
                int mcid = mcr.getMcid();
                if (mcid >= 0) {
                    Rectangle mcrRect = mcidBounds.get(mcid);
                    if (mcrRect != null) {
                        bounds = Geometry.union(bounds, mcrRect);
                    }
                }
            } else if (kid instanceof PdfStructElem childElem) {
                Rectangle childBounds =
                        collectBounds(
                                ctx,
                                childElem,
                                targetPage,
                                mcidBounds,
                                elemBounds,
                                elemDepths,
                                depth + 1);
                if (childBounds != null) {
                    bounds = Geometry.union(bounds, childBounds);
                }
            }
        }

        if (bounds != null) {
            elemBounds.put(elem, bounds);
            elemDepths.put(elem, depth);
        }

        return bounds;
    }

    @Override
    public String describe() {
        return "Created tag for unmarked Link annotation";
    }

    @Override
    public String describe(DocContext ctx) {
        String uri = Link.getUri(annotDict);
        if (uri == null || uri.isBlank()) {
            return describe();
        }
        return describe() + " to " + Format.truncate(uri);
    }

    @Override
    public IssueMsg describeLocated(DocContext ctx) {
        int objNumber =
                annotDict.getIndirectReference() != null
                        ? annotDict.getIndirectReference().getObjNumber()
                        : 0;
        if (objNumber > 0) {
            return new IssueMsg(
                    describe(ctx), Locus.atObj(objNumber, pageNum, Locus.ObjKind.ANNOT));
        }
        if (pageNum > 0) {
            return new IssueMsg(describe(ctx), Locus.atPage(pageNum));
        }
        return new IssueMsg(describe(ctx), Locus.none());
    }

    @Override
    public IssueMsg describeRemainder(DocContext ctx) {
        return new IssueMsg(
                "No block-level parent found for Link tag", describeLocated(ctx).where());
    }

    @Override
    public String groupLabel() {
        return "Link tags created";
    }
}
