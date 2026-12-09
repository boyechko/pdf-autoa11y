// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.document;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class RoleTreeNotationTest {
    @Test
    void formatsLeafWithEmptyBrackets() {
        assertEquals("Note[]", RoleTreeNotation.format(new TreeNode<>("Note", List.of())));
    }

    @Test
    void formatsSiblingsSeparatedByCommaAndSpace() {
        TreeNode<String> tree =
                new TreeNode<>(
                        "L",
                        List.of(
                                new TreeNode<>(
                                        "LI",
                                        List.of(
                                                new TreeNode<>("Lbl", List.of()),
                                                new TreeNode<>(
                                                        "LBody",
                                                        List.of(
                                                                new TreeNode<>(
                                                                        "P", List.of())))))));

        assertEquals("L[LI[Lbl[], LBody[P[]]]]", RoleTreeNotation.format(tree));
    }
}
