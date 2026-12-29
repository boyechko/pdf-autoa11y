// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.document;

import com.itextpdf.io.source.PdfTokenizer;
import com.itextpdf.io.source.RandomAccessFileOrArray;
import com.itextpdf.io.source.RandomAccessSourceFactory;
import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfLiteral;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfNumber;
import com.itextpdf.kernel.pdf.PdfObject;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.PdfResources;
import com.itextpdf.kernel.pdf.PdfStream;
import com.itextpdf.kernel.pdf.canvas.parser.util.PdfCanvasParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntUnaryOperator;

/** Interprets parsed content-stream operations, notably marked-content (BDC/BMC/EMC) operands. */
public final class ContentStream {

    private ContentStream() {}

    /** True if the parsed operands end with the given operator literal. */
    public static boolean isOperator(List<PdfObject> operands, String op) {
        if (operands.isEmpty()) {
            return false;
        }
        return isLiteral(operands.get(operands.size() - 1), op);
    }

    /** True if the object is the given operator or keyword literal. */
    public static boolean isLiteral(PdfObject object, String literalText) {
        return object instanceof PdfLiteral literal && literalText.equals(literal.toString());
    }

    /** Returns a BDC operation's MCID, or null when absent or not a BDC. */
    public static Integer mcidOfBdc(
            List<PdfObject> operands, PdfPage page, PdfResources resources) {
        if (!isOperator(operands, "BDC") || operands.size() < 3) {
            return null;
        }
        return resolveMcid(resolvePropertiesOperand(operands, page), resources);
    }

    /** Returns a BDC operation's tag name (e.g. /P), or null when not a BDC. */
    public static PdfName tagOfBdc(List<PdfObject> operands) {
        if (!isOperator(operands, "BDC") || !(operands.get(0) instanceof PdfName tag)) {
            return null;
        }
        return tag;
    }

    private static PdfObject resolvePropertiesOperand(List<PdfObject> operands, PdfPage page) {
        // BDC uses tag + properties + operator.
        if (operands.size() == 3) {
            return operands.get(1);
        }

        // Some producers emit an indirect reference: /Tag objNum genNum R BDC
        if (operands.size() == 5
                && operands.get(1) instanceof PdfNumber objNum
                && operands.get(2) instanceof PdfNumber
                && isLiteral(operands.get(3), "R")) {
            return page.getDocument().getPdfObject(objNum.intValue());
        }

        return null;
    }

    private static Integer resolveMcid(PdfObject propertiesOperand, PdfResources resources) {
        if (propertiesOperand instanceof PdfDictionary dict) {
            return dict.getAsInt(PdfName.MCID);
        }
        if (propertiesOperand instanceof PdfName name && resources != null) {
            PdfObject propertiesObj = resources.getProperties(name);
            if (propertiesObj instanceof PdfDictionary propertiesDict) {
                return propertiesDict.getAsInt(PdfName.MCID);
            }
        }
        return null;
    }

    // == Marked-content block splitting ==================================

    /** Operators that move the text position to a new line. */
    private static final Set<String> LINE_OPS = Set.of("Td", "TD", "T*", "Tm");

    /** Operators that show text. */
    private static final Set<String> SHOW_OPS = Set.of("Tj", "TJ");

    /** Operators that both move to the next line and show text. */
    private static final Set<String> NEXT_LINE_SHOW_OPS = Set.of("'", "\"");

    /** Operators that paint content, which must not end up outside marked-content blocks. */
    private static final Set<String> PAINT_OPS =
            Set.of("S", "s", "f", "F", "f*", "B", "B*", "b", "b*", "sh", "Do", "BI", "ID", "EI");

    private static final byte[] NO_BYTES = new byte[0];

    /** Effective sizes closer than this (in user-space points) count as the same size. */
    private static final double SIZE_EPS = 0.1;

    /** One text object (BT...ET) inside the block: positions just after the BT and at the ET. */
    public record TextSpan(int afterBt, int etStart) {}

    /**
     * The block's operator geometry: the opening BDC's bytes and byte range, the closing EMC's byte
     * range, the text objects and show operators inside the block, the edits deleting inert
     * marked-content pairs nested in it (see {@link #isInertMarker}), and hazards that rule out
     * relocating the marked-content boundaries.
     */
    public record BlockShape(
            byte[] bdcBytes,
            int bdcStart,
            int bdcEnd,
            int emcStart,
            int emcEnd,
            List<TextSpan> textSpans,
            List<Integer> showOffsets,
            List<Edit> inertMarkerDeletions,
            boolean irregular,
            boolean paintsOutsideText) {}

    /**
     * One marked-content block's split plan: its page, tag, line-split offsets, the subset of those
     * offsets where the effective (matrix-scaled) font size changes from the previous line, whether
     * its BDC opened inside a text object (and where that text object ends), and the block's
     * geometry.
     */
    public record SplitPlan(
            PdfPage page,
            PdfName tag,
            List<Integer> splitOffsets,
            List<Integer> sizeChangeOffsets,
            boolean bdcInsideText,
            int bdcTextEnd,
            BlockShape shape) {}

    /** A byte-level stream edit: replaces deleteLen bytes at offset with the given text. */
    public record Edit(int offset, int deleteLen, byte[] text) {}

    /**
     * Supplies the MCID opening one marked-content block of a segment, where segment 0 is the
     * block's original content and segment i+1 the content after splice i.
     *
     * <p>Called once per block rather than once per segment: each text object must open and close
     * its own marked content, so a segment whose lines straddle text objects needs a block in each,
     * and every block after a segment's first needs an MCID of its own. An implementation either
     * mints one — attaching its marked-content reference to the same element, which then owns
     * several — or refuses, leaving the block unsplittable.
     */
    @FunctionalInterface
    public interface SegmentMcids {
        int nextFor(int segment);

        /**
         * Allows each segment one block only, looking its MCID up by splice index, and refuses a
         * segment that asks for a second — the contract callers owning one marked-content reference
         * per segment can keep.
         */
        static SegmentMcids oneBlockPerSegment(SplitPlan plan, IntUnaryOperator mcidOf) {
            // Segment 0 starts out spent: its first block reuses the original BDC and never asks.
            Set<Integer> spent = new HashSet<>(Set.of(0));
            return segment -> {
                if (!spent.add(segment)) {
                    throw new IllegalStateException(
                            "Splitting the "
                                    + plan.tag().getValue()
                                    + " block is not possible: an item's lines sit in separate"
                                    + " text objects");
                }
                return mcidOf.applyAsInt(segment - 1);
            };
        }
    }

    /**
     * Locates the MCID's BDC...EMC block on the page and plans the line splits. Offsets index the
     * page's content streams joined into one (see {@link PdfPage#getContentBytes()}), since a
     * producer may cut its content mid-operation.
     */
    public static SplitPlan planLineSplit(PdfPage page, int targetMcid) throws IOException {
        SplitPlan plan = planSplitInContent(page, targetMcid);
        if (plan != null) {
            return plan;
        }
        throw new IllegalStateException(
                "Marked-content block for MCID "
                        + targetMcid
                        + " not found on page "
                        + page.getDocument().getPageNumber(page));
    }

    private static SplitPlan planSplitInContent(PdfPage page, int targetMcid) throws IOException {
        byte[] contentBytes = page.getContentBytes();
        if (contentBytes == null || contentBytes.length == 0) {
            return null;
        }

        PdfResources resources = page.getResources();
        RandomAccessFileOrArray source =
                new RandomAccessFileOrArray(
                        new RandomAccessSourceFactory().createSource(contentBytes));
        try (PdfTokenizer tokenizer = new PdfTokenizer(source)) {
            PdfCanvasParser parser = new PdfCanvasParser(tokenizer, resources);
            List<PdfObject> operands = new ArrayList<>();
            boolean insideText = false;

            // Text state carried up to the BDC: the font size persists across BT/ET, so a block
            // that shows text without its own Tf inherits it from here.
            TextPos seed = new TextPos();

            while (true) {
                int opStart = (int) tokenizer.getPosition();
                parser.parse(operands);
                if (operands.isEmpty()) {
                    return null; // stream ended before the block started
                }
                Integer mcid = mcidOfBdc(operands, page, resources);
                if (mcid != null && mcid == targetMcid) {
                    PdfName tag = tagOfBdc(operands);
                    int bdcEnd = (int) tokenizer.getPosition();
                    return scanBlock(
                            page,
                            tag,
                            contentBytes,
                            tokenizer,
                            parser,
                            insideText,
                            opStart,
                            bdcEnd,
                            seed.copy());
                }
                String op = operatorOf(operands);
                seed.apply(op, operands);
                if ("BT".equals(op)) {
                    insideText = true;
                } else if ("ET".equals(op)) {
                    insideText = false;
                }
            }
        } finally {
            source.close();
        }
    }

    /**
     * Scans the found block to its closing EMC, collecting the line-split offsets plus the operator
     * geometry needed to splice without interleaving BT/ET and BDC/EMC pairs.
     */
    private static SplitPlan scanBlock(
            PdfPage page,
            PdfName tag,
            byte[] contentBytes,
            PdfTokenizer tokenizer,
            PdfCanvasParser parser,
            boolean bdcInsideText,
            int bdcStart,
            int bdcEnd,
            TextPos pos)
            throws IOException {
        List<PdfObject> operands = new ArrayList<>();
        int depth = 1;
        boolean lineHasShownText = false;
        int pendingSplit = -1;
        List<Integer> splits = new ArrayList<>();

        boolean insideText = bdcInsideText;
        int bdcTextEnd = Integer.MAX_VALUE;
        List<TextSpan> textSpans = new ArrayList<>();
        int openSpanStart = -1;
        List<Integer> showOffsets = new ArrayList<>();
        boolean irregular = false;
        boolean paintsOutsideText = false;

        // Nested blocks still open, innermost last: true for an inert one, which the split deletes
        // and which neither deepens the block nor hides its lines.
        Deque<Boolean> nested = new ArrayDeque<>();
        List<Edit> inertMarkerDeletions = new ArrayList<>();

        // Per-line size tracking: each line's effective (matrix-scaled) font size is captured at
        // its
        // first show, and adjacent lines are later diffed to find the size-change offsets. A "line"
        // is only started when the text baseline drops (prevLineY), so a horizontal or in-place
        // reposition around an inline font change (e.g. a bolded word) does not count as a new
        // line.
        List<Double> lineSizes = new ArrayList<>();
        boolean lineSizeCaptured = false;
        double prevLineY = Double.NaN;

        while (true) {
            int opStart = (int) tokenizer.getPosition();
            parser.parse(operands);
            if (operands.isEmpty()) {
                return null; // stream ended before the block closed
            }

            String op = operatorOf(operands);
            pos.apply(op, operands);

            if ("BDC".equals(op) || "BMC".equals(op)) {
                boolean inert = isInertMarker(operands);
                nested.push(inert);
                if (inert) {
                    inertMarkerDeletions.add(deletion(opStart, tokenizer));
                } else {
                    depth++;
                    irregular = true; // nested blocks defeat boundary relocation
                }
            } else if ("EMC".equals(op) && !nested.isEmpty()) {
                if (nested.pop()) {
                    inertMarkerDeletions.add(deletion(opStart, tokenizer));
                } else {
                    depth--;
                }
            } else if ("EMC".equals(op)) {
                if (insideText && !bdcInsideText) {
                    irregular = true; // block closes inside a text object it did not open in
                }
                BlockShape shape =
                        new BlockShape(
                                Arrays.copyOfRange(contentBytes, bdcStart, bdcEnd),
                                bdcStart,
                                bdcEnd,
                                opStart,
                                (int) tokenizer.getPosition(),
                                List.copyOf(textSpans),
                                List.copyOf(showOffsets),
                                List.copyOf(inertMarkerDeletions),
                                irregular,
                                paintsOutsideText);
                return new SplitPlan(
                        page,
                        tag,
                        splits,
                        sizeChangeOffsets(splits, lineSizes),
                        bdcInsideText,
                        bdcTextEnd,
                        shape);
            } else if ("BT".equals(op)) {
                if (insideText) {
                    irregular = true;
                }
                insideText = true;
                openSpanStart = (int) tokenizer.getPosition();
            } else if ("ET".equals(op)) {
                insideText = false;
                if (openSpanStart >= 0) {
                    textSpans.add(new TextSpan(openSpanStart, opStart));
                    openSpanStart = -1;
                } else if (bdcInsideText && bdcTextEnd == Integer.MAX_VALUE) {
                    bdcTextEnd = opStart;
                } else {
                    irregular = true;
                }
            } else if (SHOW_OPS.contains(op)) {
                if (insideText) {
                    showOffsets.add(opStart);
                } else {
                    paintsOutsideText = true;
                }
                if (pendingSplit >= 0) {
                    // A pending reposition is only a line break if it dropped the baseline;
                    // otherwise it stayed on the line (a horizontal or in-place move).
                    if (droppedBelow(pos.baselineY(), prevLineY)) {
                        splits.add(pendingSplit);
                        prevLineY = pos.baselineY();
                        lineSizeCaptured = false;
                    }
                    pendingSplit = -1;
                } else if (Double.isNaN(prevLineY)) {
                    prevLineY = pos.baselineY();
                }
                if (!lineSizeCaptured) {
                    lineSizes.add(pos.effSize());
                    lineSizeCaptured = true;
                }
                lineHasShownText = true;
            } else if (NEXT_LINE_SHOW_OPS.contains(op)) {
                if (insideText) {
                    showOffsets.add(opStart);
                } else {
                    paintsOutsideText = true;
                }
                if (pendingSplit >= 0) {
                    splits.add(pendingSplit);
                    pendingSplit = -1;
                    prevLineY = pos.baselineY();
                    lineSizeCaptured = false;
                } else if (depth == 1 && lineHasShownText) {
                    splits.add(opStart);
                    prevLineY = pos.baselineY();
                    lineSizeCaptured = false;
                } else if (Double.isNaN(prevLineY)) {
                    prevLineY = pos.baselineY();
                }
                if (!lineSizeCaptured) {
                    lineSizes.add(pos.effSize());
                    lineSizeCaptured = true;
                }
                lineHasShownText = true;
            } else if (depth == 1 && LINE_OPS.contains(op) && lineHasShownText) {
                // Split before the first positioning operator of the run; further
                // positioning operators belong to the same upcoming line.
                if (pendingSplit < 0) {
                    pendingSplit = opStart;
                    lineHasShownText = false;
                }
            } else if (!insideText && PAINT_OPS.contains(op)) {
                paintsOutsideText = true;
            }
        }
    }

    /**
     * True for a nested BMC, or a BDC with an empty inline property list, that is not an artifact:
     * marked content no structure element can own and that says nothing about its content, such as
     * the {@code /P <<>>BDC} Word's PDFMaker leaves inside blocks Acrobat later tags. Deleting the
     * pair changes nothing for readers.
     */
    private static boolean isInertMarker(List<PdfObject> operands) {
        if (!(operands.get(0) instanceof PdfName tag) || PdfName.Artifact.equals(tag)) {
            return false;
        }
        return switch (operatorOf(operands)) {
            case "BMC" -> true;
            case "BDC" -> operands.get(1) instanceof PdfDictionary dict && dict.isEmpty();
            default -> false;
        };
    }

    /**
     * An edit replacing the operation just parsed, from its start to the tokenizer's position, with
     * a space that keeps its neighbours apart.
     */
    private static Edit deletion(int opStart, PdfTokenizer tokenizer) {
        return new Edit(opStart, (int) tokenizer.getPosition() - opStart, ascii(" "));
    }

    /**
     * Returns the subset of line-split offsets whose line's effective font size differs from the
     * previous line's, i.e. the boundaries where a run of same-size lines ends. Empty when the
     * per-line sizes do not align with the splits (one more line than splits) or nothing changes. A
     * resource-only change (a bolded run at the same size) is deliberately not a boundary.
     */
    private static List<Integer> sizeChangeOffsets(List<Integer> splits, List<Double> lineSizes) {
        List<Integer> changes = new ArrayList<>();
        if (lineSizes.size() != splits.size() + 1) {
            return changes;
        }
        for (int i = 1; i < lineSizes.size(); i++) {
            if (Math.abs(lineSizes.get(i) - lineSizes.get(i - 1)) > SIZE_EPS) {
                changes.add(splits.get(i - 1));
            }
        }
        return changes;
    }

    /** Returns the numeric operand at the index, or 0 when it is not a number. */
    private static double numberAt(List<PdfObject> operands, int index) {
        return operands.get(index) instanceof PdfNumber number ? number.doubleValue() : 0.0;
    }

    /** A baseline this much lower (in user-space points) starts a new line. */
    private static final double LINE_DROP_MIN = 1.0;

    /** True when {@code y} sits at least {@link #LINE_DROP_MIN} below a known {@code prevY}. */
    private static boolean droppedBelow(double y, double prevY) {
        return !Double.isNaN(prevY) && y < prevY - LINE_DROP_MIN;
    }

    /**
     * Text-positioning state tracked while scanning: the current font size (for the effective glyph
     * size) and the text baseline's y in user space (to tell a real new line from a horizontal or
     * in-place move). {@code Td}/{@code TD} translate in text space, so their vertical step is
     * scaled by the text matrix; {@code Tm} sets the baseline absolutely; {@code BT} resets the
     * matrix (but the font size and leading persist).
     */
    private static final class TextPos {
        private double fontSize = 0;
        private double matrixScale = 1; // hypot of the matrix column, for effective glyph size
        private double verticalScale = 1; // signed matrix d, for baseline math
        private double leading = 0;
        private double baselineY = 0;

        void apply(String op, List<PdfObject> operands) {
            switch (op) {
                case "Tf" -> {
                    if (operands.size() >= 3) {
                        fontSize = numberAt(operands, 1);
                    }
                }
                case "Tm" -> {
                    if (operands.size() >= 7) {
                        matrixScale = Math.hypot(numberAt(operands, 2), numberAt(operands, 3));
                        verticalScale = numberAt(operands, 3);
                        baselineY = numberAt(operands, 5);
                    }
                }
                case "Td", "TD" -> {
                    if (operands.size() >= 3) {
                        baselineY += numberAt(operands, 1) * verticalScale;
                        if ("TD".equals(op)) {
                            leading = -numberAt(operands, 1);
                        }
                    }
                }
                case "TL" -> {
                    if (operands.size() >= 2) {
                        leading = numberAt(operands, 0);
                    }
                }
                case "T*", "'", "\"" -> baselineY -= leading * verticalScale;
                case "BT" -> {
                    matrixScale = 1;
                    verticalScale = 1;
                    baselineY = 0;
                }
                default -> {}
            }
        }

        TextPos copy() {
            TextPos c = new TextPos();
            c.fontSize = fontSize;
            c.matrixScale = matrixScale;
            c.verticalScale = verticalScale;
            c.leading = leading;
            c.baselineY = baselineY;
            return c;
        }

        double effSize() {
            return fontSize * matrixScale;
        }

        double baselineY() {
            return baselineY;
        }
    }

    /** Returns the operator literal of a parsed operation. */
    private static String operatorOf(List<PdfObject> operands) {
        return operands.get(operands.size() - 1).toString();
    }

    /**
     * Builds the byte edits realizing one block's MCID switches (i.e. the transitions between
     * MCIDs), refusing shapes that cannot be spliced without interleaving operator pairs or
     * orphaning painted content. When the block's BDC opened inside a text object, every splice
     * must stay in that text object and then a plain EMC/BDC insertion at each splice suffices.
     * Otherwise, the block is demoted to sit inside each text object it covers.
     */
    public static List<Edit> blockEditsFor(
            SplitPlan plan, List<Integer> spliceOffsets, SegmentMcids mcids) {
        if (plan.bdcInsideText()) {
            if (spliceOffsets.get(spliceOffsets.size() - 1) >= plan.bdcTextEnd()) {
                throw new IllegalStateException(
                        "Splitting the "
                                + plan.tag().getValue()
                                + " block would splice outside the text object enclosing its BDC");
            }
            List<Edit> edits = new ArrayList<>();
            for (int i = 0; i < spliceOffsets.size(); i++) {
                String marker = "\nEMC " + bdcMarker(plan.tag(), mcids.nextFor(i + 1)) + "\n";
                edits.add(new Edit(spliceOffsets.get(i), 0, ascii(marker)));
            }
            return withInertMarkersDeleted(edits, plan);
        }
        BlockShape shape = plan.shape();
        if (shape.irregular()) {
            throw new IllegalStateException(
                    "Splitting the "
                            + plan.tag().getValue()
                            + " block requires relocating its marked-content boundaries, but its"
                            + " operator structure is too irregular");
        }
        if (shape.paintsOutsideText()) {
            throw new IllegalStateException(
                    "Splitting the "
                            + plan.tag().getValue()
                            + " block would leave painted content outside any marked-content"
                            + " block");
        }
        return withInertMarkersDeleted(relocatedEdits(plan, spliceOffsets, mcids), plan);
    }

    /**
     * Appends the deletions of the block's inert nested markers. They go last so that, sorted
     * stably by offset, an insertion at a deleted marker's offset still lands before it.
     */
    private static List<Edit> withInertMarkersDeleted(List<Edit> edits, SplitPlan plan) {
        edits.addAll(plan.shape().inertMarkerDeletions());
        return edits;
    }

    /**
     * Rebuilds the block's marked-content boundaries to hug its text objects: the original BDC/EMC
     * pair (opened outside any text object) is dropped, each text object opens the current item's
     * marked content just inside its BT and closes it at its ET, and each splice switches to its
     * new MCID. A marked-content block is only opened where it would cover a show operator, so
     * unsplit slivers produce no empty duplicate-MCID blocks.
     */
    private static List<Edit> relocatedEdits(
            SplitPlan plan, List<Integer> splices, SegmentMcids mcids) {
        BlockShape shape = plan.shape();
        List<Edit> edits = new ArrayList<>();
        edits.add(new Edit(shape.bdcStart(), shape.bdcEnd() - shape.bdcStart(), NO_BYTES));
        edits.add(new Edit(shape.emcStart(), shape.emcEnd() - shape.emcStart(), NO_BYTES));

        boolean open = false;
        boolean originalEmitted = false;
        int segment = 0; // 0 = the original MCID's segment; i+1 = splice i's segment
        int splice = 0;
        int show = 0;
        List<Integer> shows = shape.showOffsets();
        for (TextSpan span : shape.textSpans()) {
            int pendingOpen = span.afterBt();
            while (splice < splices.size() && splices.get(splice) <= span.afterBt()) {
                segment = ++splice;
            }
            while (show < shows.size() && shows.get(show) < span.etStart()) {
                int showOffset = shows.get(show);
                while (splice < splices.size() && splices.get(splice) <= showOffset) {
                    if (open) {
                        edits.add(new Edit(splices.get(splice), 0, ascii("\nEMC\n")));
                        open = false;
                    }
                    pendingOpen = splices.get(splice);
                    segment = ++splice;
                }
                if (!open) {
                    // The original BDC opens the first block of segment 0, keeping its MCID and
                    // any other entries it carries; every later block asks for an MCID of its own.
                    byte[] marker;
                    if (segment == 0 && !originalEmitted) {
                        marker = wrapInNewlines(shape.bdcBytes());
                        originalEmitted = true;
                    } else {
                        marker = ascii("\n" + bdcMarker(plan.tag(), mcids.nextFor(segment)) + "\n");
                    }
                    edits.add(new Edit(pendingOpen, 0, marker));
                    open = true;
                }
                show++;
            }
            while (splice < splices.size() && splices.get(splice) < span.etStart()) {
                if (open) {
                    edits.add(new Edit(splices.get(splice), 0, ascii("\nEMC\n")));
                    open = false;
                }
                segment = ++splice;
            }
            if (open) {
                edits.add(new Edit(span.etStart(), 0, ascii("\nEMC\n")));
                open = false;
            }
        }
        return edits;
    }

    /** Renders a BDC operation opening the tag's block with the given MCID. */
    private static String bdcMarker(PdfName tag, int mcid) {
        return "/" + tag.getValue() + " <</MCID " + mcid + ">> BDC";
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    /** Returns the bytes with a newline on each side, keeping moved operators token-safe. */
    private static byte[] wrapInNewlines(byte[] bytes) {
        byte[] wrapped = new byte[bytes.length + 2];
        wrapped[0] = '\n';
        System.arraycopy(bytes, 0, wrapped, 1, bytes.length);
        wrapped[wrapped.length - 1] = '\n';
        return wrapped;
    }

    /**
     * Applies the byte edits to the page's joined content, lowest offset first. A page whose
     * content spans several streams is rewritten as one, as the edits may straddle their seams.
     */
    public static void applyEdits(PdfPage page, List<Edit> edits) {
        List<Edit> ordered = new ArrayList<>(edits);
        ordered.sort(Comparator.comparingInt(Edit::offset)); // stable: same-offset edits keep order

        byte[] contentBytes = page.getContentBytes();
        ByteArrayOutputStream rewritten = new ByteArrayOutputStream(contentBytes.length + 256);
        int lastCopied = 0;
        for (Edit edit : ordered) {
            rewritten.write(contentBytes, lastCopied, edit.offset() - lastCopied);
            rewritten.writeBytes(edit.text());
            lastCopied = edit.offset() + edit.deleteLen();
        }
        rewritten.write(contentBytes, lastCopied, contentBytes.length - lastCopied);
        if (page.getContentStreamCount() == 1) {
            page.getContentStream(0).setData(rewritten.toByteArray());
        } else {
            PdfStream merged = new PdfStream(rewritten.toByteArray());
            page.getPdfObject().put(PdfName.Contents, merged.makeIndirect(page.getDocument()));
        }
    }
}
