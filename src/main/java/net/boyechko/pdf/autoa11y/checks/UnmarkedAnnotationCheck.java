// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.annot.PdfAnnotation;
import java.util.Set;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Format;
import net.boyechko.pdf.autoa11y.document.Link;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.fixes.TagAnnotationFix;
import net.boyechko.pdf.autoa11y.fixes.TagLinkFix;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueSev;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import net.boyechko.pdf.autoa11y.validation.DocumentCheck;

/** Detects links, sticky notes and other annotations missing from the structure tree. */
public class UnmarkedAnnotationCheck extends DocumentCheck {
    /** Subtypes that PDF/UA keeps out of the tree, plus Widget, which needs a Form tag instead. */
    private static final Set<PdfName> SKIPPED_SUBTYPES =
            Set.of(PdfName.Popup, PdfName.PrinterMark, PdfName.TrapNet, PdfName.Widget);

    @Override
    public String name() {
        return "Unmarked Annotation Check";
    }

    @Override
    public String description() {
        return "Detects annotations that are not tagged as structure elements";
    }

    @Override
    public String passedMessage() {
        return "All annotations are tagged";
    }

    @Override
    public String failedMessage() {
        return "Some annotations are not tagged";
    }

    @Override
    public IssueList findIssues(DocContext ctx) {
        IssueList issues = new IssueList();
        for (int pageNum = 1; pageNum <= ctx.doc().getNumberOfPages(); pageNum++) {
            for (PdfAnnotation annot : ctx.doc().getPage(pageNum).getAnnotations()) {
                if (needsTag(annot)) {
                    issues.add(issueFor(annot.getPdfObject(), pageNum));
                }
            }
        }
        return issues;
    }

    private static boolean needsTag(PdfAnnotation annot) {
        PdfName subtype = annot.getSubtype();
        return subtype != null
                && !SKIPPED_SUBTYPES.contains(subtype)
                && !annot.hasFlag(PdfAnnotation.HIDDEN)
                && !annot.getPdfObject().containsKey(PdfName.StructParent);
    }

    private static Issue issueFor(PdfDictionary annotDict, int pageNum) {
        boolean isLink = PdfName.Link.equals(annotDict.getAsName(PdfName.Subtype));
        IssueFix fix =
                isLink
                        ? new TagLinkFix(annotDict, pageNum)
                        : new TagAnnotationFix(annotDict, pageNum);
        var ref = annotDict.getIndirectReference();
        Locus where =
                ref != null
                        ? Locus.atObj(ref.getObjNumber(), pageNum, Locus.ObjKind.ANNOT)
                        : Locus.atPage(pageNum);
        return new Issue(
                IssueType.UNMARKED_ANNOTATION,
                IssueSev.ERROR,
                where,
                "Untagged " + describe(annotDict),
                fix);
    }

    /** Names an annotation by subtype and object number, plus a link's target. */
    private static String describe(PdfDictionary annotDict) {
        StringBuilder sb =
                new StringBuilder(annotDict.getAsName(PdfName.Subtype).getValue())
                        .append(" annotation");
        var ref = annotDict.getIndirectReference();
        if (ref != null) {
            sb.append(' ').append(Format.objNum(ref.getObjNumber()));
        }
        String uri = Link.getUri(annotDict);
        if (uri != null) {
            sb.append(" to ").append(Format.truncate(uri));
        }
        return sb.toString();
    }
}
