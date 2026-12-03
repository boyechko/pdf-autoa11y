# Writing Alternative Text

Guidelines for an agent (or person) writing `Figure` alt text in the YAML file
produced by `--dump-alt-text` (see `docs/alt-text.md`). Condensed from:

- AFB, [Writing Effective Image Descriptions][afb]
- Section508.gov, [Authoring Meaningful Alternative Text][508]
  (reviewed May 2025)

[afb]: https://afb.org/digital-inclusion/accessibility-resources/writing-effective-image-descriptions
[508]: https://www.section508.gov/create/alternative-text/

## Before writing

1. Look at the image **and** the text around it: the page, the nearby
   paragraphs, any caption, and the heading it sits under.
2. Ask why the author included the image. The alt text conveys that purpose,
   not the image's appearance.
3. Decide which kind of image it is (see below), then apply that kind's rules.

## General rules

- **Be brief.** Every syllable costs a screen reader user time. No fixed
  length limit applies; aim for one sentence, less where possible.
- **Same information, not same pixels.** Convey what a sighted reader gets
  from the image in this context. Omit visual detail that does not serve that.
- **Most important information first.** "Acme logo: sun rising over a
  desert" beats "Sun rising over a desert: Acme logo."
- **Never start with "image of", "picture of", or "photo of".** The screen
  reader already announces a figure. Name the medium only when it matters
  (e.g. a painting in an art history text).
- **Don't repeat the page.** If the caption or body text already says it,
  don't say it again; add only what the image contributes.
- **Context decides the description.** The same photo may be "man in a
  business suit walking with a white cane" in an article on employment, but
  "Kirk Adams, AFB president and CEO" where it introduces a speaker.
- **Match the document's language.** Write alt text in the language of the
  surrounding content.
- **Spell correctly** and write in plain sentences; misspellings are
  mispronounced.
- **Never use** a file name, a path, or a generic word like "image",
  "graphic", or "logo" on its own.
- **Don't settle for a generic visual description** (the kind an image
  captioner produces) that misses why the image is there.

## By kind of image

### Decorative

An image is decorative if a reader loses nothing without it: ornaments,
spacers, separator lines, borders, stock photos that merely set a mood.
Mark it `artifact: true` instead of writing alt text.

Be cautious: "I can't think of anything to say" does not make an image
decorative. Logos are **never** decorative.

### Photos and portraits

Identify what matters in context, usually who or what is shown. Prefer
"Dr. Martin Luther King Jr." to "Black and white photo of Dr. Martin Luther
King Jr. wearing a suit and tie." Name a person only if the document
identifies them; don't guess identities.

### Text in images

Transcribe the text **verbatim**. If the image is mostly text, the alt text is
mostly that text, e.g. "Card with text: Acquisition training for the real
world..." rather than "Event details."

### Logos

Name the organization and include any logo text verbatim: "GSA logo with
text: Section508.gov Buy. Build. Be Accessible." Not "Logo."

### Signatures

"Signature: Jane Doe." Not "Jane Doe written in neat cursive", and not just
"Signature."

### Functional images (links, buttons, icons)

Describe the function or destination, not the appearance: "Search the
library catalog", not "Books scattered on a table"; "Next", not "Right
arrow"; "Required", not "Asterisk."

An image standing in for a list bullet is "Bullet", unless its shape carries
meaning ("Checkbox checked").

### Charts, graphs, and diagrams

- Start with the type: "Bar chart", "Scatter plot", "Flowchart."
- Summarize what the chart shows: the main trend, comparison, or takeaway the
  author is using it for. Include key values if the chart is small.
- Don't restate trends the body text already describes.
- For a flowchart or decision tree, give the order of steps or the decision
  relationships. For an org chart, give the reporting lines.
- If the data is too detailed for a sentence or two, keep the alt text short
  and point to where the full data lives ("Details in Table 3"). If no such
  table or text exists in the document, flag it for a human rather than
  writing a paragraph-long alt text.
- "Event sales graph" and "Org chart" alone are not acceptable.

### Watermarks and background images

A watermark or background carrying real information ("Confidential",
"Draft") belongs in the document's text, not only in alt text; flag it.
Otherwise treat it as decorative.

## When unsure

If the image's purpose cannot be determined from the document, or doing it
justice needs a long description the document lacks, leave `alt` blank (the
figure is then left unchanged) and report the object number with the reason,
rather than guessing.
