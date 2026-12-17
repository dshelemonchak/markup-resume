ALTER TABLE public.vacancies DROP CONSTRAINT vacancies_resume_id_unique;

ALTER TABLE public.vacancies
    ADD COLUMN salary_text text,
    ADD COLUMN employment_note text,
    ADD COLUMN stack text,
    ADD COLUMN next_step text,
    ADD COLUMN has_letter boolean DEFAULT false NOT NULL;
