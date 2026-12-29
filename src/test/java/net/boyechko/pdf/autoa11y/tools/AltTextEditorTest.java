// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.tools;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.io.font.PdfEncodings;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.PdfString;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocValue.Scribble;
import net.boyechko.pdf.autoa11y.document.Tag;
import org.junit.jupiter.api.Test;

class AltTextEditorTest {

    @Test
    void dumpListsEachFigureWithItsPageAndExistingAlt() throws Exception {
        try (PdfDocument doc = newTaggedDocument()) {
            PdfPage page2 = doc.addNewPage();
            PdfStructElem docElem = documentElem(doc);
            PdfStructElem blank = addKid(doc, docElem, PdfName.Figure, doc.getPage(1));
            PdfStructElem described = addKid(doc, docElem, PdfName.Figure, page2);
            described.setAlt(new PdfString("A \"quoted\" photo"));
            addKid(doc, docElem, PdfName.P, page2);

            String dump = AltTextEditor.dumpToString(doc);

            assertTrue(dump.contains(objNum(blank) + ":  # p. 1\n  alt: \"\"\n"), dump);
            assertTrue(
                    dump.contains(
                            objNum(described) + ":  # p. 2\n  alt: \"A \\\"quoted\\\" photo\"\n"),
                    dump);
            assertEquals(2, dump.lines().filter(l -> l.matches("\\d+:.*")).count(), dump);
        }
    }

    @Test
    void dumpOmitsTrailingNulThatAcrobatAppendsToAlt() throws Exception {
        try (PdfDocument doc = newTaggedDocument()) {
            PdfStructElem figure = addKid(doc, documentElem(doc), PdfName.Figure, doc.getPage(1));
            figure.setAlt(new PdfString("UW Medicine logo\u0000"));

            String dump = AltTextEditor.dumpToString(doc);

            assertTrue(dump.contains("  alt: \"UW Medicine logo\"\n"), dump);
        }
    }

    @Test
    void applySetsUnicodeAltOnListedFigure() throws Exception {
        try (PdfDocument doc = newTaggedDocument()) {
            PdfStructElem figure = addKid(doc, documentElem(doc), PdfName.Figure, doc.getPage(1));

            AltTextEditor.ApplyResult result =
                    AltTextEditor.applyFromString(
                            doc,
                            objNum(figure) + ":\n  alt: >-\n    Café “terrace”\n    at dusk\n",
                            msg -> {});

            assertEquals("Café “terrace” at dusk", figure.getAlt().toUnicodeString());
            assertEquals(1, result.updated());
        }
    }

    @Test
    void applyLeavesFigureWithBlankAltUntouched() throws Exception {
        try (PdfDocument doc = newTaggedDocument()) {
            PdfStructElem figure = addKid(doc, documentElem(doc), PdfName.Figure, doc.getPage(1));
            figure.setAlt(new PdfString("Existing"));

            AltTextEditor.ApplyResult result =
                    AltTextEditor.applyFromString(
                            doc, objNum(figure) + ":\n  alt: \"\"\n", m -> {});

            assertEquals("Existing", figure.getAlt().toUnicodeString());
            assertEquals(1, result.pending());
            assertEquals(0, result.updated());
        }
    }

    @Test
    void applyScribblesArtifactInstructionForDecorativeFigure() throws Exception {
        try (PdfDocument doc = newTaggedDocument()) {
            PdfStructElem figure = addKid(doc, documentElem(doc), PdfName.Figure, doc.getPage(1));

            AltTextEditor.ApplyResult result =
                    AltTextEditor.applyFromString(
                            doc, objNum(figure) + ":\n  artifact: true\n", msg -> {});

            assertEquals(Scribble.user("!ARTIFACT"), Tag.of(figure).scribble());
            assertNull(figure.getAlt());
            assertEquals(1, result.artifacted());
        }
    }

    @Test
    void applyReportsUnknownAndNonFigureKeysWithoutChangingThem() throws Exception {
        try (PdfDocument doc = newTaggedDocument()) {
            PdfStructElem para = addKid(doc, documentElem(doc), PdfName.P, doc.getPage(1));
            List<String> warnings = new ArrayList<>();

            AltTextEditor.ApplyResult result =
                    AltTextEditor.applyFromString(
                            doc,
                            objNum(para) + ":\n  alt: Text\n99999:\n  alt: Text\n",
                            warnings::add);

            assertNull(para.getAlt());
            assertEquals(2, result.unmatched());
            assertEquals(2, warnings.size());
        }
    }

    @Test
    void reapplyingTheSameFileChangesNothing() throws Exception {
        try (PdfDocument doc = newTaggedDocument()) {
            PdfStructElem figure = addKid(doc, documentElem(doc), PdfName.Figure, doc.getPage(1));
            figure.setAlt(new PdfString("Ünïcode photo", PdfEncodings.UNICODE_BIG));

            String dump = AltTextEditor.dumpToString(doc);
            AltTextEditor.ApplyResult result = AltTextEditor.applyFromString(doc, dump, msg -> {});

            assertEquals(1, result.unchanged());
            assertEquals(0, result.updated());
        }
    }

    // === Helpers ==============================================================

    private static PdfDocument newTaggedDocument() {
        PdfDocument doc = new PdfDocument(new PdfWriter(new ByteArrayOutputStream()));
        doc.setTagged();
        doc.addNewPage();
        doc.getStructTreeRoot().addKid(new PdfStructElem(doc, PdfName.Document));
        return doc;
    }

    private static PdfStructElem documentElem(PdfDocument doc) {
        return (PdfStructElem) doc.getStructTreeRoot().getKids().get(0);
    }

    private static PdfStructElem addKid(
            PdfDocument doc, PdfStructElem parent, PdfName role, PdfPage page) {
        PdfStructElem kid = new PdfStructElem(doc, role, page);
        parent.addKid(kid);
        return kid;
    }

    private static int objNum(PdfStructElem elem) {
        return Tag.of(elem).objNum();
    }
}
