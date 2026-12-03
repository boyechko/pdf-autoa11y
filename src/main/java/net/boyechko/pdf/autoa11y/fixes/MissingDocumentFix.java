// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import com.itextpdf.kernel.pdf.PdfArray;
import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfObject;
import com.itextpdf.kernel.pdf.tagging.IStructureNode;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import com.itextpdf.kernel.pdf.tagging.PdfStructTreeRoot;
import java.util.ArrayList;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.Locus;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import net.boyechko.pdf.autoa11y.issue.IssueMsg;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Ensures the structure tree has a top-level Document element. */
public class MissingDocumentFix implements IssueFix {
    private static final Logger logger = LoggerFactory.getLogger(MissingDocumentFix.class);

    private int elementsWrapped = 0;

    @Override
    public List<PdfStructElem> touchedElements() {
        return List.of();
    }

    @Override
    public void apply(DocContext ctx) throws Exception {
        PdfStructTreeRoot root = ctx.doc().getStructTreeRoot();
        if (root == null) {
            return;
        }

        ensureDocumentWrapper(ctx, root);
    }

    private PdfStructElem ensureDocumentWrapper(DocContext ctx, PdfStructTreeRoot root) {
        List<IStructureNode> kids = root.getKids();
        if (kids == null || kids.isEmpty()) {
            return root.addKid(new PdfStructElem(ctx.doc(), PdfName.Document));
        }

        for (IStructureNode kid : kids) {
            if (kid instanceof PdfStructElem elem) {
                if (elem.getRole() == PdfName.Document) {
                    return elem;
                }
            }
        }

        List<PdfStructElem> elementsToMove = new ArrayList<>();
        for (IStructureNode kid : kids) {
            if (kid instanceof PdfStructElem elem) {
                elementsToMove.add(elem);
            }
        }

        PdfStructElem document = root.addKid(new PdfStructElem(ctx.doc(), PdfName.Document));

        PdfDictionary rootDict = root.getPdfObject();
        PdfObject kObj = rootDict.get(PdfName.K);

        if (kObj instanceof PdfArray kArray) {
            // Remove all elements except Document from the K array
            List<PdfObject> toRemove = new ArrayList<>();
            for (int i = 0; i < kArray.size(); i++) {
                PdfObject obj = kArray.get(i);
                if (obj != document.getPdfObject()
                        && !obj.equals(document.getPdfObject().getIndirectReference())) {
                    toRemove.add(obj);
                }
            }
            for (PdfObject obj : toRemove) {
                kArray.remove(obj);
            }
        }

        for (PdfStructElem elem : elementsToMove) {
            document.addKid(elem);
        }

        elementsWrapped = elementsToMove.size();
        logger.debug("Wrapped {} element(s) in Document", elementsWrapped);

        return document;
    }

    // TODO: It would be nice if this could use onDetail()
    @Override
    public String describe() {
        if (elementsWrapped > 0) {
            return "Set up document structure: wrapped "
                    + elementsWrapped
                    + " element(s) in Document";
        }
        return "Set up document structure";
    }

    @Override
    public String describe(DocContext ctx) {
        return describe();
    }

    @Override
    public IssueMsg describeLocated(DocContext ctx) {
        return new IssueMsg(describe(ctx), Locus.none());
    }
}
