-- O registo das correções feitas a jornadas já fechadas.
--
-- Até aqui uma pontuação errada numa jornada antiga, ou numa já cobrada, só se
-- corrigia diretamente na base de dados. A aplicação passa a fazê-lo, e cada
-- correção deixa aqui uma linha a dizer o que mudou: pontos, posições e os
-- acertos de dinheiro que lançou. É o que permite ao gestor (e ao treinador)
-- perceber depois porque é que uma posição ou um valor deixaram de ser os que
-- eram.
--
-- Nunca se apaga uma linha daqui: é histórico. Apagar a jornada apagava-as,
-- mas nada na aplicação apaga jornadas.
create table correcao_jornada (
    id          uuid primary key,
    jornada_id  uuid          not null references jornada (id) on delete cascade,
    feita_em    timestamptz   not null,
    -- O que mudou nas pontuações. Vê-o toda a gente que vê a jornada,
    -- treinadores incluídos.
    descricao   varchar(4000) not null,
    -- Os acertos em euros e os avisos sobre cobranças de época. Só o gestor:
    -- a vista do treinador nunca mostrou valores de ninguém (nem a regra da
    -- liga), e um registo de correções não pode ser a porta por onde passam.
    detalhe_gestor varchar(4000)
);

create index idx_correcao_jornada_jornada on correcao_jornada (jornada_id, feita_em);

-- A data da última correção, na própria jornada. Mudá-la faz subir a versão da
-- jornada (optimistic locking): sem isso, duas correções em simultâneo não
-- disputavam linha nenhuma e lançavam os acertos de dinheiro a dobrar.
alter table jornada add column corrigida_em timestamptz;
