// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import com.itextpdf.kernel.pdf.PdfName;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.boyechko.pdf.autoa11y.document.Content;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Format;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.document.MarkedContent;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.fixes.RetagAsHeadingFix;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueSev;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import net.boyechko.pdf.autoa11y.validation.StructTreeCheck;
import net.boyechko.pdf.autoa11y.validation.Visit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Detects P elements set larger than body text, which may be untagged headings, and proposes a
 * heading level for each. Only paragraphs with nothing but grouping elements above them count, not
 * those inside lists, tables, captions and the like.
 *
 * <p>Sizes are compared within each {@code Art}, where the most common size is the body text.
 * Existing headings are trusted and never flagged: a paragraph takes the level most often given to
 * headings of its size, and only a size no heading uses is ranked, one level below the next larger
 * size. Proposals never skip a level or add a second H1. Text that would have to open the outline
 * below H1 is reported without a fix.
 */
public class HeadingSizedTextCheck extends StructTreeCheck {
    private static final Logger logger = LoggerFactory.getLogger(HeadingSizedTextCheck.class);

    private static final int DEEPEST_LEVEL = 6;
    private static final float MIN_EXCESS_OVER_BODY = 0.5f;

    /** Roles that may enclose a paragraph without making it part of something else. */
    private static final Set<String> GROUPING_ROLES =
            Set.of("Document", "Part", "Art", "Sect", "Div");

    private final IssueList issues = new IssueList();
    private final Map<Integer, Issue> issuesByObjNum = new HashMap<>();

    @Override
    public String name() {
        return "Heading-Sized Text Check";
    }

    @Override
    public String description() {
        return "Paragraphs set in heading-sized text";
    }

    @Override
    public void beforeTraversal(DocContext docCtx) {
        HeadingScopes.of(docCtx).forEach(scope -> proposeHeadings(scope, docCtx));
    }

    @Override
    public boolean enterElement(Visit visit) {
        Issue issue = issuesByObjNum.get(visit.objNum());
        if (issue != null) {
            issues.add(issue);
        }
        return true;
    }

    @Override
    public IssueList getIssues() {
        return issues;
    }

    /** Works out an issue for each heading-sized paragraph, in the context of its scope. */
    private void proposeHeadings(List<Tag> scope, DocContext ctx) {
        Map<Tag, Float> sizes = headingSizes(scope, ctx);
        Map<Float, Integer> taggedLevels = taggedLevelsBySize(sizes);
        Map<Float, Integer> levels = levelsBySize(sizes, taggedLevels);
        boolean hasH1 = scope.stream().anyMatch(tag -> HeadingScopes.headingLevel(tag) == 1);

        int precedingLevel = 0;
        for (Tag tag : scope) {
            int taggedLevel = HeadingScopes.headingLevel(tag);
            if (taggedLevel > 0) {
                precedingLevel = taggedLevel;
                continue;
            }
            Float size = sizes.get(tag);
            if (size == null) {
                continue;
            }

            int level = levels.get(size);
            if (level == 1 && hasH1) {
                level = 2;
            }
            if (level > 1 && precedingLevel == 0) {
                addIssue(tag, ctx, "Heading-sized text before any heading", null);
                continue;
            }
            level = Math.min(level, precedingLevel + 1);
            if (!taggedLevels.containsKey(size)) {
                levels.put(size, level); // Keep later text of this size at the same level.
            }
            hasH1 |= level == 1;
            precedingLevel = level;
            addIssue(
                    tag,
                    ctx,
                    "Heading-sized text tagged P",
                    new RetagAsHeadingFix(tag.elem(), new PdfName("H" + level)));
        }
    }

    private void addIssue(Tag tag, DocContext ctx, String problem, IssueFix fix) {
        String text = Format.truncate(ctx.pages().text(tag.elem()));
        issuesByObjNum.put(
                tag.objNum(),
                new Issue(
                        IssueType.HEADING_SIZED_TEXT,
                        IssueSev.WARNING,
                        Locus.atElem(ctx, tag),
                        problem + ": \"" + text + "\"",
                        fix));
    }

    // == Levels ==========================================================

    /**
     * Returns a level for every heading size: the tagged one, or else one below the next larger.
     */
    private static Map<Float, Integer> levelsBySize(
            Map<Tag, Float> sizes, Map<Float, Integer> taggedLevels) {
        Map<Float, Integer> levels = new HashMap<>();
        int level = 0;
        for (Float size :
                sizes.values().stream().distinct().sorted(Comparator.reverseOrder()).toList()) {
            level = taggedLevels.getOrDefault(size, Math.min(level + 1, DEEPEST_LEVEL));
            levels.put(size, level);
        }
        return levels;
    }

    /** Returns the level most often given to the existing headings of each size. */
    private static Map<Float, Integer> taggedLevelsBySize(Map<Tag, Float> sizes) {
        Map<Float, Map<Integer, Long>> counts = new HashMap<>();
        sizes.forEach(
                (tag, size) -> {
                    int level = HeadingScopes.headingLevel(tag);
                    if (level > 0) {
                        counts.computeIfAbsent(size, s -> new TreeMap<>())
                                .merge(level, 1L, Long::sum);
                    }
                });
        Map<Float, Integer> levels = new HashMap<>();
        counts.forEach((size, countByLevel) -> levels.put(size, mostCommon(countByLevel)));
        return levels;
    }

    // == Sizes ===========================================================

    /**
     * Returns the size of each heading and unverified top-level P that is set larger than body
     * text.
     */
    private static Map<Tag, Float> headingSizes(List<Tag> scope, DocContext ctx) {
        Map<Float, Long> charCounts = new HashMap<>();
        scope.forEach(tag -> countChars(tag.markedContent(), ctx, charCounts));
        Float bodySize = mostCommon(charCounts);
        Map<Tag, Float> sizes = new HashMap<>();
        if (bodySize == null) {
            return sizes;
        }

        for (Tag tag : scope) {
            boolean heading = HeadingScopes.headingLevel(tag) > 0;
            if (!heading && !isTopLevelParagraph(tag)) {
                continue;
            }
            Float size = dominantSize(tag, ctx);
            if (size != null
                    && size > bodySize + MIN_EXCESS_OVER_BODY
                    && (heading || !tag.overlapsVerified())) {
                sizes.put(tag, size);
            }
        }
        logger.debug("{}: body={}pt, {} heading-sized", scope.getFirst(), bodySize, sizes.size());
        return sizes;
    }

    private static boolean isTopLevelParagraph(Tag tag) {
        if (!"P".equals(tag.role())) {
            return false;
        }
        for (Tag up = tag.parent(); up != null; up = up.parent()) {
            if (!GROUPING_ROLES.contains(up.role())) {
                return false;
            }
        }
        return true;
    }

    /** Returns the size most of the tag's text is set in, or null when it has no text. */
    private static Float dominantSize(Tag tag, DocContext ctx) {
        Map<Float, Long> charCounts = new HashMap<>();
        countChars(tag.descendantMarkedContent(), ctx, charCounts);
        return mostCommon(charCounts);
    }

    private static void countChars(
            List<MarkedContent> contents, DocContext ctx, Map<Float, Long> charCounts) {
        for (MarkedContent content : contents) {
            Content.McidContent mc = ctx.pages().content(content.mcr());
            if (mc == null) {
                continue;
            }
            for (Content.TextSpan span : mc.spans()) {
                charCounts.merge(
                        roundSize(span.fontSize()), (long) span.text().length(), Long::sum);
            }
        }
    }

    /** Returns the key with the highest count, or null when there is none. */
    private static <K> K mostCommon(Map<K, Long> counts) {
        return counts.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(null);
    }

    /** Rounds font size to the nearest 0.25pt to handle floating-point noise. */
    private static float roundSize(float size) {
        return Math.round(size * 4) / 4.0f;
    }
}
