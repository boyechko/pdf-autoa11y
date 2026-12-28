// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.StructTree;
import net.boyechko.pdf.autoa11y.document.Tag;

/**
 * Places each split item in its own copy of a chain of new elements (e.g. LI &gt; LBody &gt; P)
 * under the element being split, each copy right after the previous one; the innermost element of
 * each copy holds the item's content.
 */
final class ChildChainPlacement implements ItemPlacement {
    private final List<PdfName> chain;

    ChildChainPlacement(List<PdfName> chain) {
        if (chain.isEmpty()) {
            throw new IllegalArgumentException("A chain needs at least one role");
        }
        this.chain = List.copyOf(chain);
    }

    @Override
    public PdfStructElem placeFirst(PdfStructElem element, PdfPage page) {
        PdfStructElem root = newElement(element, chain.get(0));
        element.addKid(root);
        return fillChain(root, page);
    }

    @Override
    public PdfStructElem placeNext(PdfStructElem previous, PdfPage page) {
        PdfStructElem previousRoot = previous;
        for (int i = 1; i < chain.size(); i++) {
            previousRoot = (PdfStructElem) previousRoot.getParent();
        }
        PdfStructElem root = newElement(previous, chain.get(0));
        Tag.of(root).insertAfter(Tag.of(previousRoot));
        return fillChain(root, page);
    }

    /**
     * Nests the rest of the chain under its root and returns the innermost element, with /Pg pinned
     * since it becomes the immediate parent of the item's MCRs.
     */
    private PdfStructElem fillChain(PdfStructElem root, PdfPage page) {
        PdfStructElem innermost = root;
        for (PdfName role : chain.subList(1, chain.size())) {
            PdfStructElem child = newElement(root, role);
            innermost.addKid(child);
            innermost = child;
        }
        innermost.getPdfObject().put(PdfName.Pg, page.getPdfObject());
        return innermost;
    }

    private static PdfStructElem newElement(PdfStructElem near, PdfName role) {
        return new PdfStructElem(StructTree.pdfDocumentFor(near), role);
    }
}
