begin;

-- Concepts share the same retention period and purge markers as questions.
-- Offline edits and feedback do not restore a deleted concept.
create or replace function reprise_private.sweep(account uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare
    item record;
    now_ms bigint := floor(extract(epoch from clock_timestamp()) * 1000)::bigint;
begin
    perform pg_advisory_xact_lock(hashtextextended(account::text, 42));
    for item in
        select d.card_id, min((d.payload->>'at')::bigint + 604800000) deadline
        from public.study_events d
        where d.owner = account and d.payload->>'kind' = 'TRASH'
          and (d.payload->>'at')::bigint + 604800000 <= now_ms
          and exists (
              select from public.study_events c where c.owner = account and c.event_id = d.card_id and (
                  (c.payload->>'kind' = 'CREATE' and d.payload->>'base' = (
                      select encode(sha256(convert_to(coalesce(string_agg(v.event_id::text, ',' order by v.event_id), ''), 'UTF8')), 'hex')
                      from public.study_events v where v.owner = account and v.card_id = d.card_id and v.payload->>'kind' in ('REVIEW','UNDO')))
                  or (c.payload->>'kind' = 'EDIT' and c.payload->>'base' = 'concept/content/v1'
                      and d.payload->>'base' = encode(sha256(convert_to('concept/trash/v1', 'UTF8')), 'hex'))
              )
          )
          and not exists (select from public.study_events r where r.owner = account and r.card_id = d.card_id
              and r.payload->>'kind' = 'RESTORE' and (r.payload->'refs') ? d.event_id::text
              and (r.payload->>'at')::bigint >= (d.payload->>'at')::bigint
              and (r.payload->>'at')::bigint < (d.payload->>'at')::bigint + 604800000)
        group by d.card_id
    loop
        insert into reprise_private.discarded_images(owner,hash)
        select distinct account, h from public.study_events e cross join lateral
            jsonb_array_elements_text(jsonb_path_query_array(e.payload,'$.body.pictures[*]') ||
                jsonb_path_query_array(e.payload,'$.body.answers[*]')) as images(h)
        where e.owner = account and e.card_id = item.card_id and h ~ '^[0-9a-f]{64}$'
        on conflict do nothing;
        delete from public.study_events where owner = account and card_id = item.card_id;
        insert into public.study_events(owner,event_id,card_id,payload)
            values (account,item.card_id,item.card_id,jsonb_build_object('kind','PURGE','card',item.card_id,
                'id',item.card_id,'at',item.deadline,'value','','base','','refs','[]'::jsonb));
    end loop;
end $$;
revoke all on function reprise_private.sweep(uuid) from public, anon, authenticated;

commit;
