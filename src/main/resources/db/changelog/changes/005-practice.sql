--liquibase formatted sql

--changeset interview-bank:005-create-practice
-- A practice session on a saved set (data-model.md: practice_session). public_id is the only id in URLs and the
-- API (FR-024a); the numeric id stays internal. last_activity_at drives the retention job (FR-024b).
create sequence practice_session_seq increment by 50;
create table practice_session (
    id               bigint      primary key default nextval('practice_session_seq'),
    public_id        uuid        not null,
    question_set_id  bigint      not null references question_set(id),
    created_at       timestamptz not null default now(),
    last_activity_at timestamptz not null default now(),
    finished_at      timestamptz,
    constraint uq_practice_session_public_id unique (public_id)
);
alter sequence practice_session_seq owned by practice_session.id;
create index ix_practice_session_last_activity on practice_session (last_activity_at);

-- One answer or skip per question of a session (FR-026). A skipped question has no text, score 0 and an empty
-- evaluation; the evaluation of an answer is a snapshot that keeps the criteria as they were (research.md §5).
create sequence practice_answer_seq increment by 50;
create table practice_answer (
    id          bigint        primary key default nextval('practice_answer_seq'),
    session_id  bigint        not null references practice_session(id) on delete cascade,
    question_id bigint        not null references question(id),
    position    int           not null check (position >= 1),
    status      varchar(10)   not null check (status in ('ANSWERED', 'SKIPPED')),
    answer_text varchar(4000),
    score       smallint      not null check (score between 0 and 100),
    evaluation  jsonb         not null,
    created_at  timestamptz   not null default now(),
    constraint uq_answer_session_question unique (session_id, question_id),
    constraint ck_answer_text check ((status = 'ANSWERED' and answer_text is not null and btrim(answer_text) <> '')
                                     or (status = 'SKIPPED' and answer_text is null))
);
alter sequence practice_answer_seq owned by practice_answer.id;
create index ix_answer_session on practice_answer (session_id);
--rollback drop table practice_answer;
--rollback drop table practice_session;
