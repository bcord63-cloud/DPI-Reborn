-- DPI Reborn | servidor (Supabase). Cole TUDO no SQL Editor do Supabase e toque em Run.
-- Pode rodar de novo sem problema (usa "if not exists" / "or replace").
-- A senha do Owner NÃO está aqui: você cria o usuário Owner pelo painel (veja LEIA-ME.md).

-- ============ PERFIS (usuário e papel) ============
create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  username text not null unique check (username ~ '^[a-z0-9_]{3,20}$'),
  role text not null default 'user' check (role in ('user', 'owner')),
  created_at timestamptz not null default now()
);
alter table public.profiles enable row level security;

drop policy if exists "profiles_select_own" on public.profiles;
create policy "profiles_select_own" on public.profiles
  for select to authenticated using (auth.uid() = id);
-- Sem política de insert/update/delete: nenhum cliente consegue mudar o próprio papel.
-- O papel 'owner' só é dado por quem tem acesso ao painel do Supabase (SQL Editor).

create or replace function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = public as $$
declare u text;
begin
  u := lower(coalesce(new.raw_user_meta_data->>'username', split_part(new.email, '@', 1)));
  insert into public.profiles (id, username, role) values (new.id, u, 'user');
  return new;
end $$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created after insert on auth.users
  for each row execute function public.handle_new_user();

create or replace function public.username_available(u text) returns boolean
language sql security definer set search_path = public stable as $$
  select not exists (select 1 from public.profiles where username = lower(u));
$$;
grant execute on function public.username_available(text) to anon, authenticated;

create or replace function public.is_owner() returns boolean
language sql security definer set search_path = public stable as $$
  select exists (select 1 from public.profiles where id = auth.uid() and role = 'owner');
$$;
grant execute on function public.is_owner() to anon, authenticated;

-- ============ CATÁLOGO ============
create table if not exists public.catalog_apps (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  description text not null default '',
  category text not null check (category in ('Emuladores','Homebrew','Mídia','Ferramentas','Aplicativos','Outros')),
  pkg_type text not null default 'Aplicativo' check (pkg_type in ('Aplicativo','DLC','Atualização','Outro')),
  platform text not null default 'PS4' check (platform = 'PS4'),
  version text,
  content_id text,
  size_bytes bigint,
  developer text,
  compat text,
  info text,
  pkg_url text check (pkg_url is null or pkg_url ~ '^https://'),
  cover_url text check (cover_url is null or cover_url ~ '^https://'),
  published boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  updated_by text
);
alter table public.catalog_apps enable row level security;

drop policy if exists "catalog_read_published" on public.catalog_apps;
create policy "catalog_read_published" on public.catalog_apps
  for select to anon, authenticated using (published = true);

drop policy if exists "catalog_owner_all" on public.catalog_apps;
create policy "catalog_owner_all" on public.catalog_apps
  for all to authenticated using (public.is_owner()) with check (public.is_owner());

create or replace function public.touch_catalog() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  new.updated_at := now();
  new.updated_by := (select username from public.profiles where id = auth.uid());
  return new;
end $$;
drop trigger if exists catalog_touch on public.catalog_apps;
create trigger catalog_touch before update on public.catalog_apps
  for each row execute function public.touch_catalog();

-- ============ HISTÓRICO DE ALTERAÇÕES (só o Owner lê) ============
create table if not exists public.catalog_log (
  id bigserial primary key,
  app_id uuid,
  app_name text,
  action text,
  by_username text,
  at timestamptz not null default now()
);
alter table public.catalog_log enable row level security;
drop policy if exists "log_owner_select" on public.catalog_log;
create policy "log_owner_select" on public.catalog_log
  for select to authenticated using (public.is_owner());

create or replace function public.log_catalog_change() returns trigger
language plpgsql security definer set search_path = public as $$
declare uname text; act text; rec public.catalog_apps;
begin
  select username into uname from public.profiles where id = auth.uid();
  if tg_op = 'DELETE' then
    rec := old; act := 'removido';
  elsif tg_op = 'INSERT' then
    rec := new; act := 'criado';
  else
    rec := new;
    act := case
      when old.published and not new.published then 'despublicado'
      when not old.published and new.published then 'publicado'
      else 'editado' end;
  end if;
  insert into public.catalog_log (app_id, app_name, action, by_username) values (rec.id, rec.name, act, uname);
  return null;
end $$;
drop trigger if exists catalog_log_trg on public.catalog_apps;
create trigger catalog_log_trg after insert or update or delete on public.catalog_apps
  for each row execute function public.log_catalog_change();

-- ============ CAPAS (Storage) ============
insert into storage.buckets (id, name, public) values ('covers', 'covers', true)
  on conflict (id) do nothing;

drop policy if exists "covers_owner_insert" on storage.objects;
create policy "covers_owner_insert" on storage.objects
  for insert to authenticated with check (bucket_id = 'covers' and public.is_owner());
drop policy if exists "covers_owner_delete" on storage.objects;
create policy "covers_owner_delete" on storage.objects
  for delete to authenticated using (bucket_id = 'covers' and public.is_owner());

-- ============ DEPOIS DE CRIAR O USUÁRIO OWNER NO PAINEL, RODE ESTA LINHA (troque o nome se quiser) ============
-- update public.profiles set role = 'owner' where username = 'evoldpireborn';
