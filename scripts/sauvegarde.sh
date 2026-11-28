#!/usr/bin/env bash
# Sauvegarde cohérente de la base et des fichiers importés (T46).
#
#   scripts/sauvegarde.sh local  [dossier]   H2 fichier (data/projetdb.mv.db) + storage/ ; application arrêtée
#   scripts/sauvegarde.sh docker [dossier]   PostgreSQL + volume de stockage du déploiement docker-compose
#
# Produit une archive sauvegarde-AAAAMMJJ-HHMMSS.tar.gz (dossier par défaut : sauvegardes/), qui contient la base,
# le stockage et un manifeste. Base et stockage sont sauvegardés ensemble : l'un sans l'autre est incohérent.
set -euo pipefail

MODE="${1:-}"
DEST="${2:-sauvegardes}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DB_FILE="${DB_FILE:-$ROOT/data/projetdb.mv.db}"
STORAGE_DIR="${STORAGE_DIR:-$ROOT/storage}"
COMPOSE=(docker compose -f "$ROOT/docker-compose.postgres.yml")
STAMP="$(date +%Y%m%d-%H%M%S)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

h2_jar() {
    ls "$HOME"/.m2/repository/com/h2database/h2/*/h2-*.jar 2>/dev/null | grep -v sources | sort -V | tail -1
}

case "$MODE" in
local)
    [ -f "$DB_FILE" ] || { echo "Base introuvable : $DB_FILE" >&2; exit 1; }
    JAR="$(h2_jar)"
    if [ -n "$JAR" ] && ! java -cp "$JAR" org.h2.tools.Shell -url "jdbc:h2:file:${DB_FILE%.mv.db}" -user sa -password "" \
            -sql "SELECT 1" >/dev/null 2>&1; then
        echo "La base est ouverte par une application en cours : arrêtez-la avant de sauvegarder." >&2
        exit 1
    fi
    mkdir -p "$WORK/base" "$WORK/storage"
    cp "$DB_FILE" "$WORK/base/projetdb.mv.db"
    [ -d "$STORAGE_DIR" ] && cp -a "$STORAGE_DIR/." "$WORK/storage/"
    ;;
docker)
    set -a; [ -f "$ROOT/.env" ] && . "$ROOT/.env"; set +a
    : "${POSTGRES_USER:=projetj2e}" "${POSTGRES_DB:=projetj2e}"
    echo "Arrêt de l'application le temps de la sauvegarde (PostgreSQL reste démarré)…"
    "${COMPOSE[@]}" stop app
    mkdir -p "$WORK/base" "$WORK/storage"
    "${COMPOSE[@]}" exec -T postgres pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc > "$WORK/base/projetdb.dump"
    "${COMPOSE[@]}" run --rm --no-deps -T --entrypoint tar app -C /app/storage -cf - . | tar -C "$WORK/storage" -xf -
    "${COMPOSE[@]}" start app
    ;;
*)
    echo "Usage : $0 local|docker [dossier]" >&2
    exit 2
    ;;
esac

{
    echo "mode=$MODE"
    echo "date=$(date -Iseconds)"
    echo "fichiers_stockes=$(find "$WORK/storage" -type f | wc -l | tr -d ' ')"
    (cd "$WORK" && find base -type f -exec sha256sum {} \;)
} > "$WORK/MANIFESTE.txt"

mkdir -p "$DEST"
ARCHIVE="$DEST/sauvegarde-$STAMP.tar.gz"
tar -C "$WORK" -czf "$ARCHIVE" MANIFESTE.txt base storage
echo "Sauvegarde créée : $ARCHIVE"
sed 's/^/  /' "$WORK/MANIFESTE.txt"
