---
name: installer
description: Ajoute la librairie AI Shield à un projet Spring Boot (limite de débit, filtrage des injections, droits sur les outils d'IA, masquage des secrets). À utiliser quand on demande d'installer AI Shield ou de protéger une application Spring Boot ou Spring AI contre les risques liés à l'IA.
---

# Installer AI Shield dans le projet courant

Réponds dans la langue de la personne.

## 1. Vérifier la compatibilité

Lis `pom.xml` ou `build.gradle(.kts)`. Il faut :

- Spring Boot 4.2 (version testée : 4.2.1) et Java 21 ou plus ;
- une application web servlet (`webmvc`), pas WebFlux ;
- si l'application utilise Spring AI : version 2.1 (testée : 2.1.1).

Si une condition manque, explique-la et arrête-toi. Ne change pas la version majeure de Spring Boot sans accord.

## 2. Compiler la librairie

Elle n'est pas publiée sur Maven Central. Ses sources sont dans ce plugin :

```bash
bash "${CLAUDE_PLUGIN_ROOT}/scripts/compiler.sh" installer "${CLAUDE_PLUGIN_DATA}/source"
```

La première compilation peut durer plusieurs minutes. Le script affiche les coordonnées exactes à utiliser.
Elle est installée sur cet ordinateur seulement : préviens la personne que son intégration continue et ses collègues devront aussi la compiler ou la prendre dans un dépôt Maven privé.

## 3. Ajouter la dépendance

Utilise les coordonnées affichées à l'étape 2. Avec Gradle, ajoute aussi `mavenLocal()` aux dépôts.

## 4. Configurer

Repère les outils d'IA (`@Tool`, `ToolCallback`, `defaultTools`, `defaultToolCallbacks`), puis ajoute à la configuration existante :

```yaml
ai-shield:
  mode: observe                        # signale sans bloquer
  hash-secret: ${SHIELD_HASH_SECRET}   # variable d'environnement, jamais en clair
  tools:
    default-policy: deny
    allowed:
      - name: nomDeLOutil
        roles: [ROLE_METIER]           # sans le préfixe ROLE_ de Spring Security
```

- Commence toujours en `observe`. Le passage à `block` est décidé par la personne, après lecture des journaux.
- Ne devine pas les rôles : reprends ceux de la configuration Spring Security, et demande en cas de doute. Une liste `roles` vide autorise tout le monde.
- Pour un outil qui supprime, paie, envoie ou exporte, propose `human-approval: true`. Sans bean `ToolApproval`, cet outil sera refusé en mode `block`.
- Derrière un proxy, vérifie `server.forward-headers-strategy`, sinon tous les clients partagent la même limite.
- `SHIELD_HASH_SECRET` doit être définie avant le démarrage.

## 5. Brancher Spring AI

Seulement si l'application utilise `ChatClient`. `ShieldAdvisor` et `ShieldTools` (paquet `io.aishield`) sont des beans déjà fournis :

```java
@Bean
ChatClient chatClient(ChatClient.Builder builder, ShieldAdvisor shield, ShieldTools tools, MesOutils mesOutils) {
	return builder
		.defaultAdvisors(shield)
		.defaultToolCallbacks(tools.protect(ToolCallbacks.from(mesOutils)))
		.build();
}
```

Remplace l'ancien enregistrement des outils : un outil passé par `defaultTools(...)` ou `.tools(...)` n'est pas contrôlé.
Pour les documents d'une recherche (RAG) ou tout contenu externe, appelle `AiShield.inspectUntrusted(source, texte)`. Si `blocked()` est vrai, n'utilise pas le texte ; sinon utilise `text()`.

## 6. Vérifier

Lance les tests du projet et démarre l'application. Cite les avertissements « AI Shield : … » du démarrage.
Termine par : ce qui a changé, les outils et leurs droits, ce qui reste à décider. Rappelle que la détection d'injection repose sur des motifs connus et peut être contournée : les droits sur les outils sont la vraie barrière.
