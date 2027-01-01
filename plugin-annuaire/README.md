# Rempart IA

Rempart IA vérifie si une application Spring Boot ou Spring AI est bien protégée contre les risques liés à l'IA : droits des outils, injections de prompt, fuites de secrets, limites de débit, contenu externe, exposition d'Actuator.

| Commande | Effet |
| --- | --- |
| `/rempart-ia:verifier` | Contrôle le projet, classe les problèmes par gravité et propose des corrections |

## Ce que fait le plugin

- Il contient seulement des instructions pour Claude : aucun programme, aucun hook, aucun serveur.
- Il ne télécharge et n'installe rien, et n'ajoute aucune dépendance au projet.
- Il n'envoie aucune donnée à l'auteur.
- La vérification ne modifie aucun fichier. Claude applique une correction seulement si vous l'acceptez.

## Limites

Claude lit le code et peut manquer un problème. Cette vérification ne remplace pas un audit de sécurité.

## In English

Rempart IA reviews a Spring Boot or Spring AI project for AI-related risks: tool permissions, prompt injection, secret leaks, rate limits, external content and Actuator exposure. It contains instructions only: no scripts, hooks or servers. It downloads and installs nothing, adds no dependency, and sends no data to the author. Files change only if you accept a proposed fix. Claude answers in your language.

## Licence

[Apache 2.0](LICENSE)
