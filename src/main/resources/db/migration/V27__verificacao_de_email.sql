-- Verificação do email das contas.
--
-- O registo é só por convite, mas ninguém confirmava que o email escrito estava
-- certo: uma gralha só se descobria no dia em que fazia falta recuperar a
-- password, e os avisos de dívida iam parar à caixa de outra pessoa.

-- Nulo enquanto a conta não confirmou. As contas que já existem contam como
-- confirmadas: usam a aplicação há meses, e pedir-lhes agora um clique num
-- email não acrescentava nada e cortava-lhes os avisos até o darem.
alter table gestor add column email_verificado_em timestamptz;
update gestor set email_verificado_em = criado_em;

-- O link de confirmação. Como na recuperação, guarda-se o resumo e não o
-- código. Guarda-se também o email para onde o link foi: se a pessoa corrigir
-- o email depois, um link antigo não pode confirmar o endereço novo.
create table verificacao_email (
    id          uuid primary key,
    codigo_hash varchar(64)  not null unique,
    gestor_id   uuid         not null references gestor (id),
    email       varchar(255) not null,
    criado_em   timestamptz  not null,
    expira_em   timestamptz  not null,
    usado_em    timestamptz,
    -- Só os que saíram contam para o travão do reenvio: uma falha do
    -- servidor de email não pode deixar a pessoa sem maneira de pedir outro.
    enviada     boolean      not null default false,

    constraint verificacao_email_validade check (expira_em > criado_em)
);

-- Para travar o reenvio repetido para a mesma conta.
create index idx_verificacao_email_gestor on verificacao_email (gestor_id, criado_em desc);
