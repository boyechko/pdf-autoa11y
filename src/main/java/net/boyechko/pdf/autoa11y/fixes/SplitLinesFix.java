// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.document.RoleMap;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueMsg;

/**
 * Splits an element's content into items of consecutive lines, by way of {@link LineSplitter},
 * placing each item in the structure a chain of roles names: with no chain, every item stays in the
 * element as its own MCR; a chain of just the element's own role makes each further item a
 * same-role sibling; any other chain (e.g. {@code LI > LBody > P}) is built anew under the element
 * for every item. The spec is parsed by {@link ItemSizes#parse}.
 */
public final class SplitLinesFix implements IssueFix {
    private final PdfStructElem element;
    private final List<String> chain;
    private final ItemSizes itemSizes;

    public SplitLinesFix(PdfStructElem element, List<String> chain, String spec) {
        this.element = element;
        this.chain = List.copyOf(chain);
        this.itemSizes = ItemSizes.parse(spec);
    }

    @Override
    public List<PdfStructElem> touchedElements() {
        return List.of(element);
    }

    @Override
    public void apply(DocContext ctx) throws Exception {
        new LineSplitter(element, itemSizes, placement()).split(ctx);
    }

    private ItemPlacement placement() {
        if (chain.isEmpty()) {
            return new SameElementPlacement();
        }
        if (chain.equals(List.of(Tag.of(element).role()))) {
            return new SiblingPlacement();
        }
        return new ChildChainPlacement(chain.stream().map(RoleMap::toPdfName).toList());
    }

    @Override
    public String describe() {
        return "Split lines of content into separate items";
    }

    @Override
    public IssueMsg describeLocated(DocContext ctx) {
        return new IssueMsg(describe(), Locus.atElem(ctx, element));
    }

    @Override
    public String groupLabel() {
        return "tags split by lines";
    }
}
