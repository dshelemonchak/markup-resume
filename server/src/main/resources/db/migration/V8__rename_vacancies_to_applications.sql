ALTER TABLE public.vacancies RENAME TO applications;
ALTER TYPE public.vacancy_status RENAME TO application_status;

ALTER TABLE public.applications RENAME CONSTRAINT vacancies_pkey TO applications_pkey;
ALTER TABLE public.applications RENAME CONSTRAINT vacancies_salary_currency_format TO applications_salary_currency_format;
ALTER TABLE public.applications RENAME CONSTRAINT vacancies_salary_max_needs_min TO applications_salary_max_needs_min;
ALTER TABLE public.applications RENAME CONSTRAINT vacancies_salary_needs_currency_and_period TO applications_salary_needs_currency_and_period;
ALTER TABLE public.applications RENAME CONSTRAINT vacancies_salary_range TO applications_salary_range;
ALTER TABLE public.applications RENAME CONSTRAINT vacancies_owner_id_fkey TO applications_owner_id_fkey;
ALTER INDEX public.vacancies_owner_id_index RENAME TO applications_owner_id_index;

ALTER TABLE public.applications RENAME CONSTRAINT vacancies_sent_revision_needs_resume TO applications_sent_revision_needs_resume;
ALTER TABLE public.applications RENAME CONSTRAINT vacancies_sent_revision_fk TO applications_sent_revision_fk;

ALTER TABLE public.applications DROP CONSTRAINT vacancies_resume_owner_fk;
ALTER TABLE public.applications
    ADD CONSTRAINT applications_resume_owner_fk FOREIGN KEY (owner_id, resume_id)
        REFERENCES public.resumes(owner_id, id) ON DELETE SET NULL (resume_id);

CREATE FUNCTION public.clear_sent_revision_of_deleted_resume() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    UPDATE public.applications SET sent_revision_id = NULL WHERE resume_id = OLD.id;
    RETURN OLD;
END;
$$;

CREATE TRIGGER resumes_clear_sent_revision BEFORE DELETE ON public.resumes
    FOR EACH ROW EXECUTE FUNCTION public.clear_sent_revision_of_deleted_resume();
