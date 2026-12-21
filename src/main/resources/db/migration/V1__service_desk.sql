create extension if not exists vector with schema public;

create table accounts (
 id bigint generated always as identity primary key,
 email varchar(180) unique not null check (email = lower(email)),
 name varchar(80) not null,
 password_hash varchar(100) not null,
 role varchar(20) not null check (role in ('EMPLOYEE','ENGINEER','ADMIN')),
 active boolean not null default true,
 auth_revision bigint not null default 0,
 version bigint not null default 0
);
create table policies (
 priority varchar(10) primary key check (priority in ('LOW','MEDIUM','HIGH','CRITICAL')),
 hours int not null check (hours between 1 and 8760),
 version bigint not null default 0
);
insert into policies(priority,hours) values ('CRITICAL',4),('HIGH',8),('MEDIUM',24),('LOW',72);

create table tickets (
 id bigint generated always as identity primary key,
 title varchar(160) not null, description text not null,
 category varchar(30) not null check(category in ('HARDWARE','SOFTWARE','NETWORK','ACCESS','OTHER')),
 priority varchar(10) not null references policies,
 status varchar(16) not null check(status in ('OPEN','IN_PROGRESS','RESOLVED','CLOSED')),
 owner_id bigint not null references accounts, assignee_id bigint references accounts,
 created_at timestamptz not null, updated_at timestamptz not null,
 due_at timestamptz not null, resolved_at timestamptz,
 version bigint not null default 0,
 check ((status in ('RESOLVED','CLOSED')) = (resolved_at is not null)),
 check (status='OPEN' or assignee_id is not null)
);
create index tickets_owner on tickets(owner_id,updated_at desc);
create index tickets_queue on tickets(updated_at desc);
create index tickets_due on tickets(due_at) where resolved_at is null;
create table ticket_events (
 id bigint generated always as identity primary key,
 ticket_id bigint not null references tickets,
 actor_id bigint references accounts,
 kind varchar(24) not null,
 body text not null,
 created_at timestamptz not null default now()
);
create index events_by_ticket on ticket_events(ticket_id,id);
create unique index one_escalation on ticket_events(ticket_id) where kind='ESCALATED';
create table articles (
 id bigint generated always as identity primary key,
 title varchar(160) not null, body text not null,
 category varchar(30) not null,
 state varchar(12) not null check(state in ('DRAFT','PUBLISHED','ARCHIVED')),
 author_id bigint not null references accounts,
 updated_at timestamptz not null, version bigint not null default 0
);
create table audit (
 id bigint generated always as identity primary key,
 actor_id bigint references accounts,
 action varchar(90) not null, target varchar(120) not null,
 created_at timestamptz not null default now()
);
create table demo_seed (id int primary key);
