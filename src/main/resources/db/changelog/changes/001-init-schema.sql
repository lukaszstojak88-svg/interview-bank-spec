--liquibase formatted sql

--changeset interview-bank:001-create-category
create table category (
    id          bigint generated always as identity primary key,
    slug        varchar(40)  not null unique,
    name        varchar(100) not null,
    description varchar(500),
    created_at  timestamptz  not null default now()
);
--rollback drop table category;

--changeset interview-bank:001-create-question
create table question (
    id                 bigint generated always as identity primary key,
    category_id        bigint        not null references category(id),
    language           varchar(2)    not null default 'PL' check (language in ('PL','EN')),
    text               varchar(1000) not null,
    difficulty         varchar(10)   not null check (difficulty in ('EASY','MEDIUM','HARD')),
    good_answer_points jsonb         not null default '[]'::jsonb,
    red_flags          jsonb         not null default '[]'::jsonb,
    follow_ups         jsonb         not null default '[]'::jsonb,
    time_minutes       smallint      not null check (time_minutes between 1 and 60),
    source             varchar(10)   not null check (source in ('AI','MANUAL')),
    content_hash       char(64)      not null,
    active             boolean       not null default true,
    created_at         timestamptz   not null default now(),
    updated_at         timestamptz,
    constraint uq_question_category_hash unique (category_id, content_hash)
);
create index ix_question_category_difficulty on question (category_id, difficulty) where active;
--rollback drop table question;
