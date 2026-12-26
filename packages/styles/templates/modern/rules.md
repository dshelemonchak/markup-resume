# Template "modern" (version 1.0.0)

One A4 page in one column: the name, headline and location on the left of the header and the other contacts on the
right, then the sections, each with a line under its heading. A CV is JSON content; Markup Résumé renders the page from
it with this template, so the layout and styles come from the template and the content only holds text.

## The content

- One JSON object: `title`, `template` (`"modern"`), `person` and `sections`, as in the example at the end. Send
  only the fields shown there; an unknown field, an unknown section type or a missing required field is rejected,
  and the error lists each problem to fix.
- `title` names the CV in the Markup Résumé viewer; it is not printed on the page.
- No HTML, CSS or `style` anywhere: every value is plain text.
- The CV must fit one A4 page; see Page limits at the end for the sizes and what to cut.

## Sections

Section types: `summary`, `skills`, `education`, `experience`, `projects`, `languages`.

Each entry of `sections` has a `type` and a `title`, the heading printed above it. The template fixes the order:
`summary`, `skills`, `experience`, `education`, `projects`, `languages`. The order of the array does not matter.
Sections may be left out.

## Blocks

**Person** — `name`, `headline` (`"Role · Remote"`, may be `null`; leave the location out of it) and `contacts`. The
header has two columns: on the left the name, the headline and each `LOCATION` contact on a line of its own; on the
right every other contact, one per line, in the order of the array, with links underlined and no icons. Each contact
has a `kind`, a `label` and an `href`:

```json
{ "kind": "EMAIL", "label": "name@example.com", "href": "mailto:name@example.com" }
```

Kinds: `EMAIL` (`href` starts with `mailto:`), `PHONE` (`tel:`), `LINKEDIN`, `GITHUB`, `TELEGRAM`, `WEBSITE`
(`https://` or `http://`), and `LOCATION`, which is plain text with `"href": null`. Show web links in `label` without
`https://`.

**Summary** — `paragraphs`, one string per paragraph, justified, with no space between them. Title it "About".

**Skills** — `items`, groups of a `heading` and a list of `skills`. Each group is one line, `Heading: a, b, c`, the
heading bold; the template adds the colon and the commas, so write neither. Mark the skills that matter most for the
vacancy bold with `**…**`.

**Education** — `items`, one school per institution with its `name` and `degrees`, newest first; each degree has
`fromDate`, `toDate` and `degreeName`. Degrees are printed in two columns, one cell per degree: the degree name, the
school name and the dates. A school with no degrees is one cell with its name.

**Experience** — `items`, one employer per company with its `name`, `fromDate`, `toDate` and `projects`, newest first;
each project is a role or project there, with `fromDate`, `toDate`, `role`, `domain` (`"Industry · Product"`, may be
`null`), `achievements` and `stack`. An employer's name and dates share a line, `Name: March 2019 - Present`; the
template adds the colon. Each achievement is one string, starting with a short bold lead that ends with a colon:
`"**Lead:** what was done and its result."` `stack` is optional and may be `null`: the technologies as plain text
separated by commas, `"Java, Spring Boot, Kafka"`. It is printed under the achievements after a "Stack:" label that the
template adds, so do not write the label. An employer's only project with the employer's dates prints no dates of its
own.

**Open source or achievements** — a `projects` section: work kept apart from employment so applicant tracking systems do
not read it as a job. Its `items` are shaped like employers: the name and link in `name`, the dates once in `fromDate`
and `toDate`, and one entry in `projects` with your `role`, what it is in `domain`, the `achievements` and, optionally,
the `stack`. That entry's own dates are not printed; repeat the item's.

**Languages** — `items`, one string per language: `"English (C1)"`. They share a line.

## Text

- Dates: full month name and year, `"March 2019"`. `toDate` is `null` for ongoing work, printed as "Present".
- Plain text only: no emoji, icon characters or decorative symbols; `·` separates parts of the headline and
  domain lines.
- `**double asterisks**` around a phrase make it bold, in summary paragraphs, skills and achievements; it is the
  only inline emphasis.

## Page limits

The CV is **one A4 page**. What does not fit prints on a second page, and the Markup Résumé viewer then shows a red
shadow along the bottom of the CV. A CV with that shadow is not finished: shorten it. You cannot see the page, so
add up the heights below before you save, and cut until the sum fits.

Sizes are in CSS px (1 px = 0.2646 mm).

- Page: A4, 210 × 297 mm = 794 × 1123 px. Margin on every side: `--resume-page-margin` 64 px.
- Content area: 666 × 995 px, about 135 characters per line; an achievement is 652 px wide, about 130 characters.
- Text line: `--resume-lh-body` 13 px. Role line: `--resume-lh-tight` 13 px.
- Section heading line: `--resume-lh-heading` 13 px. Gap between sections: `--resume-section-gap` 14 px.

Character counts are for ordinary English text; names, numbers and capitals are wider, so leave a margin.

**Height budget.** The sum must stay under 995 px; keep about 50 px spare.

- Header: the taller of its two columns. Left: 25 px for the name, 17 px for the headline, 17 px per location. Right:
  4 px plus 15 px per contact.
- Each section: 38 px (gap, heading, line and the space under it) plus its blocks.
- Summary: 13 px per line.
- Skills: 13 px per line of each group.
- Education: a row of two cells is 39 px, 8 px between rows; a cell is about 60 characters wide, and each further line
  in it adds 13 px.
- Experience and open source: per employer 13 px plus its projects; a project costs 21 px plus 13 px per line of
  achievements and 3 px between achievements; 10 px between projects, 15 px between employers. An employer with one
  project and four one-line achievements: 13 + 21 + 52 + 9 = 95 px.
- A project's `stack`: 8 px + 13 per line, about 135 characters per line including "Stack: ". Nothing when `null`.
- Languages: 13 px per line.

## When it does not fit

Never shrink fonts, spacing or margins: the template fixes them, and the content has no way to change them. Cut
content. Take these steps in order, and stop as soon as the budget fits:

1. **Merge skills.** Fold small groups into one: each group takes at least a line. Keep a group to one line of about
   135 characters, and keep the skills the vacancy asks for bold.
2. **Shorten achievements** to one line, 130 characters, each with its result. Drop the second sentence first.
3. **Remove the least relevant content**, from the least important up: minor skills (the ones the vacancy does not
   mention), the weakest achievements of recent roles (keep 3 to 5 per role), all but one or two achievements of
   older roles, the oldest or least relevant roles, then a second summary paragraph (keep two or three lines).
4. Sections may be left out (education or languages); do it last.

What stays: name, headline, contacts, every employer you keep with its dates, and the achievements that match the
vacancy. Do not drop a line only because it is long; drop it because it matters least for this CV.

After saving, tell the user what you merged or removed, so they can bring something back.
