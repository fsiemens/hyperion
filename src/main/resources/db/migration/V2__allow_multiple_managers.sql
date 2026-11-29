-- V2: Mehrere Manager pro Konto erlauben
-- Der Index "account_id" erzwang Eindeutigkeit nur auf account_managers.account_id und damit höchstens
-- einen Manager pro Konto. Das Entity-Mapping (Set<Long> managerIds) sieht mehrere vor.
-- Doppelte Einträge verhindert weiterhin die UNIQUE-Bedingung auf (account_id, manager_id);
-- deren Index deckt auch Abfragen nach account_id ab.

DROP INDEX IF EXISTS public.account_id;
