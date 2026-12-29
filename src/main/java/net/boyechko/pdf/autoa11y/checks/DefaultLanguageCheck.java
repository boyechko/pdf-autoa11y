// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import com.itextpdf.kernel.pdf.PdfString;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.LanguageTag;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueSev;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import net.boyechko.pdf.autoa11y.validation.DocumentCheck;

/**
 * Reports the document default language for manual review: a warning that it is missing, or one
 * naming it so it can be confirmed. Never sets the language itself, since only a reader of the
 * document can tell which language it is in.
 */
public class DefaultLanguageCheck extends DocumentCheck {

    @Override
    public String name() {
        return "Default Language Check";
    }

    @Override
    public String description() {
        return "Reports the document default language for review";
    }

    @Override
    public String passedMessage() {
        return "Document default language is set";
    }

    @Override
    public String failedMessage() {
        return "Document default language is not set";
    }

    @Override
    public IssueList findIssues(DocContext ctx) {
        PdfString lang = ctx.doc().getCatalog().getLang();
        if (lang == null) {
            return new IssueList(
                    new Issue(IssueType.LANGUAGE_NOT_SET, IssueSev.WARNING, failedMessage()));
        }
        return new IssueList(
                new Issue(
                        IssueType.DOCUMENT_LANGUAGE,
                        IssueSev.WARNING,
                        "Document default language is '"
                                + LanguageTag.format(lang.toUnicodeString())
                                + "'"));
    }
}
