// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.issue;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.io.ByteArrayOutputStream;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.DocValue.Scribble;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.document.Tag;
import org.junit.jupiter.api.Test;

class IssueListTest {

    @Test
    void applyFixesResolvesAllFixableIssues() {
        IssueList issues = new IssueList();

        Issue lowPriority =
                new Issue(
                        IssueType.LANGUAGE_NOT_SET,
                        IssueSev.WARNING,
                        Locus.none(),
                        "low",
                        new StubFix(200));
        Issue highPriority =
                new Issue(
                        IssueType.LANGUAGE_NOT_SET,
                        IssueSev.WARNING,
                        Locus.none(),
                        "high",
                        new StubFix(100));
        issues.add(lowPriority);
        issues.add(highPriority);

        IssueList resolved = issues.applyFixes(null);

        assertEquals(2, resolved.size());
        assertTrue(highPriority.isResolved());
        assertTrue(lowPriority.isResolved());
    }

    @Test
    void applyFixesSkipsInvalidatedFixes() {
        IssueList issues = new IssueList();

        Issue kept =
                new Issue(
                        IssueType.LANGUAGE_NOT_SET,
                        IssueSev.WARNING,
                        Locus.none(),
                        "kept",
                        new InvalidatingFix(100));
        Issue skipped =
                new Issue(
                        IssueType.LANGUAGE_NOT_SET,
                        IssueSev.WARNING,
                        Locus.none(),
                        "skipped",
                        new StubFix(200));
        issues.add(kept);
        issues.add(skipped);

        IssueList resolved = issues.applyFixes(null);

        assertEquals(2, resolved.size());
        assertTrue(kept.isResolved());
        assertTrue(skipped.isResolved());
        assertTrue(
                skipped.resolution().message().contains("Skipped"),
                "Invalidated fix should be marked as skipped");
    }

    @Test
    void applyFixesContinuesAfterFailedFix() {
        Issue failed =
                new Issue(
                        IssueType.LANGUAGE_NOT_SET,
                        IssueSev.WARNING,
                        "failed",
                        new StubFix(0) {
                            @Override
                            public void apply(DocContext ctx) {
                                throw new IllegalStateException("too few lines");
                            }
                        });
        Issue unfixable = new Issue(IssueType.LANGUAGE_NOT_SET, IssueSev.WARNING, "unfixable");
        Issue successful =
                new Issue(
                        IssueType.LANGUAGE_NOT_SET,
                        IssueSev.WARNING,
                        "successful",
                        new StubFix(10));
        IssueList issues = new IssueList(List.of(failed, unfixable, successful));
        issues.applyFixes(null);

        assertTrue(failed.hasFailed());
        assertEquals(
                "too few lines",
                failed.resolution().message(),
                "a failure records only the reason, not the fix's description");
        assertFalse(failed.isResolved());
        assertFalse(unfixable.isResolved());
        assertTrue(successful.isResolved());
    }

    @Test
    void applyFixesLeavesIssueOfPartialFixForReview() {
        Issue partlyFixed =
                new Issue(
                        IssueType.LANGUAGE_NOT_SET,
                        IssueSev.WARNING,
                        "partly fixed",
                        new StubFix(0) {
                            @Override
                            public boolean isPartial() {
                                return true;
                            }
                        });
        IssueList issues = new IssueList(List.of(partlyFixed));

        IssueList resolved = issues.applyFixes(null);

        assertEquals(IssueStatus.PARTIAL, partlyFixed.status());
        assertTrue(resolved.isEmpty(), "a partial fix resolves nothing");
        assertEquals(List.of(partlyFixed), issues.getRemainingIssues());
        assertNotNull(partlyFixed.resolution(), "what the fix did is recorded");
    }

    @Test
    void excludingVerifiedTouchesDropsIssuesWhoseFixTouchesAVerifiedElement() {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(new ByteArrayOutputStream()))) {
            doc.setTagged();
            PdfStructElem sect = new PdfStructElem(doc, PdfName.Sect);
            doc.getStructTreeRoot().addKid(sect);
            PdfStructElem verified = sect.addKid(new PdfStructElem(doc, PdfName.P));
            PdfStructElem unverified = sect.addKid(new PdfStructElem(doc, PdfName.P));
            Tag.of(verified).scribble(Scribble.user(Scribble.VERIFIED_TOKEN));

            Issue blocked =
                    new Issue(
                            IssueType.PARAGRAPH_FRAGMENTED,
                            IssueSev.WARNING,
                            "blocked",
                            new TouchingFix(List.of(unverified, verified)));
            Issue allowed =
                    new Issue(
                            IssueType.PARAGRAPH_FRAGMENTED,
                            IssueSev.WARNING,
                            "allowed",
                            new TouchingFix(List.of(unverified)));
            Issue unfixable =
                    new Issue(IssueType.PARAGRAPH_FRAGMENTED, IssueSev.WARNING, "unfixable");

            IssueList kept =
                    new IssueList(List.of(blocked, allowed, unfixable)).excludingVerifiedTouches();

            assertEquals(List.of(allowed, unfixable), kept);
        }
    }

    // --- Stub fixes for testing ---

    static class StubFix implements IssueFix {
        private final int priority;

        StubFix(int priority) {
            this.priority = priority;
        }

        @Override
        public int priority() {
            return priority;
        }

        @Override
        public void apply(DocContext ctx) {}

        @Override
        public List<PdfStructElem> touchedElements() {
            return List.of();
        }
    }

    /** A fix that declares the given elements as the ones it changes. */
    record TouchingFix(List<PdfStructElem> touchedElements) implements IssueFix {
        @Override
        public void apply(DocContext ctx) {}
    }

    /** A fix that invalidates all other fixes. */
    static class InvalidatingFix extends StubFix {
        InvalidatingFix(int priority) {
            super(priority);
        }

        @Override
        public boolean invalidates(IssueFix otherFix) {
            return true;
        }
    }
}
