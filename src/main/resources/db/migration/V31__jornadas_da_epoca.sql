-- Quantas jornadas oficiais tem a época, se o gestor o disser. Sem isto não
-- se sabe quantas faltam, e é disso que vivem a probabilidade de pagar o
-- jantar e as contas da salvação (ver JantarService). Vazio por omissão:
-- as ligas que já existem ficam como estavam até o gestor o preencher.
alter table liga add column jornadas_oficiais integer
    constraint ck_liga_jornadas_oficiais check (jornadas_oficiais between 1 and 100);
