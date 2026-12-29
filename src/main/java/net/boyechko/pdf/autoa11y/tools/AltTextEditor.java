// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.tools;

import com.itextpdf.io.font.PdfEncodings;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfString;
import com.itextpdf.kernel.pdf.tagging.IStructureNode;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import com.itextpdf.kernel.pdf.tagging.PdfStructTreeRoot;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.boyechko.pdf.autoa11y.document.DocValue.Scribble;
import net.boyechko.pdf.autoa11y.document.StructTree;
import net.boyechko.pdf.autoa11y.document.Tag;
import org.yaml.snakeyaml.Yaml;

/**
 * Dumps the alt text of a PDF's Figure elements to YAML keyed by object number, and applies an
 * edited file back. The format is documented in {@code docs/alt-text.md}.
 *
 * <p>Apply is additive: only listed figures change. A blank {@code alt} leaves its figure as it is,
 * and {@code artifact: true} scribbles {@code !ARTIFACT} for the next remediation run to carry out.
 */
public final class AltTextEditor {

    private static final String FIGURE = "Figure";
    private static final Scribble ARTIFACT_SCRIBBLE = Scribble.user("!ARTIFACT");
    private static final String HEADER =
            """
            # Alt text for Figure elements, keyed by object number (see docs/alt-text.md).
            # Fill in alt, or replace it with `artifact: true` for a decorative figure.
            # A blank alt leaves the figure as it is.
            """;

    private AltTextEditor() {}

    // === Dump =================================================================

    /** Renders every Figure in reading order as a YAML entry with its page and current alt. */
    public static String dumpToString(PdfDocument doc) {
        StringBuilder sb = new StringBuilder(HEADER);
        for (PdfStructElem figure : figuresIn(doc.getStructTreeRoot())) {
            Tag tag = Tag.of(figure);
            PdfString alt = figure.getAlt();
            sb.append('\n')
                    .append(tag.objNum())
                    .append(":  # p. ")
                    .append(tag.page())
                    .append("\n  alt: ")
                    .append(quoted(alt != null ? withoutTrailingNul(alt.toUnicodeString()) : ""))
                    .append('\n');
        }
        return sb.toString();
    }

    private static List<PdfStructElem> figuresIn(PdfStructTreeRoot root) {
        List<PdfStructElem> figures = new ArrayList<>();
        if (root != null) collectFigures(root, figures);
        return figures;
    }

    private static void collectFigures(IStructureNode node, List<PdfStructElem> out) {
        List<IStructureNode> kids = node.getKids();
        if (kids == null) return;
        for (IStructureNode kid : kids) {
            if (kid instanceof PdfStructElem elem) {
                if (FIGURE.equals(Tag.of(elem).role())) out.add(elem);
                collectFigures(elem, out);
            }
        }
    }

    /** Drops the C-style terminator Acrobat appends to alt text it writes. */
    private static String withoutTrailingNul(String text) {
        return text.endsWith("\u0000") ? text.substring(0, text.length() - 1) : text;
    }

    /** Renders text as a YAML double-quoted scalar, escaping only what that style requires. */
    private static String quoted(String text) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (Character.isISOControl(c)) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }

    // === Apply ================================================================

    /** Counts of what applying an alt-text file did, one per listed entry. */
    public record ApplyResult(
            int updated, int unchanged, int artifacted, int pending, int unmatched) {}

    /**
     * Applies each entry of the YAML to the Figure with that object number. Entries naming no
     * element, a non-Figure, or an unreadable value are reported via {@code warn} and skipped.
     */
    public static ApplyResult applyFromString(PdfDocument doc, String yaml, Consumer<String> warn) {
        Object loaded = new Yaml().load(yaml);
        if (loaded != null && !(loaded instanceof Map)) {
            throw new IllegalArgumentException("alt-text file must be a mapping of object numbers");
        }
        Map<?, ?> entries = loaded != null ? (Map<?, ?>) loaded : Map.of();
        PdfStructTreeRoot root = doc.getStructTreeRoot();

        int updated = 0, unchanged = 0, artifacted = 0, pending = 0, unmatched = 0;
        for (Map.Entry<?, ?> entry : entries.entrySet()) {
            String label = "#" + entry.getKey();
            PdfStructElem figure = figureFor(root, entry.getKey());
            if (figure == null) {
                warn.accept("no Figure element " + label);
                unmatched++;
                continue;
            }
            if (!(entry.getValue() instanceof Map<?, ?> fields)) {
                warn.accept(label + " needs an alt or artifact field");
                unmatched++;
                continue;
            }
            String alt = fields.get("alt") instanceof String s ? s : "";
            boolean artifact = Boolean.TRUE.equals(fields.get("artifact"));

            if (artifact && !alt.isBlank()) {
                warn.accept(label + " has both alt and artifact; pick one");
                unmatched++;
            } else if (artifact) {
                if (ARTIFACT_SCRIBBLE.equals(Tag.of(figure).scribble())) {
                    unchanged++;
                } else {
                    Tag.of(figure).scribble(ARTIFACT_SCRIBBLE);
                    artifacted++;
                }
            } else if (alt.isBlank()) {
                pending++;
            } else if (figure.getAlt() != null && alt.equals(figure.getAlt().toUnicodeString())) {
                unchanged++;
            } else {
                figure.setAlt(new PdfString(alt, PdfEncodings.UNICODE_BIG));
                updated++;
            }
        }
        return new ApplyResult(updated, unchanged, artifacted, pending, unmatched);
    }

    /** The Figure element the YAML key names, or null when the key names no Figure. */
    private static PdfStructElem figureFor(PdfStructTreeRoot root, Object key) {
        if (root == null || !(key instanceof Integer objNum)) return null;
        PdfStructElem elem = StructTree.findByObjNumber(root, objNum);
        return elem != null && FIGURE.equals(Tag.of(elem).role()) ? elem : null;
    }
}
