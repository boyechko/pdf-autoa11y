// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes.instruction;

import static net.boyechko.pdf.autoa11y.fixes.instruction.ScribbledInstruction.receipt;

import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.RoleMap;
import net.boyechko.pdf.autoa11y.document.Tag;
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

        List<String> chain = TagTemplate.parseChain(tagExpr);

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
}
