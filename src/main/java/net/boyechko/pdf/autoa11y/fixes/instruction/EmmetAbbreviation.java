// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes.instruction;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.boyechko.pdf.autoa11y.fixes.instruction.TagTemplate.NewStructure;
import net.boyechko.pdf.autoa11y.fixes.instruction.TagTemplate.Wrapper;

/**
 * Parser for tag templates written as Emmet abbreviations, e.g. {@code LI*3>LBody{$}}. Supports
 * Emmet's structural operators: {@code >} child, {@code +} sibling, {@code ^} climb up, {@code
 * (...)} group, {@code *N} repeat, and {@code $} for the repeat counter. Emmet's text slot {@code
 * {...}} holds a kid range instead of text.
 */
final class EmmetAbbreviation {
    private static final String SPECIAL_CHARS = ">+^()*{}$";

    private final String expr;
    private int pos;

    private EmmetAbbreviation(String expr) {
        this.expr = expr;
    }

    /** Parses an abbreviation into its top-level wrappers. */
    static List<Wrapper> parse(String expr) {
        EmmetAbbreviation parser = new EmmetAbbreviation(expr);
        List<Node> nodes = parser.parseSequence();
        if (!parser.atEnd()) {
            throw parser.error("Unexpected '" + parser.peek() + "'");
        }
        return expand(nodes, 1);
    }

    // --- Expansion ----------------------------------------------------------

    /** Expands repeats and {@code $}; {@code counter} is the nearest enclosing repeat's count. */
    private static List<Wrapper> expand(List<Node> nodes, int counter) {
        List<Wrapper> out = new ArrayList<>();
        for (Node node : nodes) {
            for (int i = 1; i <= Math.max(node.repeat(), 1); i++) {
                int n = node.repeat() > 0 ? i : counter;
                switch (node) {
                    case Group g -> out.addAll(expand(g.children(), n));
                    case Element e when e.range() != null ->
                            out.add(
                                    TagTemplate.parseRange(
                                            e.tag(), e.range().replace("$", Integer.toString(n))));
                    case Element e -> out.add(new NewStructure(e.tag(), expand(e.children(), n)));
                }
            }
        }
        return out;
    }

    // --- Parsing ------------------------------------------------------------

    /** Abbreviation AST; a repeat of 0 means no {@code *N} was given. */
    private sealed interface Node {
        int repeat();
    }

    private record Element(String tag, String range, int repeat, List<Node> children)
            implements Node {}

    private record Group(List<Node> children, int repeat) implements Node {}

    /** Parses items joined by {@code > + ^} up to a {@code )} or the end. */
    private List<Node> parseSequence() {
        List<Node> top = new ArrayList<>();
        Deque<List<Node>> outer = new ArrayDeque<>();
        List<Node> current = top;
        while (true) {
            Node item = parseItem();
            current.add(item);
            skipSpaces();
            if (atEnd() || peek() == ')') {
                return top;
            }
            char op = expr.charAt(pos++);
            switch (op) {
                case '>' -> {
                    if (!(item instanceof Element e)) {
                        throw error("'>' cannot follow a group");
                    }
                    if (e.range() != null) {
                        throw error("A kid range cannot have children");
                    }
                    outer.push(current);
                    current = e.children();
                }
                case '+' -> {}
                case '^' -> {
                    // As in Emmet, climbing past the top level stays at the top level.
                    do {
                        if (!outer.isEmpty()) current = outer.pop();
                    } while (consume('^'));
                }
                default -> throw error("Expected '>', '+' or '^' but found '" + op + "'");
            }
        }
    }

    /** Parses a group or an element, with its {@code {range}} and {@code *N} modifiers. */
    private Node parseItem() {
        skipSpaces();
        if (consume('(')) {
            List<Node> children = parseSequence();
            if (!consume(')')) {
                throw error("Missing ')'");
            }
            return new Group(children, parseRepeat());
        }
        String tag = parseName();
        String range = null;
        int repeat = 0;
        while (!atEnd() && (peek() == '{' || peek() == '*')) {
            if (peek() == '{') {
                if (range != null) throw error("Kid range given twice");
                range = parseBraces();
            } else {
                if (repeat != 0) throw error("Repeat count given twice");
                repeat = parseRepeat();
            }
        }
        return new Element(tag, range, repeat, new ArrayList<>());
    }

    private String parseName() {
        int start = pos;
        while (!atEnd() && !Character.isWhitespace(peek()) && SPECIAL_CHARS.indexOf(peek()) < 0) {
            pos++;
        }
        if (start == pos) {
            throw error("Missing tag name");
        }
        return expr.substring(start, pos);
    }

    private String parseBraces() {
        pos++; // skip '{'
        int close = expr.indexOf('}', pos);
        if (close < 0) {
            throw error("Missing '}'");
        }
        String text = expr.substring(pos, close);
        pos = close + 1;
        return text;
    }

    /** Parses an optional {@code *N}, returning 0 if absent. */
    private int parseRepeat() {
        if (!consume('*')) {
            return 0;
        }
        int start = pos;
        while (!atEnd() && Character.isDigit(peek())) pos++;
        if (start == pos) {
            throw error("Missing repeat count after '*'");
        }
        int count = Integer.parseInt(expr.substring(start, pos));
        if (count < 1) {
            throw error("Repeat count must be at least 1");
        }
        return count;
    }

    private boolean consume(char c) {
        if (!atEnd() && peek() == c) {
            pos++;
            return true;
        }
        return false;
    }

    private void skipSpaces() {
        while (!atEnd() && peek() == ' ') pos++;
    }

    private boolean atEnd() {
        return pos >= expr.length();
    }

    private char peek() {
        return expr.charAt(pos);
    }

    private IllegalArgumentException error(String message) {
        return new IllegalArgumentException(message + " at position " + pos + " in: " + expr);
    }
}
