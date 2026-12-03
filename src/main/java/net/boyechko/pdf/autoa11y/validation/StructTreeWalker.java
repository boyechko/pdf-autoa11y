// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.validation;

import com.itextpdf.kernel.pdf.tagging.IStructureNode;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import com.itextpdf.kernel.pdf.tagging.PdfStructTreeRoot;
import java.util.ArrayList;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.document.StructTree;
import net.boyechko.pdf.autoa11y.document.Tag;
import net.boyechko.pdf.autoa11y.issue.IssueList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Walks the PDF structure tree once, invoking one or more visitors at each node. Subtrees the user
 * has marked verified (see {@link net.boyechko.pdf.autoa11y.document.DocValue.Scribble#isVerified})
 * are not visited, though a check visiting their parent still sees them among its kids; keeping
 * fixes off them is {@link net.boyechko.pdf.autoa11y.issue.IssueList#excludingVerifiedTouches}'s
 * job. When {@link DocContext#scopeObjNum} is set, the walk starts at that element instead of the
 * tree root, confining every visitor to its subtree.
 */
public class StructTreeWalker {
    private static final Logger logger = LoggerFactory.getLogger(StructTreeWalker.class);

    private final List<StructTreeCheck> visitors = new ArrayList<>();

    private PdfStructTreeRoot root;
    private DocContext docCtx;
    private int globalIndex;
    private int scopeObjNum;

    public StructTreeWalker addVisitor(StructTreeCheck visitor) {
        visitors.add(visitor);
        return this;
    }

    /** Confines the walk to the subtree rooted at {@code objNum} (0 for the whole tree). */
    public StructTreeWalker scopeTo(int objNum) {
        this.scopeObjNum = objNum;
        return this;
    }

    public IssueList walk(PdfStructTreeRoot root, DocContext docCtx) {
        this.root = root;
        this.docCtx = docCtx;
        this.globalIndex = 0;

        for (StructTreeCheck visitor : visitors) {
            visitor.beforeTraversal(docCtx);
        }

        walkRoot();

        IssueList allIssues = new IssueList();
        for (StructTreeCheck visitor : visitors) {
            visitor.afterTraversal(docCtx);
            allIssues.addAll(visitor.getIssues());
        }

        return allIssues;
    }

    private void walkRoot() {
        if (scopeObjNum > 0) {
            PdfStructElem scope = StructTree.findByObjNumber(root, scopeObjNum);
            if (scope == null) {
                logger.warn("Scope element #{} not found; nothing to walk", scopeObjNum);
                return;
            }
            logger.debug("Confining walk to {} #{}", Tag.of(scope).role(), scopeObjNum);
            walkElement(scope, "/", 0);
            return;
        }

        List<IStructureNode> kids = root.getKids();
        if (kids == null) return;

        for (IStructureNode kid : kids) {
            if (kid instanceof PdfStructElem elem) {
                walkElement(elem, "/", 0);
            }
        }
    }

    private void walkElement(PdfStructElem node, String parentPath, int depth) {
        if (Tag.of(node).scribble().isVerified()) {
            logger.debug(
                    "Skipping user-verified subtree at {}{} #{}",
                    parentPath,
                    Tag.of(node).role(),
                    Tag.of(node).objNum());
            return;
        }

        globalIndex++;

        Visit visit = Visit.fromNode(node, parentPath, depth, globalIndex, docCtx);

        // Call enterElement on all visitors; track if any want to skip children
        boolean continueToChildren = true;
        for (StructTreeCheck visitor : visitors) {
            try {
                if (!visitor.enterElement(visit)) {
                    continueToChildren = false;
                }
            } catch (Exception e) {
                logger.error(
                        "Error in visitor {} at {}: {}",
                        visitor.name(),
                        visit.path(),
                        e.getMessage());
            }
        }

        if (continueToChildren) {
            for (PdfStructElem child : visit.children()) {
                walkElement(child, visit.path() + ".", depth + 1);
            }
        }

        for (StructTreeCheck visitor : visitors) {
            try {
                visitor.leaveElement(visit);
            } catch (Exception e) {
                logger.error(
                        "Error in visitor {} leaving {}: {}",
                        visitor.name(),
                        visit.path(),
                        e.getMessage());
            }
        }
    }
}
