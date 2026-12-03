// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.document;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.kernel.geom.Rectangle;
import com.itextpdf.kernel.pdf.PdfArray;
import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfNumber;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.PdfString;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.annot.PdfLinkAnnotation;
import com.itextpdf.kernel.pdf.tagging.IStructureNode;
import com.itextpdf.kernel.pdf.tagging.PdfMcr;
import com.itextpdf.kernel.pdf.tagging.PdfMcrDictionary;
import com.itextpdf.kernel.pdf.tagging.PdfMcrNumber;
import com.itextpdf.kernel.pdf.tagging.PdfObjRef;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import com.itextpdf.kernel.pdf.tagging.PdfStructTreeRoot;
import java.util.List;
import net.boyechko.pdf.autoa11y.PdfTestBase;
import net.boyechko.pdf.autoa11y.document.DocValue.Scribble;
import org.junit.jupiter.api.Test;

class TagTest extends PdfTestBase {

    @Test
    void objNumIsTheElementsObjectNumber() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            doc.getStructTreeRoot().addKid(p);

            int expected = p.getPdfObject().getIndirectReference().getObjNumber();
            assertEquals(expected, Tag.of(p).objNum());
        }
    }

    @Test
    void roleIsMappedThroughTheRoleMap() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructTreeRoot root = doc.getStructTreeRoot();
            root.addRoleMapping("Bullet", "LI");
            PdfStructElem item = new PdfStructElem(doc, new PdfName("Bullet"));
            root.addKid(item);

            assertEquals("LI", Tag.of(item).role());
        }
    }

    @Test
    void roleIsTheRawRoleWhenUnmapped() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            doc.getStructTreeRoot().addKid(p);

            assertEquals("P", Tag.of(p).role());
        }
    }

    @Test
    void parentIsTheEnclosingElement() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(div);
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            div.addKid(p);

            assertEquals(Tag.of(div), Tag.of(p).parent());
        }
    }

    @Test
    void parentIsNullDirectlyUnderTheStructTreeRoot() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem document = new PdfStructElem(doc, PdfName.Document);
            doc.getStructTreeRoot().addKid(document);

            assertNull(Tag.of(document).parent());
        }
    }

    @Test
    void closestIsTheElementItselfWhenItHasTheRole() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem item = new PdfStructElem(doc, PdfName.LI);
            doc.getStructTreeRoot().addKid(item);

            assertEquals(Tag.of(item), Tag.of(item).closest("LI"));
        }
    }

    @Test
    void closestIsTheNearestAncestorWithOneOfTheMappedRoles() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructTreeRoot root = doc.getStructTreeRoot();
            root.addRoleMapping("Bullet", "LI");
            PdfStructElem list = new PdfStructElem(doc, PdfName.L);
            root.addKid(list);
            PdfStructElem item = new PdfStructElem(doc, new PdfName("Bullet"));
            list.addKid(item);
            PdfStructElem para = new PdfStructElem(doc, PdfName.P);
            item.addKid(para);

            assertEquals(Tag.of(item), Tag.of(para).closest("L", "LI"));
        }
    }

    @Test
    void closestIsNullWhenNoElementHasTheRole() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(div);
            PdfStructElem para = new PdfStructElem(doc, PdfName.P);
            div.addKid(para);

            assertNull(Tag.of(para).closest("L"));
        }
    }

    @Test
    void isDescendantOfHoldsForAnyAncestorButNotTheElementItself() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(div);
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            div.addKid(p);
            PdfStructElem span = new PdfStructElem(doc, PdfName.Span);
            p.addKid(span);

            assertTrue(Tag.of(span).isDescendantOf(Tag.of(div)));
            assertFalse(Tag.of(div).isDescendantOf(Tag.of(span)));
            assertFalse(Tag.of(span).isDescendantOf(Tag.of(span)));
        }
    }

    @Test
    void commonAncestorIsTheDeepestElementHoldingAllOfThem() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(div);
            PdfStructElem list = new PdfStructElem(doc, PdfName.L);
            div.addKid(list);
            PdfStructElem first = new PdfStructElem(doc, PdfName.LI);
            list.addKid(first);
            PdfStructElem second = new PdfStructElem(doc, PdfName.LI);
            list.addKid(second);

            assertEquals(
                    Tag.of(list), Tag.commonAncestorOf(List.of(Tag.of(first), Tag.of(second))));
            assertEquals(Tag.of(list), Tag.commonAncestorOf(List.of(Tag.of(first), Tag.of(list))));
        }
    }

    @Test
    void childrenAreTheElementKidsOnly() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page = doc.addNewPage();
            PdfStructElem p = new PdfStructElem(doc, PdfName.P, page);
            doc.getStructTreeRoot().addKid(p);
            p.addKid(new PdfMcrNumber(new PdfNumber(0), p));
            PdfStructElem span = new PdfStructElem(doc, PdfName.Span);
            p.addKid(span);

            assertEquals(List.of(Tag.of(span)), Tag.of(p).children());
        }
    }

    @Test
    void mcrsAreTheMarkedContentKidsWithoutObjRefs() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page = doc.addNewPage();
            PdfLinkAnnotation annot = new PdfLinkAnnotation(new Rectangle(0, 0, 10, 10));
            page.addAnnotation(annot);
            PdfStructElem link = new PdfStructElem(doc, PdfName.Link, page);
            doc.getStructTreeRoot().addKid(link);
            link.addKid(new PdfMcrNumber(new PdfNumber(0), link));
            link.addKid(new PdfObjRef(annot, link, doc.getNextStructParentIndex()));

            Tag tag = Tag.of(link);
            assertEquals(1, tag.markedContent().size());
            assertEquals(0, tag.markedContent().get(0).mcid());
            assertEquals(1, tag.objectRefs().size());
        }
    }

    @Test
    void holdsOnlyMarkedContentWhenEveryKidIsAnMcr() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page = doc.addNewPage();
            PdfStructElem p = new PdfStructElem(doc, PdfName.P, page);
            doc.getStructTreeRoot().addKid(p);
            p.addKid(new PdfMcrNumber(new PdfNumber(0), p));
            p.addKid(new PdfMcrNumber(new PdfNumber(1), p));

            assertTrue(Tag.of(p).holdsOnlyMarkedContent());
        }
    }

    @Test
    void doesNotHoldOnlyMarkedContentWhenAnElementIsMixedIn() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page = doc.addNewPage();
            PdfStructElem p = new PdfStructElem(doc, PdfName.P, page);
            doc.getStructTreeRoot().addKid(p);
            p.addKid(new PdfMcrNumber(new PdfNumber(0), p));
            p.addKid(new PdfStructElem(doc, PdfName.Span));

            assertFalse(Tag.of(p).holdsOnlyMarkedContent());
        }
    }

    @Test
    void doesNotHoldOnlyMarkedContentWithAnObjRefAmongTheKids() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page = doc.addNewPage();
            PdfLinkAnnotation annot = new PdfLinkAnnotation(new Rectangle(0, 0, 10, 10));
            page.addAnnotation(annot);
            PdfStructElem link = new PdfStructElem(doc, PdfName.Link, page);
            doc.getStructTreeRoot().addKid(link);
            link.addKid(new PdfMcrNumber(new PdfNumber(0), link));
            link.addKid(new PdfObjRef(annot, link, doc.getNextStructParentIndex()));

            assertFalse(Tag.of(link).holdsOnlyMarkedContent());
        }
    }

    @Test
    void emptyElementDoesNotHoldOnlyMarkedContent() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            doc.getStructTreeRoot().addKid(p);

            assertFalse(Tag.of(p).holdsOnlyMarkedContent());
        }
    }

    @Test
    void descendantMcrsReachThroughNestedElements() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page = doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div, page);
            doc.getStructTreeRoot().addKid(div);
            div.addKid(new PdfMcrNumber(new PdfNumber(0), div));
            PdfStructElem p = new PdfStructElem(doc, PdfName.P, page);
            div.addKid(p);
            p.addKid(new PdfMcrNumber(new PdfNumber(1), p));

            List<Integer> mcids =
                    Tag.of(div).descendantMarkedContent().stream()
                            .map(MarkedContent::mcid)
                            .toList();
            assertEquals(List.of(0, 1), mcids);
        }
    }

    @Test
    void pageIsResolvedFromTheElementsKids() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfPage page2 = doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(div);
            div.addKid(new PdfStructElem(doc, PdfName.P, page2));

            assertEquals(2, Tag.of(div).page());
        }
    }

    @Test
    void pageOfADirectElementComesFromItsPgEntry() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfPage page2 = doc.addNewPage();
            PdfDictionary dict = new PdfDictionary();
            dict.put(PdfName.Type, PdfName.StructElem);
            dict.put(PdfName.S, PdfName.P);
            dict.put(PdfName.Pg, page2.getPdfObject());

            assertEquals(2, Tag.of(new PdfStructElem(dict)).page());
        }
    }

    @Test
    void tagsOfFreshWrappersAroundOneElementAreEqual() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(div);
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            div.addKid(p);

            PdfStructElem rewrapped = (PdfStructElem) div.getKids().get(0);
            assertNotSame(p, rewrapped);
            assertEquals(Tag.of(p), Tag.of(rewrapped));
            assertEquals(Tag.of(p).hashCode(), Tag.of(rewrapped).hashCode());
        }
    }

    @Test
    void tagsOfDifferentElementsAreNotEqual() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem first = new PdfStructElem(doc, PdfName.P);
            PdfStructElem second = new PdfStructElem(doc, PdfName.P);
            doc.getStructTreeRoot().addKid(first);
            doc.getStructTreeRoot().addKid(second);

            assertNotEquals(Tag.of(first), Tag.of(second));
        }
    }

    @Test
    void pageComesFromThePgEntry() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page = doc.addNewPage();

            PdfStructTreeRoot root = doc.getStructTreeRoot();
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            p.getPdfObject().put(PdfName.Pg, page.getPdfObject());
            root.addKid(p);
            assertEquals(1, Tag.of(p).page());
        }
    }

    @Test
    void pageComesFromAnElementKid() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page = doc.addNewPage();
            doc.addNewPage();

            PdfStructTreeRoot root = doc.getStructTreeRoot();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            root.addKid(div);
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            p.getPdfObject().put(PdfName.Pg, page.getPdfObject());
            div.addKid(p);
            // Div has no /Pg, but its child P does
            assertEquals(1, Tag.of(div).page());
        }
    }

    @Test
    void pageComesFromAnMcrDictionaryKid() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfPage page2 = doc.addNewPage();

            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            doc.getStructTreeRoot().addKid(p);
            p.addKid(new PdfMcrDictionary(page2, p));
            // P has no /Pg; only its MCR dictionary names the page
            assertEquals(2, Tag.of(p).page());
        }
    }

    @Test
    void pageIsTheFirstInReadingOrder() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page1 = doc.addNewPage();
            PdfPage page2 = doc.addNewPage();

            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(div);
            PdfStructElem span = new PdfStructElem(doc, PdfName.Span);
            div.addKid(span);
            span.addKid(new PdfMcrDictionary(page2, span));
            div.addKid(new PdfStructElem(doc, PdfName.P, page1));
            assertEquals(2, Tag.of(div).page());
        }
    }

    @Test
    void pageIsZeroWhenUnresolvable() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();

            PdfStructTreeRoot root = doc.getStructTreeRoot();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            root.addKid(div);
            assertEquals(0, Tag.of(div).page());
        }
    }

    @Test
    void insertAfterPlacesANewTagRightAfterItsSibling() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(div);
            PdfStructElem first = new PdfStructElem(doc, PdfName.P);
            PdfStructElem last = new PdfStructElem(doc, PdfName.P);
            div.addKid(first);
            div.addKid(last);
            PdfStructElem added = new PdfStructElem(doc, PdfName.H1);

            Tag.of(added).insertAfter(Tag.of(first));

            assertEquals(
                    List.of(Tag.of(first), Tag.of(added), Tag.of(last)), Tag.of(div).children());
        }
    }

    @Test
    void insertBeforePlacesANewTagRightBeforeItsSibling() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(div);
            PdfStructElem first = new PdfStructElem(doc, PdfName.P);
            PdfStructElem last = new PdfStructElem(doc, PdfName.P);
            div.addKid(first);
            div.addKid(last);
            PdfStructElem added = new PdfStructElem(doc, PdfName.H1);

            Tag.of(added).insertBefore(Tag.of(last));

            assertEquals(
                    List.of(Tag.of(first), Tag.of(added), Tag.of(last)), Tag.of(div).children());
        }
    }

    @Test
    void insertBeforeWorksDirectlyUnderTheStructTreeRoot() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem existing = new PdfStructElem(doc, PdfName.Document);
            doc.getStructTreeRoot().addKid(existing);
            PdfStructElem added = new PdfStructElem(doc, PdfName.Part);

            Tag.of(added).insertBefore(Tag.of(existing));

            assertEquals(
                    List.of(added.getPdfObject(), existing.getPdfObject()),
                    doc.getStructTreeRoot().getKids().stream()
                            .map(kid -> ((PdfStructElem) kid).getPdfObject())
                            .toList());
        }
    }

    @Test
    void insertAfterMovesATagOutOfItsFormerParent() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem from = new PdfStructElem(doc, PdfName.Div);
            PdfStructElem to = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(from);
            doc.getStructTreeRoot().addKid(to);
            PdfStructElem moved = new PdfStructElem(doc, PdfName.P);
            from.addKid(moved);
            PdfStructElem anchor = new PdfStructElem(doc, PdfName.P);
            to.addKid(anchor);

            Tag.of(moved).insertAfter(Tag.of(anchor));

            assertEquals(List.of(), Tag.of(from).children());
            assertEquals(List.of(Tag.of(anchor), Tag.of(moved)), Tag.of(to).children());
            assertEquals(Tag.of(to), Tag.of(moved).parent());
        }
    }

    @Test
    void insertAfterReordersATagWithinItsOwnParent() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(div);
            PdfStructElem a = new PdfStructElem(doc, PdfName.P);
            PdfStructElem b = new PdfStructElem(doc, PdfName.P);
            PdfStructElem c = new PdfStructElem(doc, PdfName.P);
            div.addKid(a);
            div.addKid(b);
            div.addKid(c);

            Tag.of(a).insertAfter(Tag.of(c));

            assertEquals(List.of(Tag.of(b), Tag.of(c), Tag.of(a)), Tag.of(div).children());
        }
    }

    @Test
    void movedTagKeepsThePageItInheritedFromItsFormerParent() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfPage page2 = doc.addNewPage();
            PdfStructElem from = new PdfStructElem(doc, PdfName.Div, page2);
            PdfStructElem to = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(from);
            doc.getStructTreeRoot().addKid(to);
            PdfStructElem moved = new PdfStructElem(doc, PdfName.P);
            from.addKid(moved);
            PdfStructElem anchor = new PdfStructElem(doc, PdfName.P);
            to.addKid(anchor);

            Tag.of(moved).insertBefore(Tag.of(anchor));

            assertEquals(2, Tag.of(moved).page());
        }
    }

    @Test
    void insertBesideATagThatIsNotInTheTreeIsRefused() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem detached = new PdfStructElem(doc, PdfName.P);
            PdfStructElem added = new PdfStructElem(doc, PdfName.P);

            assertThrows(
                    IllegalStateException.class, () -> Tag.of(added).insertAfter(Tag.of(detached)));
        }
    }

    @Test
    void replaceWithPutsTheReplacementsWhereTheTagWas() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(div);
            PdfStructElem before = new PdfStructElem(doc, PdfName.H1);
            PdfStructElem wrapper = new PdfStructElem(doc, PdfName.Sect);
            PdfStructElem after = new PdfStructElem(doc, PdfName.H2);
            div.addKid(before);
            div.addKid(wrapper);
            div.addKid(after);
            PdfStructElem one = new PdfStructElem(doc, PdfName.P);
            PdfStructElem two = new PdfStructElem(doc, PdfName.P);
            wrapper.addKid(one);
            wrapper.addKid(two);

            Tag.of(wrapper).replaceWith(List.of(Tag.of(one), Tag.of(two)));

            assertEquals(
                    List.of(Tag.of(before), Tag.of(one), Tag.of(two), Tag.of(after)),
                    Tag.of(div).children());
        }
    }

    @Test
    void nextSiblingIsTheElementThatFollows() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(div);
            PdfStructElem first = new PdfStructElem(doc, PdfName.P);
            PdfStructElem second = new PdfStructElem(doc, PdfName.P);
            div.addKid(first);
            div.addKid(second);

            assertEquals(Tag.of(second), Tag.of(first).nextSibling());
            assertNull(Tag.of(second).nextSibling());
        }
    }

    @Test
    void nextSiblingIsNullWhenMarkedContentFollows() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page = doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div, page);
            doc.getStructTreeRoot().addKid(div);
            PdfStructElem first = new PdfStructElem(doc, PdfName.P);
            div.addKid(first);
            div.addKid(new PdfMcrDictionary(page, div));
            div.addKid(new PdfStructElem(doc, PdfName.P));

            assertNull(Tag.of(first).nextSibling());
        }
    }

    @Test
    void previousSiblingIsTheElementRightBefore() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(div);
            PdfStructElem first = new PdfStructElem(doc, PdfName.P);
            PdfStructElem second = new PdfStructElem(doc, PdfName.P);
            div.addKid(first);
            div.addKid(second);

            assertEquals(Tag.of(first), Tag.of(second).previousSibling());
            assertNull(Tag.of(first).previousSibling());
        }
    }

    @Test
    void previousSiblingIsNullWhenMarkedContentPrecedes() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page = doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div, page);
            doc.getStructTreeRoot().addKid(div);
            div.addKid(new PdfStructElem(doc, PdfName.P));
            div.addKid(new PdfMcrDictionary(page, div));
            PdfStructElem last = new PdfStructElem(doc, PdfName.P);
            div.addKid(last);

            assertNull(Tag.of(last).previousSibling());
        }
    }

    @Test
    void siblingsOnEitherSideIncludeMarkedContent() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page = doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div, page);
            doc.getStructTreeRoot().addKid(div);
            div.addKid(new PdfMcrDictionary(page, div));
            PdfStructElem middle = new PdfStructElem(doc, PdfName.P);
            div.addKid(middle);
            div.addKid(new PdfStructElem(doc, PdfName.P));
            div.addKid(new PdfMcrDictionary(page, div));

            assertEquals(1, Tag.of(middle).precedingSiblings().size());
            assertEquals(2, Tag.of(middle).followingSiblings().size());
        }
    }

    @Test
    void tagIsAttachedOnlyWhileItsParentListsIt() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(div);
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);

            assertFalse(Tag.of(p).isAttached());
            div.addKid(p);
            assertTrue(Tag.of(p).isAttached());
            div.removeKid(p);
            assertFalse(Tag.of(p).isAttached());
        }
    }

    @Test
    void replacingATagThatIsNotInTheTreeIsRefused() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem detached = new PdfStructElem(doc, PdfName.Div);

            assertThrows(
                    IllegalStateException.class, () -> Tag.of(detached).replaceWith(List.of()));
        }
    }

    @Test
    void markedContentInsertedBeforeATagSitsRightBeforeIt() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page = doc.addNewPage();
            PdfStructElem p = new PdfStructElem(doc, PdfName.P, page);
            doc.getStructTreeRoot().addKid(p);
            PdfStructElem lead = new PdfStructElem(doc, PdfName.Span);
            p.addKid(lead);
            PdfStructElem link = new PdfStructElem(doc, PdfName.Link, page);
            p.addKid(link);
            PdfMcrNumber mcr = new PdfMcrNumber(page, link);
            link.addKid(mcr);

            MarkedContent.of(mcr).insertBefore(Tag.of(link));

            assertEquals(List.of(), Tag.of(link).markedContent());
            assertEquals(2, Tag.of(link).precedingSiblings().size());
            PdfMcr moved = Tag.of(p).markedContent().get(0).mcr();
            assertEquals(mcr.getMcid(), moved.getMcid());
            assertEquals(1, StructTree.pageOf(moved));
            assertSame(moved.getPdfObject(), ((PdfMcr) p.getKids().get(1)).getPdfObject());
        }
    }

    // == Scribbles =========================================================

    @Test
    void scribbleIsEmptyWhenTheElementHasNoTitle() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);

            assertEquals(Scribble.EMPTY, Tag.of(p).scribble());
        }
    }

    @Test
    void plainTitleIsNotAScribble() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            p.getPdfObject().put(PdfName.T, new PdfString("Chapter 1"));

            assertEquals(Scribble.EMPTY, Tag.of(p).scribble());
        }
    }

    @Test
    void scribbleRoundTripsThroughTheTitleKey() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            Scribble written = Scribble.user("check spacing" + Scribble.SEPARATOR + "OK");

            Tag.of(p).scribble(written);

            assertEquals(written, Tag.of(p).scribble());
            assertEquals(written.rawValue(), p.getPdfObject().getAsString(PdfName.T).getValue());
        }
    }

    @Test
    void writingAnEmptyScribbleRemovesTheTitleKey() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            Tag.of(p).scribble(Scribble.tool("ITEMS 2"));

            Tag.of(p).scribble(Scribble.EMPTY);

            assertNull(p.getPdfObject().get(PdfName.T));
        }
    }

    @Test
    void controlCharactersInTheTitleAreIgnored() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            p.getPdfObject().put(PdfName.T, new PdfString("__OK\u0000\u0001"));

            assertTrue(Tag.of(p).scribble().isVerified());
        }
    }

    @Test
    void overlapsVerifiedWhenTheTagItsAncestorOrItsDescendantIsVerified() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfStructElem sect = new PdfStructElem(doc, PdfName.Sect);
            doc.getStructTreeRoot().addKid(sect);
            PdfStructElem div = sect.addKid(new PdfStructElem(doc, PdfName.Div));
            PdfStructElem verified = div.addKid(new PdfStructElem(doc, PdfName.P));
            PdfStructElem span = verified.addKid(new PdfStructElem(doc, PdfName.Span));
            PdfStructElem sibling = sect.addKid(new PdfStructElem(doc, PdfName.P));
            Tag.of(verified).scribble(Scribble.user(Scribble.VERIFIED_TOKEN));

            assertTrue(Tag.of(verified).overlapsVerified(), "the verified tag itself");
            assertTrue(Tag.of(span).overlapsVerified(), "inside the verified subtree");
            assertTrue(Tag.of(div).overlapsVerified(), "holds the verified tag");
            assertTrue(Tag.of(sect).overlapsVerified(), "holds it further down");
            assertFalse(Tag.of(sibling).overlapsVerified(), "beside the verified tag");
        }
    }

    @Test
    void stampAppendsAToolSegment() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfStructElem list = new PdfStructElem(doc, PdfName.L);
            Tag.of(list).scribble(Scribble.user("reviewed by hand"));

            Tag.of(list).stamp("ITEMS 3");
            Tag.of(list).stamp("ITEMS 3");

            assertEquals(
                    Scribble.user("reviewed by hand" + Scribble.SEPARATOR + "ITEMS 3"),
                    Tag.of(list).scribble());
        }
    }

    // == Pages, removal and attributes ======================================

    @Test
    void addedMarkedContentUnderATagPinnedToItsPageIsABareNumber() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page = doc.addNewPage();

            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            p.getPdfObject().put(PdfName.Pg, page.getPdfObject());
            doc.getStructTreeRoot().addKid(p);

            PdfMcr mcr = Tag.of(p).addMarkedContent(page).mcr();

            assertInstanceOf(PdfMcrNumber.class, mcr);
            assertEquals(1, StructTree.pageOf(mcr));
            assertEquals(1, Tag.of(p).markedContent().size());
        }
    }

    @Test
    void addedMarkedContentUnderATagPinnedElsewhereCarriesItsOwnPage() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page1 = doc.addNewPage();
            PdfPage page2 = doc.addNewPage();

            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            p.getPdfObject().put(PdfName.Pg, page1.getPdfObject());
            doc.getStructTreeRoot().addKid(p);

            PdfMcr mcr = Tag.of(p).addMarkedContent(page2).mcr();

            assertInstanceOf(PdfMcrDictionary.class, mcr);
            assertEquals(2, StructTree.pageOf(mcr));
        }
    }

    @Test
    void replacingWithNothingRemovesATagFromItsParentElement() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();

            PdfStructTreeRoot root = doc.getStructTreeRoot();
            PdfStructElem document = new PdfStructElem(doc, PdfName.Document);
            root.addKid(document);
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            document.addKid(p);

            Tag.of(p).replaceWith(List.of());

            List<IStructureNode> kids = document.getKids();
            assertTrue(kids == null || kids.isEmpty());
        }
    }

    @Test
    void replacingWithNothingRemovesATopLevelTagFromTheRoot() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();

            PdfStructTreeRoot root = doc.getStructTreeRoot();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            root.addKid(div);

            Tag.of(div).replaceWith(List.of());

            List<IStructureNode> kids = root.getKids();
            assertTrue(kids == null || kids.isEmpty());
        }
    }

    @Test
    void removingATagTakesItOutOfItsParent() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem div = new PdfStructElem(doc, PdfName.Div);
            doc.getStructTreeRoot().addKid(div);
            PdfStructElem first = new PdfStructElem(doc, PdfName.P);
            div.addKid(first);
            PdfStructElem second = new PdfStructElem(doc, PdfName.P);
            div.addKid(second);

            Tag.of(first).remove();

            assertEquals(List.of(Tag.of(second)), Tag.of(div).kids());
        }
    }

    @Test
    void removingMarkedContentTakesItOutOfTheParentTree() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page = doc.addNewPage();
            PdfStructElem p = new PdfStructElem(doc, PdfName.P, page);
            doc.getStructTreeRoot().addKid(p);
            MarkedContent content = Tag.of(p).addMarkedContent(page);

            content.remove();

            assertEquals(List.of(), Tag.of(p).kids());
            assertNull(doc.getStructTreeRoot().findMcrByMcid(page.getPdfObject(), content.mcid()));
        }
    }

    @Test
    void removingMarkedContentThatResolvesNoPageSucceeds() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            doc.addNewPage();
            PdfStructElem p = new PdfStructElem(doc, PdfName.P);
            doc.getStructTreeRoot().addKid(p);
            p.addKid(new PdfMcrNumber(new PdfNumber(0), p));

            Tag.of(p).markedContent().get(0).remove();

            assertEquals(List.of(), Tag.of(p).kids());
        }
    }

    @Test
    void removingAnObjectRefTakesItOutOfItsTag() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfPage page = doc.addNewPage();
            PdfLinkAnnotation annot = new PdfLinkAnnotation(new Rectangle(0, 0, 10, 10));
            page.addAnnotation(annot);
            PdfStructElem link = new PdfStructElem(doc, PdfName.Link, page);
            doc.getStructTreeRoot().addKid(link);
            link.addKid(new PdfObjRef(annot, link, doc.getNextStructParentIndex()));

            Tag.of(link).objectRefs().get(0).remove();

            assertEquals(List.of(), Tag.of(link).kids());
        }
    }

    @Test
    void settingAnAttributeCreatesAnOwnedDictionaryWhenNoneExists() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfStructElem th = new PdfStructElem(doc, PdfName.TH);

            Tag.of(th).attribute(PdfName.Table, PdfName.Scope, PdfName.Column);

            assertEquals(PdfName.Column, Tag.of(th).attribute(PdfName.Table, PdfName.Scope));
        }
    }

    @Test
    void settingAnAttributeKeepsTheDictionaryOfAnotherOwner() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfStructElem th = new PdfStructElem(doc, PdfName.TH);
            PdfDictionary layout = new PdfDictionary();
            layout.put(PdfName.O, PdfName.Layout);
            layout.put(PdfName.Width, new PdfNumber(72));
            th.getPdfObject().put(PdfName.A, layout);

            Tag.of(th).attribute(PdfName.Table, PdfName.Scope, PdfName.Column);

            assertEquals(PdfName.Column, Tag.of(th).attribute(PdfName.Table, PdfName.Scope));
            assertEquals(new PdfNumber(72), Tag.of(th).attribute(PdfName.Layout, PdfName.Width));
        }
    }

    @Test
    void settingAnAttributeUpdatesTheOwnedDictionaryInPlace() throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfWriter(testOutputStream()))) {
            doc.setTagged();
            PdfStructElem th = new PdfStructElem(doc, PdfName.TH);
            PdfDictionary table = new PdfDictionary();
            table.put(PdfName.O, PdfName.Table);
            table.put(PdfName.Scope, PdfName.Row);
            PdfArray attrs = new PdfArray();
            attrs.add(table);
            attrs.add(new PdfNumber(0));
            th.getPdfObject().put(PdfName.A, attrs);

            Tag.of(th).attribute(PdfName.Table, PdfName.Scope, PdfName.Column);

            assertEquals(2, th.getPdfObject().getAsArray(PdfName.A).size());
            assertEquals(PdfName.Column, table.get(PdfName.Scope));
        }
    }
}
