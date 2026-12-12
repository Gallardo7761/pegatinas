create table app_user (
    id            varchar(255) primary key,
    name          varchar(255) not null,
    email         varchar(320),
    color         varchar(7)   not null,
    created_at    timestamptz  not null default now(),
    last_login_at timestamptz  not null default now()
);

create table sticker (
    id          uuid         primary key,
    name        varchar(128) not null,
    emojis      text[]       not null default '{}',
    tags        text[]       not null default '{}',
    animated    boolean      not null,
    format      varchar(16)  not null,
    size_bytes  integer      not null,
    uploader_id varchar(255) not null references app_user (id),
    created_at  timestamptz  not null,
    uses        integer      not null default 0
);

create index sticker_recent_idx   on sticker (created_at desc, id desc);
create index sticker_popular_idx  on sticker (uses desc, created_at desc, id desc);
create index sticker_uploader_idx on sticker (uploader_id);
create index sticker_tags_idx     on sticker using gin (tags);

create table pack (
    id              uuid         primary key,
    name            varchar(128) not null,
    publisher       varchar(128) not null,
    tray_sticker_id uuid         not null,
    sticker_ids     uuid[]       not null,
    animated        boolean      not null,
    created_by      varchar(255) not null references app_user (id),
    created_at      timestamptz  not null,
    downloads       integer      not null default 0
);

create index pack_recent_idx on pack (created_at desc, id desc);
