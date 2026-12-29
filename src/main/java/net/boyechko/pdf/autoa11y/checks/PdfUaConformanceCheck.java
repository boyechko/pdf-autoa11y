// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.issue.*;
import net.boyechko.pdf.autoa11y.validation.DocumentCheck;

/** Detects unverified PDF/UA conformance claims in XMP metadata. */
public class PdfUaConformanceCheck extends DocumentCheck {

    @Override
    public String name() {
        return "PDF/UA Conformance Check";
    }

    @Override
    public String description() {
        return "Detects unverified PDF/UA conformance claims in XMP metadata";
    }

    @Override
    public String passedMessage() {
        return "Document does not claim PDF/UA conformance";
    }

    @Override
    public String failedMessage() {
        return "Document claims PDF/UA conformance that has not been verified";
    }

    @Override
    public IssueList findIssues(DocContext ctx) {
        if (ctx.doc().getConformance().getUAConformance() == null) {
            return new IssueList();
        }

        return new IssueList(
                new Issue(IssueType.FALSE_PDFUA_CONFORMANCE, IssueSev.WARNING, failedMessage()));
    }
}
