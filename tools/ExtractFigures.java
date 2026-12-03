// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later

import com.itextpdf.kernel.geom.Matrix;
import com.itextpdf.kernel.pdf.PdfArray;
import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfNumber;
import com.itextpdf.kernel.pdf.PdfObject;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.EventType;
import com.itextpdf.kernel.pdf.canvas.parser.PdfCanvasProcessor;
import com.itextpdf.kernel.pdf.canvas.parser.data.IEventData;
import com.itextpdf.kernel.pdf.canvas.parser.data.ImageRenderInfo;
import com.itextpdf.kernel.pdf.canvas.parser.listener.IEventListener;
import com.itextpdf.kernel.pdf.xobject.PdfImageXObject;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;

/**
 * Extracts the image XObjects drawn inside given Figure struct elements.
 *
 * <p>Usage: ExtractFigures INPUT.pdf OUTDIR OBJNUM:PAGE...
 *
 * <p>Writes OUTDIR/p_PAGE_id_OBJNUM.jpg, with PAGE zero-padded to 3 digits so files sort in page
 * order, oriented as the page shows it (the stored image may be flipped and flipped back by its
 * placement matrix); a Figure drawing several images gets _a, _b, ... suffixes. Rotated placements
 * are reported but not undone.
 */
public class ExtractFigures {
    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            System.err.println("usage: ExtractFigures INPUT.pdf OUTDIR OBJNUM:PAGE...");
            System.exit(2);
        }
        System.setProperty("java.awt.headless", "true");
        Path outDir = Path.of(args[1]);
        Files.createDirectories(outDir);
        try (PdfDocument pdf = new PdfDocument(new PdfReader(args[0]))) {
            for (int i = 2; i < args.length; i++) {
                String[] parts = args[i].replace("#", "").split(":");
                extract(pdf, Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), outDir);
            }
        }
    }

    private static void extract(PdfDocument pdf, int objNum, int pageNum, Path outDir)
            throws Exception {
        PdfDictionary elem = (PdfDictionary) pdf.getPdfObject(objNum);
        PdfDictionary page = pdf.getPage(pageNum).getPdfObject();
        Set<Integer> mcids = new HashSet<>();
        collectMcids(elem, elem.getAsDictionary(PdfName.Pg), page, mcids);

        List<ImageRenderInfo> images = new ArrayList<>();
        IEventListener listener =
                new IEventListener() {
                    @Override
                    public void eventOccurred(IEventData data, EventType type) {
                        ImageRenderInfo info = (ImageRenderInfo) data;
                        if (mcids.stream().anyMatch(m -> info.hasMcid(m, false))) {
                            images.add(info);
                        }
                    }

                    @Override
                    public Set<EventType> getSupportedEvents() {
                        return Set.of(EventType.RENDER_IMAGE);
                    }
                };
        new PdfCanvasProcessor(listener).processPageContent(pdf.getPage(pageNum));

        if (images.isEmpty()) {
            System.err.printf("#%d p.%d: no images found (MCIDs %s)%n", objNum, pageNum, mcids);
        }
        for (int i = 0; i < images.size(); i++) {
            String suffix = images.size() > 1 ? "_" + (char) ('a' + i) : "";
            Path out = outDir.resolve(String.format("p_%03d_id_%d%s.jpg", pageNum, objNum, suffix));
            writeUpright(images.get(i), out);
            System.out.println(out);
        }
    }

    /**
     * Writes the image as JPEG the way the page shows it, undoing any flip in its placement. Stored
     * JPEGs that need no flip are copied byte for byte to avoid re-encoding.
     */
    private static void writeUpright(ImageRenderInfo info, Path out) throws Exception {
        PdfImageXObject img = info.getImage();
        byte[] bytes = img.getImageBytes(true);
        Matrix ctm = info.getImageCtm();
        boolean flipX = ctm.get(Matrix.I11) < 0;
        boolean flipY = ctm.get(Matrix.I22) < 0;
        if (ctm.get(Matrix.I12) != 0 || ctm.get(Matrix.I21) != 0) {
            System.err.printf("%s: placed rotated, written unrotated (%s)%n", out, ctm);
        }
        if (!flipX && !flipY && "jpg".equals(img.identifyImageFileExtension())) {
            Files.write(out, bytes);
            return;
        }
        BufferedImage src = ImageIO.read(new ByteArrayInputStream(bytes));
        int w = src.getWidth(), h = src.getHeight();
        BufferedImage dst = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
        g.drawImage(src, flipX ? w : 0, flipY ? h : 0, flipX ? -w : w, flipY ? -h : h, null);
        g.dispose();
        ImageIO.write(dst, "jpg", out.toFile());
    }

    /** Gathers MCIDs on the given page from an element's /K, descending into child elements. */
    private static void collectMcids(
            PdfDictionary elem, PdfDictionary inheritedPg, PdfDictionary page, Set<Integer> out) {
        PdfDictionary pg = elem.getAsDictionary(PdfName.Pg);
        if (pg == null) {
            pg = inheritedPg;
        }
        PdfObject k = elem.get(PdfName.K);
        if (k == null) {
            return;
        }
        List<PdfObject> kids = new ArrayList<>();
        if (k instanceof PdfArray arr) {
            for (int i = 0; i < arr.size(); i++) {
                kids.add(arr.get(i));
            }
        } else {
            kids.add(k);
        }
        for (PdfObject kid : kids) {
            if (kid instanceof PdfNumber n) {
                if (pg == null || pg.equals(page)) {
                    out.add(n.intValue());
                }
            } else if (kid instanceof PdfDictionary d) {
                PdfName type = d.getAsName(PdfName.Type);
                if (PdfName.MCR.equals(type)) {
                    PdfDictionary mcrPg = d.getAsDictionary(PdfName.Pg);
                    if (mcrPg == null) {
                        mcrPg = pg;
                    }
                    if (mcrPg == null || mcrPg.equals(page)) {
                        out.add(d.getAsNumber(PdfName.MCID).intValue());
                    }
                } else if (!PdfName.OBJR.equals(type)) {
                    collectMcids(d, pg, page, out);
                }
            }
        }
    }
}
