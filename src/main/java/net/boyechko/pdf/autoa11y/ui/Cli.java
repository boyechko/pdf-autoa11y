// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.ui;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.tagging.IStructureNode;
import java.io.IOException;
import java.nio.file.*;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.boyechko.pdf.autoa11y.checks.MistaggedArtifactCheck;
import net.boyechko.pdf.autoa11y.checks.ReorderWebCapturesCheck;
import net.boyechko.pdf.autoa11y.checks.ReplaceRoleMapCheck;
import net.boyechko.pdf.autoa11y.checks.StaleScribbleCheck;
import net.boyechko.pdf.autoa11y.core.ProcessingDefaults;
import net.boyechko.pdf.autoa11y.core.ProcessingListener;
import net.boyechko.pdf.autoa11y.core.ProcessingResult;
import net.boyechko.pdf.autoa11y.core.ProcessingService;
import net.boyechko.pdf.autoa11y.document.StructTree;
import net.boyechko.pdf.autoa11y.document.TreeNode;
import net.boyechko.pdf.autoa11y.document.TreeSnapshot;
import net.boyechko.pdf.autoa11y.file.PdfCustodian;
import net.boyechko.pdf.autoa11y.file.SafeOutput;
import net.boyechko.pdf.autoa11y.file.VersionInfo;
import net.boyechko.pdf.autoa11y.tools.AltTextEditor;
import net.boyechko.pdf.autoa11y.tools.DestinationLister;
import net.boyechko.pdf.autoa11y.tools.OutlineEditor;
import net.boyechko.pdf.autoa11y.tools.TreeDiagram;
import net.boyechko.pdf.autoa11y.tools.TreeQuery;
import net.boyechko.pdf.autoa11y.tools.TreeXml;
import net.boyechko.pdf.autoa11y.validation.Check;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Cli {
    private static final String DEFAULT_OUTPUT_SUFFIX = "_autoa11y";

    private static Logger logger;

    /** Output formats for structure-tree inspection. */
    public enum TreeFormat {
        ROLES,
        BOX,
        PLAIN,
        XML
    }

    // Configuration record to hold parsed CLI arguments
    public record CLIConfig(
            Path inputPath,
            Path outputPath,
            String password,
            boolean force_save,
            boolean analyzeOnly,
            TreeFormat treeFormat,
            String treeQuery,
            boolean listDestinations,
            boolean dumpOutline,
            Path annotateTreePath,
            Path applyOutlinePath,
            boolean dumpAltText,
            Path applyAltTextPath,
            Path reportPath,
            Path remediationLogPath,
            VerbosityLevel verbosity,
            boolean printStructureTree,
            boolean createSidecar,
            Path sidecarPath,
            Set<String> skipChecks,
            Set<String> onlyChecks,
            Set<String> includeChecks,
            int scopeObjNum) {
        public CLIConfig {
            if (inputPath == null) {
                throw new IllegalArgumentException("Input path is required");
            }
            if (treeQuery != null && treeFormat == null) {
                throw new IllegalArgumentException("Tree query requires a tree format");
            }
            if (!analyzeOnly
                    && treeFormat == null
                    && !listDestinations
                    && !dumpOutline
                    && !dumpAltText
                    && !createSidecar
                    && outputPath == null) {
                throw new IllegalArgumentException("Output path is required");
            }
            if (verbosity == null) {
                throw new IllegalArgumentException("Verbosity level is required");
            }
        }
    }

    // Custom exception for CLI errors
    public static class CLIException extends Exception {
        public CLIException(String message) {
            super(message);
        }
    }

    public static void main(String[] args) {
        try {
            if (isVersionRequested(args)) {
                System.out.println(VersionInfo.current().formatVersionMessage());
                return;
            }
            if (isHelpRequested(args)) {
                System.out.println(usageMessage());
                return;
            }
            if (isCheckListRequested(args)) {
                System.out.println(checkListMessage());
                return;
            }
            CLIConfig config = parseArguments(args);
            configureLogging(config.verbosity());
            processFile(config);
        } catch (CLIException e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(1);
        }
    }

    private static void processFile(CLIConfig config) throws CLIException {
        if (config.createSidecar()) {
            createSidecar(config);
            return;
        }
        if (config.treeFormat() != null) {
            printTreeDiagram(config);
            return;
        }
        if (config.listDestinations()) {
            listDestinations(config);
            return;
        }
        if (config.dumpOutline()) {
            dumpOutline(config);
            return;
        }
        if (config.annotateTreePath() != null) {
            annotateTree(config);
            return;
        }
        if (config.applyOutlinePath() != null) {
            applyOutline(config);
            return;
        }
        if (config.dumpAltText()) {
            dumpAltText(config);
            return;
        }
        if (config.applyAltTextPath() != null) {
            applyAltText(config);
            return;
        }

        try {
            ProcessingListener listener;
            if (config.verbosity() == VerbosityLevel.DEBUG) {
                listener = LoggingListener.withConsoleOutput();
            } else {
                listener = new FormattedListener(System.out, config.verbosity());
            }

            PdfCustodian docFactory = new PdfCustodian(config.inputPath(), config.password());

            SidecarConfig sidecar =
                    config.sidecarPath() != null
                            ? SidecarConfig.fromPath(config.sidecarPath())
                            : SidecarConfig.forPdf(config.inputPath());
            if (sidecar.isPresent()) {
                listener.onInfo(
                        "Using sidecar config: "
                                + (config.sidecarPath() != null
                                        ? config.sidecarPath()
                                        : config.inputPath().getFileName()));
            }

            ProcessingService.ProcessingServiceBuilder serviceBuilder =
                    new ProcessingService.ProcessingServiceBuilder()
                            .withPdfCustodian(docFactory)
                            .withListener(listener);

            // CLI flags adjust the sidecar's pipeline for a one-off run; --only-checks replaces it,
            // sidecar `skip-checks:` included.
            serviceBuilder
                    .skipChecks(config.skipChecks())
                    .onlyChecks(config.onlyChecks())
                    .includeChecks(config.includeChecks());
            sidecar.checks().ifPresent(serviceBuilder::withChecks);
            if (config.onlyChecks().isEmpty() && !sidecar.skipChecks().isEmpty()) {
                serviceBuilder.skipChecks(sidecar.skipChecks());
                listener.onInfo(
                        "Skipping checks: "
                                + String.join(", ", new TreeSet<>(sidecar.skipChecks())));
            }
            if (config.scopeObjNum() > 0) {
                serviceBuilder.scopeTo(config.scopeObjNum());
                listener.onInfo("Scoped to element #" + config.scopeObjNum());
            }
            applyCheckConfigs(sidecar.checkConfigs(), serviceBuilder, listener);
            if (config.printStructureTree()) {
                serviceBuilder.injectCheck(
                        () -> new StructTreeTablePrinter(listener::onVerboseOutput));
            }
            ProcessingService service;
            try {
                service = serviceBuilder.build();
            } catch (IllegalArgumentException e) {
                throw new CLIException(e.getMessage());
            }

            if (config.analyzeOnly()) {
                service.analyze();
            } else {
                ProcessingResult result = service.remediate();
                saveRemediationResult(result, config, listener);
            }
        } catch (CLIException e) {
            throw e;
        } catch (Exception e) {
            System.err.println("✗ Processing failed due to an exception:");
            System.err.println();
            e.printStackTrace();
        }
    }

    /**
     * Translates each sidecar check-config entry into a {@code replaceCheck()} call so the
     * configured check supplier is used in place of the default no-arg one. An invalid
     * configuration value aborts the run rather than falling back to the check's default.
     */
    private static void applyCheckConfigs(
            Map<String, Map<String, String>> checkConfigs,
            ProcessingService.ProcessingServiceBuilder serviceBuilder,
            ProcessingListener listener)
            throws CLIException {
        for (Map.Entry<String, Map<String, String>> entry : checkConfigs.entrySet()) {
            String checkName = entry.getKey();
            Map<String, String> config = entry.getValue();
            Supplier<Check> configured;
            try {
                configured = configuredSupplier(checkName, config);
            } catch (IllegalArgumentException e) {
                throw new CLIException("Sidecar check '" + checkName + "': " + e.getMessage());
            }
            if (configured == null) {
                listener.onInfo(
                        "Sidecar check '"
                                + checkName
                                + "' does not accept configuration; ignoring side-key");
                continue;
            }
            serviceBuilder.replaceCheck(checkName, configured);
        }
    }

    /**
     * Returns a configured supplier for the named check, or {@code null} if the check does not
     * accept configuration. Throws {@link IllegalArgumentException} if a supplied value is invalid.
     */
    private static Supplier<Check> configuredSupplier(
            String checkName, Map<String, String> config) {
        return switch (checkName) {
            case "MistaggedArtifactCheck" -> () -> new MistaggedArtifactCheck(config);
            case "ReorderWebCapturesCheck" -> {
                // YAML insertion order is preserved through SidecarConfig's LinkedHashMap, so the
                // values list reflects the user's stated URL order.
                List<String> orderedUrls = List.copyOf(config.values());
                yield () -> new ReorderWebCapturesCheck(orderedUrls);
            }
            case "ReplaceRoleMapCheck" -> () -> new ReplaceRoleMapCheck(config);
            case "StaleScribbleCheck" -> {
                // Parsed eagerly so a bad scope value is reported before processing starts.
                StaleScribbleCheck.Scope scope =
                        StaleScribbleCheck.Scope.parse(config.get("scope"));
                yield () -> new StaleScribbleCheck(scope);
            }
            default -> null;
        };
    }

    private static void saveRemediationResult(
            ProcessingResult result, CLIConfig config, ProcessingListener listener)
            throws IOException {
        if (result.tempOutputFile() == null) {
            return;
        }

        if (result.issuesResolved() == 0 && !result.dirty() && !config.force_save()) {
            listener.onInfo("No changes made; output file not created");
            return;
        }

        try (SafeOutput out = SafeOutput.at(config.outputPath())) {
            Files.copy(
                    result.tempOutputFile(),
                    out.workingPath(),
                    StandardCopyOption.REPLACE_EXISTING);
            out.commit();
        }

        listener.onSuccess("Output saved to " + config.outputPath().toString());

        if (config.reportPath() != null) {
            writeAccessibilityReport(result, config, listener);
        }

        if (config.remediationLogPath() != null) {
            appendRemediationLog(result, config, listener);
        }
    }

    /** Appends this run's entries; a log failure must not fail the remediation. */
    private static void appendRemediationLog(
            ProcessingResult result, CLIConfig config, ProcessingListener listener) {
        try {
            RemediationLog.append(
                    config.remediationLogPath(),
                    result.checkOutcomes(),
                    config.inputPath(),
                    config.outputPath());
            listener.onInfo("Remediation log appended to " + config.remediationLogPath());
        } catch (IOException e) {
            listener.onError("Failed to write remediation log: " + e.getMessage());
        }
    }

    private static void writeAccessibilityReport(
            ProcessingResult result, CLIConfig config, ProcessingListener listener) {
        try {
            AccessibilityReport.write(
                    result, config.inputPath(), config.outputPath(), config.reportPath());
            listener.onSuccess("Report saved to " + config.reportPath());
        } catch (IOException e) {
            listener.onError("Failed to write report: " + e.getMessage());
        }
    }

    private static void createSidecar(CLIConfig config) {
        try {
            Path created = SidecarConfig.createTemplate(config.inputPath());
            System.out.println("Created sidecar config: " + created);
        } catch (IOException e) {
            System.err.println("✗ Failed to create sidecar config: " + e.getMessage());
            System.exit(1);
        }
    }

    /** Applies /T scribbles from an annotated tree diagram file to the input PDF. */
    private static void annotateTree(CLIConfig config) {
        try {
            PdfCustodian custodian = new PdfCustodian(config.inputPath(), config.password());
            String content = Files.readString(config.annotateTreePath());
            TreeDiagram.AnnotateResult result =
                    custodian.modifyAndSave(
                            config.outputPath(),
                            pdfDoc ->
                                    TreeDiagram.annotateFromString(
                                            pdfDoc, content, msg -> logger().warn(msg)));
            if (config.verbosity().shouldShow(VerbosityLevel.NORMAL)) {
                System.out.printf(
                        "Annotations applied: %d updated, %d cleared, %d unchanged"
                                + " (%d unmatched line(s), %d element(s) not listed)%n",
                        result.updated(),
                        result.cleared(),
                        result.unchanged(),
                        result.unmatchedLines(),
                        result.unmatchedElements());
            }
        } catch (Exception e) {
            System.err.println("✗ Failed to annotate tree: " + e.getMessage());
            System.exit(1);
        }
    }

    /** Prints the structure tree, or the subtrees a query selects, in the requested format. */
    private static void printTreeDiagram(CLIConfig config) {
        try {
            var snapshot = readSnapshot(config);
            var matches =
                    config.treeQuery() != null
                            ? TreeQuery.select(snapshot, config.treeQuery())
                            : List.of(snapshot);
            System.out.print(
                    switch (config.treeFormat()) {
                        case ROLES -> renderEach(matches, TreeDiagram::toIndentedTreeString);
                        case BOX ->
                                renderEach(
                                        matches,
                                        tree ->
                                                TreeDiagram.toDetailedTreeString(
                                                        tree, TreeDiagram.Style.BOX));
                        case PLAIN ->
                                renderEach(
                                        matches,
                                        tree ->
                                                TreeDiagram.toDetailedTreeString(
                                                        tree, TreeDiagram.Style.PLAIN));
                        case XML ->
                                TreeXml.format(
                                        config.treeQuery() != null
                                                ? new TreeNode<TreeSnapshot.Value>(
                                                        new TreeSnapshot.Root(), matches)
                                                : snapshot);
                    });
        } catch (Exception e) {
            System.err.println("✗ Failed to inspect structure tree: " + e.getMessage());
            System.exit(1);
        }
    }

    /**
     * Reads an exported .xml tree or a PDF, skipping content extraction a roles dump never uses.
     */
    private static TreeNode<TreeSnapshot.Value> readSnapshot(CLIConfig config) throws IOException {
        int scope = config.scopeObjNum();
        if (config.inputPath().getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".xml")) {
            var snapshot = TreeXml.parse(Files.readString(config.inputPath()));
            if (scope == 0) return snapshot;
            return TreeQuery.select(snapshot, "//*[@id='" + scope + "']").stream()
                    .findFirst()
                    .orElseThrow(() -> noScopeElement(scope));
        }
        PdfCustodian custodian = new PdfCustodian(config.inputPath(), config.password());
        try (PdfDocument pdfDoc = custodian.openForReading()) {
            IStructureNode start = TreeSnapshot.startOf(pdfDoc);
            if (scope > 0) {
                start = StructTree.findByObjNumber(pdfDoc.getStructTreeRoot(), scope);
                if (start == null) throw noScopeElement(scope);
            }
            boolean needsContent =
                    config.treeFormat() != TreeFormat.ROLES || config.treeQuery() != null;
            return needsContent
                    ? TreeSnapshot.capture(pdfDoc, start)
                    : TreeSnapshot.capture(start, Map.of());
        }
    }

    private static IllegalArgumentException noScopeElement(int scope) {
        return new IllegalArgumentException("No structure element #" + scope + " for --scope");
    }

    /** Renders each tree, separating consecutive trees with a blank line. */
    private static String renderEach(
            List<TreeNode<TreeSnapshot.Value>> trees,
            Function<TreeNode<TreeSnapshot.Value>, String> renderer) {
        return trees.stream().map(renderer).collect(Collectors.joining("\n"));
    }

    /** Prints the document outline (bookmarks) of the input PDF to the console. */
    private static void dumpOutline(CLIConfig config) {
        try {
            PdfCustodian custodian = new PdfCustodian(config.inputPath(), config.password());
            try (PdfDocument pdfDoc = custodian.openForReading()) {
                System.out.print(OutlineEditor.dumpToString(pdfDoc));
            }
        } catch (Exception e) {
            System.err.println("✗ Failed to read PDF: " + e.getMessage());
            System.exit(1);
        }
    }

    /** Replaces the document outline of the input PDF with the contents of the supplied file. */
    private static void applyOutline(CLIConfig config) {
        try {
            PdfCustodian custodian = new PdfCustodian(config.inputPath(), config.password());
            String content = Files.readString(config.applyOutlinePath());
            OutlineEditor.ApplyResult result =
                    custodian.modifyAndSave(
                            config.outputPath(),
                            pdfDoc ->
                                    OutlineEditor.applyFromString(
                                            pdfDoc, content, msg -> logger().warn(msg)));
            if (config.verbosity().shouldShow(VerbosityLevel.NORMAL)) {
                System.out.printf(
                        "Outline replaced: %d previous entry(ies) removed,"
                                + " %d new entry(ies) written (%d parse error(s))%n",
                        result.previousEntries(), result.newEntries(), result.parseErrors());
            }
        } catch (Exception e) {
            System.err.println("✗ Failed to apply outline: " + e.getMessage());
            System.exit(1);
        }
    }

    /** Prints the alt text of the input PDF's Figure elements as YAML. */
    private static void dumpAltText(CLIConfig config) {
        try {
            PdfCustodian custodian = new PdfCustodian(config.inputPath(), config.password());
            try (PdfDocument pdfDoc = custodian.openForReading()) {
                System.out.print(AltTextEditor.dumpToString(pdfDoc));
            }
        } catch (Exception e) {
            System.err.println("✗ Failed to read PDF: " + e.getMessage());
            System.exit(1);
        }
    }

    /** Sets Figure alt text in the input PDF from the supplied YAML file. */
    private static void applyAltText(CLIConfig config) {
        try {
            PdfCustodian custodian = new PdfCustodian(config.inputPath(), config.password());
            String content = Files.readString(config.applyAltTextPath());
            AltTextEditor.ApplyResult result =
                    custodian.modifyAndSave(
                            config.outputPath(),
                            pdfDoc ->
                                    AltTextEditor.applyFromString(
                                            pdfDoc, content, msg -> logger().warn(msg)));
            if (config.verbosity().shouldShow(VerbosityLevel.NORMAL)) {
                System.out.printf(
                        "Alt text applied: %d updated, %d unchanged, %d marked for artifact,"
                                + " %d still blank (%d unmatched)%n",
                        result.updated(),
                        result.unchanged(),
                        result.artifacted(),
                        result.pending(),
                        result.unmatched());
            }
        } catch (Exception e) {
            System.err.println("✗ Failed to apply alt text: " + e.getMessage());
            System.exit(1);
        }
    }

    /** Prints the named destinations of the input PDF to the console. */
    private static void listDestinations(CLIConfig config) {
        try {
            PdfCustodian custodian = new PdfCustodian(config.inputPath(), config.password());
            try (PdfDocument pdfDoc = custodian.openForReading()) {
                System.out.print(DestinationLister.dumpToString(pdfDoc));
            }
        } catch (Exception e) {
            System.err.println("✗ Failed to read PDF: " + e.getMessage());
            System.exit(1);
        }
    }

    static CLIConfig parseArguments(String[] args) throws CLIException {
        if (args.length == 0) {
            throw new CLIException("No input file specified\n" + usageMessage());
        }

        CLIConfigBuilder b = new CLIConfigBuilder();

        for (int i = 0; i < args.length; i++) {
            if (args[i].startsWith("--report=")) {
                b.reportPath = Paths.get(args[i].substring("--report=".length()));
                b.generateReport = true;
            } else if (args[i].startsWith("-r=")) {
                b.reportPath = Paths.get(args[i].substring("-r=".length()));
                b.generateReport = true;
            } else if (args[i].startsWith("--skip-checks=")) {
                b.skipChecks = parseCheckNames(args[i].substring("--skip-checks=".length()));
            } else if (args[i].startsWith("--only-checks=")) {
                b.onlyChecks = parseCheckNames(args[i].substring("--only-checks=".length()));
            } else if (args[i].startsWith("--include-checks=")) {
                b.includeChecks = parseCheckNames(args[i].substring("--include-checks=".length()));
            } else if (args[i].startsWith("--dump-tree=")) {
                b.chooseTreeFormat(parseTreeFormat(args[i].substring("--dump-tree=".length())));
            } else if (args[i].startsWith("--query-tree=")) {
                b.treeQuery = parseTreeQuery(args[i].substring("--query-tree=".length()));
            } else if (args[i].startsWith("--annotate-tree=")) {
                b.annotateTreePath = Paths.get(args[i].substring("--annotate-tree=".length()));
            } else if (args[i].startsWith("--apply-outline=")) {
                b.applyOutlinePath = Paths.get(args[i].substring("--apply-outline=".length()));
            } else if (args[i].startsWith("--apply-alt-text=")) {
                b.applyAltTextPath = Paths.get(args[i].substring("--apply-alt-text=".length()));
            } else if (args[i].startsWith("--scope=")) {
                b.scopeObjNum = parseObjNum(args[i].substring("--scope=".length()));
            } else if (args[i].startsWith("--sidecar=")) {
                b.sidecarPath = Paths.get(args[i].substring("--sidecar=".length()));
            } else {
                switch (args[i]) {
                    case "-p", "--password" -> {
                        if (i + 1 < args.length) {
                            b.password = args[++i];
                        } else {
                            throw new CLIException("Password not specified after -p");
                        }
                    }
                    case "--skip-checks" -> {
                        if (i + 1 < args.length) {
                            b.skipChecks = parseCheckNames(args[++i]);
                        } else {
                            throw new CLIException("Check names not specified after --skip-checks");
                        }
                    }
                    case "--only-checks" -> {
                        if (i + 1 < args.length) {
                            b.onlyChecks = parseCheckNames(args[++i]);
                        } else {
                            throw new CLIException("Check names not specified after --only-checks");
                        }
                    }
                    case "--include-checks" -> {
                        if (i + 1 < args.length) {
                            b.includeChecks = parseCheckNames(args[++i]);
                        } else {
                            throw new CLIException(
                                    "Check names not specified after --include-checks");
                        }
                    }
                    case "--query-tree" -> {
                        if (i + 1 < args.length) {
                            b.treeQuery = parseTreeQuery(args[++i]);
                        } else {
                            throw new CLIException(
                                    "XPath expression not specified after --query-tree");
                        }
                    }
                    case "--annotate-tree" -> {
                        if (i + 1 < args.length) {
                            b.annotateTreePath = Paths.get(args[++i]);
                        } else {
                            throw new CLIException("File path not specified after --annotate-tree");
                        }
                    }
                    case "--apply-outline" -> {
                        if (i + 1 < args.length) {
                            b.applyOutlinePath = Paths.get(args[++i]);
                        } else {
                            throw new CLIException("File path not specified after --apply-outline");
                        }
                    }
                    case "--apply-alt-text" -> {
                        if (i + 1 < args.length) {
                            b.applyAltTextPath = Paths.get(args[++i]);
                        } else {
                            throw new CLIException(
                                    "File path not specified after --apply-alt-text");
                        }
                    }
                    case "--scope" -> {
                        if (i + 1 < args.length) {
                            b.scopeObjNum = parseObjNum(args[++i]);
                        } else {
                            throw new CLIException("Object number not specified after --scope");
                        }
                    }
                    case "--sidecar" -> {
                        if (i + 1 < args.length) {
                            b.sidecarPath = Paths.get(args[++i]);
                        } else {
                            throw new CLIException("File path not specified after --sidecar");
                        }
                    }
                    case "-q", "--quiet" -> b.verbosity = VerbosityLevel.QUIET;
                    case "-v", "--verbose" -> b.verbosity = VerbosityLevel.VERBOSE;
                    case "-vv", "--debug" -> b.verbosity = VerbosityLevel.DEBUG;
                    case "-t", "--print-tree" -> b.printStructureTree = true;
                    case "--dump-tree" -> b.chooseTreeFormat(TreeFormat.BOX);
                    case "--list-destinations" -> b.listDestinations = true;
                    case "--dump-outline" -> b.dumpOutline = true;
                    case "--dump-alt-text" -> b.dumpAltText = true;
                    case "--create-sidecar" -> b.createSidecar = true;
                    case "-f", "--force" -> b.forceSave = true;
                    case "-a", "--analyze" -> b.analyzeOnly = true;
                    case "-r", "--report" -> b.generateReport = true;
                    case "--no-log" -> b.noRemediationLog = true;
                    default -> {
                        if (args[i].startsWith("-")) {
                            throw new CLIException("Unknown option: " + args[i]);
                        } else if (b.inputPath == null) {
                            b.inputPath = Paths.get(args[i]);
                        } else if (b.outputPath == null) {
                            b.outputPath = Paths.get(args[i]);
                        } else {
                            throw new CLIException("Multiple input files specified");
                        }
                    }
                }
            }
        }

        return b.build();
    }

    private static void configureLogging(VerbosityLevel verbosity) {
        String level =
                switch (verbosity) {
                    case QUIET -> "error";
                    case NORMAL -> "warn";
                    case VERBOSE -> "info";
                    case DEBUG -> "debug";
                };
        LoggerContext ctx = (LoggerContext) LoggerFactory.getILoggerFactory();
        ctx.getLogger(Logger.ROOT_LOGGER_NAME).setLevel(Level.toLevel(level));
        if (verbosity == VerbosityLevel.DEBUG) {
            LoggingListener.ensureConsoleAppender();
        }
    }

    private static Logger logger() {
        if (logger == null) {
            logger = LoggerFactory.getLogger(Cli.class);
        }
        return logger;
    }

    /** Mutable builder that accumulates parsed CLI arguments and resolves derived paths. */
    static class CLIConfigBuilder {
        Path inputPath;
        Path outputPath;
        String password;
        boolean forceSave;
        boolean analyzeOnly;
        TreeFormat treeFormat;
        String treeQuery;
        boolean listDestinations;
        boolean dumpOutline;
        Path annotateTreePath;
        Path applyOutlinePath;
        boolean dumpAltText;
        Path applyAltTextPath;
        boolean generateReport;
        Path reportPath;
        boolean noRemediationLog;
        Path remediationLogPath;
        VerbosityLevel verbosity = VerbosityLevel.NORMAL;
        boolean printStructureTree;
        boolean createSidecar;
        Path sidecarPath;
        Set<String> skipChecks = Set.of();
        Set<String> onlyChecks = Set.of();
        Set<String> includeChecks = Set.of();
        int scopeObjNum;

        /** Sets the tree format, rejecting a second option that asks for a different one. */
        void chooseTreeFormat(TreeFormat format) throws CLIException {
            if (treeFormat != null && treeFormat != format) {
                throw new CLIException(
                        "Conflicting tree formats: "
                                + treeFormat.name().toLowerCase(Locale.ROOT)
                                + " and "
                                + format.name().toLowerCase(Locale.ROOT));
            }
            treeFormat = format;
        }

        CLIConfig build() throws CLIException {
            if (inputPath == null) {
                throw new CLIException("No input file specified");
            }
            if (!Files.exists(inputPath)) {
                throw new CLIException("File not found: " + inputPath);
            }
            if (sidecarPath != null && !Files.exists(sidecarPath)) {
                throw new CLIException("Sidecar config not found: " + sidecarPath);
            }
            if (treeQuery != null && treeFormat == null) {
                treeFormat = TreeFormat.BOX;
            }

            String baseName =
                    inputPath.getFileName().toString().replaceFirst("(_a11y)*[.][^.]+$", "");
            resolveOutputPath(baseName);
            resolveReportPath(baseName);
            resolveRemediationLogPath();

            return new CLIConfig(
                    inputPath,
                    outputPath,
                    password,
                    forceSave,
                    analyzeOnly,
                    treeFormat,
                    treeQuery,
                    listDestinations,
                    dumpOutline,
                    annotateTreePath,
                    applyOutlinePath,
                    dumpAltText,
                    applyAltTextPath,
                    reportPath,
                    remediationLogPath,
                    verbosity,
                    printStructureTree,
                    createSidecar,
                    sidecarPath,
                    skipChecks,
                    onlyChecks,
                    includeChecks,
                    scopeObjNum);
        }

        private void resolveOutputPath(String baseName) {
            if (analyzeOnly
                    || treeFormat != null
                    || listDestinations
                    || dumpOutline
                    || dumpAltText
                    || createSidecar) {
                return;
            }
            if (outputPath == null) {
                String outputFilename = baseName + DEFAULT_OUTPUT_SUFFIX + ".pdf";
                Path parent = inputPath.getParent();
                outputPath =
                        parent != null ? parent.resolve(outputFilename) : Paths.get(outputFilename);
            } else if (Files.isDirectory(outputPath)) {
                outputPath = outputPath.resolve(baseName + DEFAULT_OUTPUT_SUFFIX + ".pdf");
            }
        }

        /**
         * Resolves the remediation log beside the output PDF. Keying on the output (not the input)
         * keeps a chain of runs on one log: re-running the tool on its own output resolves to the
         * same lineage base.
         */
        private void resolveRemediationLogPath() {
            if (noRemediationLog || outputPath == null) {
                return;
            }
            remediationLogPath = RemediationLog.resolvePath(outputPath);
        }

        private void resolveReportPath(String baseName) {
            String reportFilename = baseName + DEFAULT_OUTPUT_SUFFIX + ".report.txt";
            if (generateReport && reportPath == null) {
                Path reportSibling = analyzeOnly ? inputPath : outputPath;
                reportPath = reportSibling.resolveSibling(reportFilename);
            } else if (reportPath != null && Files.isDirectory(reportPath)) {
                reportPath = reportPath.resolve(reportFilename);
            }
        }
    }

    /** Requires a nonempty XPath for a tree query. */
    private static String parseTreeQuery(String value) throws CLIException {
        if (value.isBlank()) throw new CLIException("XPath expression required for --query-tree");
        return value;
    }

    /** Parses the output format of {@code --dump-tree=<format>}. */
    private static TreeFormat parseTreeFormat(String value) throws CLIException {
        try {
            return TreeFormat.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new CLIException(
                    "Unknown tree format '"
                            + value
                            + "' (expected 'roles', 'box', 'plain', or 'xml')");
        }
    }

    /** Parses a {@code --scope} value, tolerating the {@code #4287} spelling used in tree dumps. */
    private static int parseObjNum(String value) throws CLIException {
        try {
            int objNum = Integer.parseInt(value.trim().replaceFirst("^#", ""));
            if (objNum <= 0) throw new NumberFormatException();
            return objNum;
        } catch (NumberFormatException e) {
            throw new CLIException("Invalid object number for --scope: " + value);
        }
    }

    /**
     * Parses comma-separated check names, supplying the optional {@code Check} suffix. Throws if a
     * name matches no known check.
     */
    private static Set<String> parseCheckNames(String value) throws CLIException {
        Set<String> known = knownCheckNames();
        Set<String> names = new LinkedHashSet<>();
        for (String typed :
                Arrays.stream(value.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toList()) {
            String name = known.contains(typed) ? typed : typed + "Check";
            if (!known.contains(name)) {
                throw new CLIException(
                        "Unknown check: " + typed + " (run --list-checks to see the known checks)");
            }
            names.add(name);
        }
        return names;
    }

    private static Set<String> knownCheckNames() {
        return ProcessingDefaults.allChecks().stream()
                .map(supplier -> supplier.get().getClass().getSimpleName())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static boolean isCheckListRequested(String[] args) {
        for (String arg : args) {
            if ("--list-checks".equals(arg)) {
                return true;
            }
        }
        return false;
    }

    /** Lists the known checks, separating those that run by default from the optional ones. */
    static String checkListMessage() {
        return "Checks run by default (omit with --skip-checks):\n"
                + indentedNames(ProcessingDefaults.defaultChecks())
                + "\n\nOptional checks (add with --include-checks):\n"
                + indentedNames(ProcessingDefaults.optionalChecks())
                + "\n\nThe trailing \"Check\" may be omitted when naming a check on the command line.";
    }

    private static String indentedNames(List<Supplier<Check>> checks) {
        return checks.stream()
                .map(supplier -> "  " + supplier.get().getClass().getSimpleName())
                .collect(Collectors.joining("\n"));
    }

    private static boolean isVersionRequested(String[] args) {
        for (String arg : args) {
            if ("-V".equals(arg) || "--version".equals(arg)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isHelpRequested(String[] args) {
        for (String arg : args) {
            if ("-h".equals(arg) || "--help".equals(arg)) {
                return true;
            }
        }
        return false;
    }

    private static String usageMessage() {
        return "Usage: java Cli [-a] [-q|-v|-vv] [-t] [-f] [-p password] [-r[=report]] <inputpath> [<outputpath>]\n"
                + "  -h, --help        Show this help message\n"
                + "  -V, --version     Show version and license information\n"
                + "  -a, --analyze     Analyze only (no remediation or output PDF)\n"
                + "  -q, --quiet       Only show errors and final status\n"
                + "  -v, --verbose     Show detailed processing information\n"
                + "  -vv, --debug      Show all debug information\n"
                + "  -t, --print-tree  Print the structure tree during processing\n"
                + "  -f, --force       Force save even if no fixes applied\n"
                + "  -p, --password    Password for encrypted PDFs\n"
                + "  -r, --report      Save accessibility report (auto-named from input)\n"
                + "                    Use -r=<file> or --report=<file> for a custom path\n"
                + "  --no-log          Do not append to <basename>.autoa11y.log\n"
                + "  --dump-tree       Print the structure tree (with MCRs and annotations) and exit\n"
                + "                    Use --dump-tree=<roles|box|plain|xml> to choose the format:\n"
                + "                    roles only, box-drawing connectors (default), plain 2-space\n"
                + "                    indentation (stable format for goal snapshots and diffing),\n"
                + "                    or xml with full text and metadata for machine use\n"
                + "  --query-tree <xpath>  Print each matching structure subtree and exit\n"
                + "                        Input may be a PDF or an exported .xml tree\n"
                + "                        Combine with --dump-tree=<format> for other formats\n"
                + "  --list-destinations  Print named destinations by target page, and exit\n"
                + "  --dump-outline    Print the document outline (bookmarks) and exit\n"
                + "  --annotate-tree <file>  Read scribbles from an annotated tree diagram\n"
                + "                          and write them to matching elements' /T keys\n"
                + "                          in the output PDF (no checks or fixes run);\n"
                + "                          a changed role becomes a !SET_ROLE scribble\n"
                + "  --apply-outline <file>  Replace the document outline with the contents of\n"
                + "                          <file> (see docs/outline-editor.md for format)\n"
                + "  --dump-alt-text   Print Figure alt text as YAML keyed by object number\n"
                + "                    and exit\n"
                + "  --apply-alt-text <file>  Set Figure alt text from an edited --dump-alt-text\n"
                + "                           file (see docs/alt-text.md for format)\n"
                + "  --create-sidecar  Create a template sidecar config file and exit\n"
                + "  --sidecar <file>  Use this sidecar config instead of <basename>.autoa11y.yaml\n"
                + "  --skip-checks <names>       Skip specific checks (comma-separated class names)\n"
                + "  --only-checks <names>       Run only these checks (comma-separated class names),\n"
                + "                              in the order given\n"
                + "  --include-checks <names>    Include optional checks (comma-separated class names)\n"
                + "                              The trailing \"Check\" in a name may be omitted\n"
                + "  --list-checks     List the known checks and exit\n"
                + "  --scope <objnum>  Confine structure-tree checks to the subtree rooted at\n"
                + "                    this element (e.g. --scope=4287, as shown by --dump-tree).\n"
                + "                    Document-level checks still see the whole file.\n"
                + "                    With --dump-tree or --query-tree, prints only that\n"
                + "                    subtree, reading content from just the pages it spans.\n"
                + "\n"
                + "Sidecar config: place a <basename>.autoa11y.yaml file next to the input PDF\n"
                + "to set persistent per-file check configuration. You can generate a template\n"
                + "with --create-sidecar argument."
                + "\n"
                + "Examples:\n"
                + "  java Cli -a -v document.pdf\n"
                + "  java Cli -r -t document.pdf\n"
                + "  java Cli --dump-tree document.pdf\n"
                + "  java Cli --report=report.txt -v document.pdf output.pdf\n"
                + "  java Cli --skip-checks=NeedlessNesting,MissingPageParts document.pdf";
    }
}
