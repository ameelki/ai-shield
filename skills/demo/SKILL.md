---
name: demo
description: Lance la démonstration locale d'AI Shield (boutique fictive, attaques simulées et tableau de bord de monitoring). À utiliser quand on veut essayer ou montrer AI Shield sur son ordinateur.
---

# Lancer la démonstration AI Shield

Tout reste sur cet ordinateur et le modèle d'IA est simulé : aucune clé n'est nécessaire. Réponds dans la langue de la personne.

1. Compile (plusieurs minutes la première fois) :

   ```bash
   bash "${CLAUDE_PLUGIN_ROOT}/scripts/compiler.sh" demo "${CLAUDE_PLUGIN_DATA}/source"
   ```

2. Lance en arrière-plan `bash "${CLAUDE_PLUGIN_DATA}/source/demo.sh"`, puis attends que http://localhost:8090/login et http://localhost:8080 répondent (un code 401 sur le second est normal).
   Si un port est pris, utilise `BOUTIQUE_PORT=8081 MONITOR_PORT=8091`. N'arrête pas un programme que tu n'as pas lancé.
3. Lance `bash "${CLAUDE_PLUGIN_DATA}/source/attaques.sh"` (avec le même `BOUTIQUE_PORT`) et résume les résultats.
4. Donne l'adresse du tableau de bord et le compte `admin`. N'affiche pas le mot de passe : indique la commande pour le lire,
   `grep MONITOR_PASSWORD "${CLAUDE_PLUGIN_DATA}/source/.env"`.
5. Laisse tourner tant que la personne regarde. À sa demande, arrête seulement la tâche lancée à l'étape 2.
