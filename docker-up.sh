#!/bin/sh
set -eu
cd "$(dirname "$0")"
APP_PORT=$(sed -n 's/^server.port=//p' src/main/resources/application.properties)
export APP_PORT

# Both projects track the compiled CSS in source control.
./mvnw package -DskipTests -Dskip.npm -Dskip.installnodenpm
docker compose up -d --force-recreate
