// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.issue;

import java.util.Objects;
import net.boyechko.pdf.autoa11y.document.Locus;

/** Represents an accessibility issue found in a PDF document. */
public final class Issue {
    private final IssueType type;
    private final IssueSev severity;
    private final Locus where;
    private final String message;
    private final IssueFix fix; // may be null if no automatic fix exists

    private IssueStatus status = IssueStatus.UNRESOLVED;
    private IssueMsg resolution;
    private IssueMsg remainder;

    public Issue(IssueType type, IssueSev sev, String message) {
        this(type, sev, Locus.none(), message, null);
    }

    public Issue(IssueType type, IssueSev sev, String message, IssueFix fix) {
        this(type, sev, Locus.none(), message, fix);
    }

    public Issue(IssueType type, IssueSev sev, Locus where, String message) {
        this(type, sev, where, message, null);
    }

    public Issue(IssueType type, IssueSev sev, Locus where, String message, IssueFix fix) {
        this.type = type;
        this.severity = sev;
        this.where = where;
        this.message = message;
        this.fix = fix;
    }

    public IssueType type() {
        return type;
    }

    public IssueSev severity() {
        return severity;
    }

    public Locus where() {
        return where;
    }

    public String message() {
        return message;
    }

    /** Returns IssueFix if an automatic fix exists; null otherwise. */
    public IssueFix fix() {
        return fix;
    }

    public IssueStatus status() {
        return status;
    }

    /** True if the fix was attempted and threw; failed issues are never also resolved. */
    public boolean hasFailed() {
        return status == IssueStatus.FAILED;
    }

    /** True once a fix resolved the issue, including fixes skipped as covered by another fix. */
    public boolean isResolved() {
        return status == IssueStatus.RESOLVED || status == IssueStatus.SKIPPED;
    }

    /** True if another fix made this one unnecessary, so this issue's fix never ran. */
    public boolean isSkipped() {
        return status == IssueStatus.SKIPPED;
    }

    /** Outcome message recorded once a fix has run, or been skipped; null before then. */
    public IssueMsg resolution() {
        return resolution;
    }

    /** What a partial fix left wrong; null unless the fix said so. */
    public IssueMsg remainder() {
        return remainder;
    }

    /** Records a successful (or superseded) fix outcome. */
    public void markResolved(IssueMsg resolution) {
        this.status = IssueStatus.RESOLVED;
        this.resolution = Objects.requireNonNull(resolution, "resolution");
    }

    /** Records a fix that ran but left part of the issue for manual review. */
    public void markPartial(IssueMsg resolution) {
        markPartial(resolution, null);
    }

    /** Records a partial fix along with what it left wrong, or null if it did not say. */
    public void markPartial(IssueMsg resolution, IssueMsg remainder) {
        this.remainder = remainder;
        this.status = IssueStatus.PARTIAL;
        this.resolution = Objects.requireNonNull(resolution, "resolution");
    }

    /**
     * Records an issue resolved by another fix; this issue's own fix never touched the document.
     */
    public void markSkipped(IssueMsg resolution) {
        this.status = IssueStatus.SKIPPED;
        this.resolution = Objects.requireNonNull(resolution, "resolution");
    }

    /**
     * Records a failed fix attempt and its reason; the issue stays unresolved for manual-review
     * reporting.
     */
    public void markFailed(IssueMsg resolution) {
        this.status = IssueStatus.FAILED;
        this.resolution = Objects.requireNonNull(resolution, "resolution");
    }
}
