// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes.instruction;

import static net.boyechko.pdf.autoa11y.fixes.instruction.ScribbledInstruction.receipt;

import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.ArrayList;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.RoleMap;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.fixes.instruction.TagTemplate.NewStructure;
import net.boyechko.pdf.autoa11y.fixes.instruction.TagTemplate.Wrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@code !ADD_PARENT <chain>}: wraps the element in a chain of new parents. The tag expression must
 * be a linear chain (each node has at most one child and the innermost is a leaf); for example,
 * {@code Reference[Link[P[]]]} applied to a Span produces {@code Reference[Link[P[Span]]]}.
 */
record AddParentInstruction(String tagExpr) implements ScribbledInstruction {
    private static final Logger logger = LoggerFactory.getLogger(AddParentInstruction.class);

    @Override
    public String apply(DocContext ctx, PdfStructElem element) {
        PdfStructElem parent = (PdfStructElem) element.getParent();
        if (parent == null) {
            logger.warn("Cannot add parent: element has no parent");
            return null;
        }

        List<Wrapper> wrappers = TagTemplate.parse(tagExpr);
        if (wrappers.size() != 1) {
            throw new IllegalArgumentException(
                    "!ADD_PARENT requires exactly one wrapper chain root, got: " + tagExpr);
        }

        List<String> chain = linearChain(wrappers.get(0));

        // Build the chain top-down: each wrapper must have /P set (via addKid on its own
        // parent) before we can addKid into it.
        PdfStructElem innermost = parent;
        PdfStructElem outermost = null;
        for (String wrapperName : chain) {
            PdfStructElem wrapper = new PdfStructElem(ctx.doc(), RoleMap.toPdfName(wrapperName));
            if (outermost == null) {
                Tag.of(wrapper).insertBefore(Tag.of(element));
                outermost = wrapper;
            } else {
                innermost.addKid(wrapper);
            }
            innermost = wrapper;
        }

        Tag.of(element).moveTo(Tag.of(innermost));
        return receipt("ADD_PARENT " + tagExpr);
    }

    /**
     * Flattens a linear chain of single-child wrappers into a list of role names, outermost first.
     * Rejects branching (more than one child at any level) and kid ranges.
     */
    private List<String> linearChain(Wrapper root) {
        List<String> names = new ArrayList<>();
        Wrapper current = root;
        while (true) {
            if (!(current instanceof NewStructure ns)) {
                throw new IllegalArgumentException(
                        "!ADD_PARENT takes no kid ranges, got: " + tagExpr);
            }
            names.add(ns.tag());
            if (ns.children().isEmpty()) {
                return names;
            }
            if (ns.children().size() > 1) {
                throw new IllegalArgumentException(
                        "!ADD_PARENT requires a linear chain (one child per level), got: "
                                + tagExpr);
            }
            current = ns.children().get(0);
        }
    }
}
