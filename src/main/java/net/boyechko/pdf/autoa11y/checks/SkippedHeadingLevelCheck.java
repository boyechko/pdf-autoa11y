// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Format;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueSev;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import net.boyechko.pdf.autoa11y.validation.StructTreeCheck;
import net.boyechko.pdf.autoa11y.validation.Visit;

/**
 * Detects headings more than one level below the heading before them, such as an H4 right after an
 * H2, judging by the tags alone. Each {@code Art} has its own outline, which must open with an H1.
 * There is no fix, since the wrong tag may be either of the two headings.
 */
public class SkippedHeadingLevelCheck extends StructTreeCheck {
    private final IssueList issues = new IssueList();

    /** Level of the preceding heading (0 for none), by object number of the skipping heading. */
    private final Map<Integer, Integer> precedingLevels = new HashMap<>();

    @Override
    public String name() {
        return "Skipped Heading Level Check";
    }

    @Override
    public String description() {
        return "Headings that skip a level";
    }

    @Override
    public void beforeTraversal(DocContext docCtx) {
        HeadingScopes.of(docCtx).forEach(this::recordSkips);
    }

    @Override
    public boolean enterElement(Visit visit) {
        Integer precedingLevel = precedingLevels.get(visit.objNum());
        if (precedingLevel != null) {
            String problem =
                    precedingLevel == 0
                            ? " with no heading before it"
                            : " right after H" + precedingLevel;
            String text = Format.truncate(visit.docCtx().pages().text(visit.node()));
            issues.add(
                    new Issue(
                            IssueType.SKIPPED_HEADING_LEVEL,
                            IssueSev.WARNING,
                            visit.locus(),
                            visit.role() + problem + ": \"" + text + "\"",
                            null));
        }
        return true;
    }

    @Override
    public IssueList getIssues() {
        return issues;
    }

    private void recordSkips(List<Tag> scope) {
        int precedingLevel = 0;
        for (Tag tag : scope) {
            int level = HeadingScopes.headingLevel(tag);
            if (level == 0) {
                continue;
            }
            if (level > precedingLevel + 1) {
                precedingLevels.put(tag.objNum(), precedingLevel);
            }
            precedingLevel = level;
        }
    }
}
