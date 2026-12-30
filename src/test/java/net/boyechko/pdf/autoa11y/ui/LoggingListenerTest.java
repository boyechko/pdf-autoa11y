// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.ui;

import static org.junit.jupiter.api.Assertions.*;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueMsg;
import net.boyechko.pdf.autoa11y.issue.IssueSev;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class LoggingListenerTest {

    private final Logger logger =
            (Logger) LoggerFactory.getLogger("net.boyechko.pdf.autoa11y.processing");
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @BeforeEach
    void captureLog() {
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void releaseLog() {
        logger.detachAppender(appender);
    }

    @Test
    void partlyFixedIssueSaysWhatWasRepaired() {
        Issue issue =
                new Issue(
                        IssueType.LIST_MISTAGGED, IssueSev.WARNING, Locus.none(), "8 loose items");
        issue.markPartial(new IssueMsg("Split lumped items", Locus.none()));

        new LoggingListener().onWarning(issue);

        String logged = appender.list.getFirst().getFormattedMessage();
        assertTrue(logged.contains("8 loose items"), logged);
        assertTrue(logged.contains("Split lumped items"), logged);
    }

    @Test
    void partialFixThatNamesItsRemainderReportsOnlyThat() {
        Issue issue =
                new Issue(
                        IssueType.UNMARKED_ANNOTATION,
                        IssueSev.ERROR,
                        Locus.none(),
                        "original issue");
        issue.markPartial(
                new IssueMsg("what was repaired", Locus.none()),
                new IssueMsg("what remains", Locus.none()));

        new LoggingListener().onWarning(issue);

        String logged = appender.list.getFirst().getFormattedMessage();
        assertTrue(logged.contains("what remains"), logged);
        assertFalse(logged.contains("original issue"), logged);
        assertFalse(logged.contains("what was repaired"), logged);
    }

    @Test
    void failedFixSaysWhyItFailed() {
        Issue issue =
                new Issue(
                        IssueType.LIST_MISTAGGED, IssueSev.WARNING, Locus.none(), "8 loose items");
        issue.markFailed(new IssueMsg("too few lines", Locus.none()));

        new LoggingListener().onWarning(issue);

        String logged = appender.list.getFirst().getFormattedMessage();
        assertTrue(logged.contains("8 loose items"), logged);
        assertTrue(logged.contains("too few lines"), logged);
    }
}
