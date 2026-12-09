// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes.instruction;

import static net.boyechko.pdf.autoa11y.fixes.instruction.TagTemplate.WrapRange.OPEN_END;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import net.boyechko.pdf.autoa11y.fixes.instruction.TagTemplate.NewStructure;
import net.boyechko.pdf.autoa11y.fixes.instruction.TagTemplate.WrapRange;
import net.boyechko.pdf.autoa11y.fixes.instruction.TagTemplate.Wrapper;
import org.junit.jupiter.api.Test;

class TagTemplateTest {

    // --- Examples from docs/scribbled-instructions.md ---------------------

    @Test
    void parsesSiblingEmptyWrappers() {
        assertEquals(List.of(leaf("Lbl"), leaf("LBody")), TagTemplate.parse("Lbl[], LBody[]"));
    }

    @Test
    void parsesSingleAndOpenRanges() {
        assertEquals(
                List.of(new WrapRange("Lbl", 1, 1), new WrapRange("LBody", 2, OPEN_END)),
                TagTemplate.parse("Lbl[1], LBody[2..]"));
    }

    @Test
    void parsesNestedEmptyWrapper() {
        assertEquals(List.of(node("TD", leaf("Caption"))), TagTemplate.parse("TD[Caption[]]"));
    }

    @Test
    void parsesRangesInsideNestedWrappers() {
        assertEquals(
                List.of(
                        node("LI", new WrapRange("LBody", 1, 1)),
                        node("LI", new WrapRange("LBody", 2, 2)),
                        node("LI", new WrapRange("LBody", 3, 3))),
                TagTemplate.parse("LI[LBody[1]], LI[LBody[2]], LI[LBody[3]]"));
    }

    @Test
    void parsesSingleParent() {
        assertEquals(List.of(leaf("Note")), TagTemplate.parse("Note[]"));
    }

    @Test
    void parsesParentChain() {
        assertEquals(
                List.of(node("Reference", node("Link", leaf("P")))),
                TagTemplate.parse("Reference[Link[P[]]]"));
    }

    // --- Other forms -------------------------------------------------------

    @Test
    void parsesBareTagAsEmptyWrapper() {
        assertEquals(List.of(leaf("Span")), TagTemplate.parse("Span"));
    }

    @Test
    void parsesClosedRange() {
        assertEquals(List.of(new WrapRange("LBody", 2, 4)), TagTemplate.parse("LBody[2..4]"));
    }

    @Test
    void parsesEmptyWrapperBetweenRanges() {
        assertEquals(
                List.of(
                        new WrapRange("Lbl", 1, 1),
                        leaf("Note"),
                        new WrapRange("LBody", 2, OPEN_END)),
                TagTemplate.parse("Lbl[1], Note[], LBody[2..]"));
    }

    @Test
    void ignoresWhitespaceAroundCommasAndInsideBrackets() {
        assertEquals(List.of(leaf("Lbl"), leaf("LBody")), TagTemplate.parse(" Lbl[] ,LBody[ ] "));
    }

    @Test
    void rejectsMissingClosingBracket() {
        assertThrows(IllegalArgumentException.class, () -> TagTemplate.parse("LI[LBody[]"));
    }

    @Test
    void rejectsTrailingContent() {
        assertThrows(IllegalArgumentException.class, () -> TagTemplate.parse("LI[]]"));
    }

    @Test
    void rejectsTagNameContainingWhitespace() {
        assertThrows(IllegalArgumentException.class, () -> TagTemplate.parse("LI x5"));
    }

    @Test
    void rejectsZeroRangeIndex() {
        assertThrows(IllegalArgumentException.class, () -> TagTemplate.parse("LBody[0]"));
    }

    @Test
    void rejectsDescendingRange() {
        assertThrows(IllegalArgumentException.class, () -> TagTemplate.parse("LBody[3..2]"));
    }

    private static NewStructure leaf(String tag) {
        return new NewStructure(tag, List.of());
    }

    private static NewStructure node(String tag, Wrapper... children) {
        return new NewStructure(tag, List.of(children));
    }
}
