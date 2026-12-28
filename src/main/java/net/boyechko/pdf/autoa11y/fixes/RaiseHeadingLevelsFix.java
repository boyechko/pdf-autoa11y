// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueMsg;

/** Marks a heading that skips a level, and the headings that move up with it, for retagging. */
public class RaiseHeadingLevelsFix implements IssueFix {

    private final Map<Tag, Integer> newLevels;

    /** Takes the new level of each heading in document order, the skipping heading first. */
    public RaiseHeadingLevelsFix(Map<Tag, Integer> newLevels) {
        this.newLevels = new LinkedHashMap<>(newLevels);
    }

    @Override
    public List<PdfStructElem> touchedElements() {
        return newLevels.keySet().stream().map(Tag::elem).toList();
    }

    @Override
    public void apply(DocContext ctx) {
        newLevels.forEach(
                (heading, level) -> {
                    if (heading.scribble().instruction() == null) {
                        heading.stamp("!SET_ROLE H" + level);
                    }
                });
    }

    @Override
    public String describe() {
        String first = "Marked for retagging as H" + newLevels.values().iterator().next();
        int others = newLevels.size() - 1;
        return others == 0 ? first : first + ", moving up " + others + " after it";
    }

    @Override
    public IssueMsg describeLocated(DocContext ctx) {
        return new IssueMsg(describe(), Locus.atElem(ctx, newLevels.keySet().iterator().next()));
    }

    @Override
    public String groupLabel() {
        return "Skipped heading levels marked for closing";
    }
}
