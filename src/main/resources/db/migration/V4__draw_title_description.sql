-- V4: optionaler Name und Beschreibung fuer Auslosungen
ALTER TABLE public.draw_session ADD COLUMN title character varying(100);
ALTER TABLE public.draw_session ADD COLUMN description character varying(1000);
