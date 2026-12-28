// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.ArrayList;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Tag;

/**
 * Splits the structure tree into the scopes that each have a heading outline of their own: every
 * {@code Art}, plus whatever lies outside any {@code Art}. Verified subtrees are included, since
 * their headings are part of the outline even though checks do not report on them.
 */
final class HeadingScopes {
    private static final String ART_ROLE = "Art";

    private final List<List<Tag>> scopes = new ArrayList<>();

    private HeadingScopes() {}

    /** Returns each scope's tags in document order, leaving out those of a nested Art. */
    static List<List<Tag>> of(DocContext ctx) {
        HeadingScopes result = new HeadingScopes();
        List<Tag> outsideArts = result.newScope();
        for (Object kid : ctx.doc().getStructTreeRoot().getKids()) {
            if (kid instanceof PdfStructElem elem) {
                result.collect(Tag.of(elem), outsideArts);
            }
        }
        return result.scopes;
    }

    /** Returns 1-6 for a tag that is an H1-H6, or 0 for any other. */
    static int headingLevel(Tag tag) {
        String role = tag.role();
        return role != null && role.matches("H[1-6]") ? role.charAt(1) - '0' : 0;
    }

    private void collect(Tag tag, List<Tag> scope) {
        List<Tag> ownScope = ART_ROLE.equals(tag.role()) ? newScope() : scope;
        ownScope.add(tag);
        tag.children().forEach(kid -> collect(kid, ownScope));
    }

    private List<Tag> newScope() {
        List<Tag> scope = new ArrayList<>();
        scopes.add(scope);
        return scope;
    }
}
