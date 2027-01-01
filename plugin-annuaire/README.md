# Rempart IA

Rempart IA aide à protéger une application Spring Boot ou Spring AI contre les risques liés à l'IA. Il s'appuie sur [AI Shield](https://github.com/ameelki/ai-shield), une librairie Java libre du même auteur : limite de débit, filtrage des injections de prompt, droits sur les outils d'IA et masquage des secrets.

| Commande | Effet |
| --- | --- |
| `/rempart-ia:verifier` | Contrôle la protection du projet et signale les points faibles, sans rien modifier |
| `/rempart-ia:installer` | Ajoute et configure AI Shield dans le projet, en mode observation |

## Ce que fait le plugin

Il contient seulement des instructions pour Claude : aucun programme, aucun hook, aucun serveur. Il n'envoie aucune donnée à l'auteur. `installer` modifie les fichiers de votre projet : relisez les changements avant de les garder.

La librairie n'est pas incluse. Vous l'installez vous-même, en suivant les [explications du dépôt](https://github.com/ameelki/ai-shield#readme). Elle demande Spring Boot 4.2 et Java 21.

## Limites

La détection d'injection repose sur des motifs connus et peut être contournée. Les droits sur les outils restent la vraie barrière. La vérification ne remplace pas un audit de sécurité.

## In English

Rempart IA helps protect Spring Boot and Spring AI applications against AI-related risks, using the open-source AI Shield library by the same author. One skill reviews your project without changing it, the other adds and configures the library in observe mode. The plugin contains instructions only: no scripts, hooks or servers, and it sends no data to the author. Claude answers in your language.

## Licence

[Apache 2.0](LICENSE)
