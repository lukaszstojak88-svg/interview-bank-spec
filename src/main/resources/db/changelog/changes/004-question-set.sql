--liquibase formatted sql

--changeset interview-bank:004-create-question-set
-- A drawn question set (data-model.md: question_set). params holds the draw parameters, language included;
-- the seed is always saved, so the draw can be repeated (FR-018, FR-019). Ids come from a sequence in blocks of 50,
-- like the other tables (003-id-sequences).
create sequence question_set_seq increment by 50;
create table question_set (
    id              bigint      primary key default nextval('question_set_seq'),
    params          jsonb       not null,
    seed            bigint      not null,
    requested_count int         not null check (requested_count between 1 and 50),
    created_at      timestamptz not null default now()
);
-- owned by the id column, so dropping the table also drops the sequence (rollback below)
alter sequence question_set_seq owned by question_set.id;

-- Questions of a set by position; a question appears at most once in a set. A replacement changes the
-- question_id of one position. Questions are never deleted (only withdrawn), so the reference has no cascade.
create table question_set_item (
    question_set_id bigint not null references question_set(id) on delete cascade,
    question_id     bigint not null references question(id),
    position        int    not null check (position >= 1),
    primary key (question_set_id, position),
    constraint uq_set_question unique (question_set_id, question_id)
);
create index ix_set_item_question on question_set_item (question_id);
--rollback drop table question_set_item;
--rollback drop table question_set;
