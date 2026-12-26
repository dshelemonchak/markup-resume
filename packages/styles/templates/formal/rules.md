# Template "formal" (version 1.1.0)

One A4 page in one column: a centred name, the headline and the contacts,
then the sections, each under a rule. A CV is JSON content; Markup Résumé renders the page from it with this template,
so the layout and styles come from the template and the content only holds text.

## The content

- One JSON object: `title`, `template` (`"formal"`), `person` and `sections`, as in the example at the end. Send
  only the fields shown there; an unknown field, an unknown section type or a missing required field is rejected,
  and the error lists each problem to fix.
- `title` names the CV in the Markup Résumé viewer; it is not printed on the page.
- No HTML, CSS or `style` anywhere: every value is plain text.
- The CV must fit one A4 page; see Page limits at the end for the sizes and what to cut.

## Sections

Section types: `summary`, `skills`, `education`, `experience`, `projects`, `languages`.

Each entry of `sections` has a `type` and a `title`, the heading printed above it. The template fixes the order:
`summary`, `skills`, `education`, `experience`, `projects`, `languages`. The order of the array does not matter.
Sections may be left out.

## Blocks

**Person** — `name`, `headline` (`"Role · Location · Remote"`, may be `null`) and `contacts`. The headline has a centred
line of its own, and the contacts share the next one, which wraps; there are no icons. Each contact has a `kind`, a
`label` and an `href`:

```json
{ "kind": "EMAIL", "label": "name@example.com", "href": "mailto:name@example.com" }
```

Kinds: `EMAIL` (`href` starts with `mailto:`), `PHONE` (`tel:`), `LINKEDIN`, `GITHUB`, `TELEGRAM`, `WEBSITE`
(`https://` or `http://`), and `LOCATION`, which is plain text with no `href`. Show web links in `label` without
`https://`.

**Summary** — `paragraphs`, one string per paragraph.

**Skills** — `items`, groups of a `heading` and a list of `skills`. Each group is one line, `Heading a, b, c`; the
template puts the commas. Mark the skills that matter most for the vacancy bold with `**…**`.

**Education** — `items`, one school per institution with its `name` and `degrees`, newest first; each degree has
`fromDate`, `toDate` and `degreeName`.

**Experience** — `items`, one employer per company with its `name`, `fromDate`, `toDate` and `projects`, newest first;
each project is a role or project there, with `fromDate`, `toDate`, `role`, `domain` (`"Industry · Product"`, may be
`null`), `achievements` and `stack`. Each achievement is one string, starting with a short bold lead that ends with a
colon: `"**Lead:** what was done and its result."` `stack` is optional and may be `null`: the technologies as plain text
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

- Page: A4, 210 × 297 mm = 794 × 1123 px. Margin on every side: `--resume-page-margin` 48 px.
- Content area: 698 × 1027 px. Text under a heading is indented and 676 px wide, about 115 characters per line;
  an achievement is 662 px wide.
- Text line: `--resume-lh-body` 15 px. Tight line (role and degree lines): `--resume-lh-tight` 14 px.
- Section heading line: `--resume-lh-heading` 20 px. Gap between sections: `--resume-section-gap` 12 px.

Character counts are for ordinary English text; names, numbers and capitals are wider, so leave a margin.

**Height budget.** The sum must stay under 1027 px; keep about 50 px spare.

- Name, headline and contacts: 68 px, plus 15 px for each further line of contacts.
- Each section: 41 px (gap, rule and heading) plus its blocks.
- Summary: 15 px per line, 6 px between paragraphs.
- Skills: 15 px per line of each group, 2 px between groups.
- Education: per school 15 px, per degree 14 px; 8 px between schools.
- Experience and open source: per employer 15 px plus its projects; a project costs 16 px plus 15 px per line of
  achievements; 6 px between projects, 8 px between employers. An employer with one project and four one-line
  achievements: 15 + 16 + 60 = 91 px.
- A project's `stack`: 2 px + 15 per line, about 115 characters per line including "Stack: ". Nothing when `null`.
- Languages: 15 px per line.

## When it does not fit

Never shrink fonts, spacing or margins: the template fixes them, and the content has no way to change them. Cut
content. Take these steps in order, and stop as soon as the budget fits:

1. **Merge skills.** Fold small groups into one: each group takes at least a line. Keep a group to one line of about
   115 characters, and keep the skills the vacancy asks for bold.
2. **Shorten achievements** to one line, 110 characters, each with its result. Drop the second sentence first.
3. **Remove the least relevant content**, from the least important up: minor skills (the ones the vacancy does not
   mention), the weakest achievements of recent roles (keep 3 to 5 per role), all but one or two achievements of
   older roles, the oldest or least relevant roles, then a second summary paragraph (keep two or three lines).
4. Sections may be left out (education or languages); do it last.

What stays: name, headline, contacts, every employer you keep with its dates, and the achievements that match the
vacancy. Do not drop a line only because it is long; drop it because it matters least for this CV.

After saving, tell the user what you merged or removed, so they can bring something back.
