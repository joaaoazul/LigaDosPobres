-- A zona do jantar: a barra "Estes pagam o jantar todo" por cima das últimas
-- equipas ativas da classificação. É do gestor, liga a liga: 3 por omissão,
-- 2, ou 0 para a desligar. Não mexe em dinheiro nenhum; é só a tabela.
alter table liga add column zona_jantar integer not null default 3;
alter table liga add constraint liga_zona_jantar_valida check (zona_jantar in (0, 2, 3));
