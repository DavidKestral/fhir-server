-- ---------------------------------------------------------------------------
-- setup-sqlserver.sql — One-time SQL Server setup for the PreLab FHIR Server
-- ---------------------------------------------------------------------------
--
-- PURPOSE:
-- Creates the KestralFHIR database and fhir_user login with db_owner rights.
-- Run this script ONCE in SQL Server Management Studio (SSMS) before starting
-- the HAPI FHIR server with SQL Server backend.
--
-- PREREQUISITES:
--   - SQL Server instance running on localhost (or update connection accordingly)
--   - You are connected as a sysadmin (sa) or a login with CREATE DATABASE and
--     ALTER ANY LOGIN permissions
--
-- IMPORTANT:
--   Replace '<PASSWORD>' below with a strong password BEFORE running this script.
--   The same password must be provided when running scripts/setup-sqlserver.py
--   (which writes it to the .env file for Docker Compose).
--
-- WHAT HAPPENS AFTER THIS:
--   1. Start the HAPI FHIR server: docker compose up -d
--   2. HAPI auto-creates all its tables (100+ tables) on first startup via
--      Hibernate and Flyway migrations — no manual schema creation needed
--   3. Run scripts/setup-sqlserver.py to create partitions and verify setup
--
-- MIGRATION NOTE FOR CUSTOM FHIR SERVER:
--   The KestralFHIR database and fhir_user login are not HAPI-specific.
--   The custom server will use the same database and credentials. You may
--   want to create a separate user with more granular permissions (instead
--   of db_owner) once the schema is stable and known.
-- ---------------------------------------------------------------------------

USE master;
GO

-- =========================================================================
-- 1. Create the KestralFHIR database
-- =========================================================================
-- WHY a dedicated database: Keeps FHIR data isolated from other applications
-- on the same SQL Server instance. Each database has its own backup schedule,
-- recovery model, and security boundary.
-- WHY the IF NOT EXISTS guard: Makes this script safe to re-run (idempotent).
-- =========================================================================
IF NOT EXISTS (SELECT 1 FROM sys.databases WHERE name = N'KestralFHIR')
BEGIN
    CREATE DATABASE [KestralFHIR];
    PRINT 'Created database: KestralFHIR';
END
ELSE
BEGIN
    PRINT 'Database KestralFHIR already exists — skipping creation.';
END
GO

-- =========================================================================
-- 2. Create the fhir_user login (server-level principal)
-- =========================================================================
-- WHY SQL Authentication (not Windows Auth):
--   Docker containers cannot use Windows Authentication — they run in an
--   isolated Linux environment (even on Docker Desktop for Windows) and
--   cannot participate in the host's Active Directory domain. SQL Auth
--   with username/password is the only option for Docker-to-host SQL Server
--   connections.
--
-- WHY CHECK_POLICY = ON:
--   Enforces Windows password complexity requirements on this SQL login.
--   Remove if your SQL Server does not have these policies enabled.
-- =========================================================================

-- >>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>
-- IMPORTANT: Replace '<PASSWORD>' with a strong password before running!
-- The same password will be needed in the .env file for Docker Compose.
-- >>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>

IF NOT EXISTS (SELECT 1 FROM sys.server_principals WHERE name = N'fhir_user')
BEGIN
    CREATE LOGIN [fhir_user]
        WITH PASSWORD = N'Kestral@FHIR2026!',
             DEFAULT_DATABASE = [KestralFHIR],
             CHECK_POLICY = ON;
    PRINT 'Created login: fhir_user';
END
ELSE
BEGIN
    PRINT 'Login fhir_user already exists — skipping creation.';
END
GO

-- =========================================================================
-- 3. Create the database user and assign db_owner role
-- =========================================================================
-- WHY db_owner: HAPI needs full DDL and DML permissions to:
--   - Create tables on first startup (~100 tables via Hibernate/Flyway)
--   - Create and modify indexes during reindex operations
--   - Run Flyway schema migrations on HAPI version upgrades
-- A more restrictive role (db_datareader + db_datawriter) would work for
-- ongoing operations, but db_owner is needed during schema creation and
-- migrations. Consider tightening permissions after the schema is stable.
-- =========================================================================

USE [KestralFHIR];
GO

IF NOT EXISTS (SELECT 1 FROM sys.database_principals WHERE name = N'fhir_user')
BEGIN
    CREATE USER [fhir_user] FOR LOGIN [fhir_user];
    ALTER ROLE [db_owner] ADD MEMBER [fhir_user];
    PRINT 'Created user fhir_user with db_owner role in KestralFHIR.';
END
ELSE
BEGIN
    PRINT 'User fhir_user already exists in KestralFHIR — skipping creation.';
END
GO

-- =========================================================================
-- 4. Enable TCP/IP connections (reminder)
-- =========================================================================
-- If Docker cannot connect to SQL Server, verify:
--   1. SQL Server Configuration Manager > SQL Server Network Configuration
--      > Protocols > TCP/IP is ENABLED
--   2. TCP/IP Properties > IP Addresses > IPAll > TCP Port = 1433
--   3. SQL Server Browser service is running (if using named instances)
--   4. Windows Firewall allows inbound TCP 1433
--   5. SQL Server is configured for "SQL Server and Windows Authentication mode"
--      (Server Properties > Security in SSMS)
--
-- After changing any of these, restart the SQL Server service.
-- =========================================================================
PRINT '';
PRINT '=== Setup complete ===';
PRINT 'Next steps:';
PRINT '  1. Ensure TCP/IP is enabled in SQL Server Configuration Manager';
PRINT '  2. Ensure SQL Server allows SQL Authentication (mixed mode)';
PRINT '  3. Run: python scripts/setup-sqlserver.py';
GO
