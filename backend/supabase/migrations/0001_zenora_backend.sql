-- ZENORA 1.1 backend schema
-- Run with: supabase db push   (or paste into the SQL editor)

create extension if not exists pgcrypto;

-- ---------------------------------------------------------------------------
-- Response cache shared by the youtube / lyrics / radio proxies
-- ---------------------------------------------------------------------------
create table if not exists public.zenora_cache (
    key         text primary key,
    payload     jsonb not null,
    created_at  timestamptz not null default now(),
    expires_at  timestamptz not null
);

create index if not exists zenora_cache_expires_idx
    on public.zenora_cache (expires_at);

-- ---------------------------------------------------------------------------
-- Fixed-window rate limiting per client IP and endpoint
-- ---------------------------------------------------------------------------
create table if not exists public.zenora_rate (
    bucket        text not null,
    window_start  timestamptz not null,
    hits          integer not null default 0,
    primary key (bucket, window_start)
);

create index if not exists zenora_rate_window_idx
    on public.zenora_rate (window_start);

create or replace function public.zenora_rate_hit(
    p_bucket text,
    p_window_seconds integer,
    p_max integer
) returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
    w timestamptz;
    h integer;
begin
    w := to_timestamp(floor(extract(epoch from now()) / p_window_seconds) * p_window_seconds);

    insert into public.zenora_rate (bucket, window_start, hits)
    values (p_bucket, w, 1)
    on conflict (bucket, window_start)
        do update set hits = public.zenora_rate.hits + 1
    returning hits into h;

    delete from public.zenora_rate where window_start < now() - interval '2 days';

    return h <= p_max;
end;
$$;

revoke all on function public.zenora_rate_hit(text, integer, integer) from public, anon, authenticated;

-- ---------------------------------------------------------------------------
-- Lock the tables down: only the service role (Edge Functions) may touch them.
-- ---------------------------------------------------------------------------
alter table public.zenora_cache enable row level security;
alter table public.zenora_rate  enable row level security;

revoke all on public.zenora_cache from anon, authenticated;
revoke all on public.zenora_rate  from anon, authenticated;

-- Housekeeping (optional): schedule from pg_cron if the extension is enabled.
-- select cron.schedule('zenora-cache-gc', '*/15 * * * *',
--   $$delete from public.zenora_cache where expires_at < now()$$);
