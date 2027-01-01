# Rempart IA

Security review for Spring Boot, Spring Security and Spring AI applications. Rempart IA reads your project and looks for the risks that come with AI features.

| Command | What it does |
| --- | --- |
| `/rempart-ia:verifier` | Reviews the project, ranks the problems by severity and suggests fixes |

## What it checks

- **Spring Security:** AI endpoints left public, rules that are too broad, CSRF turned off while sessions are used
- **Spring AI tools:** actions that run without checking the user's role, or without human approval
- **Prompt injection:** user messages, documents and web pages treated as trusted instructions
- **Leaks:** secrets or personal data in code, logs or model answers
- **Exposure and cost:** missing rate limits, exposed Actuator endpoints, unencrypted MCP servers

## What the plugin does and does not do

- It contains instructions for Claude only: no scripts, hooks or servers.
- It downloads and installs nothing, and adds no dependency to your project.
- It sends no data to the author.
- The review changes no files. Claude applies a fix only if you accept it.

Claude reads the code and can miss a problem. This review does not replace a security audit. Claude answers in your language.

## En français

Rempart IA vérifie si une application Spring Boot ou Spring AI est bien protégée contre les risques liés à l'IA : configuration Spring Security, droits des outils, injections de prompt, fuites de secrets, limites de débit, contenu externe, exposition d'Actuator.

| Commande | Effet |
| --- | --- |
| `/rempart-ia:verifier` | Contrôle le projet, classe les problèmes par gravité et propose des corrections |

### Ce que fait le plugin

- Il contient seulement des instructions pour Claude : aucun programme, aucun hook, aucun serveur.
- Il ne télécharge et n'installe rien, et n'ajoute aucune dépendance au projet.
- Il n'envoie aucune donnée à l'auteur.
- La vérification ne modifie aucun fichier. Claude applique une correction seulement si vous l'acceptez.

### Limites

Claude lit le code et peut manquer un problème. Cette vérification ne remplace pas un audit de sécurité.

## License

[Apache 2.0](LICENSE)
