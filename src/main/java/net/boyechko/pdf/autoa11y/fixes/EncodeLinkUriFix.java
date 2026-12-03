// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfString;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import com.itextpdf.kernel.pdf.tagging.PdfStructTreeRoot;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Link;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.document.ObjectRef;
import net.boyechko.pdf.autoa11y.document.StructTree;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueMsg;

/** Percent-encodes characters a Link's URI action may not contain verbatim, such as spaces. */
public class EncodeLinkUriFix implements IssueFix {

    private final PdfStructElem link;
    private final int linkObjNum;
    private String encodedUri;

    public EncodeLinkUriFix(PdfStructElem linkElem) {
        this.link = linkElem;
        this.linkObjNum = Tag.of(linkElem).objNum();
    }

    @Override
    public List<PdfStructElem> touchedElements() {
        return List.of(link);
    }

    @Override
    public void apply(DocContext ctx) throws Exception {
        PdfStructTreeRoot root = ctx.doc().getStructTreeRoot();
        if (root == null) {
            return;
        }
        PdfStructElem linkElem = StructTree.findByObjNumber(root, linkObjNum);
        if (linkElem == null) {
            return;
        }
        List<ObjectRef> objRefs = Tag.of(linkElem).objectRefs();
        if (objRefs.isEmpty() || objRefs.getFirst().referencedObject() == null) {
            return;
        }
        PdfDictionary annotDict = objRefs.getFirst().referencedObject();
        String uri = Link.getUri(annotDict);
        if (uri == null) {
            return;
        }

        encodedUri = Link.encodeIllegalUriChars(uri);
        if (!encodedUri.equals(uri)) {
            annotDict.getAsDictionary(PdfName.A).put(PdfName.URI, new PdfString(encodedUri));
        }
    }

    @Override
    public String describe() {
        return encodedUri == null
                ? "Percent-encoded Link URI"
                : "Encoded Link URI as " + encodedUri;
    }

    @Override
    public IssueMsg describeLocated(DocContext ctx) {
        return new IssueMsg(
                describe(ctx), Locus.atObj(linkObjNum, null, Locus.ObjKind.STRUCT_ELEM));
    }
}
