#!/usr/bin/env bash
# Compile les sources Java livrées avec le plugin, dans un dossier de travail conservé entre les mises à jour.
# Usage : compiler.sh installer|demo DOSSIER_DE_TRAVAIL
set -euo pipefail
action=${1:-}; work=${2:-}
case "$action" in installer|demo) ;; *) echo "Usage : compiler.sh installer|demo DOSSIER" >&2; exit 2 ;; esac
[ -n "$work" ] || { echo "Dossier de travail manquant" >&2; exit 2; }
root=$(cd "$(dirname "$0")/.." && pwd)
command -v mvn >/dev/null || { echo "Maven est introuvable : installez Maven 3.9 ou plus." >&2; exit 1; }
java_version=$(mvn -version | sed -n 's/^Java version: \([0-9]*\).*/\1/p')
[ "${java_version:-0}" -ge 21 ] || { echo "Maven utilise Java ${java_version:-inconnu} : il faut un JDK 21 ou plus (JAVA_HOME)." >&2; exit 1; }

mkdir -p "$work"
work=$(cd "$work" && pwd)
case "$work/" in "$root"/*) echo "Le dossier de travail doit être en dehors du plugin." >&2; exit 2 ;; esac
# Seules les sources sont remplacées : .env et data/ de la démonstration sont gardés.
for module in ai-shield-spring-boot-starter ai-shield-monitor ai-shield-maven-plugin demo-boutique; do
  mkdir -p "$work/$module"
  rm -rf "${work:?}/${module:?}/src"
  cp -R "$root/$module/src" "$root/$module/pom.xml" "$work/$module/"
done
cp "$root/pom.xml" "$root/demo.sh" "$root/attaques.sh" "$work/"
chmod +x "$work/demo.sh" "$work/attaques.sh"

cd "$work"
if [ "$action" = installer ]; then
  mvn -q -B install -pl ai-shield-spring-boot-starter -am
  version=$(sed -n 's:.*<version>\(.*\)</version>.*:\1:p' ai-shield-spring-boot-starter/pom.xml | head -1)
  echo "Librairie installée dans le dépôt Maven local : io.aishield:ai-shield-spring-boot-starter:$version"
else
  mvn -q -B package
  echo "Démonstration prête dans : $work"
fi
