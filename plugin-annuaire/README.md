# Spring Rempart IA

Security and quality skills for Spring Boot, Spring Security and Spring AI applications. Spring Rempart IA looks for the risks that come with AI features, and helps you build features that are ready for production.

| Command | What it does |
| --- | --- |
| `/spring-rempart-ia:verifier` | Reviews the project, ranks the problems by severity and suggests fixes |
| `/spring-rempart-ia:qualite` | Guides the design, writing or review of a feature: code structure, modules or services, API, data, settings, failures, tests, release, observability |

## What the security review checks

- **Spring Security:** AI endpoints left public, rules that are too broad, CSRF turned off while sessions are used
- **Spring AI tools:** actions that run without checking the user's role, or without human approval
- **Prompt injection:** user messages, documents and web pages treated as trusted instructions
- **Leaks:** secrets or personal data in code, logs or model answers
- **Exposure and cost:** missing rate limits, exposed Actuator endpoints, unencrypted MCP servers

## What the plugin does and does not do

- It contains instructions for Claude only: no scripts, hooks or servers.
- It downloads and installs nothing. Claude adds a dependency to your project only with your agreement.
- It sends no data to the author.
- A review changes no files. Claude applies a fix only if you accept it, and writes code only when you ask for it.

Claude reads the code and can miss a problem. This review does not replace a security audit. Claude answers in your language.

## Example prompts

Open your project in Claude, then try:

1. `/spring-rempart-ia:verifier`: reviews the whole project.
2. "Check which Spring AI tools in this project can run without a role check."
3. "Look for prompt injection risks in the way this app sends documents to the model."
4. "Are my Actuator endpoints and AI endpoints exposed without login?"
5. "Help me add an order summary written by the model, with tests."

A review gives a list ranked by severity, with the file, the line, the risk and a suggested fix.

## Troubleshooting

- **The command does not appear:** check that the plugin is turned on, then start a new session.
- **Claude says it finds no project:** open the folder that holds your `pom.xml` or `build.gradle`. In a chat, attach the files to review.
- **A large project gets a partial review:** ask for one module or one topic at a time.
- **A finding looks wrong:** ask Claude to show the code it is based on.

## Privacy and support

The plugin has no server and collects nothing. Claude reads your project under your own Claude account and its terms.

For a question, a bug or a security concern, [open an issue](https://github.com/ameelki/ai-shield/issues). Do not include secrets or private code.

## En français

Spring Rempart IA aide à protéger et à bien construire une application Spring Boot qui utilise l'IA : configuration Spring Security, droits des outils, injections de prompt, fuites de secrets, limites de débit, contenu externe, exposition d'Actuator.

| Commande | Effet |
| --- | --- |
| `/spring-rempart-ia:verifier` | Contrôle le projet, classe les problèmes par gravité et propose des corrections |
| `/spring-rempart-ia:qualite` | Aide à concevoir, écrire ou relire une fonctionnalité : structure, modules ou services, API, données, réglages, pannes, tests, mise en production, suivi |

### Ce que fait le plugin

- Il contient seulement des instructions pour Claude : aucun programme, aucun hook, aucun serveur.
- Il ne télécharge et n'installe rien. Claude ajoute une dépendance au projet seulement avec votre accord.
- Il n'envoie aucune donnée à l'auteur.
- La vérification ne modifie aucun fichier. Claude applique une correction seulement si vous l'acceptez, et écrit du code seulement si vous le demandez.

### Exemples

1. `/spring-rempart-ia:verifier` : contrôle tout le projet.
2. « Quels outils Spring AI peuvent agir sans contrôle du rôle ? »
3. « Cherche les risques d'injection de prompt dans les documents envoyés au modèle. »

### Limites

Claude lit le code et peut manquer un problème. Cette vérification ne remplace pas un audit de sécurité.

## License

Independent project, not affiliated with or endorsed by the Spring project or Broadcom.

[Apache 2.0](LICENSE)
