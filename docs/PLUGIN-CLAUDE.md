# Utiliser AI Shield comme plugin Claude Code

Le plugin contient le code Java d'AI Shield et trois commandes :

| Commande | Effet |
| --- | --- |
| `/ai-shield:installer` | Ajoute la librairie au projet Spring Boot ouvert, en mode observation |
| `/ai-shield:verifier` | Contrôle la protection du projet, sans rien modifier |
| `/ai-shield:demo` | Lance la boutique fictive, les attaques simulées et le monitoring |

Il faut Claude Code, Java 21, Maven 3.9 et bash (sous Windows : WSL ou Git Bash).

## Depuis GitHub

Dans Claude Code :

```text
/plugin install ai-shield --marketplace ameelki/ai-shield
```

Tant que le dépôt est privé, Git doit déjà y avoir accès sur l'ordinateur (`gh auth login`, puis `gh auth setup-git`).

## Dans l'application Claude ou sur claude.ai

Ouvrez [Customize > Plugins](https://claude.ai/customize/plugins), puis **Add > Add marketplace**, et indiquez `ameelki/ai-shield`. Avec un fichier zip du plugin, choisissez plutôt **Add > Upload plugin**.

Dans une conversation, Claude n'a pas accès à votre ordinateur : `installer` et `demo` servent dans Claude Code.

## Depuis un dossier

```bash
claude plugin marketplace add ./ai-shield
claude plugin install ai-shield@ai-shield-marketplace
```

Gardez ce dossier : Claude Code y lit le plugin.

## Ensuite

Ouvrez Claude Code dans votre projet Spring Boot et tapez `/ai-shield:verifier` ou `/ai-shield:installer`.

Pour le retirer : `claude plugin uninstall ai-shield@ai-shield-marketplace`.
