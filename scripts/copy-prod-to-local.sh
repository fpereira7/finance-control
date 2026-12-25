#!/usr/bin/env bash
# Replaces the local database with a copy of production, users and passwords included.
# Production is only read. The target is always the local container below.
set -euo pipefail

ENV_FILE="$HOME/.config/finance-control/prod-db.env"
CONTAINER="finance-control-db"
# Same major version as production: pg_dump refuses newer servers.
DUMP_IMAGE="postgres:17-alpine"

DB="finance_control"
NEW_DB="${DB}_new"
BACKUP_DB="${DB}_backup"
OLD_BACKUP_DB="${DB}_backup_old"

fail() {
	echo "ERRO: $*" >&2
	exit 1
}

# Usage: local_psql <database> [psql options]. Reads SQL from stdin when there is no -c.
local_psql() {
	local database="$1"
	shift
	docker exec -i "$CONTAINER" psql -U postgres -d "$database" -X -q -At -v ON_ERROR_STOP=1 "$@"
}

check_access_file() {
	[ -f "$ENV_FILE" ] || fail "arquivo de acesso não encontrado: $ENV_FILE (veja o README)."
	[ "$(ls -lL "$ENV_FILE" | cut -c5-10)" = "------" ] \
		|| fail "outros usuários podem ler $ENV_FILE. Rode: chmod 600 $ENV_FILE"
	local name
	for name in PGHOST PGPORT PGDATABASE PGUSER PGPASSWORD; do
		grep -qE "^${name}=.+" "$ENV_FILE" || fail "preencha $name em $ENV_FILE"
	done
}

check_local_database() {
	[ "$(docker inspect -f '{{.State.Running}}' "$CONTAINER" 2>/dev/null)" = "true" ] \
		|| fail "o banco local não está rodando. Rode: docker compose up -d"
	[ "$(local_psql postgres -c "select count(*) from pg_database where datname = '$DB'")" = "1" ] \
		|| fail "o banco $DB não existe no container $CONTAINER."
	local connections
	connections="$(local_psql postgres -c "select count(*) from pg_stat_activity where datname = '$DB'")"
	[ "$connections" = "0" ] \
		|| fail "$connections conexões abertas no banco local. Pare o backend e feche outros programas que usem o banco."
}

drop_new_database() {
	local_psql postgres -c "drop database if exists $NEW_DB" >/dev/null 2>&1 || true
}

copy_production() {
	drop_new_database
	local_psql postgres -c "create database $NEW_DB"
	# Postgres 16 does not know transaction_timeout, and "public" already exists in a new database.
	# pg_attver is an internal marker that Supabase adds to the columns and plain Postgres rejects.
	docker run --rm --env-file "$ENV_FILE" "$DUMP_IMAGE" \
		pg_dump --no-password --schema=public --no-owner --no-privileges \
		| sed -e '/^SET transaction_timeout = 0;$/d' \
			-e '/^ALTER TABLE ONLY .* ALTER COLUMN .* SET (pg_attver=[0-9]*);$/d' \
			-e 's/^CREATE SCHEMA public;$/CREATE SCHEMA IF NOT EXISTS public;/' \
		| local_psql "$NEW_DB" --single-transaction >/dev/null \
		|| fail "a cópia falhou. O banco local não foi alterado."
}

check_copy() {
	local table
	for table in users salaries monthly_expenses import_batches credit_card_transactions flyway_schema_history; do
		[ -n "$(local_psql "$NEW_DB" -c "select to_regclass('public.$table')")" ] \
			|| fail "a tabela $table não veio na cópia. O banco local não foi alterado."
	done
	[ "$(local_psql "$NEW_DB" -c "select count(*) > 0 from users")" = "t" ] \
		|| fail "a cópia veio sem usuários. O banco local não foi alterado."
	[ "$(local_psql "$NEW_DB" -c "select count(*) from flyway_schema_history where not success")" = "0" ] \
		|| fail "a produção tem uma migração com falha. O banco local não foi alterado."
}

# The first backup keeps the original local data under a dated name and is never replaced.
swap_databases() {
	local backup="$BACKUP_DB"
	local backups
	backups="$(local_psql postgres -c "select count(*) from pg_database where datname like '${DB}\_backup\_2%'")"
	if [ "$backups" = "0" ]; then
		backup="${BACKUP_DB}_$(date +%Y%m%d_%H%M%S)"
	fi
	local_psql postgres -c "drop database if exists $OLD_BACKUP_DB" 2>/dev/null
	local previous
	previous="$(local_psql postgres -c "select count(*) from pg_database where datname = '$backup'")"
	{
		if [ "$previous" = "1" ]; then
			echo "alter database $backup rename to $OLD_BACKUP_DB;"
		fi
		echo "alter database $DB rename to $backup;"
		echo "alter database $NEW_DB rename to $DB;"
	} | local_psql postgres --single-transaction \
		|| fail "a troca falhou. O banco local não foi alterado."
	local_psql postgres -c "drop database if exists $OLD_BACKUP_DB" 2>/dev/null
	echo "Banco anterior guardado como: $backup"
}

print_rows() {
	echo "Linhas por tabela:"
	local table
	for table in $(local_psql "$DB" -c "select tablename from pg_tables where schemaname = 'public' order by 1"); do
		printf '  %-28s %s\n' "$table" "$(local_psql "$DB" -c "select count(*) from public.$table" </dev/null)"
	done
}

check_access_file
check_local_database
trap drop_new_database EXIT
echo "Copiando a produção..."
copy_production
check_copy
swap_databases
print_rows
echo "Pronto. Ligue o backend e entre com o e-mail e a senha de produção."
