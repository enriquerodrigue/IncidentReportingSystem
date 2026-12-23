#!/bin/bash
# Runs ON the EC2 server (sent by GitHub Actions through SSM Run Command).
# Writes /opt/incidents/.env from Secrets Manager, pulls the new images and restarts the stack.
# If the backend isn't healthy within the time limit, it puts the previous version back.
#
# Usage: remote-deploy.sh REGION BACKEND_IMAGE FRONTEND_IMAGE DB_HOST APP_URL DEMO_DATA \
#                         DB_SECRET_ARN JWT_SECRET_ARN ADMIN_SECRET_ARN MAIL_SECRET_ARN
set -euo pipefail

REGION=$1 BACKEND_IMAGE=$2 FRONTEND_IMAGE=$3 DB_HOST=$4 APP_URL=$5 DEMO_DATA=$6
DB_SECRET=$7 JWT_SECRET=$8 ADMIN_SECRET=$9 MAIL_SECRET=${10}
DIR=/opt/incidents
HEALTH_TIMEOUT=300

cd "$DIR"
trap 'rm -f "$DIR/.env.new"' EXIT
log() { echo "[deploy $(date -u +%H:%M:%S)] $*"; }

# First deploy right after the server was created: wait for its setup script (Docker install) to finish
if command -v cloud-init >/dev/null; then cloud-init status --wait >/dev/null || true; fi
docker compose version >/dev/null

secret() { aws secretsmanager get-secret-value --region "$REGION" --secret-id "$1" --query SecretString --output text; }
field() { python3 -c 'import json,sys; print(json.loads(sys.argv[1]).get(sys.argv[2], ""))' "$1" "$2"; }
# NAME='value' for docker compose's .env parser (single quotes: taken literally, no expansion)
kv() {
  if [[ $2 == *"'"* || $2 == *$'\n'* ]]; then
    echo "$1 contains a single quote or a line break, which .env can't hold. Change it in Secrets Manager." >&2
    exit 1
  fi
  printf "%s='%s'\n" "$1" "$2"
}

log "Reading secrets"
db=$(secret "$DB_SECRET"); jwt=$(secret "$JWT_SECRET"); admin=$(secret "$ADMIN_SECRET"); mail=$(secret "$MAIL_SECRET")

umask 077
{
  kv BACKEND_IMAGE "$BACKEND_IMAGE"
  kv FRONTEND_IMAGE "$FRONTEND_IMAGE"
  kv DB_URL "jdbc:mysql://$DB_HOST:3306/incident_db?sslMode=REQUIRED&serverTimezone=UTC"
  kv DB_USERNAME "$(field "$db" username)"
  kv DB_PASSWORD "$(field "$db" password)"
  kv JWT_SECRET "$(field "$jwt" secret)"
  kv ADMIN_INITIAL_PASSWORD "$(field "$admin" password)"
  kv FRONTEND_URL "$APP_URL"
  kv CORS_ORIGINS "$APP_URL"
  kv DEMO_DATA "$DEMO_DATA"
  mail_host=$(field "$mail" host)
  if [ -n "$mail_host" ]; then
    kv MAIL_HOST "$mail_host"
    kv MAIL_PORT "$(field "$mail" port)"
    kv MAIL_USERNAME "$(field "$mail" username)"
    kv MAIL_PASSWORD "$(field "$mail" password)"
    kv MAIL_SMTP_AUTH true
    kv MAIL_STARTTLS true
    from=$(field "$mail" from)
    if [ -n "$from" ]; then kv MAIL_FROM "$from"; fi
  else
    kv MAIL_HOST mail.invalid   # email disabled: sends fail fast and are logged
  fi
} > .env.new

log "Logging in to the image registry"
aws ecr get-login-password --region "$REGION" | docker login --username AWS --password-stdin "${BACKEND_IMAGE%%/*}" >/dev/null

if [ -f .env ]; then cp .env .env.previous; fi
mv .env.new .env

log "Pulling $BACKEND_IMAGE and $FRONTEND_IMAGE"
docker compose pull --quiet

log "Starting"
docker compose up -d --remove-orphans

healthy() {
  local deadline=$((SECONDS + HEALTH_TIMEOUT))
  until grep -q '"UP"' <<< "$(curl -fsS http://127.0.0.1:8080/actuator/health 2>/dev/null)"; do
    if [ $SECONDS -ge $deadline ]; then return 1; fi
    sleep 5
  done
  curl -fsS -o /dev/null http://127.0.0.1/
}

if healthy; then
  log "Healthy. Deployed $BACKEND_IMAGE"
  docker image prune -af --filter "until=168h" >/dev/null || true
  exit 0
fi

log "NOT healthy after ${HEALTH_TIMEOUT}s. Backend log:"
docker compose logs --tail 80 backend || true
if [ -f .env.previous ]; then
  log "Rolling back to the previous version"
  cp .env.previous .env
  docker compose up -d --remove-orphans
  if healthy; then log "Previous version is back up"; else log "Previous version is not healthy either"; fi
fi
exit 1
