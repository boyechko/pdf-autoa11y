// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import com.itextpdf.kernel.geom.Rectangle;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.tagging.IStructureNode;
import com.itextpdf.kernel.pdf.tagging.PdfMcr;
import com.itextpdf.kernel.pdf.tagging.PdfObjRef;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.boyechko.pdf.autoa11y.document.Content;
import net.boyechko.pdf.autoa11y.document.StructTree;
import net.boyechko.pdf.autoa11y.fixes.MistaggedArtifactFix;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueSev;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import net.boyechko.pdf.autoa11y.validation.StructTreeCheck;
import net.boyechko.pdf.autoa11y.validation.Visit;

/**
 * Detects tagged decoration: space-only leaf elements (typographic spacers) and small images or
 * paths with no text. Unlike text patterns, these are judged by what the content is, not what it
 * says, so they are artifacted directly.
 */
public class TaggedDecorationCheck extends StructTreeCheck {
    @Override
    public String name() {
        return "Tagged Decoration Check";
    }

    @Override
    public String description() {
        return "Decorative spacers and graphics should be artifacted";
    }

    // Images above both thresholds are meaningful content images, not decorative
    static final float MEANINGFUL_MIN_WIDTH = 144f; // 2 inches
    static final float MEANINGFUL_MIN_HEIGHT = 72f; // 1 inch

    private static final Set<String> CHECKABLE_ROLES =
            Set.of("P", "Link", "Span", "Figure", "Lbl", "LBody");

    private final IssueList issues = new IssueList();

    @Override
    public boolean enterElement(Visit visit) {
        if (!CHECKABLE_ROLES.contains(visit.role())) {
            return true;
        }

        String textContent = getTextContent(visit);
        if (isSpaceOnlyLeaf(visit, textContent)) {
            issues.add(
                    new Issue(
                            IssueType.MISTAGGED_ARTIFACT,
                            IssueSev.WARNING,
                            visit.locus(),
                            "Space-only element should be artifact",
                            new MistaggedArtifactFix(visit.node())));
            return false;
        }

        detectDecorativeMcrs(visit);
        return true;
    }

    @Override
    public IssueList getIssues() {
        return issues;
    }

    /**
     * Detects leaf elements whose only children are MCRs containing nothing but whitespace glyphs.
     * These are typically InDesign typographic spacers that got tagged instead of artifacted.
     */
    private boolean isSpaceOnlyLeaf(Visit visit, String textContent) {
        if (textContent != null && !textContent.isBlank()) {
            return false;
        }

        List<IStructureNode> kids = visit.node().getKids();
        if (kids == null || kids.isEmpty()) {
            return false;
        }

        boolean hasMcr = false;
        for (IStructureNode kid : kids) {
            if (kid instanceof PdfStructElem || kid instanceof PdfObjRef) {
                return false;
            }
            if (kid instanceof PdfMcr) {
                hasMcr = true;
            }
        }
        if (!hasMcr) {
            return false;
        }

        // Verify no MCR has meaningful visual content (image, path, or non-whitespace text)
        for (IStructureNode kid : kids) {
            if (!(kid instanceof PdfMcr mcr)) {
                continue;
            }
            Content.McidContent mc = visit.docCtx().pages().content(mcr);
            if (mc != null && !mc.kinds().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** Detects individual decorative MCRs (images/paths without text, below size thresholds). */
    private void detectDecorativeMcrs(Visit visit) {
        boolean isFigure = PdfName.Figure.equals(visit.node().getRole());
        if (isFigure && visit.node().getAlt() != null) {
            return;
        }

        List<IStructureNode> kids = visit.node().getKids();
        if (kids == null) {
            return;
        }

        for (IStructureNode kid : kids) {
            if (!(kid instanceof PdfMcr mcr) || kid instanceof PdfObjRef) {
                continue;
            }
            int mcid = mcr.getMcid();
            if (mcid < 0) {
                continue;
            }

            int pageNum = StructTree.pageOf(mcr);
            if (pageNum <= 0) {
                continue;
            }

            String mcidText = visit.docCtx().pages().text(pageNum, mcid);
            if (mcidText != null && !mcidText.isBlank()) {
                continue;
            }

            Content.McidContent mc = visit.docCtx().pages().content(pageNum).get(mcid);
            if (mc == null
                    || mc.kinds().contains(Content.ContentKind.TEXT)
                    || (!mc.kinds().contains(Content.ContentKind.IMAGE)
                            && !mc.kinds().contains(Content.ContentKind.PATH))) {
                continue;
            }

            Map<Integer, Rectangle> boundsByMcid = visit.docCtx().pages().bounds(pageNum);
            Rectangle bounds = boundsByMcid.get(mcid);
            if (bounds != null && isMeaningfulSize(bounds)) {
                continue;
            }

            PdfPage page = visit.doc().getPage(pageNum);
            Map<PdfPage, Set<Integer>> targetMcids = new LinkedHashMap<>();
            targetMcids.computeIfAbsent(page, k -> new LinkedHashSet<>()).add(mcid);
            IssueFix fix = new MistaggedArtifactFix(visit.node(), targetMcids);
            issues.add(
                    new Issue(
                            IssueType.MISTAGGED_ARTIFACT,
                            IssueSev.WARNING,
                            visit.locus(),
                            "Decorative graphic MCR should be artifact",
                            fix));
        }
    }

    public static boolean isMeaningfulSize(Rectangle bounds) {
        float width = Math.abs(bounds.getWidth());
        float height = Math.abs(bounds.getHeight());
        return width > MEANINGFUL_MIN_WIDTH && height > MEANINGFUL_MIN_HEIGHT;
    }

    private String getTextContent(Visit visit) {
        int pageNumber = visit.page();
        if (pageNumber == 0) {
            return "";
        }
        return visit.docCtx().pages().text(visit.node(), pageNumber);
    }
}
