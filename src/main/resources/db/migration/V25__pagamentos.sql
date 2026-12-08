-- Pagamentos: como pagar a cada liga, e o "já paguei" do treinador.
--
-- Os dados de pagamento são do gestor, liga a liga (cada liga pode ter quem
-- recebe o dinheiro), e são vistos pelos treinadores dessa liga. Todos
-- opcionais: uma liga sem nenhum continua como estava.
alter table liga add column pagamento_iban varchar(34);
alter table liga add column pagamento_mbway varchar(20);
alter table liga add column pagamento_nota varchar(500);

-- Quando o treinador disse que pagou este bloco. Não é pagamento nenhum: o
-- bloco continua pendente até o gestor confirmar com "Marcar pago", ou a
-- marca sai com "Não recebi".
alter table bloco_divida add column pagamento_avisado_em timestamptz;
