# Utiliser AI Shield comme plugin Claude Code

Le plugin contient le code Java d'AI Shield et quatre commandes :

| Commande | Effet |
| --- | --- |
| `/ai-shield:installer` | Ajoute la librairie au projet Spring Boot ouvert, en mode observation |
| `/ai-shield:rapport` | Lance le rapport qualité et sécurité sur le projet, l'explique et aide à corriger |
| `/ai-shield:verifier` | Contrôle la protection du projet, sans rien modifier |
| `/ai-shield:demo` | Lance la boutique fictive, les attaques simulées et le monitoring |

Il faut Claude Code, Maven 3.9, bash (sous Windows : WSL ou Git Bash) et Java 21. Java 17 suffit pour `rapport`.

## Depuis GitHub

Dans Claude Code :

```text
/plugin install ai-shield --marketplace ameelki/ai-shield
```

## Dans l'application Claude ou sur claude.ai

Ouvrez [Customize > Plugins](https://claude.ai/customize/plugins), puis **Add > Add marketplace**, et indiquez `ameelki/ai-shield`. Avec un fichier zip du plugin, choisissez plutôt **Add > Upload plugin**.

Dans une conversation, Claude n'a pas accès à votre ordinateur : `installer`, `rapport` et `demo` servent dans Claude Code.

## Depuis un dossier

```bash
claude plugin marketplace add ./ai-shield
claude plugin install ai-shield@ai-shield-marketplace
```

Gardez ce dossier : Claude Code y lit le plugin.

## Ensuite

Ouvrez Claude Code dans votre projet Spring Boot et tapez `/ai-shield:rapport` pour savoir où en est le projet.

`rapport` compile le projet et lance le [module Java du rapport](RAPPORT-BUILD.md), sans changer votre code ni votre `pom.xml`. Claude ne corrige rien avant votre accord. Il peut aussi ajouter le rapport à votre build, pour l'avoir à chaque fois sans Claude.

Pour recevoir une nouvelle version :

```bash
claude plugin marketplace update ai-shield-marketplace
claude plugin update ai-shield@ai-shield-marketplace
```

Redémarrez ensuite Claude Code.

Pour le retirer : `claude plugin uninstall ai-shield@ai-shield-marketplace`.
