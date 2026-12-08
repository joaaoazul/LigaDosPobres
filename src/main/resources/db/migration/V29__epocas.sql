-- Épocas: uma liga que acaba e continua noutra, com as mesmas equipas.
--
-- Cada época é uma liga normal. A anterior fica terminada, tal como estava
-- (classificação, jornadas, dívidas por receber), e a seguinte nasce com as
-- equipas, os treinadores e a regra. As duas apontam uma para a outra, o que
-- dá o histórico sem mexer em nada do que já calcula classificações e
-- dívidas. Únicas: uma época só tem uma seguinte e uma anterior.
alter table liga add column liga_anterior_id uuid unique references liga (id);
alter table liga add column liga_seguinte_id uuid unique references liga (id);

-- Para o histórico dizer de quando a quando. As ligas que já existiam ficam
-- sem data de criação: não há de onde a tirar.
alter table liga add column criada_em timestamptz;
alter table liga add column terminada_em timestamptz;
