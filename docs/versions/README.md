# Comment fonctionne chaque version

Une fiche par version, à lire avant de modifier le code. Chaque fiche contient les schémas, le rôle des classes et les points à surveiller.

| Version | Date | Ce qu'elle apporte | État |
| --- | --- | --- | --- |
| [0.4.0](0.4.0.md) | 2 janvier 2027 | Rapport qualité et sécurité à chaque build | Branche `rapport-build` |
| [0.2.0](0.2.0.md) | 1er janvier 2027 | Alertes critiques par e-mail | En cours, branche `main` |
| [0.1.0](0.1.0.md) | 1er janvier 2027 | Librairie de protection, monitoring, démonstration | Commit `dfcb15c` |

## Ajouter une version

1. Copiez la dernière fiche sous le nouveau numéro.
2. N'y décrivez que ce qui change et renvoyez aux fiches précédentes pour le reste.
3. Ajoutez une ligne au tableau ci-dessus.
4. Changez le numéro dans les fichiers `pom.xml`, `demo.sh`, le `README.md`, le guide local et `.claude-plugin/plugin.json`.
