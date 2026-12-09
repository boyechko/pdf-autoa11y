// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.List;
import java.util.Set;
import net.boyechko.pdf.autoa11y.document.Content.TextLine;
import net.boyechko.pdf.autoa11y.fixes.IrregularTocFix;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueSev;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import net.boyechko.pdf.autoa11y.validation.StructTreeCheck;
import net.boyechko.pdf.autoa11y.validation.Visit;

/**
 * Detects a {@code <TOC>} whose contents were never nested into a TOCI hierarchy — typically a web
 * capture or authoring tool that emitted the table of contents as a flat run of paragraphs, or a
 * list that an earlier pass wrapped as {@code L/LI/LBody}. The schema allows a TOC only {@code
 * Caption}, {@code TOC}, and {@code TOCI} children, so anything else is the defect.
 *
 * <p>The entry hierarchy is recovered from left-edge indentation rather than from link
 * destinations, so TOCs whose entries carry no links are handled the same way.
 *
 * <p>A TOC already in TOCI form is checked for entries fused into one TOCI, and those are reported
 * without a fix. Entries are set greedily like any other text, so a line inside a TOCI that leaves
 * room for the next line's first word was broken on purpose and starts another entry. The room is
 * measured against the widest line of the outermost TOC, since entries at every level share one
 * right margin.
 *
 * @see IrregularTocFix
 */
public class IrregularTocCheck extends StructTreeCheck {

    private static final Set<String> ALLOWED_CHILD_ROLES = Set.of("Caption", "TOC", "TOCI");

    private final IssueList issues = new IssueList();

    /** The outermost regular TOC being walked, or null outside one. */
    private PdfStructElem outerToc;

    /** Right edge of the widest line in {@link #outerToc}. */
    private float measureRight;

    @Override
    public String name() {
        return "Irregular TOC Check";
    }

    @Override
    public String description() {
        return "Detects TOC contents not nested into a TOCI hierarchy";
    }

    @Override
    public boolean enterElement(Visit visit) {
        if (visit.hasRole("TOCI") && outerToc != null) {
            checkForFusedEntries(visit);
            return true;
        }
        if (!visit.hasRole("TOC") || visit.children().isEmpty()) {
            return true;
        }
        if (visit.childRoles().stream().allMatch(ALLOWED_CHILD_ROLES::contains)) {
            if (outerToc == null) {
                outerToc = visit.node();
                measureRight =
                        TextLine.measureRightOf(visit.docCtx().pages().textLines(visit.node()));
            }
            return true;
        }

        issues.add(
                new Issue(
                        IssueType.IRREGULAR_TOC,
                        IssueSev.WARNING,
                        visit.locus(),
                        "TOC contents not nested into a TOCI hierarchy",
                        new IrregularTocFix(visit.node())));

        // The fix rebuilds the whole subtree, so nested irregularities go with it.
        return false;
    }

    @Override
    public void leaveElement(Visit visit) {
        if (visit.node() == outerToc) {
            outerToc = null;
        }
    }

    @Override
    public IssueList getIssues() {
        return issues;
    }

    private void checkForFusedEntries(Visit visit) {
        List<TextLine> lines = visit.docCtx().pages().textLines(visit.node());
        int entries = 1;
        for (int i = 0; i + 1 < lines.size(); i++) {
            TextLine line = lines.get(i);
            TextLine next = lines.get(i + 1);
            if (liesBelow(next, line) && line.leavesRoomFor(next, measureRight)) {
                entries++;
            }
        }
        if (entries > 1) {
            issues.add(
                    new Issue(
                            IssueType.TOCI_FUSED,
                            IssueSev.WARNING,
                            visit.locus(),
                            entries + " TOC entries fused into one TOCI"));
        }
    }

    /**
     * True if {@code next} sits lower on the page than {@code line}. The greedy-fill test only
     * means something for a line and the one set after it, so kids out of visual order (or a pair
     * spanning a page break) are passed over rather than misread as a deliberate break.
     */
    private static boolean liesBelow(TextLine next, TextLine line) {
        return next.bounds().getTop() < line.bounds().getTop();
    }
}
