CREATE TABLE IF NOT EXISTS public.finance_user (
    id bigint PRIMARY KEY CHECK(id > 0),
    nome varchar(80) NOT NULL,
    email varchar(180) UNIQUE,
    salt bytea,
    senha bytea,
    criado timestamptz NOT NULL DEFAULT now(),
    CHECK ((email IS NOT NULL AND senha IS NOT NULL AND salt IS NOT NULL) OR
           (id=1 AND email IS NULL AND senha IS NULL AND salt IS NULL))
);
-- Reserva a propriedade do schema original para o titular, sem criar senha padrão.
INSERT INTO public.finance_user(id,nome) VALUES(1,'Titular') ON CONFLICT (id) DO NOTHING;

-- Credencial opcional por identidade, fora das tabelas exportadas no backup.
ALTER TABLE public.finance_user ADD COLUMN IF NOT EXISTS gemini_secret bytea;
