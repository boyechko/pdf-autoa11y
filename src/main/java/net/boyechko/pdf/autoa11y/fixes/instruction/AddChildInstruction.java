// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes.instruction;

import static net.boyechko.pdf.autoa11y.fixes.instruction.ScribbledInstruction.receipt;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfObject;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.ArrayList;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.RoleMap;
import net.boyechko.pdf.autoa11y.document.StructNode;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.fixes.instruction.TagTemplate.NewStructure;
import net.boyechko.pdf.autoa11y.fixes.instruction.TagTemplate.WrapRange;
import net.boyechko.pdf.autoa11y.fixes.instruction.TagTemplate.Wrapper;

/**
 * {@code !ADD_CHILD <template>}: parses the tag expression and redistributes the element's kids
 * into the new wrappers per the template. Enforces strict coverage: every existing kid must land in
 * some range. On an empty element, coverage is trivially satisfied and only new empty wrappers are
 * created.
 */
record AddChildInstruction(String tagExpr) implements ScribbledInstruction {

    @Override
    public String apply(DocContext ctx, PdfStructElem element) {
        List<Wrapper> specs = TagTemplate.parse(tagExpr);

        // Snapshot the original kids before the new wrappers join them.
        List<StructNode> origKids = Tag.of(element).kids();
        validateCoverage(specs, origKids.size());

        PdfObject effectivePg = Tag.of(element).pageEntry();
        for (Wrapper spec : specs) {
            PdfStructElem wrapper = new PdfStructElem(ctx.doc(), RoleMap.toPdfName(spec.tag()));
            element.addKid(wrapper);
            populateWrapper(ctx.doc(), element, wrapper, spec, origKids, effectivePg);
        }
        return receipt("ADD_CHILD " + tagExpr);
    }

    private static void populateWrapper(
            PdfDocument doc,
            PdfStructElem element,
            PdfStructElem wrapper,
            Wrapper spec,
            List<StructNode> origKids,
            PdfObject effectivePg) {
        if (spec instanceof NewStructure ns) {
            for (Wrapper child : ns.children()) {
                PdfStructElem nested = new PdfStructElem(doc, RoleMap.toPdfName(child.tag()));
                wrapper.addKid(nested);
                populateWrapper(doc, element, nested, child, origKids, effectivePg);
            }
        } else if (spec instanceof WrapRange wr) {
            // Set /Pg on the immediate parent of MCRs so Acrobat preflight accepts them.
            if (effectivePg != null) {
                wrapper.getPdfObject().put(PdfName.Pg, effectivePg);
            }
            int from = wr.from() - 1;
            int to = Math.min(wr.to(), origKids.size());
            for (int i = from; i < to; i++) {
                origKids.get(i).moveTo(Tag.of(wrapper));
            }
        }
    }

    /** Validates that ranges cover 1..kidCount exactly, appearing in ascending order. */
    private void validateCoverage(List<Wrapper> specs, int kidCount) {
        List<WrapRange> ranges = new ArrayList<>();
        collectRanges(specs, ranges);
        if (ranges.isEmpty()) return;

        int expectedNext = 1;
        for (WrapRange wr : ranges) {
            if (wr.from() != expectedNext) {
                throw new IllegalArgumentException(
                        String.format(
                                "!ADD_CHILDREN ranges must be ascending and contiguous; expected"
                                        + " index %d, got %d in: %s",
                                expectedNext, wr.from(), tagExpr));
            }
            int to = Math.min(wr.to(), kidCount);
            if (to < wr.from()) {
                throw new IllegalArgumentException("!ADD_CHILDREN range is empty in: " + tagExpr);
            }
            expectedNext = to + 1;
        }
        if (expectedNext - 1 != kidCount) {
            throw new IllegalArgumentException(
                    String.format(
                            "!ADD_CHILDREN ranges must cover all %d kid(s); last covered index"
                                    + " was %d in: %s",
                            kidCount, expectedNext - 1, tagExpr));
        }
    }

    /** Collects all WrapRange specs in depth-first order. */
    private static void collectRanges(List<Wrapper> specs, List<WrapRange> out) {
        for (Wrapper spec : specs) {
            if (spec instanceof WrapRange wr) {
                out.add(wr);
            } else if (spec instanceof NewStructure ns) {
                collectRanges(ns.children(), out);
            }
        }
    }
}
