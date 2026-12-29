# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with
code in this repository.

## When Responding

Be as concise as possible and don't dump multiple paragraphs of text for the
user to read. When possible, focus each response on one point only; other
related points or ideas can be mentioned once the discussion about the first
point is exhausted. The user will prompt for "Is there anything else you wanted
to bring up?" when they are ready to shift topics.

## Project Overview

PDF-Auto-A11y is a Java-based PDF accessibility remediation tool that validates
and automatically fixes common PDF/UA-1 tag structure issues using iText PDF
library.

Project codename: PurpleElephant

## Build and Development Commands

```bash
# Build
mvn clean package

# Run tests
mvn test

# Run a single test class
mvn test -Dtest=TagSingleChildFixTest

# Run a single test method
mvn test -Dtest=TagSingleChildFixTest#testMethodName

# Run integration tests (disabled by default)
mvn test -Dgroups=GoalDriven -Dmaven-surefire-plugin.excludedGroups=

# Format code (Google Java Format - AOSP style)
mvn spotless:apply

# Run CLI via Maven
mvn exec:java -Dexec.args="input.pdf output.pdf"
mvn exec:java -Dexec.args="-vv input.pdf output.pdf"  # log-like output
mvn exec:java -Dexec.args="--dump-tree input.pdf"  # print structure tree with MCRs and exit

# After build, it's also possible to use wrapper scripts
./pdf-autoa11y input.pdf output.pdf

# Choosing which checks run (comma-separated class names; also accept a space
# instead of `=`). Prefer --only-checks when working on a single check: it
# selects from *all* checks, optional ones included, and never goes stale as
# checks are added to ProcessingDefaults.
./pdf-autoa11y --only-checks=BadlySplitLinkCheck input.pdf
./pdf-autoa11y --skip-checks=NeedlessNestingCheck,MissingPagePartsCheck input.pdf
./pdf-autoa11y --include-checks=WrapWebCapturesCheck input.pdf  # defaults + optional

# Confining a run to one subtree. Takes an object number as shown by --dump-tree
# (the `#` is optional), and applies to structure-tree checks only; document-level
# checks still see the whole file. Useful for verifying a new check's behavior on
# one section of a long document instead of the whole thing at once.
./pdf-autoa11y --only-checks=MistaggedListCheck --scope=4287 input.pdf output.pdf
# With --dump-tree/--query-tree, --scope prints only that subtree and reads
# content from just its pages -- a quick refresh of one section's diagram.
./pdf-autoa11y --dump-tree --scope=4287 input.pdf

# Edit the PDF outline (bookmarks): dump to text, edit, then apply back
./pdf-autoa11y --dump-outline input.pdf > outline.txt
./pdf-autoa11y --apply-outline=outline.txt input.pdf output.pdf

# Write Figure alt text in YAML keyed by object number (see docs/alt-text.md)
./pdf-autoa11y --dump-alt-text input.pdf > alt-text.yaml
./pdf-autoa11y --apply-alt-text=alt-text.yaml input.pdf output.pdf

# Edit /T scribbles via the tree diagram: dump to text, annotate, then apply back.
# Append a quoted scribble after an element's `Role #objNum` to set it; matching
# is keyed on the object number, so box-drawing/indentation need not be preserved.
# Changing an element's role (e.g. `TH #18211` -> `TD #18211`) scribbles
# `__!SET_ROLE TD`, which ScribbledInstructionCheck carries out on the next run.
./pdf-autoa11y --dump-tree input.pdf > tree.txt
./pdf-autoa11y --annotate-tree=tree.txt input.pdf output.pdf

# For bulk scribbling, drive the annotation with sed keyed on object number.
# Anchor the number with `$` so it matches the struct-elem line (not <link #...>
# refs or longer-number substrings) and stays idempotent on re-runs:
sed -i '' '/#8018$/s/$/ "__!ARTIFACT"/; /#8019$/s/$/ "__!ARTIFACT"/' tree.txt
./pdf-autoa11y --annotate-tree=tree.txt input.pdf output.pdf

# Find subtrees with XPath 1.0 (see docs/tree-queries.md). Input is a PDF or an
# exported .xml tree; exporting once avoids re-extracting content per query.
# Output defaults to the box diagram; --dump-tree=roles|plain|xml picks another
# (xml exports the matches for further queries).
./pdf-autoa11y --dump-tree=xml input.pdf > input.tree.xml
./pdf-autoa11y --query-tree="//Art[@id='4291']//L[LI/LBody/H3]" input.tree.xml
./pdf-autoa11y --query-tree="//L" --dump-tree=roles input.tree.xml
```

## Architecture

### Package Structure

```
net.boyechko.pdf.autoa11y/
├── checks/          # Check implementations (DefaultLanguageCheck, MistaggedArtifactCheck, etc.)
├── core/            # ProcessingService orchestration, ProcessingListener, ProcessingDefaults
├── document/        # Utilities for extracting data from PDF (Content, DocContext, PdfCustodian, StructTree, etc.)
├── fixes/           # Isue fixes (NeedlessNestingFix, BadlyMappedLigatureFix, etc.)
├── issue/           # Issue, IssueFix, IssueLoc, IssueType, IssueSev, IssueList
├── ui/              # UI entry points (Cli, Gui) and shared reporting (LoggingListener, FormattedListener)
├── validation/      # RuleEngine, Rule interface, PatternMatcher
```

### Package Dependencies

UI sits on top and may depend on any package. Core depends on checks,
validation, issue, and document. Checks depend on validation (the `Check` and
`StructTreeCheck` bases), fixes, issue, and document. Fixes depend on issue and
document; validation depends on issue and document; issue and tools depend only
on document. `document` is the shared bottom layer: a type needed by checks,
fixes, and issue alike belongs there. IssueFix lives in `issue/` to prevent
circular dependencies since Issue references IssueFix.

## Code Style

- Google Java Format with AOSP style
- Java 21 features: sealed interfaces, pattern matching
- All output should go through LoggingListener or FormattedListener
- Write one-line Javadoc comments for methods if not obvious from name
- Wrap committed markdown/plain text files (README.md, CONTRIBUTING.md, etc.) at 80 characters
- Prefer coding approach championed by Agile, Clean Code, Martin Fowler, Robert Martin, Kent Beck
- Organize source code following "newspaper metaphor"
- Suggest design patterns from GoF 1995 if applicable
- Before adding a new helper method, grep the target class for existing
  methods with an overlapping name or purpose (`get*`, `*Of`, `find*`, etc.)
  and either extend one or state why a new one is warranted (e.g. a
  genuinely different type contract)

## Tests

1. Write tests before implementation (following Test-Driven Development)
2. Don't write brittle tests asserting specific error message text
3. Names of test methods should be descriptive of what they test
   (e.g. `blankDocumentIsNotImageOnly` in ImageOnlyDocumentCheckTest.java)

To pull a page range out of a PDF into a new tagged PDF, use
`tools/extract-pages.sh SOURCE_PDF PAGE_RANGE [OUTPUT_PDF]`.

To cut a goal-driven fixture out of a working PDF, use
`tools/extract-fixture.sh SOURCE_PDF PAGE_RANGE CHECK [BASE]`. It extracts the
page range into `src/test/resources/`, refuses to continue unless the named
check actually fires on the extract, then remediates and writes the matching
`.goal.txt`. Cut from the *pre-run* archive of a document,
not from an already remediated copy. Lines starting with `#` in a goal file are
comments (e.g. noting that the goal is only partly correct); the test ignores
them and `tools/patch-goal-files.py` keeps them.

When a change alters only how the tree is rendered, re-sync the existing goal
files instead of regenerating them: run the GoalDriven suite, then
`tools/patch-goal-files.py` (dry run) and `--apply` to write. It refuses any
hunk that adds or removes lines, since that means the remediation itself
changed.

## Key Resources

- Tag schema: `src/main/resources/tagschema-PDF-UA1.yaml`
- Development scripts that are not part of the build: `tools/` directory.
  Run its Java tools with `tools/run NAME [ARGS...]`; they must import only
  iText and other dependencies, never `net.boyechko.*`
- iText 9.5.0 kernel sources: `.itext-sources/` (gitignored, read with
  the `Read` tool — no Bash needed)

# Adding New Rules/Fixes

1. Ensure fixes are idempotent

## Changelog Discipline

When a change is user-visible, contributor-visible, or affects documented
behavior, consider whether `CHANGELOG.md` should be updated.

Examples that usually warrant a changelog entry:
- new checks, fixes, CLI options, reports, or workflows
- behavior changes that affect output, remediation, validation, or defaults
- bug fixes with user-visible impact
- dependency upgrades with meaningful behavioral or compatibility impact

Changelog entries should follow Keep a Changelog style:
- prefer high-level, user-facing summaries
- group entries under `Added`, `Changed`, `Fixed`, or `Removed`
- avoid raw commit-log wording and internal refactor details unless they are
  externally relevant

Before wrapping up substantial work, explicitly state either:
- that `CHANGELOG.md` was updated
- or why no changelog entry is needed

## Commit Messages

Commit message summary should not exceed 62 characters and use Conventional
Commits format. Commit message body should be wrapped at 72 characters.

## Releasing

See `docs/releasing.md` for the release workflow. In brief: the version lives
only in the `CHANGELOG.md` header and an annotated git tag (`pom.xml` stays at
`1.0-SNAPSHOT`); a release is a changelog roll plus a `vX.Y.Z` tag dated to the
release date.
