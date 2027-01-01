# AI Shield : protection et monitoring pour Spring Boot

Version 0.3.0, pour essai. Spring Boot 4.2.1, Spring AI 2.1.1, Java 21.

| Module | Rôle |
| --- | --- |
| `ai-shield-spring-boot-starter` | Librairie à ajouter à vos applications |
| `ai-shield-monitor` | Application de monitoring (tableau de bord, alertes, journaux) |
| `demo-boutique` | Boutique fictive avec un faux modèle d'IA, pour tester sans frais |

## Essayer

Il faut Java 21, Maven et bash (sous Windows : WSL ou Git Bash).

```bash
mvn package      # compile et lance les 35 tests
./demo.sh        # démarre le monitoring (8090) et la boutique (8080)
./attaques.sh    # dans un autre terminal : attaques simulées, en local
```

Guide pas à pas, avec les résultats attendus et les pannes courantes : [Tester en local](docs/TESTER-EN-LOCAL.md).
Fonctionnement de chaque version, avec schémas : [Versions](docs/versions/README.md).

Ouvrez http://localhost:8090. Le compte est `admin` ; son mot de passe aléatoire est dans `.env`.

## Plugin Claude Code

Dans Claude Code :

```text
/plugin install ai-shield --marketplace ameelki/ai-shield
```

- `/ai-shield:installer` ajoute la librairie à votre projet Spring Boot, en mode observation.
- `/ai-shield:verifier` contrôle la protection du projet, sans rien modifier.
- `/ai-shield:demo` lance la démonstration sur votre ordinateur.

Le plugin ne contient ni hook ni serveur, et n'envoie aucune donnée. `installer` et `demo` lancent `scripts/compiler.sh`, qui compile les sources avec Maven : Maven télécharge les dépendances, et `installer` place la librairie dans votre dépôt Maven local. `demo` démarre deux applications locales. Autres façons de l'ajouter : [mode d'emploi](docs/PLUGIN-CLAUDE.md).

**In English:** AI Shield helps protect Spring Boot and Spring AI applications: rate limiting, prompt-injection filtering, access rules for AI tools, and masking of secrets. The plugin installs the library, reviews your configuration, or runs a local demo, and answers in your language.

## Connecteur Claude (MCP)

Le monitoring peut répondre à Claude, en lecture seule : « Quelles attaques ont été bloquées aujourd'hui ? ».
Le plugin ne l'installe pas : c'est un branchement séparé, en local pour l'instant. [Mode d'emploi](docs/CONNECTEUR-CLAUDE.md).

## Protéger votre application

Ajoutez la dépendance `io.aishield:ai-shield-spring-boot-starter:0.3.0-SNAPSHOT` (après `mvn install`), puis :

```yaml
ai-shield:
  mode: observe            # signale sans bloquer ; passez à « block » ensuite
  hash-secret: ${SHIELD_HASH_SECRET}   # garde les mêmes pseudonymes après un redémarrage
  tools:
    allowed:
      - name: consulterCommande
        roles: [CLIENT]
  monitor:
    url: https://monitoring.exemple.com
    key: ${MONITOR_KEY}
```

Avec Spring AI, ajoutez `ShieldAdvisor` au `ChatClient` et passez vos outils par `ShieldTools.protect(...)`
(exemple dans `BoutiqueApplication`). Un outil qui n'y passe pas n'est pas contrôlé.

Côté monitoring, déclarez chaque application avec `MONITOR_APPS_0_NAME` et `MONITOR_APPS_0_KEY`.

Pour recevoir les alertes critiques par e-mail, indiquez `MONITOR_MAIL_TO` et un serveur d'envoi : [réglages](docs/versions/0.2.0.md#activer).

## Limites connues

- La détection d'injection repose sur des motifs connus : elle sera contournée par des formulations nouvelles. Les droits sur les outils sont la vraie barrière.
- Les compteurs sont en mémoire : avec plusieurs instances, chacune a sa propre limite (Redis prévu).
- Derrière un proxy, configurez `server.forward-headers-strategy`, sinon tous les clients partagent une même adresse IP.
- Les documents ajoutés par une recherche (RAG) ne sont pas inspectés automatiquement : appelez `AiShield.inspectUntrusted`.
- La validation humaine refuse par défaut et attend un bean `ToolApproval`. Le lien avec la confirmation native de Spring AI 2.1 reste à faire.
- Les serveurs MCP de vos applications ne sont pas encore contrôlés par la librairie.
- Les réponses en streaming sont regroupées avant l'envoi, pour être contrôlées en entier.
- Les e-mails d'alerte partent du monitoring : s'il s'arrête, aucun e-mail ne part.
- En production, placez le monitoring derrière HTTPS et remplacez la base H2 par une base gérée.

## Licence

[Apache 2.0](LICENSE) : utilisation, modification et redistribution libres, y compris commerciales, sans garantie.
