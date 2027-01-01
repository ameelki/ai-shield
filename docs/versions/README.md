# Comment fonctionne chaque version

Une fiche par version, à lire avant de modifier le code. Chaque fiche contient les schémas, le rôle des classes et les points à surveiller.

| Version | Date | Ce qu'elle apporte | État |
| --- | --- | --- | --- |
| [0.3.0](0.3.0.md) | 1er janvier 2027 | Connecteur Claude en lecture seule | En cours, branche `connecteur-mcp` |
| [0.2.0](0.2.0.md) | 1er janvier 2027 | Alertes critiques par e-mail | Branche `main` |
| [0.1.0](0.1.0.md) | 1er janvier 2027 | Librairie de protection, monitoring, démonstration | Commit `dfcb15c` |

## Ajouter une version

1. Copiez la dernière fiche sous le nouveau numéro.
2. N'y décrivez que ce qui change et renvoyez aux fiches précédentes pour le reste.
3. Ajoutez une ligne au tableau ci-dessus.
4. Changez le numéro dans les fichiers `pom.xml`, `demo.sh`, le `README.md`, le guide local et `.claude-plugin/plugin.json`.
