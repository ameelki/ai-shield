#!/usr/bin/env bash
# Lance le rapport AI Shield sur un projet Maven, sans modifier son pom.xml.
# Usage : rapport.sh DOSSIER_DU_PROJET DOSSIER_DE_TRAVAIL
set -euo pipefail
project=${1:-}; work=${2:-}
[ -n "$project" ] && [ -n "$work" ] || { echo "Usage : rapport.sh DOSSIER_DU_PROJET DOSSIER_DE_TRAVAIL" >&2; exit 2; }
root=$(cd "$(dirname "$0")/.." && pwd)
source_dir="$root/ai-shield-maven-plugin"
mkdir -p "$work"
work=$(cd "$work" && pwd)
cd "$project"
[ -f pom.xml ] || { echo "Aucun pom.xml dans $(pwd) : le rapport demande un projet Maven (Gradle n'est pas pris en charge)." >&2; exit 1; }

# Le Maven du projet d'abord, puis celui de l'ordinateur.
if [ -f mvnw ]; then maven=(sh "$(pwd)/mvnw")
elif command -v mvn >/dev/null; then maven=(mvn)
else echo "Maven est introuvable : installez Maven 3.9, ou ajoutez Maven Wrapper (mvnw) au projet." >&2; exit 1; fi
java_version=$("${maven[@]}" -version | sed -n 's/^Java version: \([0-9]*\).*/\1/p')
[ "${java_version:-0}" -ge 17 ] || { echo "Maven utilise Java ${java_version:-inconnu} : il faut un JDK 17 ou plus (JAVA_HOME)." >&2; exit 1; }

version=$(sed -n 's:^  <version>\(.*\)</version>.*:\1:p' "$source_dir/pom.xml" | head -1)
goal="io.aishield:ai-shield-maven-plugin:$version:rapport"

# Installe le module à partir des sources livrées avec ce plugin, une fois tant qu'elles ne changent pas.
sources=$(cd "$source_dir" && find src/main pom.xml -type f | LC_ALL=C sort | while read -r f; do cat "$f"; done | cksum | cut -d' ' -f1)
installed="$work/installe-$version-$sources"
if [ ! -f "$installed" ]; then
  echo "Première utilisation : installation du module de rapport $version dans le dépôt Maven local…"
  mkdir -p "$work/module-$version-$sources"
  cp -R "$source_dir/src" "$source_dir/pom.xml" "$work/module-$version-$sources/"
  "${maven[@]}" -q -B -f "$work/module-$version-$sources/pom.xml" install -Dmaven.test.skip=true
  touch "$installed"
fi

# Compile, puis contrôle. Les tests ne sont pas lancés.
echo "Contrôle du projet…"
goals=(process-test-classes)
# Si le projet déclare déjà le rapport, Maven le lance avec les réglages du projet.
grep -rqs --include=pom.xml --exclude-dir=target "<goal>rapport</goal>" . || goals+=("$goal")
touch "$work/debut"
log="$work/dernier-controle.log"
status=0
"${maven[@]}" -B "${goals[@]}" > "$log" 2>&1 || status=$?
grep -E 'AI Shield : ([0-9]|aucune|ce module)' "$log" || true
find . -path '*/target/ai-shield/rapport.json' -newer "$work/debut" | while read -r report; do echo "Données : $(pwd)/${report#./}"; done
if [ "$status" -ne 0 ]; then
  grep 'ERROR' "$log" | head -15 >&2 || true
  # Module effacé du dépôt Maven local : il sera réinstallé au prochain essai.
  if grep -q 'ERROR.*Plugin io.aishield:ai-shield-maven-plugin' "$log"; then rm -f "$installed"; fi
  echo "Le build a échoué. Journal complet : $log" >&2
  exit 1
fi
