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
import net.boyechko.pdf.autoa11y.validation.StructTreeCheck;
import net.boyechko.pdf.autoa11y.validation.Visit;

/**
 * Reports, for manual review, every structure element whose /Lang names a primary language other
 * than the document default language's; region is ignored, so {@code zh} matches {@code zh-CN}.
 * Each element is compared with the default, not with its ancestors, so nested elements in the same
 * other language are each reported. With no default set, every /Lang is reported.
 */
public class LanguageChangeCheck extends StructTreeCheck {

    private final IssueList issues = new IssueList();
    private String defaultLang;

    @Override
    public String name() {
        return "Language Change Check";
    }

    @Override
    public String description() {
        return "Elements in a language other than the document default language should be reviewed";
    }

    @Override
    public void beforeTraversal(DocContext docCtx) {
        PdfString lang = docCtx.doc().getCatalog().getLang();
        defaultLang = lang != null ? lang.toUnicodeString() : null;
    }

    @Override
    public boolean enterElement(Visit visit) {
        PdfString lang = visit.node().getLang();
        if (lang == null) {
            return true;
        }
        String elemLang = lang.toUnicodeString();
        if (LanguageTag.samePrimaryLanguage(elemLang, defaultLang)) {
            return true;
        }
        String spec = "Language specification '" + LanguageTag.format(elemLang) + "'";
        String message =
                defaultLang != null
                        ? spec
                                + " differs from document default of '"
                                + LanguageTag.format(defaultLang)
                                + "'"
                        : spec + " found, but document default language is not set";
        issues.add(new Issue(IssueType.LANGUAGE_CHANGE, IssueSev.WARNING, visit.locus(), message));
        return true;
    }

    @Override
    public IssueList getIssues() {
        return issues;
    }
}
