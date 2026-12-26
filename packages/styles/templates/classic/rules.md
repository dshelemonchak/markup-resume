# Template "classic" (version 1.2.0)

One A4 page: name and headline, a summary across the page, then a narrow sidebar (contacts, skills, education,
languages) next to the main column (experience, then open source). A CV is JSON content; Markup Résumé renders the page
from it with this template, so the layout and styles come from the template and the content only holds text.

## The content

- One JSON object: `title`, `template` (`"classic"`), `person` and `sections`, as in the example at the end. Send
  only the fields shown there; an unknown field, an unknown section type or a missing required field is rejected,
  and the error lists each problem to fix.
- `title` names the CV in the Markup Résumé viewer; it is not printed on the page.
- No HTML, CSS or `style` anywhere: every value is plain text.
- The CV must fit one A4 page; see Page limits at the end for the sizes and what to cut.

## Sections

Section types: `summary`, `skills`, `education`, `experience`, `projects`, `languages`.

Each entry of `sections` has a `type` and a `title`, the heading printed above it. `summary` goes across the page;
`skills`, `education` and `languages` go into the sidebar, `experience` and `projects` into the main column. The
template fixes the order: `summary`; in the sidebar, under the contacts, `skills`, `education`, `languages`; in the main
column `experience`, `projects`. The order of the array does not matter. Sections may be left out.

## Blocks

**Person** — `name`, `headline` (`"Role · Location · Remote"`, may be `null`) and `contacts`, printed at the top of
the sidebar under a fixed "Contacts" heading. Each contact has a `kind`, which picks the icon, a `label` and an
`href`:

```json
{ "kind": "EMAIL", "label": "name@example.com", "href": "mailto:name@example.com" }
```

Kinds: `EMAIL` (`href` starts with `mailto:`), `PHONE` (`tel:`), `LINKEDIN`, `GITHUB`, `TELEGRAM`, `WEBSITE`
(`https://` or `http://`), and `LOCATION`, which is plain text with no `href`. Show web links in `label` without
`https://`.

**Summary** — `paragraphs`, one string per paragraph.

**Skills** — `items`, groups of a `heading` and a list of `skills`, each printed as one bullet. Mark the skills that
matter most for the vacancy bold with `**…**`.

**Education** — `items`, one school per institution with its `name` and `degrees`, newest first; each degree has
`fromDate`, `toDate` and `degreeName`.

**Experience** — `items`, one employer per company with its `name`, `fromDate`, `toDate` and `projects`, newest first;
each project is a role or project there, with `fromDate`, `toDate`, `role`, `domain` (`"Industry · Product"`, may be
`null`), `achievements` and `stack`. Each achievement is one string, starting with a short bold lead that ends with a
colon: `"**Lead:** what was done and its result."` `stack` is optional and may be `null`: the technologies as plain text
separated by commas, `"Java, Spring Boot, Kafka"`. It is printed under the achievements after a "Stack:" label that the
template adds, so do not write the label.

**Open source** — a `projects` section, after the experience: your own projects, kept apart from employment so applicant
tracking systems do not read them as a job. Its `items` are shaped like employers: the project and its link in `name`,
the dates once in `fromDate` and `toDate`, and one entry in `projects` with your `role` (e.g. `"Creator & Maintainer"`),
what it is in `domain`, the `achievements` and, optionally, the `stack`. That entry's own dates are not printed; repeat
the project's.

**Languages** — `items`, one string per language: `"English (C1)"`.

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

Sizes are in design px, the unit of the template's CSS (1 px = 0.8028 CSS px = 0.2124 mm).

- Page: A4, 210 × 297 mm = 989 × 1399 px. Margin on every side: `--resume-page-margin` 40 px.
- Content area: 909 × 1319 px. The summary spans all 909 px, about 120 characters per line.
- Main column: 571 px wide, lists inside it 550 px, about 75 characters per line.
- Sidebar: 300 px wide, lists inside it 279 px, about 38 characters per line. A longer skill wraps to a second line.
- Text line: `--resume-lh-body` 20 px. Tight line (employer, school, dates in the employer header): `--resume-lh-tight` 17 px.
- Section heading line: `--resume-lh-heading` 24 px. Gap between sections in a column: `--resume-section-gap` 29 px.

Character counts are for ordinary English text; names, numbers and capitals are wider, so leave a margin.

**Height budget.** The top of the page costs 71 px (name and headline) + 23 + 38 (summary heading) + 20 per summary
line (+ 6 between paragraphs) + 29 before the columns. Each column then has `1158 − 20 × summary lines` px: 1098 px for
a three-line summary. The sidebar and the main column are separate: each must fit on its own, the taller one decides.
Keep about 60 px spare.

**Sidebar blocks**

- Contacts: 36 + 28 per contact − 8 px.
- Skills: 37 px + per group 20 (heading) + 20 per skill, 20 between groups. Several skills may share one string
  (see below): that costs 20 px, not 20 px per skill.
- Education: 36 px + per school 17 + per degree 59 (one line of degree name; 20 more per extra line).
- Languages: 36 + 28 per language − 8 px.
- 29 px between sections.

**Main column blocks**

- Section heading, for experience and for open source: 51 px (the heading and the gap under it).
- Employer: 34 px header + 31 + its projects. A project costs 73 px + 20 per line of achievements; 23 px between
  projects, 29 px between employers. An achievement of 150 characters takes two lines, 40 px.
- A project's `stack`: 6 px + 20 per line, about 75 characters per line including "Stack: ". Nothing when `null`.
- An employer with one project and four two-line achievements: 34 + 31 + 73 + 160 = 298 px.
- An open-source project is an employer block: the same costs.

## When it does not fit

Never shrink fonts, spacing or margins: the template fixes them, and the content has no way to change them. Cut
content. Take these steps in order, and stop as soon as the budget fits:

1. **Merge skills.** One string per group of related skills, separated by commas, instead of one string per skill:
   `"**Angular**, TypeScript, RxJS, Signals"` is 20 px; four skills on their own lines are 80 px. Fill a line to
   about 38 characters, and fold small groups into one: a group costs 40 px before its first skill (heading and
   gap). Keep the skills the vacancy asks for bold.
2. **Shorten achievements** to one line, 75 characters, each with its result. Drop the second sentence first.
3. **Remove the least relevant content**, from the least important up: minor skills (the ones the vacancy does not
   mention), the weakest achievements of recent roles (keep 3 to 5 per role), all but one or two achievements of
   older roles, the oldest or least relevant roles, then a second summary paragraph (keep two or three lines).
4. Sections may be left out (education or languages); do it last.

What stays: name, headline, contacts, every employer you keep with its dates, and the achievements that match the
vacancy. Do not drop a line only because it is long; drop it because it matters least for this CV.

After saving, tell the user what you merged or removed, so they can bring something back.
