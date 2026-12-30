// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.boyechko.pdf.autoa11y.checks.*;
import net.boyechko.pdf.autoa11y.validation.Check;

/**
 * Default checks, ordered so that document-level checks run first and structure-tree checks follow
 * in dependency order.
 */
public final class ProcessingDefaults {
    private ProcessingDefaults() {}

    public static List<Supplier<Check>> defaultChecks() {
        return List.of(
                ImageOnlyDocumentCheck::new,
                StructureTreeExistsCheck::new,
                MissingDocumentCheck::new,
                TabOrderCheck::new,
                TaggedPdfCheck::new,
                PdfUaConformanceCheck::new,
                // low-level repairs
                BadlyMappedLigatureCheck::new,
                OrphanedContentCheck::new,
                BadlyMarkedContentCheck::new,
                FragmentedParagraphCheck::new,
                FusedParagraphCheck::new,
                // language
                DefaultLanguageCheck::new,
                LanguageChangeCheck::new,
                // annotations
                UnmarkedAnnotationCheck::new,
                UnexpectedWidgetCheck::new,
                EmptyLinkTagCheck::new,
                InvalidLinkUriCheck::new,
                BadlySplitLinkCheck::new,
                // figures
                TaggedDecorationCheck::new,
                FigureWithTextCheck::new,
                MissingAltTextCheck::new,
                // tables
                UnscopedTableHeaderCheck::new,
                // structrures
                SkippedHeadingLevelCheck::new,
                IrregularTocCheck::new,
                MistaggedListCheck::new,
                AdjacentListsCheck::new,
                // cleanup
                EmptyElementCheck::new,
                SchemaValidationCheck::new);
    }

    /** Self-contained optional checks that can be activated directly. */
    public static List<Supplier<Check>> optionalChecks() {
        return List.of(
                ClearRoleMapCheck::new,
                () -> new ReplaceRoleMapCheck(Map.of()),
                BoilerplateTextCheck::new,
                HeadingSizedTextCheck::new,
                InconsistentParentTreeCheck::new,
                InlineDestinationsCheck::new,
                MisartifactedTextCheck::new,
                MissingPagePartsCheck::new,
                NeedlessNestingCheck::new,
                ReorderWebCapturesCheck::new,
                ScribbledInstructionCheck::new,
                StaleScribbleCheck::new,
                StructTreeOrderCheck::new,
                UnmarkedListItemCheck::new,
                WrapWebCapturesCheck::new);
    }

    /** All known checks: defaults followed by optional. */
    public static List<Supplier<Check>> allChecks() {
        List<Supplier<Check>> all = new ArrayList<>(defaultChecks());
        all.addAll(optionalChecks());
        return all;
    }
}
