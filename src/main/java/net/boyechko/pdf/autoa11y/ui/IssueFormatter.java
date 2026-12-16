// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.ui;

import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueMsg;
import net.boyechko.pdf.autoa11y.issue.IssueStatus;

/** Strategy interface for rendering Issues in different output surfaces. */
public interface IssueFormatter {
    String format(Locus where);

    default String format(IssueMsg msg) {
        return msg.message() + format(msg.where());
    }

    /** An issue's message and location, and what a partial fix repaired before leaving it. */
    default String formatIssue(Issue issue) {
        String line = issue.message() + format(issue.where());
        return issue.status() == IssueStatus.PARTIAL
                ? line + "; partly repaired: " + formatResolution(issue)
                : line;
    }

    default String formatResolution(Issue issue) {
        IssueMsg resolution = issue.resolution();
        if (resolution == null) {
            throw new IllegalStateException(
                    "Issue has no resolution payload: " + issue.type() + " :: " + issue.message());
        }
        return format(resolution);
    }
}
