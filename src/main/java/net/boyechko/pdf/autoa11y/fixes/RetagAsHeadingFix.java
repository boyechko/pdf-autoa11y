// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.DocValue.Scribble;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueMsg;

/** Marks a P for retagging as a heading of the given level. */
public class RetagAsHeadingFix implements IssueFix {

    private final PdfStructElem element;
    private final PdfName headingLevel;

    public RetagAsHeadingFix(PdfStructElem element, PdfName headingLevel) {
        this.element = element;
        this.headingLevel = headingLevel;
    }

    @Override
    public List<PdfStructElem> touchedElements() {
        return List.of(element);
    }

    @Override
    public void apply(DocContext ctx) {
        if (!"P".equals(Tag.of(element).role())) {
            return;
        }
        Tag.of(element).scribble(Scribble.tool("!SET_ROLE " + headingLevel.getValue()));
    }

    @Override
    public String describe() {
        return "Marked for retagging as " + headingLevel.getValue();
    }

    @Override
    public IssueMsg describeLocated(DocContext ctx) {
        return new IssueMsg(describe(), Locus.atElem(ctx, element));
    }

    @Override
    public String groupLabel() {
        return "Paragraphs marked for retagging as headings";
    }
}
