// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later

package net.boyechko.pdf.autoa11y.checks;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.kernel.geom.Rectangle;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.tagging.PdfMcrNumber;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.checks.MistaggedListCheck.BulletLine;
import net.boyechko.pdf.autoa11y.checks.MistaggedListCheck.Finding;
import net.boyechko.pdf.autoa11y.checks.MistaggedListCheck.MismatchedLists;
import net.boyechko.pdf.autoa11y.checks.MistaggedListCheck.MismatchedLists.OwnedLine;
import net.boyechko.pdf.autoa11y.document.Content;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.MarkedContent;
import net.boyechko.pdf.autoa11y.document.RoleMap;
import net.boyechko.pdf.autoa11y.document.StructTree;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.fixes.FoldIntoPreviousItemFix;
import net.boyechko.pdf.autoa11y.fixes.RepairListFix;
import net.boyechko.pdf.autoa11y.fixes.SplitIntoSublistFix;
import net.boyechko.pdf.autoa11y.fixes.WrapBulletedRunInList;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import net.boyechko.pdf.autoa11y.validation.StructTreeWalker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MistaggedListCheckTest extends PdfTestBase {

    /**
     * Catalog pages whose paragraphs lump many bulleted items into one tag: P #43 covers seven
     * bullets over sixteen lines, P #69 and P #72 lump nine items across two LIs of one list, and P
     * #76 opens mid-item ahead of ten hollow sub-bullets. P #75 carries a single bullet.
     */
    private static final Path LUMPED_PDF = Path.of("src/test/resources/catalog_098-102.pdf");

    /**
     * A catalog page whose Part holds four bulleted P elements in a row (#48 through #51), each one
     * link, plus P #55, two lines deep with a single bullet on the first.
     */
    private static final Path LOOSE_PDF = Path.of("src/test/resources/catalog_006.pdf");

    /**
     * Catalog pages whose L #76 is tagged as two items but sets three: P #79 opens the first item
     * on page 1, and P #82 finishes it on page 2 before running two more items at that same indent.
     */
    private static final Path CONTINUED_PDF = Path.of("src/test/resources/catalog_110-111.pdf");

    /**
     * Catalog pages whose L #63 is tagged as two items but sets four: P #66 lumps two of them on
     * page 1, and P #69 finishes the second on page 2 before opening two more at that indent.
     */
    private static final Path CONTINUED_AFTER_LUMP_PDF =
            Path.of("src/test/resources/catalog_199-200.pdf");

    /**
     * A catalog index page whose P #47 and P #10069 each open with an unbulleted lead-in sentence
     * and then lump the bulleted program links after it, four and five of them.
     */
    private static final Path LEAD_IN_PDF = Path.of("src/test/resources/catalog_009.pdf");

    /**
     * Catalog pages whose Div #47 sets its items as loose paragraphs: P #67 on page 2 lumps two
     * items, and P #68 opens with the tail of the second before lumping five more.
     */
    private static final Path CONTINUED_FROM_LOOSE_LUMP_PDF =
            Path.of("src/test/resources/catalog_370-371.pdf");

    /**
     * A catalog page whose Div #25 sets five bullets with two sublists, the first two-deep and the
     * fourth three-deep: P #26 lumps item 1 with its sublist, items 2-4 sit in L #27, the fourth
     * item's sublist is L #37 beside it rather than inside it, and item 5 is L #47 on its own. L
     * #53 after it sets four bullets as one well-formed list.
     */
    private static final Path MISMATCHED_PDF = Path.of("src/test/resources/catalog_123.pdf");

    private static MistaggedListCheck checkOf(Path pdf) throws Exception {
        MistaggedListCheck check = new MistaggedListCheck();
        try (PdfDocument pdfDoc = new PdfDocument(new PdfReader(pdf.toString()))) {
            walkWith(pdfDoc, check);
        }
        return check;
    }

    private static void walkWith(PdfDocument pdfDoc, MistaggedListCheck check) throws Exception {
        StructTreeWalker walker = new StructTreeWalker();
        walker.addVisitor(check);
        walker.walk(pdfDoc.getStructTreeRoot(), new DocContext(pdfDoc));
    }

    /** Maps object number to issue message for every issue of the given type. */
    private static Map<Integer, String> issuesByObjNum(MistaggedListCheck check, IssueType type) {
        return check.getIssues().stream()
                .filter(issue -> issue.type() == type)
                .collect(
                        Collectors.toMap(
                                issue -> issue.where().objNum(),
                                Issue::message,
                                (first, second) -> first,
                                LinkedHashMap::new));
    }

    // == Lumped items: one element covering several bullets ==============

    @ParameterizedTest
    @CsvSource({"Note, false", "Link, false", "Span, false", "Em, true", "Strong, true"})
    void lumpedItemsBelongOnlyToRolesNotClassifiedAsInline(String role, boolean reported)
            throws Exception {
        MistaggedListCheck check = new MistaggedListCheck();
        try (PdfDocument pdfDoc =
                new PdfDocument(
                        new PdfReader(LUMPED_PDF.toString()),
                        new PdfWriter(testOutputStream(role + ".pdf")))) {
            elementByObjNum(pdfDoc, 43).setRole(RoleMap.toPdfName(role));

            walkWith(pdfDoc, check);

            assertEquals(reported, findingsByObjNum(check).containsKey(43));
        }
    }

    @Test
    void paragraphOwnsLumpedItemsWrappedInAnInlineNote() throws Exception {
        MistaggedListCheck check = new MistaggedListCheck();
        try (PdfDocument pdfDoc =
                new PdfDocument(
                        new PdfReader(LUMPED_PDF.toString()), new PdfWriter(testOutputStream()))) {
            PdfStructElem paragraph = elementByObjNum(pdfDoc, 43);
            var kids = Tag.of(paragraph).kids();
            PdfStructElem note = new PdfStructElem(pdfDoc, PdfName.Note);
            paragraph.addKid(note);
            for (var kid : kids) {
                kid.moveTo(Tag.of(note));
            }

            walkWith(pdfDoc, check);

            Map<Integer, Finding> lumped = findingsByObjNum(check);
            assertTrue(lumped.containsKey(43));
            assertFalse(lumped.containsKey(Tag.of(note).objNum()));
            Finding finding =
                    check.findings().stream()
                            .filter(i -> Integer.valueOf(43).equals(i.where().objNum()))
                            .findFirst()
                            .orElseThrow();
            assertNull(finding.fix(), "Inline markup requires manual review");
        }
    }

    @Test
    void derivesItemLineCountsFromBulletSpacing() throws Exception {
        // P #43's sixteen lines carry seven bullets, so its items wrap 2, 3, 1, 3, 3, 2 and 2
        // lines — a spec no whole-element comparison could recover.
        try (PdfDocument pdfDoc =
                new PdfDocument(
                        new PdfReader(LUMPED_PDF.toString()), new PdfWriter(testOutputStream()))) {
            MistaggedListCheck check = new MistaggedListCheck();
            walkWith(pdfDoc, check);
            Finding finding =
                    check.findings().stream()
                            .filter(i -> Integer.valueOf(43).equals(i.where().objNum()))
                            .findFirst()
                            .orElseThrow();
            finding.fix().apply(new DocContext(pdfDoc));

            Tag list = Tag.of(elementByObjNum(pdfDoc, 43)).closest("L");
            DocContext after = new DocContext(pdfDoc);
            assertEquals(
                    List.of(2, 3, 1, 3, 3, 2, 2),
                    list.children().stream()
                            .filter(item -> "LI".equals(item.role()))
                            .map(item -> after.pages().lineBounds(item.elem(), 1).size())
                            .toList());
        }
    }

    @Test
    void reportsLumpedItemsInsideAWellFormedList() throws Exception {
        // P #69 and P #72 are the sole paragraphs of two LIs in one list, yet between them
        // they lump nine items; the list looks well-formed from the structure alone.
        Map<Integer, Finding> lumped = findingsByObjNum(checkOf(LUMPED_PDF));

        assertTrue(lumped.containsKey(69), "P #69 should be reported: " + lumped);
        assertTrue(lumped.containsKey(72), "P #72 should be reported: " + lumped);
    }

    @Test
    void foldsLeadingLinesIntoPreviousItemAndNestsTheRest() throws Exception {
        // P #76 opens with a line finishing the item P #75 began, then runs ten hollow
        // sub-bullets. Splitting on the bullets alone would hand that line to the wrong item.
        Finding finding =
                checkOf(LUMPED_PDF).findings().stream()
                        .filter(i -> Integer.valueOf(76).equals(i.where().objNum()))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("P #76 not reported"));

        assertTrue(finding.message().contains("10 lumped items"), finding.message());
        assertInstanceOf(SplitIntoSublistFix.class, finding.fix());
    }

    @Test
    void rebuiltItemJoinsTheListAlreadyTaggedAfterIt() throws Exception {
        // P #75's item and L #77's items share a bullet indent, so remediation must end with
        // one three-item list — the rebuilt item, then L #77's two — not two lists in a row.
        MistaggedListCheck check = new MistaggedListCheck();
        try (PdfDocument pdfDoc =
                new PdfDocument(
                        new PdfReader(LUMPED_PDF.toString()), new PdfWriter(testOutputStream()))) {
            walkWith(pdfDoc, check);
            check.getIssues().applyFixes(new DocContext(pdfDoc));

            assertEquals(
                    "L[LI[LBody[P[],P[],L[LI[LBody[P[]]],LI[LBody[P[]]],LI[LBody[P[]]],"
                            + "LI[LBody[P[]]],LI[LBody[P[]]],LI[LBody[P[]]],LI[LBody[P[]]],"
                            + "LI[LBody[P[]]],LI[LBody[P[]]],LI[LBody[P[]]]]]],"
                            + "LI[LBody[P[]]],LI[LBody[P[]]]]",
                    StructTree.toRoleTreeString(elementByObjNum(pdfDoc, 77)),
                    "one list of three items, the first carrying the ten-item sublist");
        }
    }

    @Test
    void foldsLeadingLinesIntoThePreviousItemOfTheSameList() throws Exception {
        // P #82's bullets sit at P #79's own indent, so its opening line finishes #79's item
        // and the rest open the list's next items rather than a sublist of the one it continues.
        Finding finding =
                checkOf(CONTINUED_PDF).findings().stream()
                        .filter(i -> Integer.valueOf(82).equals(i.where().objNum()))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("P #82 not reported"));

        assertTrue(finding.message().contains("2 lumped items"), finding.message());
        assertInstanceOf(FoldIntoPreviousItemFix.class, finding.fix());
    }

    @Test
    void continuedListHasOneTaggedItemPerBullet() throws Exception {
        MistaggedListCheck check = new MistaggedListCheck();
        try (PdfDocument pdfDoc =
                new PdfDocument(
                        new PdfReader(CONTINUED_PDF.toString()),
                        new PdfWriter(testOutputStream()))) {
            walkWith(pdfDoc, check);
            check.getIssues().applyFixes(new DocContext(pdfDoc));

            assertEquals(
                    "L[LI[LBody[P[]]],LI[LBody[P[]]],LI[LBody[P[]]]]",
                    StructTree.toRoleTreeString(elementByObjNum(pdfDoc, 76)),
                    "the two tagged items become the three visible items");
        }
    }

    @Test
    void foldsIntoTheItemTheLumpAheadOfItWasSplitInto() throws Exception {
        // The item P #69 continues does not exist until P #66's lump is split, and the fold must
        // land in the last of the items it becomes, not the element the lump started as.
        MistaggedListCheck check = new MistaggedListCheck();
        try (PdfDocument pdfDoc =
                new PdfDocument(
                        new PdfReader(CONTINUED_AFTER_LUMP_PDF.toString()),
                        new PdfWriter(testOutputStream()))) {
            walkWith(pdfDoc, check);
            check.getIssues().applyFixes(new DocContext(pdfDoc));

            PdfStructElem list = elementByObjNum(pdfDoc, 63);
            List<PdfStructElem> items =
                    Tag.of(list).children().stream()
                            .filter(kid -> "LI".equals(kid.role()))
                            .map(Tag::elem)
                            .toList();
            assertEquals(4, items.size(), "one item per bullet");
            String second = itemText(pdfDoc, items.get(1));
            assertTrue(second.startsWith("Competently access"), second);
            assertTrue(second.endsWith("populations."), second);
        }
    }

    @Test
    void leavesItemsLumpedAfterALeadInForReview() throws Exception {
        // The lead-in is prose, not the end of an earlier item, so there is nothing to fold it
        // into; splitting on the bullets alone would hand it to the first item.
        MistaggedListCheck check = checkOf(LEAD_IN_PDF);

        for (int objNum : List.of(47, 10069)) {
            Issue issue =
                    check.getIssues().stream()
                            .filter(i -> Integer.valueOf(objNum).equals(i.where().objNum()))
                            .findFirst()
                            .orElseThrow(() -> new AssertionError("P #" + objNum + " unreported"));
            assertNull(issue.fix(), "P #" + objNum + " should be left for review");
        }
    }

    @Test
    void leavesContinuationOfALooseLumpForReview() throws Exception {
        // The item P #68 continues is lumped into P #67, a loose paragraph outside any list, so
        // neither folding into a list's previous item nor nesting under a lone opener applies.
        // P #67's own lump can still be split, which leaves the list only partly repaired.
        RepairListFix repair =
                checkOf(CONTINUED_FROM_LOOSE_LUMP_PDF).getIssues().stream()
                        .map(Issue::fix)
                        .filter(fix -> fix instanceof RepairListFix)
                        .map(RepairListFix.class::cast)
                        .filter(fix -> touches(fix, 67))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("no repair for P #67's list"));

        assertTrue(repair.isPartial(), "the list should stay in review");
        assertTrue(
                repair.steps().stream().noneMatch(step -> touches(step, 68)),
                "P #68 should be left for review");
    }

    @Test
    void ignoresElementCoveringASingleBullet() throws Exception {
        // P #52, P #75 and P #89 are each one bulleted line: correctly one item apiece.
        Map<Integer, Finding> lumped = findingsByObjNum(checkOf(LUMPED_PDF));

        assertFalse(lumped.containsKey(52), "P #52 covers one bullet: " + lumped);
        assertFalse(lumped.containsKey(75), "P #75 covers one bullet: " + lumped);
        assertFalse(lumped.containsKey(89), "P #89 covers one bullet: " + lumped);
    }

    @Test
    void ignoresMultiLineElementWithNoBullets() throws Exception {
        // P #93's twelve lines and P #114's nine carry no bullets at all: plain prose.
        Map<Integer, Finding> lumped = findingsByObjNum(checkOf(LUMPED_PDF));

        assertFalse(lumped.containsKey(93), "P #93 has no bullets: " + lumped);
        assertFalse(lumped.containsKey(114), "P #114 has no bullets: " + lumped);
    }

    @Test
    void doesNotCountOneBulletTwiceWhenItsLineIsSetInSeveralRuns() throws Exception {
        // P #55 and P #56 each set their bulleted line in two runs of marked content, the Link
        // and the text after it. That is one line carrying one bullet, so neither lumps items.
        Map<Integer, Finding> lumped = findingsByObjNum(checkOf(LOOSE_PDF));

        assertFalse(lumped.containsKey(55), "P #55 carries one bullet: " + lumped);
        assertFalse(lumped.containsKey(56), "P #56 carries one bullet: " + lumped);
    }

    // == Loose items: several siblings each covering one bullet ==========

    @ParameterizedTest
    @ValueSource(strings = {"Div", "L", "Table"})
    void groupingListAndTableRolesDoNotBecomeLooseItems(String role) throws Exception {
        MistaggedListCheck check = new MistaggedListCheck();
        try (PdfDocument pdfDoc =
                new PdfDocument(
                        new PdfReader(LOOSE_PDF.toString()),
                        new PdfWriter(testOutputStream(role + ".pdf")))) {
            for (int objNum = 48; objNum <= 51; objNum++) {
                elementByObjNum(pdfDoc, objNum).setRole(RoleMap.toPdfName(role));
            }

            walkWith(pdfDoc, check);
            check.getIssues().applyFixes(new DocContext(pdfDoc));

            for (int objNum = 48; objNum <= 51; objNum++) {
                assertEquals(44, Tag.of(elementByObjNum(pdfDoc, objNum)).parent().objNum());
            }
        }
    }

    @Test
    void wrapsConsecutiveBulletedSiblingsInOneList() throws Exception {
        // P #48 through P #51 each carry one bullet at the same indent under Part #44, and
        // each holds the single Link that is its item's text.
        MistaggedListCheck check = new MistaggedListCheck();
        try (PdfDocument pdfDoc =
                new PdfDocument(
                        new PdfReader(LOOSE_PDF.toString()), new PdfWriter(testOutputStream()))) {
            walkWith(pdfDoc, check);
            check.getIssues().applyFixes(new DocContext(pdfDoc));

            assertEquals(
                    "L[LI[LBody[P[Link[]]]],LI[LBody[P[Link[]]]],LI[LBody[P[Link[]]]],"
                            + "LI[LBody[P[Link[]]]]]",
                    StructTree.toRoleTreeString(
                            Tag.of(elementByObjNum(pdfDoc, 48)).closest("L").elem()),
                    "the four bulleted paragraphs become one four-item list");
        }
    }

    @Test
    void doesNotWrapALoneBulletedSiblingAsAOneItemList() throws Exception {
        // P #75 carries a single bullet, so a pass counting bullets against whole elements
        // would wrap it alone. Its item runs on into P #76, which claims it, and one item is
        // not a list in any case.
        assertTrue(
                checkOf(LUMPED_PDF).findings().stream()
                        .noneMatch(finding -> finding.fix() instanceof WrapBulletedRunInList),
                "no lone bullet should become a list");
    }

    @Test
    void carvesABulletedTailOutOfAProseParagraphToOpenARun() throws Exception {
        // P #55 sets a line of prose and then the run's first item; P #56 sets the second. The
        // item is carved out of P #55, which keeps its prose, and the two become one list.
        MistaggedListCheck check = new MistaggedListCheck();
        try (PdfDocument pdfDoc =
                new PdfDocument(
                        new PdfReader(LOOSE_PDF.toString()), new PdfWriter(testOutputStream()))) {
            walkWith(pdfDoc, check);
            check.getIssues().applyFixes(new DocContext(pdfDoc));

            assertEquals(
                    "P[Link[]]",
                    StructTree.toRoleTreeString(elementByObjNum(pdfDoc, 55)),
                    "P #55 keeps the prose the carve left behind");
            assertEquals(
                    "L[LI[LBody[P[Link[]]]],LI[LBody[P[Link[]]]]]",
                    StructTree.toRoleTreeString(nextSiblingOf(pdfDoc, 55)),
                    "the carved item and P #56 become one two-item list");
        }
    }

    // == Reporting: one issue per mistagged list ========================

    @ParameterizedTest
    @ValueSource(
            strings = {
                "catalog_006.pdf",
                "catalog_009.pdf",
                "catalog_098-102.pdf",
                "catalog_110-111.pdf",
                "catalog_123.pdf",
                "catalog_199-200.pdf",
                "catalog_202.pdf",
                "catalog_370-371.pdf"
            })
    void reportsEveryProblemAsAMistaggedList(String fixture) throws Exception {
        List<Issue> issues = checkOf(Path.of("src/test/resources", fixture)).getIssues();

        assertFalse(issues.isEmpty());
        assertTrue(
                issues.stream().allMatch(i -> i.type() == IssueType.LIST_MISTAGGED),
                "only mistagged lists are reported: " + issues);
    }

    @Test
    void listRepairCarriesTheTargetedFixesForItsElements() throws Exception {
        // P #76's continuation-then-sublist is planned during traversal; the fix must reach the
        // document through the repair of the list P #76 belongs to.
        assertTrue(
                checkOf(LUMPED_PDF).getIssues().stream()
                        .map(Issue::fix)
                        .filter(fix -> fix instanceof RepairListFix)
                        .flatMap(fix -> ((RepairListFix) fix).steps().stream())
                        .anyMatch(
                                step -> step instanceof SplitIntoSublistFix && touches(step, 76)));
    }

    // == Mismatched lists: tagging that disagrees with bullet indentation =

    @Test
    void reportsListWhoseItemsAreTaggedInSeparateLists() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            pdfDoc.setTagged();
            pdfDoc.addNewPage();
            PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
            pdfDoc.getStructTreeRoot().addKid(document);
            PdfStructElem first = addItem(pdfDoc, addKid(pdfDoc, document, PdfName.L), PdfName.P);
            PdfStructElem second = addItem(pdfDoc, addKid(pdfDoc, document, PdfName.L), PdfName.P);

            List<Issue> issues =
                    MismatchedLists.find(
                            new DocContext(pdfDoc),
                            List.of(bulletLine(first, 0, 72), bulletLine(second, 1, 72)),
                            List.of());

            assertEquals(1, issues.size(), "one list with mismatched tagging: " + issues);
            assertEquals(
                    Tag.of(second).objNum(),
                    issues.get(0).where().objNum(),
                    "located at the stray item");
            assertNotNull(issues.get(0).fix(), "the list can be rebuilt");
        }
    }

    @Test
    void acceptsListWhoseTaggingMatchesItsBulletOutline() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            pdfDoc.setTagged();
            pdfDoc.addNewPage();
            PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
            pdfDoc.getStructTreeRoot().addKid(document);
            PdfStructElem list = addKid(pdfDoc, document, PdfName.L);
            PdfStructElem first = addItem(pdfDoc, list, PdfName.P);
            PdfStructElem second = addItem(pdfDoc, list, PdfName.P);

            assertEquals(
                    List.of(),
                    MismatchedLists.find(
                            new DocContext(pdfDoc),
                            List.of(bulletLine(first, 0, 72), bulletLine(second, 1, 72)),
                            List.of()));
        }
    }

    @Test
    void rebuildsSublistTaggedBesideItsParentItemInsideIt() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            pdfDoc.setTagged();
            pdfDoc.addNewPage();
            PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
            pdfDoc.getStructTreeRoot().addKid(document);
            PdfStructElem list = addKid(pdfDoc, document, PdfName.L);
            PdfStructElem first = addItem(pdfDoc, list, PdfName.P);
            PdfStructElem parent = addItem(pdfDoc, list, PdfName.P);
            PdfStructElem sublist = addKid(pdfDoc, document, PdfName.L);
            PdfStructElem child1 = addItem(pdfDoc, sublist, PdfName.P);
            PdfStructElem child2 = addItem(pdfDoc, sublist, PdfName.P);
            List<OwnedLine> lines =
                    List.of(
                            bulletLine(first, 0, 72),
                            bulletLine(parent, 1, 72),
                            bulletLine(child1, 2, 90),
                            bulletLine(child2, 3, 90));

            for (Issue issue : MismatchedLists.find(new DocContext(pdfDoc), lines, List.of())) {
                issue.fix().apply(new DocContext(pdfDoc));
            }

            assertEquals(
                    "Document[L[LI[LBody[P[]]],LI[LBody[P[],L[LI[LBody[P[]]],LI[LBody[P[]]]]]]]]",
                    StructTree.toRoleTreeString(document));
            assertEquals(
                    List.of(),
                    MismatchedLists.find(new DocContext(pdfDoc), lines, List.of()),
                    "the rebuilt list matches");
        }
    }

    @Test
    void doesNotRebuildListWhenAnElementRunsOnPastIt() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            pdfDoc.setTagged();
            pdfDoc.addNewPage();
            PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
            pdfDoc.getStructTreeRoot().addKid(document);
            PdfStructElem first = addItem(pdfDoc, addKid(pdfDoc, document, PdfName.L), PdfName.P);
            PdfStructElem second = addItem(pdfDoc, addKid(pdfDoc, document, PdfName.L), PdfName.P);

            // The second item's element runs on into a line set back at the bullets, ending the
            // list
            assertReportedWithoutFix(
                    MismatchedLists.find(
                            new DocContext(pdfDoc),
                            List.of(
                                    bulletLine(first, 0, 72),
                                    bulletLine(second, 1, 72),
                                    textLine(second, 2, 72)),
                            List.of()));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"Div", "L", "Table"})
    void doesNotRebuildListWhoseBulletIsOwnedByAGroupingListOrTable(String role) throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream(role + ".pdf")))) {
            pdfDoc.setTagged();
            pdfDoc.addNewPage();
            PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
            pdfDoc.getStructTreeRoot().addKid(document);
            PdfStructElem first =
                    addItem(pdfDoc, addKid(pdfDoc, document, PdfName.L), RoleMap.toPdfName(role));
            PdfStructElem second = addItem(pdfDoc, addKid(pdfDoc, document, PdfName.L), PdfName.P);

            assertReportedWithoutFix(
                    MismatchedLists.find(
                            new DocContext(pdfDoc),
                            List.of(bulletLine(first, 0, 72), bulletLine(second, 1, 72)),
                            List.of()));
        }
    }

    @Test
    void doesNotRebuildListWhenAnElementOpensOnAContinuation() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            pdfDoc.setTagged();
            pdfDoc.addNewPage();
            PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
            pdfDoc.getStructTreeRoot().addKid(document);
            PdfStructElem first = addItem(pdfDoc, addKid(pdfDoc, document, PdfName.L), PdfName.P);
            PdfStructElem second = addItem(pdfDoc, addKid(pdfDoc, document, PdfName.L), PdfName.P);

            // The second element finishes the first item before opening its own
            assertReportedWithoutFix(
                    MismatchedLists.find(
                            new DocContext(pdfDoc),
                            List.of(
                                    bulletLine(first, 0, 72),
                                    textLine(second, 1, 84),
                                    bulletLine(second, 2, 72)),
                            List.of()));
        }
    }

    @Test
    void doesNotRebuildBulletsLumpedAroundInlineMarkup() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            pdfDoc.setTagged();
            pdfDoc.addNewPage();
            PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
            pdfDoc.getStructTreeRoot().addKid(document);
            PdfStructElem lumped = addItem(pdfDoc, addKid(pdfDoc, document, PdfName.L), PdfName.P);
            lumped.addKid(new PdfMcrNumber(pdfDoc.getPage(1), lumped));
            addKid(pdfDoc, lumped, PdfName.Link);

            assertReportedWithoutFix(
                    MismatchedLists.find(
                            new DocContext(pdfDoc),
                            List.of(bulletLine(lumped, 0, 72), bulletLine(lumped, 1, 72)),
                            List.of()));
        }
    }

    @Test
    void doesNotRebuildTableOfContentsIntoAPlainList() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            pdfDoc.setTagged();
            pdfDoc.addNewPage();
            PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
            pdfDoc.getStructTreeRoot().addKid(document);
            PdfStructElem first =
                    addKid(
                            pdfDoc,
                            addKid(pdfDoc, addKid(pdfDoc, document, PdfName.TOC), PdfName.TOCI),
                            PdfName.P);
            PdfStructElem second =
                    addKid(
                            pdfDoc,
                            addKid(pdfDoc, addKid(pdfDoc, document, PdfName.TOC), PdfName.TOCI),
                            PdfName.P);

            assertReportedWithoutFix(
                    MismatchedLists.find(
                            new DocContext(pdfDoc),
                            List.of(bulletLine(first, 0, 72), bulletLine(second, 1, 72)),
                            List.of()));
        }
    }

    @Test
    void doesNotRebuildListWhoseWrapperHoldsAnotherListsBullets() throws Exception {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            pdfDoc.setTagged();
            pdfDoc.addNewPage();
            PdfStructElem document = new PdfStructElem(pdfDoc, PdfName.Document);
            pdfDoc.getStructTreeRoot().addKid(document);
            // L holds the first list's opening item and both items of the list after it
            PdfStructElem shared = addKid(pdfDoc, document, PdfName.L);
            PdfStructElem opener = addItem(pdfDoc, shared, PdfName.P);
            PdfStructElem stray = addItem(pdfDoc, addKid(pdfDoc, document, PdfName.L), PdfName.P);
            PdfStructElem prose = addKid(pdfDoc, document, PdfName.P);
            PdfStructElem later1 = addItem(pdfDoc, shared, PdfName.P);
            PdfStructElem later2 = addItem(pdfDoc, shared, PdfName.P);

            assertReportedWithoutFix(
                    MismatchedLists.find(
                            new DocContext(pdfDoc),
                            List.of(
                                    bulletLine(opener, 0, 72),
                                    bulletLine(stray, 1, 72),
                                    textLine(prose, 2, 72),
                                    bulletLine(later1, 3, 72),
                                    bulletLine(later2, 4, 72)),
                            List.of()));
        }
    }

    @Test
    void rebuildsListToMatchBulletIndentation() throws Exception {
        // Item 1 and its two sub-bullets are split out of P #26; items 2-5 gather into one list,
        // and the sublist L #37 moves inside item 4, where its bullets set it.
        String item = "LI[LBody[P[]]]";
        String itemWith2 = "LI[LBody[P[],L[" + String.join(",", item, item) + "]]]";
        String itemWith3 = "LI[LBody[P[],L[" + String.join(",", item, item, item) + "]]]";
        String expected =
                "Div[L[" + String.join(",", itemWith2, item, item, itemWith3, item) + "]]";
        try (PdfDocument pdfDoc =
                new PdfDocument(
                        new PdfReader(MISMATCHED_PDF.toString()),
                        new PdfWriter(testOutputStream()))) {
            MistaggedListCheck check = new MistaggedListCheck();
            walkWith(pdfDoc, check);
            check.getIssues().applyFixes(new DocContext(pdfDoc));

            assertEquals(expected, StructTree.toRoleTreeString(elementByObjNum(pdfDoc, 25)));

            MistaggedListCheck recheck = new MistaggedListCheck();
            walkWith(pdfDoc, recheck);
            assertTrue(
                    issuesByObjNum(recheck, IssueType.LIST_MISTAGGED).isEmpty(),
                    "the rebuilt list matches its outline");
        }
    }

    // == Helpers =========================================================

    /** The check's traversal findings, keyed by the object number of where each was found. */
    private static Map<Integer, Finding> findingsByObjNum(MistaggedListCheck check) {
        return check.findings().stream()
                .collect(
                        Collectors.toMap(
                                finding -> finding.where().objNum(),
                                finding -> finding,
                                (first, second) -> first,
                                LinkedHashMap::new));
    }

    /** Whether the fix changes, moves or removes the element with the given object number. */
    private static boolean touches(IssueFix fix, int objNum) {
        return fix.touchedElements().stream().anyMatch(elem -> Tag.of(elem).objNum() == objNum);
    }

    /**
     * Asserts that one list with mismatched tagging was reported and that it was left without a
     * fix.
     */
    private static void assertReportedWithoutFix(List<Issue> issues) {
        assertEquals(1, issues.size(), "one list with mismatched tagging: " + issues);
        assertNull(issues.get(0).fix(), "the list should not be rebuilt");
    }

    /** A page-1 line in the given row, its bullet at x and its text 12pt past the bullet. */
    private static OwnedLine bulletLine(PdfStructElem owner, int row, float x) {
        Rectangle bounds = new Rectangle(x + 12, 688 - 14 * row, 300, 12);
        return new OwnedLine(new BulletLine(1, bounds, x), Tag.of(owner));
    }

    /** A page-1 unbulleted line in the given row, its text starting at left. */
    private static OwnedLine textLine(PdfStructElem owner, int row, float left) {
        Rectangle bounds = new Rectangle(left, 688 - 14 * row, 300, 12);
        return new OwnedLine(new BulletLine(1, bounds, null), Tag.of(owner));
    }

    /** Appends a new element of the given role to the parent and returns it. */
    private static PdfStructElem addKid(PdfDocument pdfDoc, PdfStructElem parent, PdfName role) {
        PdfStructElem kid = new PdfStructElem(pdfDoc, role);
        parent.addKid(kid);
        return kid;
    }

    /** Appends an LI &gt; LBody item to the list and returns its new content element. */
    private static PdfStructElem addItem(PdfDocument pdfDoc, PdfStructElem list, PdfName role) {
        PdfStructElem lBody = addKid(pdfDoc, addKid(pdfDoc, list, PdfName.LI), PdfName.LBody);
        return addKid(pdfDoc, lBody, role);
    }

    /** Concatenates the raw text of every MCR under an element, in reading order. */
    private static String itemText(PdfDocument doc, PdfStructElem elem) {
        StringBuilder text = new StringBuilder();
        for (MarkedContent marked : Tag.of(elem).descendantMarkedContent()) {
            int pageNum = marked.page();
            Content.McidContent content =
                    Content.extractContentForPage(doc.getPage(pageNum)).get(marked.mcid());
            if (content != null) {
                content.spans().forEach(span -> text.append(span.text()));
            }
        }
        return text.toString().strip();
    }

    /** Returns the element following the given one among its parent's children. */
    private static PdfStructElem nextSiblingOf(PdfDocument doc, int objNum) {
        PdfStructElem elem = elementByObjNum(doc, objNum);
        List<Tag> siblings = Tag.of(elem).parent().children();
        for (int i = 0; i < siblings.size() - 1; i++) {
            if (siblings.get(i).equals(Tag.of(elem))) {
                return siblings.get(i + 1).elem();
            }
        }
        throw new AssertionError("no sibling after #" + objNum);
    }

    private static PdfStructElem elementByObjNum(PdfDocument doc, int objNum) {
        return StructTree.findByObjNumber(doc.getStructTreeRoot(), objNum);
    }
}
