// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueMsg;

/**
 * Repairs one list's tagging as a single fix: the targeted fixes found for its elements, in their
 * priority order, then the rebuild from its bullet outline when there is one. Without a rebuild,
 * the targeted fixes may leave the list still mistagged, so the repair is partial and the list
 * stays in manual review.
 *
 * <p>A step that fails does not stop the others, since each one works on its own elements; the
 * repair fails once all have run.
 */
public final class RepairListFix implements IssueFix {

    private final List<IssueFix> steps;
    private final IssueFix rebuild;

    /** Takes the targeted fixes in any order and the rebuild, or null when there is none. */
    public RepairListFix(List<IssueFix> steps, IssueFix rebuild) {
        this.steps = steps.stream().sorted(Comparator.comparingInt(IssueFix::priority)).toList();
        this.rebuild = rebuild;
    }

    /** The targeted fixes, in the order they run. */
    public List<IssueFix> steps() {
        return steps;
    }

    @Override
    public boolean isPartial() {
        return rebuild == null;
    }

    @Override
    public List<PdfStructElem> touchedElements() {
        Set<PdfStructElem> touched = new LinkedHashSet<>();
        allFixes().forEach(fix -> touched.addAll(fix.touchedElements()));
        return List.copyOf(touched);
    }

    @Override
    public void apply(DocContext ctx) throws Exception {
        List<Exception> failures = new ArrayList<>();
        for (IssueFix fix : allFixes().toList()) {
            try {
                fix.apply(ctx);
            } catch (Exception e) {
                failures.add(e);
            }
        }
        if (!failures.isEmpty()) {
            IllegalStateException failed =
                    new IllegalStateException(
                            failures.stream()
                                    .map(Exception::getMessage)
                                    .collect(Collectors.joining("; ")),
                            failures.get(0));
            failures.stream().skip(1).forEach(failed::addSuppressed);
            throw failed;
        }
    }

    @Override
    public String describe() {
        return allFixes().map(IssueFix::describe).collect(Collectors.joining("; "));
    }

    @Override
    public IssueMsg describeLocated(DocContext ctx) {
        IssueMsg first = allFixes().findFirst().orElseThrow().describeLocated(ctx);
        return new IssueMsg(describe(), first.where());
    }

    @Override
    public String groupLabel() {
        return "lists repaired from their bullets";
    }

    private Stream<IssueFix> allFixes() {
        return rebuild == null ? steps.stream() : Stream.concat(steps.stream(), Stream.of(rebuild));
    }
}
