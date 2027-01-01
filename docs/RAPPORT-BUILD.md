# Rapport qualité et sécurité à chaque build

`ai-shield-maven-plugin` contrôle un projet Spring Boot pendant son build Maven. Il écrit un rapport en français, avec le fichier, la ligne et la correction de chaque point. Il ne modifie pas votre code et n'envoie rien.

Il faut Maven 3.9 et Java 17 ou plus. Gradle n'est pas encore pris en charge.

## 1. Installer

Le module n'est pas encore sur Maven Central. Il faut donc l'installer une fois sur chaque ordinateur.

- **Windows, sans terminal** : extrayez le zip `ai-shield-rapport-0.4.0.zip`, puis double-cliquez sur `INSTALLER.cmd`.
- **Avec Maven** : lancez `mvn install` dans le dossier `ai-shield-maven-plugin`.

## 2. Ajouter au projet

Dans le `pom.xml` de votre application, dans `<build><plugins>` :

```xml
<plugin>
  <groupId>io.aishield</groupId>
  <artifactId>ai-shield-maven-plugin</artifactId>
  <version>0.4.0</version>
  <executions>
    <execution>
      <goals><goal>rapport</goal></goals>
    </execution>
  </executions>
</plugin>
```

## 3. Lire le rapport

Lancez votre build habituel, par exemple `mvn package`, ou **Maven > Lifecycle > package** dans IntelliJ. Ouvrez ensuite :

- `target/ai-shield/rapport.html` dans un navigateur ;
- `target/ai-shield/rapport.json` pour un autre outil.

Le rapport est écrit juste avant les tests : il existe donc même si un test échoue. Dans un projet à plusieurs modules, chaque module Spring a le sien.

| Mot | Sens |
| --- | --- |
| Problème | Le code le montre |
| À vérifier | Le code ne suffit pas à conclure : une personne doit regarder |
| Rien trouvé | La règle a été appliquée, sans résultat. Ce n'est pas une preuve de sécurité |
| Sans objet | Le projet n'a rien à contrôler pour cette règle |
| Non contrôlée | La règle a échoué : son sujet n'a pas été vérifié |

## Réglages

À placer dans `<configuration>`, ou en ligne de commande :

| Réglage | Ligne de commande | Effet |
| --- | --- | --- |
| `failOn` | `-Dai-shield.report.failOn=HIGH` | Arrête le build s'il reste un problème de cette gravité ou plus : `HIGH`, `MEDIUM` ou `LOW`. Par défaut `NEVER`. Un point « à vérifier » n'arrête jamais le build |
| `ignoredRules` | `-Dai-shield.report.ignoredRules=QUA-05,SEC-15` | Ne lance pas ces règles. Elles restent affichées comme ignorées |
| `reportDirectory` | `-Dai-shield.report.directory=…` | Change le dossier du rapport |
| `skip` | `-Dai-shield.report.skip` | N'écrit pas de rapport |

## Les 34 règles

Elles reprennent les guides `verifier` et `qualite` de [Spring Rempart IA](../plugin-annuaire/README.md), pour les points qu'un programme peut contrôler.

- **Sécurité (SEC-01 à SEC-15)** : accès sans connexion, CSRF, mots de passe de test, droits des outils d'IA, actions sensibles, taille des messages, instructions système, réponse en HTML, SQL, limite de débit, serveurs MCP, secrets, journaux, Actuator, proxy.
- **AI Shield (SHD-01 à SHD-03)** : mode de protection, règles des outils, `ShieldAdvisor`. Sans objet si vous n'utilisez pas la librairie.
- **Qualité (QUA-01 à QUA-16)** : cycles entre modules, règles métier, place du modèle, transactions, contrôleurs, entités dans l'API, validation, requêtes, base de données, durées maximales, jetons, erreurs, réglages, état de santé, tests, Docker.

## Limites

- Certains points demandent une personne : le propriétaire des données, l'usage des réponses de l'IA, les échanges entre services… Chaque rapport en donne la liste.
- Les appels à l'IA sont reconnus avec Spring AI, LangChain4j et les clients Java d'OpenAI et d'Anthropic. Un appel HTTP fait à la main n'est pas vu.
- Une protection placée dans un autre module ou devant l'application n'est pas visible.
- En Kotlin, seules les règles qui lisent le code compilé ou la configuration fonctionnent. Celles qui lisent le code source (par exemple SEC-01 à SEC-03, SEC-07 et SEC-09) peuvent afficher « Rien trouvé » à tort.
- Le rapport ne montre jamais la valeur d'un secret. Il montre des noms de fichiers et de classes : ne le publiez pas sans le relire.
