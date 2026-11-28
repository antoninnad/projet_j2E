#!/usr/bin/env bash
# Restauration d'une sauvegarde produite par scripts/sauvegarde.sh (T46).
#
#   scripts/restauration.sh local  sauvegardes/sauvegarde-….tar.gz   application arrêtée
#   scripts/restauration.sh docker sauvegardes/sauvegarde-….tar.gz
#
# En local, la base et le stockage actuels sont d'abord mis de côté (suffixe .avant-restauration-…), puis la
# cohérence est vérifiée : chaque fichier enregistré en base doit avoir son contenu. Au démarrage suivant,
# l'application l'affiche aussi : « Stockage vérifié : N fichier(s), aucun contenu manquant… ».
set -euo pipefail

MODE="${1:-}"
ARCHIVE="${2:-}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DB_FILE="${DB_FILE:-$ROOT/data/projetdb.mv.db}"
STORAGE_DIR="${STORAGE_DIR:-$ROOT/storage}"
COMPOSE=(docker compose -f "$ROOT/docker-compose.postgres.yml")
STAMP="$(date +%Y%m%d-%H%M%S)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

[ -n "$MODE" ] && [ -f "$ARCHIVE" ] || { echo "Usage : $0 local|docker <archive.tar.gz>" >&2; exit 2; }
tar -C "$WORK" -xzf "$ARCHIVE"
grep -q "^mode=$MODE$" "$WORK/MANIFESTE.txt" || { echo "Cette archive n'a pas été faite en mode $MODE." >&2; exit 1; }
(cd "$WORK" && grep ' base/' MANIFESTE.txt | sha256sum -c --quiet -) || { echo "Archive corrompue (empreinte de la base)." >&2; exit 1; }

h2_jar() {
    ls "$HOME"/.m2/repository/com/h2database/h2/*/h2-*.jar 2>/dev/null | grep -v sources | sort -V | tail -1
}

case "$MODE" in
local)
    JAR="$(h2_jar)"
    if [ -f "$DB_FILE" ] && [ -n "$JAR" ] && ! java -cp "$JAR" org.h2.tools.Shell -url "jdbc:h2:file:${DB_FILE%.mv.db}" \
            -user sa -password "" -sql "SELECT 1" >/dev/null 2>&1; then
        echo "La base est ouverte par une application en cours : arrêtez-la avant de restaurer." >&2
        exit 1
    fi
    [ -f "$DB_FILE" ] && mv "$DB_FILE" "$DB_FILE.avant-restauration-$STAMP"
    [ -d "$STORAGE_DIR" ] && mv "$STORAGE_DIR" "$STORAGE_DIR.avant-restauration-$STAMP"
    mkdir -p "$(dirname "$DB_FILE")" "$STORAGE_DIR"
    cp "$WORK/base/projetdb.mv.db" "$DB_FILE"
    cp -a "$WORK/storage/." "$STORAGE_DIR/"

    if [ -n "$JAR" ]; then
        missing=0
        while IFS= read -r path; do
            [ -z "$path" ] && continue
            [ -f "$STORAGE_DIR/$path" ] || { echo "  contenu manquant : $path" >&2; missing=$((missing + 1)); }
        done < <(java -cp "$JAR" org.h2.tools.Shell -url "jdbc:h2:file:${DB_FILE%.mv.db}" -user sa -password "" \
                    -sql "SELECT storage_path FROM files" | sed '1d;$d' | tr -d ' ')
        total=$(java -cp "$JAR" org.h2.tools.Shell -url "jdbc:h2:file:${DB_FILE%.mv.db}" -user sa -password "" \
                    -sql "SELECT COUNT(*) FROM files" | sed -n 2p | tr -d ' ')
        echo "Vérification : $total fichier(s) en base, $missing contenu(s) manquant(s)."
        [ "$missing" -eq 0 ] || exit 1
    fi
    echo "Restauration terminée. Anciennes données conservées avec le suffixe .avant-restauration-$STAMP."
    ;;
docker)
    set -a; [ -f "$ROOT/.env" ] && . "$ROOT/.env"; set +a
    : "${POSTGRES_USER:=projetj2e}" "${POSTGRES_DB:=projetj2e}"
    "${COMPOSE[@]}" stop app
    "${COMPOSE[@]}" exec -T postgres pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists --no-owner \
        < "$WORK/base/projetdb.dump"
    tar -C "$WORK/storage" -cf - . | "${COMPOSE[@]}" run --rm --no-deps -T --entrypoint sh app \
        -c 'find /app/storage -mindepth 1 -delete && tar -C /app/storage -xf -'
    "${COMPOSE[@]}" start app
    echo "Restauration terminée. Vérifier le journal : ${COMPOSE[*]} logs app | grep 'Stockage'"
    ;;
*)
    echo "Usage : $0 local|docker <archive.tar.gz>" >&2
    exit 2
    ;;
esac
