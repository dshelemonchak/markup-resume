import type { ResumeContent } from './resume-content';

export const RESUME_CONTENT_FIXTURE: ResumeContent = {
  title: 'Example — classic template',
  template: 'classic',
  person: {
    name: 'Alex Morgan',
    headline: 'Senior Frontend Engineer · Lisbon, Portugal · Remote',
    contacts: [
      { kind: 'EMAIL', label: 'alex.morgan@example.com', href: 'mailto:alex.morgan@example.com' },
      { kind: 'LINKEDIN', label: 'linkedin.com/in/example', href: 'https://www.linkedin.com/in/example' },
      { kind: 'GITHUB', label: 'github.com/example', href: 'https://github.com/example' },
      { kind: 'PHONE', label: '+351 000 000 000', href: 'tel:+351000000000' },
    ],
  },
  sections: [
    {
      type: 'summary',
      title: 'Summary',
      paragraphs: [
        'Frontend engineer with **8 years** of experience building logistics, retail and travel products. I design **component libraries** and the data flow around them, so that teams ship features without rewriting the same screens. I like problems without an obvious answer: I prototype the options, measure them and take the chosen one to production.',
      ],
    },
    {
      type: 'skills',
      title: 'Skills',
      items: [
        {
          heading: 'Frontend',
          skills: ['**Angular**', '**TypeScript**', 'RxJS', 'Signals', 'HTML / CSS', 'Web Components'],
        },
        {
          heading: 'Practices',
          skills: ['**Design systems**', 'Accessibility', 'Web performance', 'Testing'],
        },
        {
          heading: 'Backend',
          skills: ['Node.js, PostgreSQL, REST'],
        },
      ],
    },
    {
      type: 'education',
      title: 'Education',
      items: [
        {
          name: 'Example University of Technology',
          degrees: [
            {
              fromDate: 'September 2014',
              toDate: 'June 2016',
              degreeName: "Master's degree, Computer Science",
            },
            {
              fromDate: 'September 2010',
              toDate: 'June 2014',
              degreeName: "Bachelor's degree, Software Engineering",
            },
          ],
        },
      ],
    },
    {
      type: 'experience',
      title: 'Experience',
      items: [
        {
          name: 'Northwind Logistics - remote',
          fromDate: 'March 2019',
          toDate: null,
          projects: [
            {
              fromDate: 'May 2021',
              toDate: null,
              role: 'Senior Frontend Engineer',
              domain: 'Logistics · Fleet planning platform',
              achievements: [
                '**Built the design system:** 40 components used by four product teams.',
                '**Cut load time in half:** lazy routes, smaller bundles and font subsetting.',
                '**Led the Signals migration:** moved 300 components without a feature freeze.',
              ],
              stack: 'Angular, TypeScript, RxJS, Signals, Web Components',
            },
            {
              fromDate: 'March 2019',
              toDate: 'April 2021',
              role: 'Frontend Engineer',
              domain: 'Retail · Store operations app',
              achievements: [
                '**Offline first:** stock counts keep working without a connection.',
                '**Accessible forms:** keyboard and screen reader support for every screen.',
              ],
              stack: null,
            },
          ],
        },
      ],
    },
    {
      type: 'projects',
      title: 'Open Source',
      items: [
        {
          name: 'Route Planner - github.com/example/route-planner',
          fromDate: 'February 2024',
          toDate: null,
          projects: [
            {
              fromDate: 'February 2024',
              toDate: null,
              role: 'Creator & Maintainer',
              domain: 'Delivery route optimiser · TypeScript, Node.js',
              achievements: ['**Used by small fleets:** plans 200 stops in under a second.'],
              stack: null,
            },
          ],
        },
      ],
    },
    {
      type: 'languages',
      title: 'Languages',
      items: ['English (Native)', 'Portuguese (B2)'],
    },
  ],
};
