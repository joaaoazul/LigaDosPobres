-- Avisos por email aos treinadores: quando um bloco de dívida fecha, e quando
-- o gestor carrega em "Lembrar quem deve".
--
-- Desligados por omissão em todas as ligas, as que já existem e as novas. É o
-- gestor que os liga, liga a liga: são mensagens sobre dinheiro, em nome dele,
-- e começar a mandá-las sozinho no dia em que isto chega a produção era
-- decidir por ele.
alter table liga add column avisos_email boolean not null default false;

-- Quando foi o último "Lembrar quem deve" desta liga: o travão de um por dia.
alter table liga add column ultimo_lembrete_em timestamptz;

-- Do lado de quem recebe: cada conta pode desligar os avisos de todas as
-- ligas onde treina. Ligados por omissão, porque só chegam a quem já aceitou
-- um convite e entrou na aplicação.
alter table gestor add column recebe_avisos boolean not null default true;
