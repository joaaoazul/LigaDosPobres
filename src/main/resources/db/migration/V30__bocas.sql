-- Bocas: comentários curtos numa jornada fechada, entre o gestor e os
-- treinadores da liga. Não aparecem no link público.
--
-- Apagam-se em cascata com a jornada ou com a conta de quem as escreveu: não
-- são registo de nada, são conversa.
create table boca (
    id         uuid primary key,
    jornada_id uuid         not null references jornada (id) on delete cascade,
    autor_id   uuid         not null references gestor (id) on delete cascade,
    texto      varchar(280) not null,
    criada_em  timestamptz  not null
);

create index idx_boca_jornada on boca (jornada_id, criada_em);
create index idx_boca_autor on boca (autor_id, criada_em);

-- Reações de um conjunto fixo (ver BocasService.REACOES): uma de cada por
-- pessoa e por boca.
create table reacao_boca (
    id        uuid primary key,
    boca_id   uuid        not null references boca (id) on delete cascade,
    autor_id  uuid        not null references gestor (id) on delete cascade,
    codigo    varchar(16) not null,
    criada_em timestamptz not null,
    unique (boca_id, autor_id, codigo)
);
