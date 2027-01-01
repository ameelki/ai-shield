# Utiliser AI Shield comme plugin Claude Code

Le plugin contient le code Java d'AI Shield et trois commandes :

| Commande | Effet |
| --- | --- |
| `/ai-shield:installer` | Ajoute la librairie au projet Spring Boot ouvert, en mode observation |
| `/ai-shield:verifier` | Contrôle la protection du projet, sans rien modifier |
| `/ai-shield:demo` | Lance la boutique fictive, les attaques simulées et le monitoring |

Il faut Claude Code, Java 21, Maven 3.9 et bash (sous Windows : WSL ou Git Bash).

## Depuis le fichier zip

Décompressez-le, puis dans un terminal, depuis le dossier qui contient `ai-shield` :

```bash
claude plugin marketplace add ./ai-shield
claude plugin install ai-shield@ai-shield-marketplace
```

Gardez ce dossier : Claude Code y lit le plugin.

## Depuis GitHub

Le dépôt est privé : Git doit déjà y avoir accès sur l'ordinateur (`gh auth login`, puis `gh auth setup-git`).

```bash
claude plugin marketplace add ameelki/ai-shield#plugin-claude
claude plugin install ai-shield@ai-shield-marketplace
```

Une fois la branche `plugin-claude` fusionnée, `ameelki/ai-shield` suffit.

## Ensuite

Ouvrez Claude Code dans votre projet Spring Boot et tapez `/ai-shield:verifier` ou `/ai-shield:installer`.

Pour le retirer : `claude plugin uninstall ai-shield@ai-shield-marketplace`.
