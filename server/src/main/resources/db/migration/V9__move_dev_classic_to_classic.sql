UPDATE public.resume_revisions
SET content = jsonb_set(content, '{template}', '"classic"'),
    template_name = 'classic',
    content_bytes = content_bytes - 4
WHERE content ->> 'template' = 'dev-classic';
