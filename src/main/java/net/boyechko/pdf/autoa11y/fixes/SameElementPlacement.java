// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;

/**
 * Keeps every split item in the element itself, so each item becomes only its own marked-content
 * block. The splitter appends each item's MCRs in reading order, moving later kids to the end.
 */
final class SameElementPlacement implements ItemPlacement {

    @Override
    public PdfStructElem placeFirst(PdfStructElem element, PdfPage page) {
        return element;
    }

    @Override
    public PdfStructElem placeNext(PdfStructElem previous, PdfPage page) {
        return previous;
    }
}
