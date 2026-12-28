// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Format;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.fixes.RaiseHeadingLevelsFix;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueSev;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import net.boyechko.pdf.autoa11y.validation.StructTreeCheck;
import net.boyechko.pdf.autoa11y.validation.Visit;

/**
 * Detects headings more than one level below the heading before them, such as an H4 right after an
 * H2, judging by the tags alone. Each {@code Art} has its own outline, which must open with an H1.
 *
 * <p>The fix moves the skipping heading up to close the gap, along with the headings below or
 * beside it, up to the next heading that is already where it belongs. An outline that opens below
 * H1 has no fix, since its H1 may be missing rather than mistagged.
 */
public class SkippedHeadingLevelCheck extends StructTreeCheck {
    private final IssueList issues = new IssueList();
    private final Map<Integer, Skip> skipsByObjNum = new HashMap<>();

    /** A skipped level: the level before it (0 for none) and the headings to move up, if any. */
    private record Skip(int precedingLevel, Map<Tag, Integer> newLevels) {}

    /** A heading later ones may belong under, with the skip that moved it, or null. */
    private record Placed(int taggedLevel, int newLevel, Skip skip) {}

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
        Skip skip = skipsByObjNum.get(visit.objNum());
        if (skip != null) {
            String problem =
                    skip.precedingLevel() == 0
                            ? " with no heading before it"
                            : " right after H" + skip.precedingLevel();
            String text = Format.truncate(visit.docCtx().pages().text(visit.node()));
            issues.add(
                    new Issue(
                            IssueType.SKIPPED_HEADING_LEVEL,
                            IssueSev.WARNING,
                            visit.locus(),
                            visit.role() + problem + ": \"" + text + "\"",
                            fixFor(skip)));
        }
        return true;
    }

    @Override
    public IssueList getIssues() {
        return issues;
    }

    /** Returns null when there is nothing to move, or when moving would alter a verified tag. */
    private static IssueFix fixFor(Skip skip) {
        Map<Tag, Integer> newLevels = skip.newLevels();
        return newLevels.isEmpty() || newLevels.keySet().stream().anyMatch(Tag::overlapsVerified)
                ? null
                : new RaiseHeadingLevelsFix(newLevels);
    }

    /** Places each heading one level below the nearest earlier heading that outranks it. */
    private void recordSkips(List<Tag> scope) {
        Deque<Placed> enclosing = new ArrayDeque<>();
        int precedingLevel = 0;
        for (Tag tag : scope) {
            int level = HeadingScopes.headingLevel(tag);
            if (level == 0) {
                continue;
            }

            Skip skip = null;
            while (!enclosing.isEmpty() && enclosing.peek().taggedLevel() >= level) {
                skip = enclosing.pop().skip();
            }
            Placed parent = enclosing.peek();
            if (skip == null && parent != null) {
                skip = parent.skip();
            }
            if (level > precedingLevel + 1) {
                skip = new Skip(precedingLevel, new LinkedHashMap<>());
                skipsByObjNum.put(tag.objNum(), skip);
            }

            int newLevel = parent == null ? level : parent.newLevel() + 1;
            if (newLevel == level) {
                skip = null;
            } else {
                skip.newLevels().put(tag, newLevel);
            }
            enclosing.push(new Placed(level, newLevel, skip));
            precedingLevel = level;
        }
    }
}
