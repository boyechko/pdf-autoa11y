// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import net.boyechko.pdf.autoa11y.document.Format;
import net.boyechko.pdf.autoa11y.fixes.MarkAsArtifactFix;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueSev;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import net.boyechko.pdf.autoa11y.validation.StructTreeCheck;
import net.boyechko.pdf.autoa11y.validation.Visit;
import org.yaml.snakeyaml.Yaml;

/**
 * Detects tagged boilerplate text (page numbers, capture timestamps, URL footers) by matching it
 * against regex patterns. A pattern match is a guess, so matches are only marked {@code !ARTIFACT}
 * for review and carried out by ScribbledInstructionCheck on a later run.
 */
public class BoilerplateTextCheck extends StructTreeCheck {
    @Override
    public String name() {
        return "Boilerplate Text Check";
    }

    @Override
    public String description() {
        return "Boilerplate text such as page numbers and timestamps should be artifacted";
    }

    /** Classpath resource containing built-in boilerplate patterns. */
    static final String DEFAULT_PATTERNS_RESOURCE = "/boilerplate_patterns.yaml";

    private static final Set<String> CHECKABLE_ROLES =
            Set.of("P", "Link", "Span", "Figure", "Lbl", "LBody");

    private final IssueList issues = new IssueList();
    private final List<TextPatternRule> rules;

    /** Loads built-in patterns from the classpath YAML resource. */
    public BoilerplateTextCheck() {
        this(loadFromResource(DEFAULT_PATTERNS_RESOURCE));
    }

    /** Uses the given name-to-regex map as patterns (replaces defaults). */
    public BoilerplateTextCheck(Map<String, String> patterns) {
        this(rulesFromMap(patterns));
    }

    BoilerplateTextCheck(List<TextPatternRule> rules) {
        this.rules = rules == null ? List.of() : List.copyOf(rules);
    }

    @Override
    public boolean enterElement(Visit visit) {
        if (!CHECKABLE_ROLES.contains(visit.role())) {
            return true;
        }
        String text = getTextContent(visit);
        if (!matchesAnyPattern(text)) {
            return true;
        }
        issues.add(
                new Issue(
                        IssueType.MISTAGGED_ARTIFACT,
                        IssueSev.WARNING,
                        visit.locus(),
                        "Boilerplate text should be artifact: \"" + Format.truncate(text) + "\"",
                        new MarkAsArtifactFix(visit.node())));
        return false;
    }

    @Override
    public IssueList getIssues() {
        return issues;
    }

    private boolean matchesAnyPattern(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (TextPatternRule rule : rules) {
            if (rule.pattern().matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    private String getTextContent(Visit visit) {
        int pageNumber = visit.page();
        if (pageNumber == 0) {
            return "";
        }
        return visit.docCtx().pages().text(visit.node(), pageNumber);
    }

    @SuppressWarnings("unchecked")
    private static List<TextPatternRule> loadFromResource(String resourcePath) {
        try (InputStream in = BoilerplateTextCheck.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IllegalArgumentException("Resource not found: " + resourcePath);
            }
            Map<String, String> data = new Yaml().load(in);
            if (data == null) {
                return List.of();
            }
            return rulesFromMap(data);
        } catch (IOException e) {
            throw new IllegalArgumentException(
                    "Failed to load boilerplate patterns from "
                            + resourcePath
                            + ": "
                            + e.getMessage(),
                    e);
        }
    }

    private static List<TextPatternRule> rulesFromMap(Map<String, String> patterns) {
        List<TextPatternRule> rules = new ArrayList<>();
        for (Map.Entry<String, String> entry : patterns.entrySet()) {
            rules.add(textRule(entry.getKey(), entry.getValue()));
        }
        return rules;
    }

    static TextPatternRule textRule(String name, String regex) {
        return new TextPatternRule(name, Pattern.compile(regex, Pattern.CASE_INSENSITIVE));
    }

    record TextPatternRule(String name, Pattern pattern) {
        TextPatternRule {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("name must not be blank");
            }
            if (pattern == null) {
                throw new IllegalArgumentException("pattern must not be null");
            }
        }
    }
}
