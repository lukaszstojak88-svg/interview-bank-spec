--liquibase formatted sql

--changeset interview-bank:002-seed-categories
insert into category (slug, name) values
    ('java', 'Java'),
    ('spring', 'Spring'),
    ('sql', 'SQL / PostgreSQL'),
    ('jpa', 'JPA / Hibernate'),
    ('testing', 'Testowanie'),
    ('architecture', 'Architektura');
--rollback delete from category where slug in ('java','spring','sql','jpa','testing','architecture');
