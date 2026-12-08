-- Link público da classificação: quem o tiver vê a classificação geral e a
-- última jornada da liga, sem entrar. Nulo é desligado, que é como começam
-- todas as ligas; o gestor liga-o, desliga-o, ou gera um novo (o antigo deixa
-- de servir no mesmo instante).
--
-- O código é aleatório e grande (ver CodigosAleatorios): é ele que protege a
-- página, como no convite de treinador. Único, porque é por ele que a liga é
-- encontrada.
alter table liga add column codigo_publico varchar(64);
alter table liga add constraint uk_liga_codigo_publico unique (codigo_publico);
