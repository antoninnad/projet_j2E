#!/usr/bin/env bash
set -euo pipefail

storage=$(mktemp -d)
trap 'rm -rf -- "$storage"' EXIT
trap 'exit 143' TERM

export SERVER_ADDRESS=127.0.0.1
export SPRING_DATASOURCE_URL='jdbc:h2:mem:lagui_e2e;DB_CLOSE_DELAY=-1'
export SPRING_DATASOURCE_USERNAME=sa
export SPRING_DATASOURCE_PASSWORD=
export SPRING_FLYWAY_URL="$SPRING_DATASOURCE_URL"
export SPRING_FLYWAY_USER=sa
export SPRING_FLYWAY_PASSWORD=
export SPRING_DEVTOOLS_RESTART_ENABLED=false
export APP_DEMO_ENABLED=true
export APP_STORAGE_ROOT="$storage"
export APP_FRONTEND_DEV_SERVER_URL=

./mvnw -B -q spring-boot:run -Dspring-boot.run.profiles=h2 \
  '-Dspring-boot.run.arguments=--debug=false --logging.level.root=INFO --logging.level.org.hibernate.SQL=INFO'
