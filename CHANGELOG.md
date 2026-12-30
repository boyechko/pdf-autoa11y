# Changelog

All notable changes to this project will be documented in this file.

The format is based on Keep a Changelog, and this project follows [Semantic
Versioning](https://semver.org/).

## Unreleased

### Added
- New `LanguageChangeCheck` reports, for manual review, each structure
  element whose `/Lang` names a different language than the document
  default language (region is ignored, so `zh` matches `zh-CN`).
- `IrregularTocCheck` now also warns when a TOC already in `TOCI` form has
  several entries fused into one `TOCI`, judged by a line that stops short
  of the margin with room for the next line's first word. Warning only; no
  automatic fix.
- `!ADD_CHILD` and `!ADD_PARENT` templates can now be written as Emmet
  abbreviations, so nesting needs no closing brackets: `Reference>Link>P`,
  or `LI*3>LBody{$}` for one list item per kid. Bracket notation still
  works. See `docs/scribbled-instructions.md`.
- New `--dump-alt-text` and `--apply-alt-text <file>` options: dump every
  `Figure` to a YAML file keyed by object number, write the alt text there,
  and apply it back. `artifact: true` marks a decorative figure for removal on
  the next run. See `docs/alt-text.md`.
- Sidecar `skip-checks:` key leaves the named checks out of the pipeline.
  Unlike `checks:`, it doesn't pin the pipeline, so checks added to the
  defaults later still run. Combined with `checks:`, it drops the named
  checks from that list.
- New `!SET_ACTUAL_TEXT <text>` scribbled instruction sets an element's
  `/ActualText`, with `\uXXXX` escapes for non-ASCII characters, e.g.
  `\u2212` so a grade like `C-` reads as "C minus".
- `--scope` now applies to `--dump-tree` and `--query-tree`: they print only
  that subtree and read content from just its pages, so refreshing one
  section of a long document is quick. Works on `.xml` exports too.
- New `tools/run` launcher for the Java tools in `tools/`, e.g.
  `tools/run SplitOffLbl --page=235 --mcid=27 in.pdf`. It needs no prior
  build and keeps the project's own classes off the classpath, so tools stay
  standalone.
- New `tools/SplitOffLbl.java`: splits a leading or trailing `*` footnote
  marker off a marked-content block into its own `Lbl`, cutting inside the
  text run where Acrobat can't. The `Lbl` is wrapped in a `P`, ready to retag
  as a `Reference` or `Note`. Edits the PDF in place unless given an output
  path, so repeated runs split several blocks.
- New optional `UnmarkedListItemCheck`: finds content mistagged as list items,
  such as headings and paragraphs, by marking each item the page sets without
  a bullet or number `__!BREAK_OUT`; items with a `Lbl` are left alone. Every
  list is stamped with its item and marker counts (e.g. `__:items 4,
  markers 1`).
- List scribbles now lead with the list's object number (e.g. `__:65848 //
  items 4, markers 1`), so a list spotted in Acrobat's Tags pane can be found
  in a dumped tree. A stale leading number is replaced.
- New `UnscopedTableHeaderCheck`: reports `TH` cells without a `Scope`
  attribute, and scopes them by position when the layout is unambiguous: a
  header row as `Column`, a header column below it as `Row`. A table it can't
  scope is stamped with its object number and a finding (e.g. `__:17928 //
  ?unscoped headers`), and each of its rows with their cell roles (e.g.
  `__:cells TH,TDx3`), so both show in Acrobat's Tags pane.
- `--annotate-tree` can retag elements: change an element's role in the
  tree file (e.g. `TH #18211` to `TD #18211`) and it scribbles
  `__!SET_ROLE TD` for `ScribbledInstructionCheck` to carry out, instead of
  rejecting the line.
- New `FusedParagraphCheck`: splits a `P` that holds several paragraphs set
  with no indent or blank line between them, detected by a line that stops
  short even though the next line's first word would have fit. Each paragraph
  gets its own `P`, stamped `__:SPLIT paragraphs`; an inline `Link` or `Span`
  moves whole into the paragraph holding it.
- New `FragmentedParagraphCheck`: merges consecutive `P` tags that are one
  paragraph broken at a page break or layout line, such as a sentence whose
  tail landed in a `P` of its own, so a screen reader reads it as one
  paragraph. A tail opening with a capital, such as a proper noun, is caught
  when the line before it had no room for its first word. Merged tags are
  stamped `__:MERGE paragraphs`.
- `--dump-tree=xml` exports a machine-readable structure tree with full text,
  element metadata, and ordered content references.
- `--query-tree` selects structure subtrees using XPath, from either a PDF
  or an exported XML tree, and prints each match in context.
- New `!HOIST` scribbled instruction: lifts an element out of the chain of
  single-kid wrappers above it, so it takes the outermost wrapper's place.
- `!SPLIT_LINES` item sizes accept an `NxK` shorthand for K consecutive
  N-line items, so `1,1,2,1x5` stands for `1,1,2,1,1,1,1,1`.
- New `!BREAK_OUT` scribbled instruction: takes a stray item out of its list,
  moving its content up beside the list and splitting the list around it, so
  a list that swallowed the headings and prose after it can be taken apart.
- `MistaggedListCheck` now reads each bulleted list's outline from the
  placement of its bullet glyphs and reports lists whose tagging disagrees
  with it: lumped or loose items, one list split across several, or a sublist
  outside its parent item. Such lists are rebuilt from the outline, keeping
  any headings or prose mistagged into them in reading order.

### Changed
- `UnmarkedLinkCheck` is renamed `UnmarkedAnnotationCheck` and now also tags
  sticky notes and other markup annotations, each as an `Annot` in its own
  `P` beside the nearest element on the page. Hidden annotations are skipped.
  Update any `checks:`/`skip-checks:` lists or flags that name the old check.
- `UnmarkedAnnotationCheck` keeps a link in manual review when its new `Link` tag
  lands directly under a grouping element such as `Document` or `Div`.
- `SchemaValidationCheck` now reports a `Link` directly under `Div` or
  `Part`, as it already did under `Sect` and `Art`. Wrap such links in a `P`.
- `MistaggedArtifactCheck` is split in two. `TaggedDecorationCheck` (still a
  default) artifacts space-only spacers and small graphics. The new optional
  `BoilerplateTextCheck` only marks text matching its patterns `!ARTIFACT` for
  review. Sidecar files must rename the `MistaggedArtifactCheck:` key to
  `BoilerplateTextCheck:`.
- `LanguageSetCheck` is renamed `DefaultLanguageCheck`, and it no longer
  sets a missing document default language to `en-US`; it warns that the
  language is missing, or names it so it can be confirmed. Update any
  `checks:`/`skip-checks:` lists or flags that name the old check.
- `PdfUaConformanceCheck` now only warns about an unverified PDF/UA
  conformance claim; it no longer strips the claim from the metadata.
- `!SPLIT_LINES` takes an optional chain naming the structure each line
  gets: `!SPLIT_LINES P` makes sibling `P`s, `!SPLIT_LINES LI>LBody>P`
  builds a list item per line under the scribbled `L`. Without a chain it
  now only splits the content, one MCR per line, instead of building a list.
- `MistaggedHeadingCheck` is replaced by two checks. `SkippedHeadingLevelCheck`
  runs by default and finds headings that skip a level, judging by tags
  alone, and marks them and the headings that depend on them to move up.
  `HeadingSizedTextCheck` is optional and proposes headings for
  paragraphs set larger than body text. Existing headings are no longer
  re-leveled by font size.
- `MistaggedListCheck` now reports each mistagged list once, as
  `LIST_MISTAGGED` located at its first mistagged item, instead of also
  reporting its lumped and loose items separately. A list whose items can be
  fixed but which cannot be rebuilt as a whole stays in manual review, marked
  `partial`; terminal output, the `--report` file and the remediation log say
  what was repaired.
- `MistaggedListCheck` warnings now count items by a small set of terms,
  e.g. "List with 2 loose items; 1 mis-nested item", defined in
  `docs/checks-and-fixes.md`. Redundant debug messages from the check have
  been removed.
- `InvalidLinkUriCheck` now repairs URIs whose only fault is an unencoded
  character, such as a space, by percent-encoding it (`%20`). Only URIs that
  stay invalid after encoding are scribbled for manual review.
- CLI flags now adjust a sidecar `checks:` list instead of being ignored:
  `--skip-checks` removes from it, `--include-checks` appends to it, and
  `--only-checks` replaces it (along with sidecar `skip-checks:`). A one-off
  run no longer requires editing the sidecar.
- `!MERGE` now reaches into a preceding sibling of a different role for the
  closest element of the same role, so a paragraph's tail stranded after a
  list rejoins the `P` in the list's last item instead of being refused.
- `--only-checks` now runs the named checks in the order given, rather than
  in the default pipeline order, so e.g. `ScribbledInstruction` can be run
  ahead of a check that should see its result.
- `--annotate-tree` warns and skips a quoted value that does not begin with
  `__`, instead of writing it to `/T` as a plain title.
- `--dump-roles` is replaced by `--dump-tree=roles`, so every tree format,
  including roles-only, is chosen the same way and works with `--query-tree`.
  Conflicting `--dump-tree` formats and unknown options are now rejected.
- `EmptyLinkTagCheck` also reunites a Link holding only its annotation with
  a Link elsewhere on the page holding only its text, as when a tagger
  dumps link annotations at the end of a section.
- `!SPLIT_LINES` always builds its new list where the scribbled element is,
  instead of joining an enclosing list: a scribbled `P` is replaced by the
  list, and an element holding marked content directly (e.g. an `LBody`)
  receives the list inside it.
- Remediation logs now append one JSON record per run, nesting each check's
  detected issues with their outcomes (resolved, skipped, failed, or
  unresolved) in place of separate `run` and `fix` records. Fields use
  descriptive names such as `input`, `object`, and `page` instead of
  abbreviations; see `docs/remediation-log.md`.

### Fixed
- `BadlyMarkedContentCheck` and the line splits now work on pages whose
  content PDFMaker cut into several streams mid-operation. These pages used
  to be skipped. A split on such a page merges its streams into one.
- `!SPLIT_LINES` and the other line splits no longer refuse content that
  Word's PDFMaker wrapped in an extra, unnumbered marked-content block
  before Acrobat tagged it; the empty wrapper is dropped as part of the
  split.
- Issues whose fix failed now say why in the manual-review list, e.g. a
  `!SPLIT_LINES` that found too few lines to split.
- `IrregularTocCheck` no longer nests a `P` inside each entry's `P` when the
  TOC was tagged as bare paragraphs; the entry's content goes straight into
  the `TOCI`'s single `P`. Empty leftover elements in the TOC no longer
  join the entries on either side of them into one.
- An `OK` scribble now shields its element from every fix. Checks that
  inspect an element's kids could still merge, move or remove a verified
  kid, e.g. merging a verified paragraph with its neighbor; such fixes are
  now dropped, and the issue is not reported.
- `InvalidLinkUriCheck` no longer flags `mailto:` links; it accepts them when
  the address has a plausible domain.
- `!ADD_CHILD` now rejects a template whose wrappers aren't separated by
  commas, or whose tag name contains a space, instead of quietly creating an
  element with a bogus role (e.g. `LI[]x5` made an `LI` plus an `x5`).
- An element whose page is named only on its marked-content references, not
  on the element itself, is no longer treated as having no page: checks such
  as `FigureWithTextCheck` and `MissingAltTextCheck` now examine it, and
  reports show its page number.
- Checks that read an element's text on one page, such as
  `FigureWithTextCheck` and `MistaggedArtifactCheck`, no longer miss content
  referenced through MCR dictionaries, nor read a child's text from the wrong
  page when its MCIDs repeat ones on the page being checked.
- `InconsistentParentTreeCheck` now drops ParentTree entries for structure
  elements no longer in the tree (e.g. left behind by re-tagging), which kept
  reclaiming live content after every save, and covers subtrees marked `OK`.
  Clears Acrobat preflight's "inconsistent ParentTree mapping" on such files.
- Lists built by `!SPLIT_LINES` no longer carry a `BULLETS N` scribble, which
  claimed bullets that were never there; they carry just the item count.
- Kids placed by `!REORDER_KIDS` are now marked `REORDER N` instead of
  `!REORDER N`, so the marker is no longer mistaken for an instruction of its
  own and reported as a failed fix. Old `!REORDER N` markers are reported as
  unsupported; drop the `!` to use them.
- `!SPLIT_LINES` no longer counts a marked-content fragment that continues a
  line (such as text left behind by a dissolved span) as a line of its own,
  so item sizes match the lines visible on the page.
- Checks no longer crash on structure elements stored inline rather than as
  indirect objects. Issues found on such elements are reported at their page
  instead.

## [0.6.0] - 2026-09-17

### Added
- New `--list-checks` option prints the known checks, separating those that
  run by default from the optional ones that `--include-checks` activates.
- `MistaggedListCheck` now remediates a list item that runs on across a page
  break into a block opening further items at the same indent: the continuing
  lines are folded back into the item that began them and the rest become the
  list's next items, instead of being reported for manual review. The item to
  fold into is resolved when the fix runs, so an item ahead that lumps several
  of its own is followed into the items it is split into.
- New `--scope=<objnum>` option confines structure-tree checks to the subtree
  rooted at one element, e.g. `--scope=4287` for the `Art #4287` shown by
  `--dump-tree`. Fixes follow the checks, so a scoped run changes nothing
  outside that subtree, making a long document reviewable one section at a
  time. Document-level checks still see the whole file.
- Tag schemas now support explicit `types` lists for grouping, block, inline,
  illustration, heading, list, and table classifications. Role assignments
  remain editable in YAML, with unknown type names rejected during loading.
- Every PDF the tool writes now records that it was modified: a tool-authored
  timestamp scribbled on the `Document` element, e.g.
  `__:STAMP 2026-08-21 Fri 12:01`, and a `modified using PDF-AutoA11y
  v0.5.0` note appended to the document's `/Creator` entry. This covers
  remediation as well as `--annotate-tree` and `--apply-outline`. Re-running
  replaces the previous stamp rather than adding to it, leaving other scribble
  segments and the original authoring application intact.
- Remediation runs now append to a per-document remediation log,
  `<basename>.autoa11y.log`, recording which fix changed which element and
  when. Entries are anchored on PDF object numbers, so they line up with
  `--dump-tree` output. The log accumulates across runs; `--no-log` skips it.
  See `docs/remediation-log.md`.
- New `AdjacentListsCheck`: merges every run of adjacent sibling lists into
  its first list, including lists produced by earlier automatic fixes or
  scribbled instructions. Lists no longer have to be discovered as part of a
  bullet run to qualify for merging.

### Changed
- An unrecognized check name passed to `--only-checks`, `--skip-checks`, or
  `--include-checks` now aborts the run with an error pointing at
  `--list-checks`, instead of being silently ignored.
- `--only-checks`, `--skip-checks`, and `--include-checks` now accept check
  names with the trailing `Check` omitted, so `--only-checks=MistaggedList`
  selects `MistaggedListCheck`. Full class names still work.
- Replaced the `!UNWRAP_LIST` scribble instruction with a general `!FLATTEN`,
  which hoists every leaf element in the scribbled element's subtree to become
  an immediate child of it and drops the emptied intermediates. Undoing a
  false-positive list conversion now means scribbling `!FLATTEN` on the list's
  parent. It knows no roles, so it will take apart a genuine list as readily as
  a spurious one; only an intermediate mixing marked content with nested
  elements is refused.
- Splitting a marked-content block no longer refuses when one of the resulting
  items has its lines set in separate text objects. Each text object opens and
  closes its own marked content, so such an item is now given a block in each
  and owns a marked-content reference per block. This unblocks lumped listings
  that previously had to be split by hand.
- `MistaggedListCheck` now reads bullets one text line at a time throughout,
  instead of also matching them against whole elements. A paragraph that ends
  with the first item of a list has that item carved out of it and the prose
  left where it stands. Lumping the tool cannot split safely is reported for
  review.
- List fixes now scribble the bullet count they acted on, e.g. `BULLETS 5`, in
  place of a name for the internal pass that ran, so a list's `/T` reads as the
  evidence beside the item count it produced.
- An executed scribbled instruction now leaves a receipt naming what it did
  rather than a bare `INST OK`: `!SET_ROLE H2` leaves `INST SET_ROLE P -> H2`,
  `!MERGE` leaves `INST MERGE absorbed 2`, and a reordered child leaves
  `INST REORDER 3 -> 1` in place of the old `MOVE` segment. `OK` no longer
  appears in tool output at all, leaving it to the user's verification mark.
- `pom.xml` now carries the released version instead of `1.0-SNAPSHOT`, so a
  build made without git can still name its release. The git tag remains
  authoritative; see `docs/releasing.md` for the bump step.
- Tool-authored scribble segments now all open with an upper-case tag naming
  what wrote them. A list records what each fix did in its own segment and
  keeps the item count in a `LIST` segment of its own, so a list touched by
  several fixes reads as a short history rather than remembering only the last
  one. Segments naming an action now lead with the verb throughout: the former
  `LINKS MERGED` and `CONTENT SPLIT` scribbles are now `MERGE links` and
  `SPLIT content`. See `docs/checks-and-fixes.md`.

### Removed
- Indentation-only and link-only list detection. `MistaggedListCheck` now
  reports bulleted content only: a run of paragraphs was previously called a
  list on the strength of a shared indent, or of holding nothing but links,
  which led to false positives.

### Fixed
- `StructTreeOrderCheck` now reads reading order off the page geometry instead
  of MCID order, so it no longer moves correctly placed elements out of place.
  Splitting fixes mint new MCIDs at the end of a page's numbering, which left
  anything the tool had already split looking like it belonged at the foot of
  its page. The check also declines to judge a parent whose children include
  content it cannot locate, such as a paragraph holding only a link
  annotation, rather than guessing at its position. A table row's cells are
  ordered left to right instead of down the page, since cells in one row are
  staggered vertically; siblings that share a vertical band outside a `TR`,
  such as a column layout, are still ordered down the page. See
  `docs/checks-and-fixes.md`.
- Tool-written scribble segments are now consistently marked tool-authored.
  The merge and reorder receipts, `SchemaValidationCheck` findings, and
  `InvalidLinkUriCheck` findings were written as if by hand, so
  `StaleScribbleCheck` in `TOOL_AUTHORED` scope left them behind.
- A list touched by more than one automatic fix no longer keeps a stale item
  count in its `/T` scribble. The count segment is now recognized and replaced
  whichever fix stamped it, instead of accumulating one segment per fix.

## [0.5.0] - 2026-08-20

### Added
- `MistaggedListCheck` now reconciles an element that begins in the middle of
  a list item with the element that began it: the opening lines fold back into
  that item and the deeper-bulleted lines that follow become its sublist. When
  a list is already tagged after the element, the rebuilt item opens that list
  instead of starting a second one beside it. The element that opened the item
  is no longer wrapped alone as a one-item list, which the bullet-run pass did
  whenever an item ran on past its own tag.
- `MistaggedListCheck` now takes a bullet census of every content element,
  reading the page a line at a time: each bullet glyph promises a list item,
  so an element whose lines cover several bullets has lumped that many items
  into one tag — whether or not it already sits in a list, and invisibly to
  any check comparing whole elements. The spacing between bullets gives each
  item's line count, so wrapped items survive the split intact. An element
  whose opening lines finish the previous item is reported for review rather
  than split.
- New `-V` and `--version` CLI flags that display the release version, Git
  commit hash, and AGPLv3+ license banner derived automatically at build time
  from Git tags.
- New `!MERGE` scribbled instruction: folds an element's kids into the preceding
  sibling element with the same mapped role. Marking a run of elements collapses
  them all leftward, and content moving across a page break keeps its own page.
- New `tools/` directory for development scripts that support the repo
  without being part of the build. `extract-pages.sh` cuts a page range out
  of a PDF into a new tagged PDF; `extract-fixture.sh` builds on it to cut a
  goal-driven test fixture, verifying the named check still fires before
  writing the fixture and its goal file; `patch-goal-files.py` re-syncs
  existing goal files after a change that alters only how the tree is
  rendered.
- New `IrregularTocCheck`: rebuilds a `TOC` whose entries were never nested
  into a TOCI hierarchy — whether emitted as flat paragraphs or wrapped as a
  list by an earlier pass. Entries are recovered by grouping content into
  visual lines, and nesting depth comes from left-edge indentation, so TOCs
  whose entries carry no links are handled the same way. A line that wraps is
  folded back into the entry it continues.
- `StaleScribbleCheck` now takes a `scope` setting in the sidecar config.
  The default, `ALL`, clears every scribble as before; `TOOL_AUTHORED`
  clears only the tool's own scribbles, so hand-written notes and pending
  instructions survive mid-workflow runs.
- New `BadlySplitLinkCheck`: merges consecutive `Link` tags that are one
  hyperlink the authoring tool split across lines into a single `Link`, so a
  screen reader announces one link instead of repeating the same destination.
  Both link annotations are kept, the merged tag's OBJRs are grouped ahead of
  its content as the Tagged PDF Best Practice Guide recommends, and the
  surviving tag is stamped `__:LINKS MERGED`.

### Changed
- `--dump-tree` now shows a table cell's `/Scope` attribute after its role and
  object number (e.g. `TH #18675 /Scope /Column`), read from the `/Table`-owned
  dictionary in the element's `/A`. Header cells missing a scope stand out by
  having no such marker.
- Truncated text excerpts in issue descriptions, reports, and tree diagrams now
  append the count of omitted characters after the ellipsis (e.g. `…+50`).
- `--dump-tree` now shows a plain `/T` title as `/T "Chapter 1"`, distinct
  from a scribble's `"__..."`. Annotating such a line still requires the quoted
  scribble to follow the object number, so a title survives a dump-and-apply
  round trip untouched.
- `MistaggedHeadingCheck` no longer gives up when a heading's font size ranks
  it deeper than the outline has room for. If a heading already stands above
  it, the element is retagged at the level the outline expects and the smaller
  sizes in the same article shift with it, so its subordinate headings are
  retagged too instead of being flagged one by one. Only a heading with
  nothing above it — where the article would have to open at a subordinate
  level — is still left alone for manual review.

### Fixed
- A plain `/T` title such as `Chapter 1` is no longer mistaken for a scribble.
  Previously any `/T` counted, so hand-authored titles were reported as stale
  scribbles and cleared, and `--dump-tree` displayed them with a scribble
  prefix they never had.
- `--dump-tree` now shows each marked-content reference's own text. Previously
  every MCR line under an element repeated that element's entire text, so a
  paragraph or link split across several MCRs looked like it held the same
  text two or three times over.
- `MistaggedListCheck` no longer turns a link-only paragraph into a list when
  every link in it targets the same destination. Such paragraphs are a single
  link that the authoring tool split across two tags, not list items, and
  converting them produced phantom two-item lists in tables of contents.


## [0.5.0] - 2026-07-30

### Added
- New `BadlyMarkedContentCheck`: flags a paragraph or heading whose single
  marked-content block lumps together lines of different font sizes, such as a
  heading run into its subtitle, and splits it into one same-role element per
  size run. Splits happen only where the text baseline drops to a new line, so
  a wrapped line stays together and a same-size inline change (e.g. a bolded
  word or lead-in label) is never split off. Only paragraphs and headings are
  eligible; table cells and list items are left alone. Every element the
  split produces is stamped with a `CONTENT SPLIT` scribble so the split is
  visible when reviewing the tree.
- New `!UNWRAP_LIST` scribble instruction: undoes a false-positive list
  conversion by hoisting the elements wrapped in each `LI > LBody` back to
  the list's original position and removing the wrappers. Refuses lists
  with `Lbl` bullets or direct marked content, which are likely genuine.
- New `!SPLIT_LINES [spec]` scribble instruction: splits marked-content
  blocks that lump several one-line list items into individual
  `LI > LBody > P` items, rewriting the content stream so each line gets its
  own MCID. Handles elements holding several MCRs, even spanning pages;
  joins an enclosing list or wraps a bare paragraph in a new one. The optional spec is an expected
  line count that makes the fix refuse when the actual count differs, or
  per-item line counts (e.g. `1,1,2`) that group wrapped lines into
  multi-line items.

### Changed
- `--dump-tree` now shows a text excerpt for every element with marked
  content, not just links and headings; excerpts other than those are
  clipped. Text excerpts in issue messages and the structure table now clip
  to a uniform width.
- Consolidated `ListlikeParagraphsCheck`, `MistaggedBulletedListCheck`, and
  `ParagraphOfLinksCheck` into a single `MistaggedListCheck` covering all
  three kinds of evidence (bullet glyphs, indentation, link-only
  paragraphs). Sidecar configs referencing the old check names must be updated.

### Fixed
- Fixed `!SPLIT_LINES` producing unbalanced content-stream operators
  (Acrobat preflight: "Unbalanced operators at end of content stream") when a
  block's `BDC` opens outside the text objects it marks. The splice now
  relocates marked-content boundaries inside each `BT`/`ET` pair, and refuses
  shapes it cannot rewrite legally.
- `--annotate-tree` no longer clears (and miscounts as "cleared") empty `/T`
  keys that render as nothing in the dump. Feeding an unchanged dump back is
  now a true no-op instead of silently stripping invisible keys.
- Fixed `MistaggedListCheck`'s bullet-alignment fix corrupting the page
  ParentTree: when it wrapped bare text runs into a list, the moved marked
  content was not re-registered, so the reverse index kept pointing at the old
  parent. Affected content became invisible to page extraction and was flagged
  by Acrobat preflight as "inconsistent ParentTree mapping". Moved marked
  content is now re-registered under its new element.
- Fixed `MistaggedBulletedListCheck` misdetecting lists in Articles that span
  multiple pages. Elements are now judged against their own page, runs may
  continue across page breaks, and rebuilt lists keep reading order. Paragraphs
  fully drained of list items are removed, and items recovered from a split list
  rejoin the adjacent rebuilt list.
- Fixed `MistaggedBulletedListCheck` corrupting the structure tree when bulleted
  paragraphs sat inside an `Art` container. Bullet-aligned kids are now located
  by object identity rather than by position, so earlier fixes can no longer
  redirect them.

### Added
- Added `InconsistentParentTreeCheck`, which detects and repairs marked content
  that is present in the structure tree but missing from (or mismatched in) the
  page ParentTree — the reverse index that page extraction and Acrobat rely on.
  Runs by default and re-registers the affected references so the ParentTree is
  rewritten consistently, fixing files corrupted by earlier tooling.
- Lists created or reshaped by `MistaggedListCheck`'s fixes now carry a tool
  scribble noting their direct item count (e.g. `__:5 items`), so rebuilt lists
  can be sanity-checked at a glance.
- `MistaggedBulletedListCheck` now recognizes sublists: a bullet run indented
  relative to the list immediately before it is nested inside that list's last
  item rather than wrapped as a sibling list, and a list split in two around
  such a sublist is merged back into one.
- `MistaggedBulletedListCheck` now recognizes hollow (stroke-only) bullet
  circles in addition to filled ones, so indented sub-level list items marked
  with hollow bullets are detected and wrapped as lists.
- Added the `OK` scribble mark for elements reviewed to be correct: a
  user-authored `OK` scribble segment (e.g. `__OK`) shields the element and its
  entire subtree from all checks and fixes.
- Added `--dump-tree=<box|plain>` CLI option for choosing the tree line style:
  box-drawing connectors (default) or plain 2-space indentation — the latter a
  stable format for goal snapshots and diffing.

## [0.4.0] - 2026-06-04

### Added
- Added `MistaggedHeadingCheck` that flags paragraphs and mis-leveled
  headings using per-Article font-size analysis and marks them for
  retagging at the appropriate heading level. Headings that would skip a
  level (e.g. H3 to H5, or a subheading before any top-level heading) are
  reported separately as improperly nested for manual review rather than
  retagged.
- Added `--dump-outline` and `--apply-outline <file>` CLI options for
  round-tripping a PDF's outline (bookmarks) through an editable text file.
  Useful for cleaning up the noisy outlines that Adobe Web Capture and
  similar HTML-to-PDF tools produce. See `docs/outline-editor.md` for the
  format and workflow.
- Added `OrphanedContentCheck` (and corresponding `OrphanedContentFix`)
  that detects MCRs and OBJRs whose page reference no longer resolves --
  typically structure-tree remnants left after pages are deleted in
  Acrobat without cleaning up the tags. The fix removes the orphan and
  cascade-prunes any ancestor that becomes empty (stopping at the
  Document element). Runs early in the structure-tree check phase so
  downstream tree-walkers see a cleaned tree.
- Added optional `ReorderWebCapturesCheck` (and corresponding
  `ReorderWebCapturesFix`) that reorders the document's pages to match a
  configured URL order from the sidecar's `ReorderWebCapturesCheck:` key
  (a YAML map whose values are URLs in desired order). For each configured
  URL, the check looks up its `/O` page list in `/Catalog /Names /URLS` and
  moves those pages to the next available position via
  `pdfDoc.movePage()`. Designed to run *before* `WrapWebCapturesCheck` while
  the structure is still flat, so iText's `movePage` doesn't split
  multi-page Articles.
- Added optional `WrapWebCapturesCheck` (and corresponding
  `WrapWebCapturesFix`) that wraps each Adobe Web Capture URL's pages in an
  `<Art>` (Article) structure element, giving assistive-technology users
  landmark navigation across captured pages.
- Added optional `InlineDestinationsCheck` that replaces named-destination
  references in annotations, outlines, and `/OpenAction` with explicit fit-page
  destinations. Orphan references (names not in `/Dests`) are left alone with a
  debug log entry.
- Added `--list-destinations` CLI option that prints the PDF's named
  destinations (`/Catalog /Names /Dests` tree), one row per destination,
  sorted by target page.
- `--dump-tree` also appends text MCR content inside Link and H1-H6 elements.
- `--dump-tree` now appends Link annotation destinations after each `<link #N>`
  OBJR label: `/URI (https://...)` for URI actions, `/GoTo pN` for explicit
  page-reference destinations resolved to a page number, and `/GoTo Name` for
  named destinations (left unresolved). Only Link annotations are extracted;
  widgets and other annotation subtypes render as before. For web-captured
  PDFs, the link's `/PA` "previously associated URI" (the original URL before
  Web Capture rewrote the action to an internal `/GoTo`) is also appended,
  e.g. `<link #N> /GoTo p152 /URI (https://www.uwb.edu/)`.
- Added `--sidecar <file>` CLI option to explicitly specify a sidecar config
  file, overriding the auto-discovered `<basename>.autoa11y.yaml`.
- `InvalidLinkUriCheck` flags `Link` elements whose `/A /URI` action is not a
  plausible http(s) web address (non-http scheme, non-letter or overly short
  TLD, malformed syntax, etc.). Links that use an internal `/Dest` or a
  non-URI action (e.g., GoTo) are out of scope and are not flagged. Writes a
  `LINK_URI` scribble on each offending element so reviewers can inspect
  offenders via `--dump-tree` and replace the scribble with an instruction
  (e.g., `!UNLINK`).
- `!UNLINK` scribbled-instruction unwraps a `Link` element: promotes its
  non-`OBJR` kids to the parent at the Link's original position, removes the
  Link struct element, and deletes the associated Link annotation from the
  page's `/Annots` array. Intended workflow: `InvalidLinkUriCheck` writes
  `LINK_URI` scribbles on spurious Links; reviewers rewrite them to `!UNLINK`;
  the next run applies them. Bare-int MCRs promoted into a parent that lacks
  `/Pg` are kept resolvable by copying the Link's effective `/Pg` onto the
  parent.
- Added `--annotate-tree=<file>` CLI option that reads an edited
  `--dump-tree` output file and writes the quoted scribbles back to the
  matching elements' `/T` keys (matched by role + object number). Lines
  without a quoted scribble clear `/T` on the referenced element; role
  mismatches and unknown object numbers warn and skip. Enables bulk
  scribble edits via regex substitution in a text editor, e.g.,
  `:%s/H3 \(.*\)/H3 \1 "__!SET_ROLE H4"/` to rewrite every `H3`.
- `!ADD_CHILDREN` now accepts index and range references to redistribute
  existing kids into new wrappers. Syntax: `Tag[N]` (single kid, 1-based),
  `Tag[N..M]` (inclusive range), `Tag[N..]` (from N to last). Example:
  `!ADD_CHILDREN Lbl[1], LBody[2..]` on an `LI` with several MCRs produces
  `LI[Lbl[MCR1], LBody[MCR2..N]]`. New empty wrappers can be mixed in,
  e.g., `Lbl[1], Note[], LBody[2..]`. Ranges may appear at any nesting
  depth (e.g., `LI[LBody[1]], LI[LBody[2]]` on an `L`) and must appear
  in ascending order, covering every existing kid exactly once.
- `!ADD_PARENT` (and new alias `!ADD_PARENTS`) now accepts a nested chain
  expression to create multiple wrapping levels at once, e.g.,
  `!ADD_PARENTS Reference[Link[P[]]]` wraps the element in
  `Reference > Link > P`. Previously only the outermost tag was created and
  any inner structure in the expression was silently discarded. Branching
  (more than one child at a level) is rejected.

### Changed
- Scribble (`/T`) notes now use a small authored grammar: a leading `:`
  marks a scribble as tool-written (vs. user-written), `:!` is a directive
  the tool auto-runs on the next pass, and `:?` is an informational finding
  that is never executed. Segments are separated by ` // ` instead of `; `,
  so notes may contain semicolons and parentheticals freely.
- Sidecar config now uses a single ordered `checks:` list instead of the three
  separate `skip-checks:`, `only-checks:`, and `include-checks:` keys. The
  listed checks run in the given order, fully specifying the pipeline. Per-
  check parameters are supplied via top-level keys whose name matches the
  check's class (e.g. `MistaggedArtifactCheck:` for artifact patterns,
  `ReplaceRoleMapCheck:` for role-map replacements). The legacy `role-map:`
  and `artifact-patterns:` directives are no longer recognized; their behavior
  is now expressed by listing the corresponding check (`ClearRoleMapCheck`,
  `ReplaceRoleMapCheck`, `MistaggedArtifactCheck`) in `checks:` together with
  any side-key configuration. All removed keys (`skip-checks`, `only-checks`,
  `include-checks`, `role-map`, `artifact-patterns`) are ignored at load with
  a warning. The CLI flags `--skip-checks`, `--only-checks`, and
  `--include-checks` are unchanged but only apply when no sidecar `checks:`
  list is present.
- Schema and instruction checks now clear their prior scribbles in a tree-wide
  pre-pass and persist side-effect-only changes to the output PDF via a new
  dirty-tracking flag.
- Scribbled-instruction success breadcrumb changed from __OK to __INST OK.
- `MistaggedArtifactFix` now prunes empty structure elements left behind
  after artifacting MCRs, cascading upward through newly-empty ancestors.
  Previously this cleanup relied on `EmptyElementCheck` running afterward;
  the fix is now self-contained and works correctly even when that check
  is skipped.

### Fixed
- Passing the same path for input and output now works (e.g.
  `pdf-autoa11y --annotate-tree=foo.tree.txt foo.pdf foo.pdf`). Output is
  staged in a sibling `.autoa11y-tmp` file and atomically renamed into place,
  so the input is no longer truncated underneath iText's memory-mapped reader
  (which previously crashed with `InternalError: a fault occurred in an
  unsafe memory access operation`). Applies to remediation, `--annotate-tree`,
  and `--apply-outline`.
- `--dump-tree` no longer crashes on PDFs with MCRs that have no page
  reference (e.g. after pages were deleted in Acrobat). Orphaned MCRs are
  now displayed as `[orphaned mcid N]` instead of crashing with a
  `NullPointerException` inside iText's `PdfMcr.getPageObject()`.
- `!ARTIFACT` on a `Link` element that has no text MCRs (only a `PdfObjRef`
  pointing to its annotation) now correctly prunes the empty `Link` after
  removing the annotation. Previously, `MistaggedArtifactFix` left the `OBJR`
  in the structure tree and skipped pruning because the MCID map was empty,
  leaving a structurally empty `Link` element in the output.
- `--dump-tree` content-kind labels (`text`, `image`, `path`) on MCRs are now
  correct on multi-page PDFs. Previously, the per-page kind maps were merged by
  raw MCID across pages, so an MCID reused on a later page would overwrite
  earlier pages' entries and mis-label every collision.
- `--dump-tree` no longer fails on PDFs whose structure tree lacks a `Document`
  wrapper element. When the `Document` element is present the output is
  unchanged; when it is absent, the direct struct-element children of
  `StructTreeRoot` become the top lines of the dump.

## [0.3.0] - 2026-04-11

### Added
- Added `ScribbledInstructionCheck` and `ScribbledInstructionFix` to carry out
  structural instructions encoded in /T scribbles. Supports a workflow where a
  remediator annotates elements in Acrobat and the tool executes the
  instructions. Supported instructions: `!ADD_CHILD <tags>` (adds structure
  elements as children, e.g., `Reference[Lbl[]]`), `!ADD_PARENT <tag>`
  (wraps element in a new parent, e.g., `Note[]`), and `!ARTIFACT` (converts
  the element and its subtree to artifacts).
- Added `StaleScribbleCheck` to flag structure elements with workflow
  scribbles (/T values starting with `__`) left over from manual remediation
  in Acrobat. Runs last in the pipeline; no automatic fix.
- Added structure tree order check and fix (`StructTreeOrderCheck` /
  `StructTreeOrderFix`) that detects and corrects siblings out of reading order
  by sorting them based on their first marked-content appearance (page number,
  then MCID within page).
- Added detection for image-only PDFs and other fatal document-level problems so
  remediation can stop early when OCR or manual intervention is required.
- Added checks for unexpected widget annotations, missing figure alt text, and
  unverified PDF/UA conformance claims.
- Added stronger remediation for mistagged bulleted lists, including fixes for
  bullet-aligned content that should be converted into proper list structure.
- Added cleanup for empty structural elements at the end of processing.
- Added space-only leaf element detection to `MistaggedArtifactCheck`:
  elements whose only children are MCRs containing nothing but whitespace
  glyphs are now flagged as artifacts. Common in InDesign-produced PDFs.
- Added optional `MisartifactedTextCheck` to detect digit-only text inside
  artifact blocks that may have been incorrectly artifacted. Inserts a
  scribbled `Lbl` signpost (`__misartifacted`) near the neighboring structure
  element to mark where manual de-artifacting is needed. Activate via
  `--include-checks=MisartifactedTextCheck`.
- Added an accessibility report output (`-r/--report`) so processing results can
  be saved as an audit trail, with a "Resolved Breakdown" summary section.
- Added CLI options `--skip-checks` and `--only-checks` to skip or run only
  selected checks.
- Added `--include-checks` CLI option and sidecar `include-checks:` key to
  activate optional checks that don't run by default.
- Added optional check registry (`ProcessingDefaults.optionalChecks()`) so new
  opt-in checks only need a class and one registry line — no CLI changes.
- Added `ClearRoleMapCheck` optional check to remove `/RoleMap` from the
  structure tree root, activatable via `--include-checks=ClearRoleMapCheck`
  or sidecar config.
- Added `ReplaceRoleMapCheck` to replace `/RoleMap` with custom mappings
  specified in the sidecar config under the `role-map:` key.
- Added per-PDF sidecar config files (`<basename>.autoa11y.yaml`) for persistent
  check configuration, so skip/only-checks settings travel with each input file.
- Added sidecar `role-map:` key supporting both a mapping dictionary and the
  literal `clear` to remove the role map entirely.
- Added sidecar `artifact-patterns` key for specifying custom text artifact
  patterns (name-to-regex map in YAML) that replace the built-in defaults.
  Converted built-in patterns from `artifact_patterns.txt` to
  `artifact_patterns.yaml`.
- Added `--create-sidecar` CLI option to generate a template
  `<basename>.autoa11y.yaml` file with all known checks and options listed as
  commented-out examples.
- Added configurable per-input pipeline temp directories via
  `AUTOA11Y_PIPELINE_DIR` or `-Dautoa11y.pipeline.dir=...`.

### Changed
- Schema validation violations now scribble the issue onto the offending
  element's /T key (e.g., `__SCHEMA <P> not allowed under <L>`), making
  them visible in Acrobat's tags panel for manual remediation.
- `WrapBulletAlignedKidsInLBody` now builds the full L > LI > LBody > P
  structure in a single step, reusing an adjacent L element if one exists.
  Previously it created an orphaned LBody that relied on a second-pass
  schema fix to move into the correct structure.
- `--skip-checks` and `--only-checks` now apply to all checks, including
  document-level checks (previously only structure tree checks were filterable).
- `--only-checks` now selects from all known checks (default and optional),
  so `--only-checks=ClearRoleMapCheck` works without also needing
  `--include-checks`.
- Simplified `ProcessingResult` to three unified issue lists (`detectedIssues`,
  `appliedFixes`, `remainingIssues`) instead of separate document-level and
  tag-level fields.
- Accessibility report now groups all issues by type in a single section instead
  of splitting into "Document-Level" and "Structure Tree" sections.
- Improved CLI and report output to make issue locations, resolutions, and
  summaries clearer and easier to scan.
- Updated structure-tree dump output to show object-reference details more
  clearly.
- Refined paragraph-of-links detection to avoid reporting shorter sequences that
  do not meet the minimum threshold.
- Expanded mistagged-artifact detection to handle path content and individual
  marked-content references more precisely.
- Standardized the tool's terminology around "checks" in the CLI and
  documentation.
- Upgraded iText PDF from `9.3.0` to `9.5.0`.

### Fixed
- Fixed `--only-checks` ignoring sidecar check replacements (e.g.,
  `artifact-patterns`). The `only` filter was not consulting the `skip` set,
  causing both the default and sidecar-injected check to run.
- Fixed default `page-number` artifact pattern matching bare numbers like "2" or
  "15". The `Page` prefix is now required, preventing false positives on list
  labels, footnote markers, and other legitimate numeric content.
- Fixed `--dump-tree` page markers appearing after grouping elements instead of
  before them, so the output now correctly shows which page a subtree belongs to.
- Fixed fatal-issue handling so processing stops sooner and reports those
  failures more accurately.
- Fixed widget-removal remediation to also remove annotations from `/AcroForm`.
- Fixed PDF/UA metadata handling so the tool no longer adds conformance claims
  automatically.
- Fixed detailed structure-tree output to preserve `/K` order more reliably.
- Fixed output-file handling so CLI output is copied safely from temporary
  pipeline files.
- Fixed tag-schema validation for several valid structures, including inline
  elements under `LBody`, `Figure` under `Lbl`, and `Form` under `P`.
- Fixed several paragraph/list remediation edge cases, including handling for
  marked-content references inside paragraph-of-links patterns.

### Removed
- Removed `SchemaValidationFix` and all `fixes/schema/` classes (WrapInLI,
  WrapInLBody, WrapPairsOfLblPInLI, WrapPairsOfLblLBodyInLI,
  ChangePToLblInLI, ExtractLBodyToList, TreatLblFigureAsBullet).
  SchemaValidationCheck now reports violations without attempting automatic
  fixes; use scribbled instructions for manual remediation instead.

## [0.2.0] - 2026-02-17

### Added
- New structural validation architecture based on visitors and a dedicated
  structure tree walker/context.
- New remediation capabilities for common tagging issues, including unmarked
  links, empty link tags, mistagged artifacts, figure-text mismatches, and
  needless nesting.
- New list remediation features: paragraph-run and paragraph-of-links
  detection/fixes, plus page-part normalization.
- New CLI options for analysis and tree inspection output, including
  `-a/--analyze`, `--dump-tree`, and `--dump-tree-detailed`.
- New role-tree utility renderers in `StructureTree` for compact, indented,
  and detailed debug output.
- New goal-driven integration testing flow for remediation outputs.

### Changed
- Refactored `ProcessingService` and related core types for clearer
  construction, defaults, and result handling.
- Consolidated and expanded `StructureTree` utilities, including normalization
  and traversal helpers.
- Updated validation/reporting flow to improve issue descriptions and output
  readability.

### Fixed
- Stopped visitor state leakage by switching visitor construction to
  `Supplier`-based initialization.
- Fixed multiple CLI edge cases around logging, option mapping, and error
  handling.
- Adjusted tag-schema handling and related validation messages.

### Removed
- Replaced several legacy rule implementations with visitor-based equivalents
  where appropriate.

## [0.1.0] - 2025-09-16

### Added
- Initial public release.
