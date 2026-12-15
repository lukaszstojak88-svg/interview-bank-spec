--liquibase formatted sql

--changeset interview-bank:003-id-sequences
-- Ids come from sequences instead of identity columns (PR #3 review): Hibernate fetches ids in blocks of 50
-- (allocationSize) and can batch inserts. The column default keeps plain SQL inserts working.
-- Each sequence starts above the current maximum id, so existing rows (e.g. seeded categories) are safe.
alter table category alter column id drop identity;
create sequence category_seq increment by 50 owned by category.id;
select setval('category_seq', (select coalesce(max(id), 0) + 50 from category));
alter table category alter column id set default nextval('category_seq');

alter table question alter column id drop identity;
create sequence question_seq increment by 50 owned by question.id;
select setval('question_seq', (select coalesce(max(id), 0) + 50 from question));
alter table question alter column id set default nextval('question_seq');
--rollback alter table question alter column id drop default;
--rollback drop sequence question_seq;
--rollback alter table question alter column id add generated always as identity;
--rollback alter table category alter column id drop default;
--rollback drop sequence category_seq;
--rollback alter table category alter column id add generated always as identity;
