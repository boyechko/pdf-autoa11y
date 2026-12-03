# Alt Text Editor

`pdf-autoa11y` can dump the alt text of every `Figure` element to a YAML file
and apply an edited version back, so alt text can be written in a text editor
rather than one figure at a time in Acrobat. For what to write, see
`docs/alt-text-guidelines.md`.

## Round-trip workflow

```
pdf-autoa11y --dump-alt-text input.pdf > alt-text.yaml
$EDITOR alt-text.yaml
pdf-autoa11y --apply-alt-text alt-text.yaml input.pdf output.pdf
```

`--dump-alt-text` is read-only and writes to stdout. `--apply-alt-text` runs
no checks or fixes; it changes only the figures the file lists, and applying
the same file twice changes nothing.

## File format

Each entry is keyed by the figure's object number, the same `#objNum` that
`--dump-tree` shows. The dump adds the page as a comment and lists figures in
reading order:

```yaml
25921:  # p. 1
  alt: ""

4384:  # p. 628
  alt: >-
    The 1923 faculty seated on the
    library steps.

109253:  # p. 526
  artifact: true
```

### Rules

- **`alt`** sets the figure's `/Alt`. Any Unicode is fine. A folded block
  (`>-`) lets long text wrap across lines and joins them with spaces.
- **A blank `alt`** leaves the figure as it is, so a partly filled file can
  be applied as you go.
- **`artifact: true`** marks a decorative figure by scribbling `__!ARTIFACT`.
  Running the tool on the output then converts the figure to an artifact (see
  `docs/scribbled-instructions.md`). This replaces any scribble already on the
  figure.
- An entry with both a non-blank `alt` and `artifact: true`, or one whose key
  names no `Figure`, is reported and skipped.
