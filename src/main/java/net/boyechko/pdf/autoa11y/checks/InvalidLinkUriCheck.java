// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.checks;

import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import com.itextpdf.kernel.pdf.tagging.PdfStructTreeRoot;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Link;
import net.boyechko.pdf.autoa11y.document.ObjectRef;
import net.boyechko.pdf.autoa11y.document.StructTree;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.fixes.EncodeLinkUriFix;
import net.boyechko.pdf.autoa11y.issue.Issue;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import net.boyechko.pdf.autoa11y.issue.IssueSev;
import net.boyechko.pdf.autoa11y.issue.IssueType;
import net.boyechko.pdf.autoa11y.validation.StructTreeCheck;
import net.boyechko.pdf.autoa11y.validation.Visit;

/**
 * Detects Link elements whose URI is not a plausible http(s) web address or mailto: address. URIs
 * that only need percent-encoding (e.g. a raw space) are fixed; the rest are scribbled for review.
 */
public class InvalidLinkUriCheck extends StructTreeCheck {

    /** Tag prefix written to /T on offending elements and cleared on each run. */
    static final String CHECK_SCRIBBLE_PREFIX = "LINK_URI";

    private final IssueList issues = new IssueList();

    @Override
    public String name() {
        return "Invalid Link URI Check";
    }

    @Override
    public String description() {
        return "Link elements should point to valid web or email addresses";
    }

    @Override
    public void beforeTraversal(DocContext docCtx) {
        PdfStructTreeRoot root = docCtx.doc().getStructTreeRoot();
        if (root != null && StructTree.clearScribbleSegmentsInTree(root, CHECK_SCRIBBLE_PREFIX)) {
            markDocChanged();
        }
    }

    @Override
    public void afterTraversal(DocContext docCtx) {
        if (!issues.isEmpty()) {
            markDocChanged();
        }
    }

    @Override
    public boolean enterElement(Visit visit) {
        PdfStructElem node = visit.node();
        if (!PdfName.Link.equals(node.getRole())) {
            return true;
        }

        List<ObjectRef> objRefs = Tag.of(node).objectRefs();
        if (objRefs.isEmpty()) {
            return true;
        }
        PdfDictionary annotDict = objRefs.getFirst().referencedObject();
        if (annotDict == null) {
            return true;
        }

        String uri = Link.getUri(annotDict);
        if (uri == null || Link.isValidLinkUri(uri)) {
            return true;
        }

        if (Link.isValidLinkUri(Link.encodeIllegalUriChars(uri))) {
            issues.add(
                    new Issue(
                            IssueType.INVALID_LINK_URI,
                            IssueSev.WARNING,
                            visit.locus(),
                            "Link URI has unencoded characters: " + uri,
                            new EncodeLinkUriFix(node)));
            return true;
        }

        String scribble = CHECK_SCRIBBLE_PREFIX + " invalid: " + uri;
        Tag.of(node).stamp(scribble);

        issues.add(
                new Issue(
                        IssueType.INVALID_LINK_URI,
                        IssueSev.WARNING,
                        visit.locus(),
                        "Link has invalid URI: " + uri));
        return true;
    }

    @Override
    public IssueList getIssues() {
        return issues;
    }
}
