// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes.instruction;

import static net.boyechko.pdf.autoa11y.fixes.instruction.ScribbledInstruction.receipt;

import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.fixes.SplitLinesFix;

/**
 * {@code !SPLIT_LINES [chain] [spec]}: delegates to SplitLinesFix to split the element's blocks at
 * line boundaries. The chain, when given, is the structure each item gets (see SplitLinesFix); the
 * spec is a line count or per-item counts.
 */
record SplitLinesInstruction(String chain, String spec) implements ScribbledInstruction {

    @Override
    public String apply(DocContext ctx, PdfStructElem element) throws Exception {
        List<String> roles = chain == null ? List.of() : TagTemplate.parseChain(chain);
        new SplitLinesFix(element, roles, spec).apply(ctx);
        return receipt(
                Stream.of("SPLIT_LINES", chain, spec)
                        .filter(Objects::nonNull)
                        .collect(Collectors.joining(" ")));
    }
}
