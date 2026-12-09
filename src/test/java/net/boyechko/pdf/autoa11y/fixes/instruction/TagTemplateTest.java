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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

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

    // --- Emmet syntax: each abbreviation must equal its bracket form -----

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            delimiter = '|',
            value = {
                "Lbl+LBody                | Lbl[], LBody[]",
                "Lbl{1}+LBody{2..}        | Lbl[1], LBody[2..]",
                "TD>Caption               | TD[Caption[]]",
                "LI*3>LBody{$}            | LI[LBody[1]], LI[LBody[2]], LI[LBody[3]]",
                "Note                     | Note[]",
                "Reference>Link>P         | Reference[Link[P[]]]",
                "Lbl{1}+Note+LBody{2..}   | Lbl[1], Note[], LBody[2..]",
                "LBody{2..4}              | LBody[2..4]",
                "L>LI>Lbl+LBody>P^^Caption | L[LI[Lbl[], LBody[P[]]], Caption[]]",
                "L>LI>P^LI>P              | L[LI[P[]], LI[P[]]]",
                "(LI>Lbl+LBody)*2         | LI[Lbl[], LBody[]], LI[Lbl[], LBody[]]",
                "(LI>LBody{$})*2+Note     | LI[LBody[1]], LI[LBody[2]], Note[]",
                "L>(LI>P)+Caption         | L[LI[P[]], Caption[]]",
                "LI{$}*2                  | LI[1], LI[2]",
                "LBody{$}                 | LBody[1]",
                "Note^^Span               | Note[], Span[]",
                "LI > LBody > P           | LI[LBody[P[]]]",
            })
    void emmetAbbreviationMatchesBracketForm(String emmet, String bracket) {
        assertEquals(TagTemplate.parse(bracket), TagTemplate.parse(emmet));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "LBody{1}>P", // a kid range cannot also have children
                "(LI)>P", // child of a group is ambiguous
                "LI*", // missing repeat count
                "LI*0",
                "LI{1", // unclosed brace
                "(LI", // unclosed group
                "LI)", // stray close
                "LI>", // dangling operator
                "{1}", // missing tag name
                "LI*2*3", // repeat given twice
                "LI x5", // whitespace inside a tag name
            })
    void rejectsMalformedEmmet(String emmet) {
        assertThrows(IllegalArgumentException.class, () -> TagTemplate.parse(emmet));
    }

    private static NewStructure leaf(String tag) {
        return new NewStructure(tag, List.of());
    }

    private static NewStructure node(String tag, Wrapper... children) {
        return new NewStructure(tag, List.of(children));
    }
}
