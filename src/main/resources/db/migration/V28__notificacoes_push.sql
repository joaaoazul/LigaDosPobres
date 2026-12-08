-- Notificações push: cada aparelho onde alguém ligou as notificações.
--
-- Uma conta pode ter vários (o telemóvel e o computador); um aparelho é de uma
-- conta só, a que lá estava quando as ligou. O endpoint é o endereço do
-- serviço de push do browser (Google, Mozilla, Apple, Microsoft) e é único: se
-- outra conta entrar no mesmo aparelho e as ligar, a linha passa para ela.
create table subscricao_push (
    id        uuid primary key,
    gestor_id uuid          not null references gestor (id),
    endpoint  varchar(1000) not null unique,
    p256dh    varchar(120)  not null,
    auth      varchar(40)   not null,
    criada_em timestamptz   not null
);

create index idx_subscricao_push_gestor on subscricao_push (gestor_id);
