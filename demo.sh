#!/usr/bin/env bash
# Lance le monitoring et la boutique de démonstration, avec des clés aléatoires créées au premier lancement.
set -euo pipefail
cd "$(dirname "$0")"
if [ ! -f .env ]; then
  umask 077
  rand() { od -An -N24 -tx1 /dev/urandom | tr -d ' \n'; }
  printf 'MONITOR_USER=admin\nMONITOR_PASSWORD=%s\nMONITOR_KEY=%s\n' "$(rand)" "$(rand)" > .env
fi
# Un .env créé par une version précédente n'a pas encore de jeton pour le connecteur Claude.
grep -q '^MONITOR_MCP_TOKEN=' .env || printf 'MONITOR_MCP_TOKEN=%s\n' "$(od -An -N24 -tx1 /dev/urandom | tr -d ' \n')" >> .env
set -a; . ./.env; set +a
[ -f ai-shield-monitor/target/ai-shield-monitor-0.3.0-SNAPSHOT.jar ] && [ -f demo-boutique/target/demo-boutique-0.3.0-SNAPSHOT.jar ] || mvn -q package
SPRING_SECURITY_USER_NAME=$MONITOR_USER SPRING_SECURITY_USER_PASSWORD=$MONITOR_PASSWORD \
  MONITOR_APPS_0_NAME=boutique-demo MONITOR_APPS_0_KEY=$MONITOR_KEY \
  java -jar ai-shield-monitor/target/ai-shield-monitor-0.3.0-SNAPSHOT.jar & monitor=$!
MONITOR_URL=http://localhost:${MONITOR_PORT:-8090} java -jar demo-boutique/target/demo-boutique-0.3.0-SNAPSHOT.jar & shop=$!
trap 'kill $monitor $shop 2>/dev/null' EXIT
echo "Monitoring : http://localhost:${MONITOR_PORT:-8090}  (compte $MONITOR_USER, mot de passe dans .env)"
wait
