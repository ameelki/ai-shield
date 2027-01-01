# Connecteur Claude : interroger le monitoring

Claude peut lire le monitoring AI Shield et répondre à des questions comme « Que s'est-il passé cette dernière heure ? ». Il ne peut rien modifier.

| Outil | Ce que Claude lit |
| --- | --- |
| `etat_securite` | Alertes en cours, état des applications, nombre d'actions bloquées, masquées ou observées |
| `principales_attaques` | Règles les plus déclenchées et outils visés |
| `evenements` | Journal détaillé, avec filtres |

## Essayer sous Windows

1. Faites un clic droit sur `ai-shield-connecteur-windows-0.3.0.zip`, puis **Extraire tout**.
2. Double-cliquez sur `CONNECTER.cmd`.

Le lanceur démarre le monitoring et la boutique fictive, simule des attaques, branche le connecteur, puis ouvre Claude Code avec une première question. Il faut Java 21 : s'il manque, le lanceur propose de l'installer. Quand Claude Code se ferme, tout s'arrête.

## Essayer avec bash

```bash
mvn package && ./demo.sh
```

Dans un autre terminal, au même endroit :

```bash
./attaques.sh
. ./.env
claude mcp add --scope user --header "Authorization: Bearer $MONITOR_MCP_TOKEN" --transport http ai-shield http://localhost:8090/mcp
claude
```

Le monitoring doit tourner pendant que vous l'utilisez. Dans Claude Code, `/mcp` montre l'état du connecteur. Pour le retirer : `claude mcp remove --scope user ai-shield`.

## Sur votre propre monitoring

Définissez `MONITOR_MCP_TOKEN` (32 caractères au minimum, aléatoires) au démarrage. Sans cette variable, le connecteur refuse tout.

## Données et sécurité

- Ce que Claude lit est envoyé à votre compte Claude : noms d'applications, règles, outils, compteurs, pseudonymes, identifiants de requêtes et avertissements de configuration. Le texte des messages n'est jamais conservé par AI Shield.
- Le jeton n'ouvre ni le tableau de bord ni l'envoi d'événements. Claude Code le garde dans sa configuration sur votre ordinateur.
- Toute personne qui a le jeton peut lire toutes les applications surveillées.
- **Claude.ai et l'application Claude ne peuvent pas joindre `localhost`.** Il faudra héberger le monitoring en HTTPS et remplacer le jeton par une vraie connexion (OAuth).
