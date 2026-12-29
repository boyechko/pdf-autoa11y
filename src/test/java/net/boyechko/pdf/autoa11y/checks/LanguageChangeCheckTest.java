// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfString;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueSev;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import org.junit.jupiter.api.Test;

class LanguageChangeCheckTest extends PdfTestBase {

    @Test
    void flagsElementInLanguageOtherThanDefault() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            PdfStructElem document = taggedDocument(doc, "en-US");
            addP(doc, document, "fr-FR");
            addP(doc, document, null);

            IssueList issues = new LanguageChangeCheck().findIssues(new DocContext(doc));

            assertEquals(1, issues.size());
            Issue issue = issues.get(0);
            assertEquals(IssueType.LANGUAGE_CHANGE, issue.type());
            assertEquals(IssueSev.WARNING, issue.severity());
            assertNull(issue.fix());
            assertTrue(issue.message().contains("fr-FR"), "Should name the language");
        }
    }

    @Test
    void ignoresElementInDefaultPrimaryLanguageRegardlessOfRegionOrCase() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            PdfStructElem document = taggedDocument(doc, "zh-cn");
            addP(doc, document, "ZH");
            addP(doc, document, "zh-TW");

            IssueList issues = new LanguageChangeCheck().findIssues(new DocContext(doc));

            assertTrue(issues.isEmpty());
        }
    }

    @Test
    void reportsLanguageTagsInCanonicalCase() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            PdfStructElem document = taggedDocument(doc, "zh-cn");
            addP(doc, document, "EN-us");

            IssueList issues = new LanguageChangeCheck().findIssues(new DocContext(doc));

            String message = issues.get(0).message();
            assertTrue(message.contains("en-US"), message);
            assertTrue(message.contains("zh-CN"), message);
        }
    }

    @Test
    void flagsNestedElementsEachInLanguageOtherThanDefault() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            PdfStructElem document = taggedDocument(doc, "en-US");
            PdfStructElem div = addKid(doc, document, PdfName.Div, "fr-FR");
            addP(doc, div, "fr-FR");

            IssueList issues = new LanguageChangeCheck().findIssues(new DocContext(doc));

            assertEquals(2, issues.size());
        }
    }

    @Test
    void flagsEveryElementLanguageWhenDefaultNotSet() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            PdfStructElem document = taggedDocument(doc, null);
            addP(doc, document, "en-US");
            addP(doc, document, "fr-FR");

            IssueList issues = new LanguageChangeCheck().findIssues(new DocContext(doc));

            assertEquals(2, issues.size());
        }
    }

    private PdfStructElem taggedDocument(PdfDocument doc, String defaultLang) {
        doc.setTagged();
        doc.addNewPage();
        if (defaultLang != null) {
            doc.getCatalog().setLang(new PdfString(defaultLang));
        }
        PdfStructElem document = new PdfStructElem(doc, PdfName.Document);
        doc.getStructTreeRoot().addKid(document);
        return document;
    }

    private PdfStructElem addP(PdfDocument doc, PdfStructElem parent, String lang) {
        return addKid(doc, parent, PdfName.P, lang);
    }

    private PdfStructElem addKid(PdfDocument doc, PdfStructElem parent, PdfName role, String lang) {
        PdfStructElem kid = new PdfStructElem(doc, role);
        parent.addKid(kid);
        if (lang != null) {
            kid.setLang(new PdfString(lang));
        }
        return kid;
    }
}
