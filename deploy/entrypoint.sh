#!/bin/sh
set -eu

# Render provides a PostgreSQL URI, while the JDBC driver needs a JDBC URL.
# User/password are supplied separately by Render's database references so no
# URL decoding or credentials-in-query-string conversion is necessary.
case "${DATABASE_URL:-}" in
  postgres://*|postgresql://*)
    : "${DATABASE_USER:?Set DATABASE_USER from the database user property}"
    : "${DATABASE_PASSWORD:?Set DATABASE_PASSWORD from the database password property}"
    database_endpoint="${DATABASE_URL#*://}"
    database_endpoint="${database_endpoint#*@}"
    export DATABASE_URL="jdbc:postgresql://${database_endpoint}"
    ;;
esac

if [ -z "${BASE_URL:-}" ] && [ -n "${RENDER_EXTERNAL_URL:-}" ]; then
  export BASE_URL="$RENDER_EXTERNAL_URL"
fi

exec java -jar /app/linkverse.jar
