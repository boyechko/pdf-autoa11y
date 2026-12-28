// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes.instruction;

import java.util.ArrayList;
import java.util.List;

/**
 * Parser for the tag templates taken by {@code !ADD_CHILD}, {@code !ADD_PARENT} and {@code
 * !SPLIT_LINES}, in bracket notation ({@code Lbl[1], LBody[2..]}) or as an Emmet abbreviation
 * ({@code Lbl{1}+LBody{2..}}; see {@link EmmetAbbreviation}). Both produce the same list of
 * top-level {@link Wrapper}s; the grammar is documented in {@code docs/scribbled-instructions.md}.
 */
final class TagTemplate {
    private TagTemplate() {}

    /** A wrapper element to create. */
    sealed interface Wrapper {
        String tag();
    }

    /** A new wrapper, possibly containing further nested wrappers. */
    record NewStructure(String tag, List<Wrapper> children) implements Wrapper {}

    /** A wrapper that claims existing kids in the 1-based inclusive range [from, to]. */
    record WrapRange(String tag, int from, int to) implements Wrapper {
        /** Sentinel: open-ended range (N..) to the last kid. */
        static final int OPEN_END = Integer.MAX_VALUE;
    }

    /**
     * Parses a linear chain of new wrappers (one child per level, no kid ranges) into its role
     * names, outermost first.
     */
    static List<String> parseChain(String expr) {
        List<Wrapper> roots = parse(expr);
        if (roots.size() != 1) {
            throw new IllegalArgumentException("A chain requires exactly one root, got: " + expr);
        }
        List<String> names = new ArrayList<>();
        Wrapper current = roots.get(0);
        while (true) {
            if (!(current instanceof NewStructure ns)) {
                throw new IllegalArgumentException("A chain takes no kid ranges, got: " + expr);
            }
            names.add(ns.tag());
            if (ns.children().isEmpty()) {
                return names;
            }
            if (ns.children().size() > 1) {
                throw new IllegalArgumentException(
                        "A chain must be linear (one child per level), got: " + expr);
            }
            current = ns.children().get(0);
        }
    }

    /** Parses a template into its top-level wrappers; brackets or commas mean bracket notation. */
    static List<Wrapper> parse(String expr) {
        if (expr.indexOf('[') < 0 && expr.indexOf(',') < 0) {
            return EmmetAbbreviation.parse(expr);
        }
        int[] pos = {0};
        List<Wrapper> out = parseWrapperList(expr, pos);
        if (pos[0] < expr.length()) {
            throw new IllegalArgumentException(
                    "Unexpected trailing content at position " + pos[0] + " in: " + expr);
        }
        return out;
    }

    /** Parses comma-separated wrappers up to a closing ']' or the end of the template. */
    private static List<Wrapper> parseWrapperList(String expr, int[] pos) {
        List<Wrapper> list = new ArrayList<>();
        skipSpaces(expr, pos);
        if (pos[0] >= expr.length() || expr.charAt(pos[0]) == ']') {
            return list;
        }
        while (true) {
            list.add(parseWrapper(expr, pos));
            skipSpaces(expr, pos);
            if (pos[0] >= expr.length() || expr.charAt(pos[0]) == ']') {
                return list;
            }
            if (expr.charAt(pos[0]) != ',') {
                throw new IllegalArgumentException(
                        "Expected ',' between wrappers at position " + pos[0] + " in: " + expr);
            }
            pos[0]++;
            skipSpaces(expr, pos);
        }
    }

    private static Wrapper parseWrapper(String expr, int[] pos) {
        int nameStart = pos[0];
        while (pos[0] < expr.length()
                && expr.charAt(pos[0]) != '['
                && expr.charAt(pos[0]) != ']'
                && expr.charAt(pos[0]) != ',') {
            pos[0]++;
        }
        String tag = expr.substring(nameStart, pos[0]).trim();
        if (tag.isEmpty()) {
            throw new IllegalArgumentException("Missing tag name at position " + pos[0]);
        }
        if (tag.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException(
                    "Tag name '" + tag + "' contains whitespace in: " + expr);
        }

        // A wrapper without [...] body is a leaf new structure.
        if (pos[0] >= expr.length() || expr.charAt(pos[0]) != '[') {
            return new NewStructure(tag, List.of());
        }
        pos[0]++; // skip '['

        // Peek first non-space char to decide: digit → range; otherwise → nested template.
        int save = pos[0];
        while (save < expr.length() && expr.charAt(save) == ' ') save++;
        char peek = save < expr.length() ? expr.charAt(save) : ']';

        Wrapper result;
        if (Character.isDigit(peek)) {
            result = parseRangeWrapper(tag, expr, pos);
        } else {
            result = new NewStructure(tag, parseWrapperList(expr, pos));
        }

        if (pos[0] < expr.length() && expr.charAt(pos[0]) == ']') {
            pos[0]++;
        } else {
            throw new IllegalArgumentException("Missing ']' in: " + expr);
        }
        return result;
    }

    /** Parses a whole kid range, e.g. {@code 2..4}, as the body of a {@code tag} wrapper. */
    static WrapRange parseRange(String tag, String text) {
        int[] pos = {0};
        WrapRange range = parseRangeWrapper(tag, text, pos);
        if (pos[0] < text.length()) {
            throw new IllegalArgumentException("Malformed kid range '" + text + "'");
        }
        return range;
    }

    private static WrapRange parseRangeWrapper(String tag, String expr, int[] pos) {
        skipSpaces(expr, pos);
        int from = parseInt(expr, pos);
        int to = from;
        skipSpaces(expr, pos);
        if (pos[0] + 1 < expr.length()
                && expr.charAt(pos[0]) == '.'
                && expr.charAt(pos[0] + 1) == '.') {
            pos[0] += 2;
            skipSpaces(expr, pos);
            if (pos[0] < expr.length() && Character.isDigit(expr.charAt(pos[0]))) {
                to = parseInt(expr, pos);
                if (to < from) {
                    throw new IllegalArgumentException(
                            "Range end " + to + " precedes start " + from + " in: " + expr);
                }
            } else {
                to = WrapRange.OPEN_END;
            }
        }
        skipSpaces(expr, pos);
        if (from < 1) {
            throw new IllegalArgumentException(
                    "Range indices are 1-based; got " + from + " in: " + expr);
        }
        return new WrapRange(tag, from, to);
    }

    private static int parseInt(String expr, int[] pos) {
        int start = pos[0];
        while (pos[0] < expr.length() && Character.isDigit(expr.charAt(pos[0]))) {
            pos[0]++;
        }
        return Integer.parseInt(expr.substring(start, pos[0]));
    }

    private static void skipSpaces(String expr, int[] pos) {
        while (pos[0] < expr.length() && expr.charAt(pos[0]) == ' ') pos[0]++;
    }
}
