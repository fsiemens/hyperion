-- V3: Feature-Schalter (Paket 1d)
-- Globaler Modus pro Feature; ohne Eintrag gilt die Vorgabe aus der FeatureDefinition.
CREATE TABLE public.feature_state (
    feature_id character varying(64) NOT NULL,
    mode character varying(16) NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    updated_by bigint,
    CONSTRAINT feature_state_pkey PRIMARY KEY (feature_id),
    CONSTRAINT feature_state_mode_check CHECK (mode IN ('ENABLED', 'DISABLED', 'OPT_IN'))
);

-- Abweichung pro Server; ohne Eintrag gilt der globale Modus.
CREATE TABLE public.guild_feature_state (
    guild_id bigint NOT NULL,
    feature_id character varying(64) NOT NULL,
    enabled boolean NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    updated_by bigint,
    CONSTRAINT guild_feature_state_pkey PRIMARY KEY (guild_id, feature_id)
);
