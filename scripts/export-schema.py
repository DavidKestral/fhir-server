#!/usr/bin/env python3
"""export-schema.py — Exports the HAPI-generated SQL Server schema as DDL files.

Usage: python export-schema.py [OPTIONS]
  -S, --server   SQL Server host (default: localhost)
  -d, --database Database name (default: KestralFHIR)
  -U, --username SQL login (default: fhir_user)
  -P, --password SQL password (prompted if not provided, or read from .env)
  -o, --output   Output directory (default: ../schema/ relative to this script)

Prerequisites:
  - sqlcmd must be installed and on PATH
    (ships with SQL Server, SSMS, or install via: winget install Microsoft.SqlCmd)
  - The HAPI FHIR server must have started at least once with SQL Server so that
    Hibernate/Flyway have created the schema tables

WHY THIS SCRIPT EXISTS:
  HAPI auto-generates its database schema (~100 tables) on first startup using
  Hibernate DDL generation and Flyway migrations. This schema is critical reference
  material for building the custom FHIR server that will replace HAPI. By exporting
  the schema as plain SQL DDL files, the team has a complete, readable blueprint of
  every table, column, index, and constraint that the custom server must replicate.

OUTPUT STRUCTURE:
  schema/
    tables.sql         — CREATE TABLE statements for all tables
    indexes.sql        — CREATE INDEX statements (non-primary-key indexes)
    foreign-keys.sql   — ALTER TABLE ADD CONSTRAINT ... FOREIGN KEY statements
    summary.txt        — Table list with column counts and row counts
"""

import getpass
import os
import subprocess
import sys
import textwrap

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
PROJECT_DIR = os.path.normpath(os.path.join(SCRIPT_DIR, ".."))
DEFAULT_OUTPUT = os.path.join(PROJECT_DIR, "schema")
ENV_FILE = os.path.join(PROJECT_DIR, ".env")

# ANSI colours
GREEN = "\033[0;32m"
RED = "\033[0;31m"
YELLOW = "\033[1;33m"
NC = "\033[0m"


def read_password_from_env() -> str | None:
    """Try to read HAPI_DB_PASSWORD from the .env file."""
    if not os.path.isfile(ENV_FILE):
        return None
    with open(ENV_FILE, "r", encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if line.startswith("HAPI_DB_PASSWORD="):
                return line.split("=", 1)[1].strip()
    return None


def parse_args() -> dict:
    """Simple argument parser (no external dependencies)."""
    args = {
        "server": "localhost",
        "database": "KestralFHIR",
        "username": "fhir_user",
        "password": "",
        "output": DEFAULT_OUTPUT,
    }
    i = 1
    while i < len(sys.argv):
        arg = sys.argv[i]
        if arg in ("-S", "--server") and i + 1 < len(sys.argv):
            args["server"] = sys.argv[i + 1]
            i += 2
        elif arg in ("-d", "--database") and i + 1 < len(sys.argv):
            args["database"] = sys.argv[i + 1]
            i += 2
        elif arg in ("-U", "--username") and i + 1 < len(sys.argv):
            args["username"] = sys.argv[i + 1]
            i += 2
        elif arg in ("-P", "--password") and i + 1 < len(sys.argv):
            args["password"] = sys.argv[i + 1]
            i += 2
        elif arg in ("-o", "--output") and i + 1 < len(sys.argv):
            args["output"] = sys.argv[i + 1]
            i += 2
        elif arg in ("-h", "--help"):
            print(__doc__)
            sys.exit(0)
        else:
            i += 1
    return args


def run_sqlcmd(server: str, database: str, username: str, password: str,
               query: str) -> str:
    """Execute a SQL query via sqlcmd and return the output.

    Uses pipe-delimited output with no headers for easy parsing.
    Raises RuntimeError if sqlcmd fails.
    """
    cmd = [
        "sqlcmd",
        "-S", server,
        "-d", database,
        "-U", username,
        "-P", password,
        "-Q", query,
        "-s", "|",       # Column separator
        "-W",            # Trim trailing spaces
        "-h", "-1",      # No column headers
        "-w", "65535",   # Wide output to avoid line wrapping
    ]
    result = subprocess.run(cmd, capture_output=True, text=True, timeout=60)
    if result.returncode != 0:
        stderr = result.stderr.strip()
        raise RuntimeError(f"sqlcmd failed (exit {result.returncode}): {stderr}")
    return result.stdout


def parse_rows(output: str) -> list[list[str]]:
    """Parse pipe-delimited sqlcmd output into a list of row-lists."""
    rows = []
    for line in output.strip().split("\n"):
        line = line.strip()
        if not line or line.startswith("(") or "rows affected" in line.lower():
            continue
        cells = [c.strip() for c in line.split("|")]
        rows.append(cells)
    return rows


def get_tables(server: str, database: str, username: str, password: str) -> list[tuple[str, str]]:
    """Get all user tables as (schema, name) tuples."""
    query = textwrap.dedent("""\
        SET NOCOUNT ON;
        SELECT TABLE_SCHEMA, TABLE_NAME
        FROM INFORMATION_SCHEMA.TABLES
        WHERE TABLE_TYPE = 'BASE TABLE'
        ORDER BY TABLE_SCHEMA, TABLE_NAME;
    """)
    output = run_sqlcmd(server, database, username, password, query)
    tables = []
    for row in parse_rows(output):
        if len(row) >= 2:
            tables.append((row[0], row[1]))
    return tables


def get_columns(server: str, database: str, username: str, password: str,
                schema: str, table: str) -> list[dict]:
    """Get column definitions for a table."""
    query = textwrap.dedent(f"""\
        SET NOCOUNT ON;
        SELECT
            c.COLUMN_NAME,
            c.DATA_TYPE,
            CAST(COALESCE(c.CHARACTER_MAXIMUM_LENGTH, -1) AS VARCHAR(20)),
            CAST(COALESCE(c.NUMERIC_PRECISION, -1) AS VARCHAR(20)),
            CAST(COALESCE(c.NUMERIC_SCALE, -1) AS VARCHAR(20)),
            c.IS_NULLABLE,
            COALESCE(c.COLUMN_DEFAULT, '')
        FROM INFORMATION_SCHEMA.COLUMNS c
        WHERE c.TABLE_SCHEMA = '{schema}' AND c.TABLE_NAME = '{table}'
        ORDER BY c.ORDINAL_POSITION;
    """)
    output = run_sqlcmd(server, database, username, password, query)
    columns = []
    for row in parse_rows(output):
        if len(row) >= 7:
            col = {
                "name": row[0],
                "data_type": row[1],
                "max_length": int(row[2]) if row[2] != "-1" else None,
                "precision": int(row[3]) if row[3] != "-1" else None,
                "scale": int(row[4]) if row[4] != "-1" else None,
                "nullable": row[5] == "YES",
                "default": row[6] if row[6] else None,
            }
            columns.append(col)
    return columns


def get_primary_keys(server: str, database: str, username: str, password: str,
                     schema: str, table: str) -> list[str]:
    """Get primary key column names for a table."""
    query = textwrap.dedent(f"""\
        SET NOCOUNT ON;
        SELECT kcu.COLUMN_NAME
        FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS tc
        JOIN INFORMATION_SCHEMA.KEY_COLUMN_USAGE kcu
            ON tc.CONSTRAINT_NAME = kcu.CONSTRAINT_NAME
            AND tc.TABLE_SCHEMA = kcu.TABLE_SCHEMA
        WHERE tc.TABLE_SCHEMA = '{schema}'
            AND tc.TABLE_NAME = '{table}'
            AND tc.CONSTRAINT_TYPE = 'PRIMARY KEY'
        ORDER BY kcu.ORDINAL_POSITION;
    """)
    output = run_sqlcmd(server, database, username, password, query)
    return [row[0] for row in parse_rows(output) if row]


def get_indexes(server: str, database: str, username: str, password: str,
                schema: str, table: str) -> list[dict]:
    """Get non-primary-key indexes for a table."""
    query = textwrap.dedent(f"""\
        SET NOCOUNT ON;
        SELECT
            i.name,
            CASE WHEN i.is_unique = 1 THEN 'UNIQUE' ELSE '' END,
            i.type_desc,
            STRING_AGG(c.name, ', ') WITHIN GROUP (ORDER BY ic.key_ordinal)
        FROM sys.indexes i
        JOIN sys.index_columns ic
            ON i.object_id = ic.object_id AND i.index_id = ic.index_id
        JOIN sys.columns c
            ON ic.object_id = c.object_id AND ic.column_id = c.column_id
        WHERE i.object_id = OBJECT_ID('{schema}.{table}')
            AND i.is_primary_key = 0
            AND i.type > 0
            AND ic.is_included_column = 0
        GROUP BY i.name, i.is_unique, i.type_desc
        ORDER BY i.name;
    """)
    output = run_sqlcmd(server, database, username, password, query)
    indexes = []
    for row in parse_rows(output):
        if len(row) >= 4:
            indexes.append({
                "name": row[0],
                "unique": row[1] == "UNIQUE",
                "type": row[2],
                "columns": row[3],
            })
    return indexes


def get_foreign_keys(server: str, database: str, username: str, password: str) -> list[dict]:
    """Get all foreign key constraints in the database."""
    query = textwrap.dedent("""\
        SET NOCOUNT ON;
        SELECT
            fk.name,
            OBJECT_SCHEMA_NAME(fk.parent_object_id) + '.' + OBJECT_NAME(fk.parent_object_id),
            STRING_AGG(COL_NAME(fkc.parent_object_id, fkc.parent_column_id), ', ')
                WITHIN GROUP (ORDER BY fkc.constraint_column_id),
            OBJECT_SCHEMA_NAME(fk.referenced_object_id) + '.' + OBJECT_NAME(fk.referenced_object_id),
            STRING_AGG(COL_NAME(fkc.referenced_object_id, fkc.referenced_column_id), ', ')
                WITHIN GROUP (ORDER BY fkc.constraint_column_id)
        FROM sys.foreign_keys fk
        JOIN sys.foreign_key_columns fkc
            ON fk.object_id = fkc.constraint_object_id
        GROUP BY fk.name, fk.parent_object_id, fk.referenced_object_id
        ORDER BY OBJECT_SCHEMA_NAME(fk.parent_object_id),
                 OBJECT_NAME(fk.parent_object_id),
                 fk.name;
    """)
    output = run_sqlcmd(server, database, username, password, query)
    fks = []
    for row in parse_rows(output):
        if len(row) >= 5:
            fks.append({
                "name": row[0],
                "child_table": row[1],
                "child_columns": row[2],
                "parent_table": row[3],
                "parent_columns": row[4],
            })
    return fks


def format_column_type(col: dict) -> str:
    """Format a column's SQL data type string."""
    dt = col["data_type"].upper()
    if col["max_length"] is not None:
        if col["max_length"] == -1:
            return f"{dt}(MAX)"
        return f"{dt}({col['max_length']})"
    if col["precision"] is not None and col["scale"] is not None:
        if dt in ("DECIMAL", "NUMERIC"):
            return f"{dt}({col['precision']}, {col['scale']})"
    return dt


def generate_create_table(schema: str, table: str, columns: list[dict],
                          pk_columns: list[str]) -> str:
    """Generate a CREATE TABLE DDL statement."""
    lines = [f"CREATE TABLE [{schema}].[{table}] ("]
    col_lines = []
    for col in columns:
        type_str = format_column_type(col)
        null_str = "NULL" if col["nullable"] else "NOT NULL"
        default_str = f" DEFAULT {col['default']}" if col["default"] else ""
        col_lines.append(f"    [{col['name']}] {type_str} {null_str}{default_str}")

    if pk_columns:
        pk_str = ", ".join(f"[{c}]" for c in pk_columns)
        col_lines.append(f"    CONSTRAINT [PK_{table}] PRIMARY KEY ({pk_str})")

    lines.append(",\n".join(col_lines))
    lines.append(");")
    return "\n".join(lines)


def generate_create_index(schema: str, table: str, idx: dict) -> str:
    """Generate a CREATE INDEX DDL statement."""
    unique = "UNIQUE " if idx["unique"] else ""
    idx_type = "NONCLUSTERED " if "NONCLUSTERED" in idx["type"].upper() else ""
    return (
        f"CREATE {unique}{idx_type}INDEX [{idx['name']}]\n"
        f"    ON [{schema}].[{table}] ({idx['columns']});"
    )


def generate_foreign_key(fk: dict) -> str:
    """Generate an ALTER TABLE ADD FOREIGN KEY statement."""
    return (
        f"ALTER TABLE [{fk['child_table']}]\n"
        f"    ADD CONSTRAINT [{fk['name']}]\n"
        f"    FOREIGN KEY ({fk['child_columns']})\n"
        f"    REFERENCES [{fk['parent_table']}] ({fk['parent_columns']});"
    )


def main() -> int:
    args = parse_args()

    # Resolve password: CLI arg > .env file > interactive prompt
    password = args["password"]
    if not password:
        password = read_password_from_env() or ""
    if not password:
        password = getpass.getpass(f"Enter password for {args['username']}@{args['server']}: ")
    if not password:
        print(f"{RED}FAIL{NC}  No password provided.")
        return 1

    server = args["server"]
    database = args["database"]
    username = args["username"]
    output_dir = args["output"]

    print()
    print("PreLab FHIR Server — Schema Export")
    print(f"Server   : {server}")
    print(f"Database : {database}")
    print(f"Output   : {output_dir}")
    print("========================================")

    # Verify sqlcmd is available
    try:
        subprocess.run(["sqlcmd", "-?"], capture_output=True, timeout=10)
    except FileNotFoundError:
        print(f"{RED}FAIL{NC}  sqlcmd not found on PATH.")
        print("      Install via: winget install Microsoft.SqlCmd")
        print("      Or install SQL Server Management Studio (SSMS).")
        return 1

    # Verify connectivity
    print()
    print("Connecting to SQL Server...")
    try:
        run_sqlcmd(server, database, username, password, "SELECT 1;")
        print(f"{GREEN}  OK{NC}    Connected to {server}/{database}")
    except RuntimeError as e:
        print(f"{RED}  FAIL{NC}  {e}")
        return 1

    # Get tables
    print()
    print("Discovering schema...")
    tables = get_tables(server, database, username, password)
    if not tables:
        print(f"{RED}  FAIL{NC}  No tables found. Has HAPI started at least once?")
        return 1
    print(f"  Found {len(tables)} tables.")

    os.makedirs(output_dir, exist_ok=True)

    # -----------------------------------------------------------------------
    # Export CREATE TABLE statements
    # -----------------------------------------------------------------------
    print()
    print("Exporting table definitions...")
    table_ddl_parts = []
    summary_lines = []

    for schema, table in tables:
        columns = get_columns(server, database, username, password, schema, table)
        pk_columns = get_primary_keys(server, database, username, password, schema, table)

        if columns:
            ddl = generate_create_table(schema, table, columns, pk_columns)
            table_ddl_parts.append(ddl)
            summary_lines.append(f"{schema}.{table}: {len(columns)} columns")
            print(f"  {GREEN}OK{NC}    [{schema}].[{table}] ({len(columns)} columns)")
        else:
            print(f"  {YELLOW}SKIP{NC}  [{schema}].[{table}] (no columns found)")

    tables_file = os.path.join(output_dir, "tables.sql")
    with open(tables_file, "w", encoding="utf-8") as f:
        f.write("-- =======================================================================\n")
        f.write(f"-- HAPI FHIR auto-generated schema — {database}\n")
        f.write("-- =======================================================================\n")
        f.write("-- This file was exported by scripts/export-schema.py.\n")
        f.write("-- It contains the CREATE TABLE statements for all tables generated by\n")
        f.write("-- HAPI FHIR's Hibernate DDL and Flyway migrations on first startup.\n")
        f.write("--\n")
        f.write("-- PURPOSE: Reference material for building the custom FHIR server.\n")
        f.write("-- DO NOT run this file against the KestralFHIR database — HAPI manages\n")
        f.write("-- its own schema. This export is for reading and understanding only.\n")
        f.write("--\n")
        f.write("-- KEY OBSERVATIONS FOR MIGRATION:\n")
        f.write("--   - Tables prefixed HFJ_ are HAPI's core resource storage tables\n")
        f.write("--   - PARTITION_ID columns enable multi-tenant data isolation\n")
        f.write("--   - RES_ID is HAPI's internal surrogate key for resources\n")
        f.write("--   - SP_ prefixed tables store search parameter indexes\n")
        f.write("--   - IDX_ prefixed tables store composite search indexes\n")
        f.write("-- =======================================================================\n")
        f.write(f"-- Total tables: {len(table_ddl_parts)}\n")
        f.write("-- =======================================================================\n\n")
        f.write("\n\n".join(table_ddl_parts))
        f.write("\n")
    print(f"  Wrote {tables_file}")

    # -----------------------------------------------------------------------
    # Export indexes
    # -----------------------------------------------------------------------
    print()
    print("Exporting indexes...")
    index_ddl_parts = []
    index_count = 0

    for schema, table in tables:
        indexes = get_indexes(server, database, username, password, schema, table)
        for idx in indexes:
            ddl = generate_create_index(schema, table, idx)
            index_ddl_parts.append(ddl)
            index_count += 1

    indexes_file = os.path.join(output_dir, "indexes.sql")
    with open(indexes_file, "w", encoding="utf-8") as f:
        f.write("-- =======================================================================\n")
        f.write(f"-- HAPI FHIR auto-generated indexes — {database}\n")
        f.write("-- =======================================================================\n")
        f.write("-- Non-primary-key indexes. Includes both HAPI's default indexes and\n")
        f.write("-- any indexes created during search parameter registration.\n")
        f.write("--\n")
        f.write("-- KEY OBSERVATIONS FOR MIGRATION:\n")
        f.write("--   - Most indexes include PARTITION_ID as the leading column\n")
        f.write("--   - SP_ table indexes support FHIR search parameter lookups\n")
        f.write("--   - The custom server should create equivalent indexes for any\n")
        f.write("--     search parameters it supports\n")
        f.write("-- =======================================================================\n")
        f.write(f"-- Total indexes: {index_count}\n")
        f.write("-- =======================================================================\n\n")
        f.write("\n\n".join(index_ddl_parts))
        f.write("\n")
    print(f"  {index_count} indexes -> {indexes_file}")

    # -----------------------------------------------------------------------
    # Export foreign keys
    # -----------------------------------------------------------------------
    print()
    print("Exporting foreign keys...")
    fks = get_foreign_keys(server, database, username, password)

    fk_file = os.path.join(output_dir, "foreign-keys.sql")
    with open(fk_file, "w", encoding="utf-8") as f:
        f.write("-- =======================================================================\n")
        f.write(f"-- HAPI FHIR auto-generated foreign keys — {database}\n")
        f.write("-- =======================================================================\n")
        f.write("-- Foreign key constraints define relationships between HAPI's tables.\n")
        f.write("-- The custom server may choose different referential integrity strategies\n")
        f.write("-- (e.g., application-level enforcement instead of database FK constraints)\n")
        f.write("-- but should understand these relationships.\n")
        f.write("-- =======================================================================\n")
        f.write(f"-- Total foreign keys: {len(fks)}\n")
        f.write("-- =======================================================================\n\n")
        for fk in fks:
            f.write(generate_foreign_key(fk))
            f.write("\n\n")
    print(f"  {len(fks)} foreign keys -> {fk_file}")

    # -----------------------------------------------------------------------
    # Write summary
    # -----------------------------------------------------------------------
    summary_file = os.path.join(output_dir, "summary.txt")
    with open(summary_file, "w", encoding="utf-8") as f:
        f.write(f"HAPI FHIR Schema Summary — {database}\n")
        f.write("=" * 60 + "\n")
        f.write(f"Tables:       {len(tables)}\n")
        f.write(f"Indexes:      {index_count}\n")
        f.write(f"Foreign keys: {len(fks)}\n")
        f.write("=" * 60 + "\n\n")
        f.write("Tables:\n")
        for line in summary_lines:
            f.write(f"  {line}\n")
    print(f"  Summary -> {summary_file}")

    # -----------------------------------------------------------------------
    # Done
    # -----------------------------------------------------------------------
    print()
    print("========================================")
    print(f"{GREEN}Schema export complete.{NC}")
    print(f"  Output: {output_dir}/")
    print(f"  Tables: {len(tables)}, Indexes: {index_count}, FKs: {len(fks)}")
    print()
    return 0


if __name__ == "__main__":
    sys.exit(main())
