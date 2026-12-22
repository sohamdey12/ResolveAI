create table ai_sources (
    id bigint generated always as identity primary key,
    article_id bigint unique references articles on delete cascade,
    ticket_id bigint unique references tickets on delete cascade,
    reviewed_by bigint not null references accounts,
    reviewed_at timestamptz not null default now(),
    title varchar(180) not null,
    model varchar(80) not null,
    check (num_nonnulls(article_id,ticket_id) = 1)
);
create table ai_chunks (
    id bigint generated always as identity primary key,
    source_id bigint not null references ai_sources on delete cascade,
    position int not null check (position >= 0),
    passage text not null,
    embedding vector(768),
    state varchar(10) not null default 'PENDING' check(state in ('PENDING','READY','FAILED')),
    check ((state='READY') = (embedding is not null)),
    unique(source_id,position)
);

-- Retire reviewed material synchronously, including vectors and dependent conversations.
create table ai_turns (
    id bigint generated always as identity primary key,
    user_id bigint not null references accounts on delete cascade,
    question varchar(1200) not null,
    answer text not null,
    chunk_ids bigint[] not null,
    created_at timestamptz not null default now()
);
create index ai_user_turns on ai_turns(user_id,id desc);
create function forget_citations() returns trigger language plpgsql as $$
begin
    delete from ai_turns where old.id=any(chunk_ids);
    return old;
end $$;
create trigger forget_turns before delete on ai_chunks for each row execute function forget_citations();

create function retire_ai_source() returns trigger language plpgsql as $$
begin
    if tg_table_name='articles' then
        delete from ai_sources where article_id=new.id;
    else
        delete from ai_sources where ticket_id=new.id;
    end if;
    return new;
end $$;
create trigger retire_article after update on articles for each row execute function retire_ai_source();
create trigger retire_resolution after update of status on tickets for each row
    when (new.status not in ('RESOLVED','CLOSED')) execute function retire_ai_source();

create view searchable_chunks as
select c.id, c.source_id, c.passage, c.embedding, c.position, s.title, s.model, s.article_id, s.ticket_id
from ai_chunks c join ai_sources s on s.id=c.source_id
left join articles a on a.id=s.article_id
left join tickets t on t.id=s.ticket_id
where (a.state='PUBLISHED' or t.status in ('RESOLVED','CLOSED'))
and c.state='READY' and not exists (
    select 1 from ai_chunks pending where pending.source_id=s.id and pending.state<>'READY'
);
