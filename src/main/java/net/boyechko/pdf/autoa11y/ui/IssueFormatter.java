// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.ui;

import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueMsg;

/** Strategy interface for rendering Issues in different output surfaces. */
public interface IssueFormatter {
    String format(Locus where);

    default String format(IssueMsg msg) {
        return msg.message() + format(msg.where());
    }

    /** An issue's message and location, plus how an incomplete or failed fix left it. */
    default String formatIssue(Issue issue) {
        String line = issue.message() + format(issue.where());
        return switch (issue.status()) {
            case PARTIAL ->
                    issue.remainder() != null
                            ? format(issue.remainder())
                            : line + "; partly repaired: " + formatResolution(issue);
            case FAILED -> line + " failed: " + issue.resolution().message();
            default -> line;
        };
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
