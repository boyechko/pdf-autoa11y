// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.issue;

import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Locus;

/** Represents a fix for an accessibility issue found in a PDF document. */
public interface IssueFix {
    /**
     * Orders fixes within a single check's {@link IssueList#applyFixes} pass (lower runs first;
     * ties keep emission order). Each check runs on its own copy of the PDF, so priorities never
     * interact across checks. Override only when one check emits multiple fix classes whose apply
     * order matters, as MistaggedListCheck's fixes do.
     */
    default int priority() {
        return 0;
    }

    /**
     * Whether the fix leaves part of its issue for manual review, so that the issue stays open once
     * the fix has run.
     */
    default boolean isPartial() {
        return false;
    }

    /** Mutates the document to resolve the issue; must be idempotent. */
    void apply(DocContext ctx) throws Exception;

    /**
     * The existing structure elements this fix changes, moves or removes, so that a fix reaching
     * into user-verified structure is dropped before it runs. Declare the elements whose subtrees
     * the fix rearranges rather than the container it inserts new tags into; return an empty list
     * only for a fix that targets no particular element.
     */
    List<PdfStructElem> touchedElements();

    /** Past-tense, context-free summary of what the fix did, for reports. */
    default String describe() {
        return getClass().getSimpleName();
    }

    /** Like {@link #describe()}, but may consult the document for detail (e.g. counts). */
    default String describe(DocContext ctx) {
        return describe();
    }

    /** Description plus location; becomes the issue's resolution (or failure) message. */
    default IssueMsg describeLocated(DocContext ctx) {
        return new IssueMsg(describe(ctx), Locus.none());
    }

    /**
     * What a partial fix leaves wrong, reported in place of the original issue; null to report the
     * original issue along with what was repaired.
     */
    default IssueMsg describeRemainder(DocContext ctx) {
        return null;
    }

    /** Headline for report groups when several fixes of this kind are batched together. */
    default String groupLabel() {
        return getClass().getSimpleName();
    }

    /**
     * True if applying this fix made {@code otherFix} unnecessary; skipped fixes are marked
     * resolved.
     */
    default boolean invalidates(IssueFix otherFix) {
        return false;
    }

    /**
     * Returns how many items this fix resolved for report group headlines.
     *
     * <p>A non-positive value means "use the default issue count".
     */
    default int resolvedItemCount() {
        return 0;
    }
}
