// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.DocValue.Scribble;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueMsg;

/** Marks an element for artifacting by a later ScribbledInstructionCheck run. */
public class MarkAsArtifactFix implements IssueFix {

    private final PdfStructElem element;

    public MarkAsArtifactFix(PdfStructElem element) {
        this.element = element;
    }

    @Override
    public List<PdfStructElem> touchedElements() {
        return List.of(element);
    }

    @Override
    public void apply(DocContext ctx) {
        Tag.of(element).scribble(Scribble.tool("!ARTIFACT"));
    }

    @Override
    public String describe() {
        return "Marked for artifacting";
    }

    @Override
    public IssueMsg describeLocated(DocContext ctx) {
        return new IssueMsg(describe(), Locus.atElem(ctx, element));
    }

    @Override
    public String groupLabel() {
        return "Elements marked for artifacting";
    }
}
