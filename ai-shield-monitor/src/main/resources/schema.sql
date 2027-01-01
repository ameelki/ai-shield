create table if not exists event (
  id varchar(36) primary key, app varchar(60) not null, ts timestamp with time zone not null,
  request_id varchar(40), user_ref varchar(40), control varchar(20) not null, rule_name varchar(120),
  tool varchar(120), decision varchar(20) not null, prompt_hash varchar(100), occurrences int not null);
create index if not exists event_ts on event(ts);
create table if not exists heartbeat (
  app varchar(60) not null, ts timestamp with time zone not null, requests bigint not null,
  errors bigint not null, total_millis bigint not null);
create index if not exists heartbeat_ts on heartbeat(app, ts);
create table if not exists app_state (
  app varchar(60) primary key, last_seen timestamp with time zone not null, boot_version varchar(30),
  shield_mode varchar(20), uptime_seconds bigint, heap_used_mb bigint, heap_max_mb bigint,
  dropped_events bigint, findings varchar(4000));
create table if not exists alert_mail (
  app varchar(60) not null, code varchar(20) not null, last_sent timestamp with time zone not null,
  last_seen timestamp with time zone not null, primary key (app, code));
