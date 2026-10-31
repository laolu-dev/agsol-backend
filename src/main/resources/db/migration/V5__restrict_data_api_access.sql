-- Only the backend reads and writes these tables, connecting as postgres (BYPASSRLS).
-- Nothing uses the Supabase Data API, so its roles get no access at all.

-- RLS with no policies: any role without BYPASSRLS sees and changes nothing
ALTER TABLE public.farmer                ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.farm                  ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.farm_boundary_file    ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.otp_code              ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.verification_tokens   ENABLE ROW LEVEL SECURITY;
-- flyway_schema_history is left alone: Flyway holds it open on a second connection while
-- migrating, so altering it here waits forever. Its grants are revoked below like the rest.

-- The Supabase roles don't exist on plain PostgreSQL (local, CI), so skip what's missing
DO $$
DECLARE
    api_role text;
BEGIN
    FOREACH api_role IN ARRAY ARRAY['anon', 'authenticated', 'service_role'] LOOP
        CONTINUE WHEN NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = api_role);

        EXECUTE format('REVOKE ALL ON ALL TABLES    IN SCHEMA public FROM %I', api_role);
        EXECUTE format('REVOKE ALL ON ALL SEQUENCES IN SCHEMA public FROM %I', api_role);
        EXECUTE format('REVOKE ALL ON ALL FUNCTIONS IN SCHEMA public FROM %I', api_role);

        -- Stop tables that later migrations create from being granted to the role
        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'postgres') THEN
            EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public REVOKE ALL ON TABLES    FROM %I', api_role);
            EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public REVOKE ALL ON SEQUENCES FROM %I', api_role);
            EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public REVOKE ALL ON FUNCTIONS FROM %I', api_role);
        END IF;
    END LOOP;
END $$;
