export interface ResumeContent {
  readonly title: string;
  readonly template: string;
  readonly person: Person;
  readonly sections: readonly Section[];
}

export interface Person {
  readonly name: string;
  readonly headline: string | null;
  readonly contacts: readonly Contact[];
}

export type ContactKind = 'EMAIL' | 'PHONE' | 'LINKEDIN' | 'GITHUB' | 'TELEGRAM' | 'WEBSITE' | 'LOCATION';

export interface Contact {
  readonly kind: ContactKind;
  readonly label: string;
  readonly href: string | null;
}

export type Section = Summary | Skills | Education | Experience | Projects | Languages;

export interface Summary {
  readonly type: 'summary';
  readonly title: string;
  readonly paragraphs: readonly string[];
}

export interface Skills {
  readonly type: 'skills';
  readonly title: string;
  readonly items: readonly SkillGroup[];
}

export interface SkillGroup {
  readonly heading: string;
  readonly skills: readonly string[];
}

export interface Education {
  readonly type: 'education';
  readonly title: string;
  readonly items: readonly School[];
}

export interface School {
  readonly name: string;
  readonly degrees: readonly Degree[];
}

export interface Degree {
  readonly fromDate: string;
  readonly toDate: string | null;
  readonly degreeName: string;
}

export interface Experience {
  readonly type: 'experience';
  readonly title: string;
  readonly items: readonly Employer[];
}

export interface Projects {
  readonly type: 'projects';
  readonly title: string;
  readonly items: readonly Employer[];
}

export interface Employer {
  readonly name: string;
  readonly fromDate: string;
  readonly toDate: string | null;
  readonly projects: readonly Project[];
}

export interface Project {
  readonly fromDate: string;
  readonly toDate: string | null;
  readonly role: string;
  readonly domain: string | null;
  readonly achievements: readonly string[];
  readonly stack: string | null;
}

export interface Languages {
  readonly type: 'languages';
  readonly title: string;
  readonly items: readonly string[];
}
