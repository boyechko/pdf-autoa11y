// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.List;
import net.boyechko.pdf.autoa11y.checks.DefaultLanguageCheck;
import net.boyechko.pdf.autoa11y.checks.NeedlessNestingCheck;
import net.boyechko.pdf.autoa11y.checks.SchemaValidationCheck;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueMsg;
import net.boyechko.pdf.autoa11y.issue.IssueSev;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

public class FormattedListenerTest {
    @Test
    @Tag("visual")
    void rendersVisualTranscriptWithoutRunningRemediation() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        FormattedListener reporter =
                new FormattedListener(new PrintStream(buffer), VerbosityLevel.NORMAL);

        replayProcessingTranscript(reporter);
        reporter.onSuccess("Output saved to output/five_acro_autoa11y_pass1.pdf");

        String rendered = normalize(buffer);

        System.out.println("--- Visual Transcript Preview ---");
        System.out.print(rendered);
        System.out.println("--- End Preview ---");
    }

    private void replayProcessingTranscript(FormattedListener reporter) {
        IssueList summaryIssues = new IssueList();

        reporter.onCheckStart(new DefaultLanguageCheck());
        reporter.onDetectedSectionStart();
        Issue missingLanguage =
                issue(
                        IssueType.LANGUAGE_NOT_SET,
                        IssueSev.ERROR,
                        "Document language (Lang) is not set");
        Issue missingDocumentElement =
                issue(
                        IssueType.MISSING_DOCUMENT_ELEMENT,
                        IssueSev.ERROR,
                        "Structure tree root has no Document element");
        reporter.onWarning(missingLanguage);
        reporter.onWarning(missingDocumentElement);
        reporter.onSuccess("Document tab order is set to follow structure tree");

        reporter.onFixesSectionStart();
        missingLanguage.markResolved(
                new IssueMsg("Set document language (Lang)", missingLanguage.where()));
        reporter.onIssueFixed(missingLanguage);

        reporter.onManualReviewSectionStart();
        reporter.onWarning(missingDocumentElement);
        summaryIssues.add(missingLanguage);
        summaryIssues.add(missingDocumentElement);

        reporter.onCheckStart(new NeedlessNestingCheck());
        reporter.onDetectedSectionStart();
        IssueList groupedNestingIssues = new IssueList();
        groupedNestingIssues.add(
                issue(
                        IssueType.NEEDLESS_NESTING,
                        IssueSev.WARNING,
                        1,
                        "Found needless Part wrapper #311"));
        groupedNestingIssues.add(
                issue(
                        IssueType.NEEDLESS_NESTING,
                        IssueSev.WARNING,
                        2,
                        "Found needless Part wrapper #401"));
        groupedNestingIssues.add(
                issue(
                        IssueType.NEEDLESS_NESTING,
                        IssueSev.WARNING,
                        3,
                        "Found needless Part wrapper #511"));
        reporter.onIssueGroup(IssueType.NEEDLESS_NESTING.groupLabel(), groupedNestingIssues);

        reporter.onFixesSectionStart();
        for (Issue issue : groupedNestingIssues) {
            issue.markResolved(new IssueMsg("Flattened needless wrapper", issue.where()));
        }
        reporter.onFixGroup(IssueType.NEEDLESS_NESTING.groupLabel(), groupedNestingIssues);
        summaryIssues.addAll(groupedNestingIssues);

        reporter.onCheckStart(new SchemaValidationCheck());
        reporter.onDetectedSectionStart();
        Issue invalidSchemaTag =
                issue(
                        IssueType.TAG_WRONG_CHILD,
                        IssueSev.ERROR,
                        "<Link> not allowed under <Document>");
        reporter.onWarning(invalidSchemaTag);
        reporter.onManualReviewSectionStart();
        reporter.onWarning(invalidSchemaTag);
        summaryIssues.add(invalidSchemaTag);

        reporter.onSummary(summaryIssues);
    }

    private Issue issue(IssueType type, IssueSev severity, String message) {
        return new Issue(type, severity, message);
    }

    private Issue issue(IssueType type, IssueSev severity, Integer page, String message) {
        return new Issue(type, severity, Locus.atPage(page), message);
    }

    @Test
    void partlyFixedIssueUnderReviewSaysWhatWasRepaired() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        FormattedListener reporter =
                new FormattedListener(new PrintStream(buffer), VerbosityLevel.NORMAL);

        reporter.onWarning(partlyFixedIssue());

        assertTrue(buffer.toString().contains("Split lumped items"), buffer.toString());
    }

    @Test
    void partlyFixedIssueInSummarySaysWhatWasRepaired() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        FormattedListener reporter =
                new FormattedListener(new PrintStream(buffer), VerbosityLevel.NORMAL);

        reporter.onSummary(new IssueList(List.of(partlyFixedIssue())));

        assertTrue(buffer.toString().contains("Split lumped items"), buffer.toString());
    }

    /** A mistagged list whose fix ran but left it for review. */
    private static Issue partlyFixedIssue() {
        Issue issue =
                new Issue(
                        IssueType.LIST_MISTAGGED,
                        IssueSev.WARNING,
                        Locus.atPage(2),
                        "8 loose items");
        issue.markPartial(new IssueMsg("Split lumped items", Locus.atPage(2)));
        return issue;
    }

    private String normalize(ByteArrayOutputStream buffer) {
        return buffer.toString().replace("\r\n", "\n");
    }
}
