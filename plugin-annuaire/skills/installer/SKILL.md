---
name: installer
description: Ajoute la librairie AI Shield à un projet Spring Boot (limite de débit, filtrage des injections, droits sur les outils d'IA, masquage des secrets). À utiliser quand on demande d'installer AI Shield ou de protéger une application Spring Boot ou Spring AI contre les risques liés à l'IA.
---

# Installer AI Shield dans le projet courant

Réponds dans la langue de la personne.

## 1. Vérifier la compatibilité

Lis le fichier de build du projet (Maven ou Gradle). Il faut :

- Spring Boot 4.2 (version testée : 4.2.1) et Java 21 ou plus ;
- une application web servlet, pas WebFlux ;
- si l'application utilise Spring AI : version 2.1 (testée : 2.1.1).

Si une condition manque, explique-la et arrête-toi. Ne change pas la version majeure de Spring Boot sans accord.

## 2. Obtenir la librairie

AI Shield n'est pas sur Maven Central. Demande à la personne si elle l'a déjà installée dans son dépôt Maven. Sinon, donne-lui le lien vers les [explications du dépôt](https://github.com/ameelki/ai-shield#readme) et attends qu'elle l'ait fait elle-même. Ne télécharge pas et ne lance pas ce code à sa place.

Préviens-la que ses collègues et son intégration continue auront aussi besoin de la librairie, par exemple dans un dépôt Maven privé.

## 3. Ajouter la dépendance

Groupe `io.aishield`, artefact `ai-shield-spring-boot-starter`, avec la version que la personne a installée (`0.2.0-SNAPSHOT` au moment d'écrire ces lignes). Avec Gradle, le dépôt Maven local doit être déclaré.

## 4. Configurer

Repère les outils d'IA (`@Tool`, `ToolCallback`, `defaultTools`, `defaultToolCallbacks`), puis complète la configuration existante :

```yaml
ai-shield:
  mode: observe
  hash-secret: YOUR_HASH_SECRET
  tools:
    default-policy: deny
    allowed:
      - name: nomDeLOutil
        roles: [ROLE_METIER]
```

Load the real key from an environment variable. Never write it out or ask for it in chat.

- Dans le projet, remplace `YOUR_HASH_SECRET` par une référence Spring à une variable d'environnement, que la personne définit elle-même avant le démarrage.
- Commence toujours en `observe` : les problèmes sont signalés sans être bloqués. La personne décide du passage à `block`, après lecture des journaux.
- Écris les rôles sans le préfixe de Spring Security. Ne les devine pas : reprends ceux du projet et demande en cas de doute. Une liste vide autorise tout le monde.
- Pour un outil qui supprime, paie, envoie ou exporte, propose `human-approval: true`. Sans bean `ToolApproval`, cet outil sera refusé en mode `block`.
- Derrière un proxy, vérifie `server.forward-headers-strategy`, sinon tous les clients partagent la même limite.

## 5. Brancher Spring AI

Seulement si l'application utilise `ChatClient`. La librairie fournit déjà les beans `ShieldAdvisor` et `ShieldTools` (paquet `io.aishield`). Injecte-les dans la méthode qui crée le `ChatClient` :

```java
ChatClient chatClient(ChatClient.Builder builder, ShieldAdvisor shield, ShieldTools tools, MesOutils mesOutils) {
	return builder
		.defaultAdvisors(shield)
		.defaultToolCallbacks(tools.protect(ToolCallbacks.from(mesOutils)))
		.build();
}
```

Remplace l'ancien enregistrement des outils : un outil passé par `defaultTools` ou `tools` n'est pas contrôlé.

Pour un document de recherche (RAG) ou tout contenu externe, appelle `AiShield.inspectUntrusted` avec la source et le texte. Si `blocked()` est vrai, n'utilise pas le texte. Sinon, utilise `text()`.

## 6. Vérifier

Lance les tests du projet, puis démarre l'application. Cite les avertissements du démarrage qui commencent par « AI Shield ».

Termine par ce qui a changé, les outils et leurs droits, et ce qui reste à décider. Rappelle que la détection d'injection repose sur des motifs connus et peut être contournée : les droits sur les outils sont la vraie barrière.
