// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.fixes;

import static org.junit.jupiter.api.Assertions.*;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import net.boyechko.pdf.autoa11y.document.DocContext;
import net.boyechko.pdf.autoa11y.issue.IssueFix;
import org.junit.jupiter.api.Test;

class RepairListFixTest {

    @Test
    void appliesStepsByPriorityThenTheRebuild() throws Exception {
        List<String> applied = new ArrayList<>();
        RepairListFix fix =
                new RepairListFix(
                        List.of(new StepFix("wrap", 10, applied), new StepFix("split", 5, applied)),
                        new StepFix("rebuild", 40, applied));

        fix.apply(null);

        assertEquals(List.of("split", "wrap", "rebuild"), applied);
    }

    @Test
    void isPartialOnlyWithoutARebuild() {
        List<String> applied = new ArrayList<>();
        List<IssueFix> steps = List.of(new StepFix("split", 5, applied));

        assertTrue(new RepairListFix(steps, null).isPartial());
        assertFalse(new RepairListFix(steps, new StepFix("rebuild", 40, applied)).isPartial());
    }

    @Test
    void touchesEveryElementItsFixesTouch() {
        try (PdfDocument pdfDoc = new PdfDocument(new PdfWriter(new ByteArrayOutputStream()))) {
            pdfDoc.setTagged();
            PdfStructElem first = new PdfStructElem(pdfDoc, PdfName.P);
            PdfStructElem second = new PdfStructElem(pdfDoc, PdfName.P);
            List<String> applied = new ArrayList<>();
            RepairListFix fix =
                    new RepairListFix(
                            List.of(new StepFix("split", 5, applied, first)),
                            new StepFix("rebuild", 40, applied, first, second));

            assertEquals(List.of(first, second), fix.touchedElements());
        }
    }

    @Test
    void failedStepDoesNotStopTheRest() {
        List<String> applied = new ArrayList<>();
        RepairListFix fix =
                new RepairListFix(
                        List.of(
                                new StepFix("split", 5, applied) {
                                    @Override
                                    public void apply(DocContext ctx) {
                                        throw new IllegalStateException("cannot split");
                                    }
                                },
                                new StepFix("wrap", 10, applied)),
                        new StepFix("rebuild", 40, applied));

        assertThrows(Exception.class, () -> fix.apply(null));
        assertEquals(List.of("wrap", "rebuild"), applied);
    }

    /** A fix that records its name when applied. */
    private static class StepFix implements IssueFix {
        private final String name;
        private final int priority;
        private final List<String> applied;
        private final List<PdfStructElem> touched;

        StepFix(String name, int priority, List<String> applied, PdfStructElem... touched) {
            this.name = name;
            this.priority = priority;
            this.applied = applied;
            this.touched = List.of(touched);
        }

        @Override
        public int priority() {
            return priority;
        }

        @Override
        public void apply(DocContext ctx) {
            applied.add(name);
        }

        @Override
        public List<PdfStructElem> touchedElements() {
            return touched;
        }

        @Override
        public String describe() {
            return name;
        }
    }
}
