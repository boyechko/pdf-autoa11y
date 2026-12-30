// Extract a page range into a new tagged PDF, preserving the structure tree.
//
// Normally driven by tools/extract-pages.sh, which picks the output name. On
// its own:
//
//   tools/run ExtractPages <in.pdf> <out.pdf> <firstPage> <lastPage>
//
// copyPagesTo carries the structure subtree for the copied pages when the
// destination is marked tagged. Keep plain titles and pending instructions,
// but drop workflow notes: object numbers change in the copy. Link annotations
// survive; AcroForm fields do not, which no fixture has needed so far.

import com.itextpdf.io.font.PdfEncodings;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.PdfString;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.tagging.IStructureNode;
import com.itextpdf.kernel.pdf.tagging.PdfStructElem;
import java.util.ArrayList;

public class ExtractPages {
    public static void main(String[] args) throws Exception {
        if (args.length != 4) {
            System.err.println("usage: ExtractPages <in.pdf> <out.pdf> <firstPage> <lastPage>");
            System.exit(2);
        }
        int first = Integer.parseInt(args[2]);
        int last = Integer.parseInt(args[3]);

        try (PdfDocument src = new PdfDocument(new PdfReader(args[0]));
                PdfDocument dst = new PdfDocument(new PdfWriter(args[1]))) {
            if (last > src.getNumberOfPages()) {
                System.err.println(
                        "page "
                                + last
                                + " is past the end of "
                                + args[0]
                                + " ("
                                + src.getNumberOfPages()
                                + " pages)");
                System.exit(1);
            }
            dst.setTagged();
            src.copyPagesTo(first, last, dst);
            stripScribbles(dst.getStructTreeRoot(), false);
        }
        System.out.println("extracted pages " + first + "-" + last + " into " + args[1]);
    }

    // Mirror DocValue.Scribble's segment syntax. Standalone tools cannot
    // depend on application classes. REORDER N belongs to the parent's
    // !REORDER_KIDS instruction, so keep it only under that instruction.
    private static void stripScribbles(IStructureNode parent, boolean reorderKids) {
        for (IStructureNode kid : parent.getKids()) {
            if (!(kid instanceof PdfStructElem elem)) continue;
            var dict = elem.getPdfObject();
            PdfString title = dict.getAsString(PdfName.T);
            boolean reorder = false;
            String raw = title == null ? "" : title.toUnicodeString();
            if (raw.startsWith("__")) {
                String prefix = raw.startsWith("__:") ? "__:" : "__";
                var kept = new ArrayList<String>();
                for (String segment : raw.substring(prefix.length()).split(" // ")) {
                    if (segment.startsWith("!")
                            || (reorderKids && segment.matches("REORDER\\s+\\d+"))) {
                        kept.add(segment);
                    }
                }
                reorder = kept.contains("!REORDER_KIDS");
                if (kept.isEmpty()) {
                    dict.remove(PdfName.T);
                } else {
                    String cleaned = prefix + String.join(" // ", kept);
                    if (!cleaned.equals(raw)) {
                        dict.put(PdfName.T, new PdfString(cleaned, PdfEncodings.UNICODE_BIG));
                    }
                }
            }
            stripScribbles(elem, reorder);
        }
    }
}
