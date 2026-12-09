// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.document;

/** Formats role trees in bracket notation, e.g. {@code L[LI[Lbl[], LBody[]]]}. */
public final class RoleTreeNotation {
    private RoleTreeNotation() {}

    /** Formats a role tree, e.g. {@code Document[L[LI[Lbl[], LBody[P[]]]]]}. */
    public static String format(TreeNode<String> node) {
        StringBuilder sb = new StringBuilder();
        appendNode(sb, node);
        return sb.toString();
    }

    private static void appendNode(StringBuilder sb, TreeNode<String> node) {
        sb.append(node.value()).append('[');
        for (int i = 0; i < node.children().size(); i++) {
            if (i > 0) sb.append(", ");
            appendNode(sb, node.children().get(i));
        }
        sb.append(']');
    }
}
