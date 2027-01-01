---
name: verifier
description: Reviews a Spring Boot project that uses AI (Spring AI, an LLM API or MCP servers) for AI tool permissions, prompt injection, secret leaks, rate limits, Spring Security rules on AI endpoints and Actuator exposure. Reports problems with file and line, then suggests fixes and applies one only if the user accepts it. Use when the user asks to check or audit the AI security of a Spring application. Vérifie la sécurité de l'IA dans une application Spring.
---

# Vérifier la protection du projet courant

Pendant la vérification, ne modifie aucun fichier. Réponds dans la langue de la personne.

Cherche d'abord si le projet utilise Spring Boot et une IA. Sinon, dis-le et demande à la personne si elle veut continuer.

Lis le code et la configuration de tous les profils (`application*.yml`, `application*.properties`). Contrôle chaque point :

| Point | À signaler |
| --- | --- |
| Spring Security | Point d'accès à l'IA ouvert par `permitAll`, règle trop large, CSRF désactivé alors que l'application utilise des sessions, compte ou mot de passe de test hors des tests |
| Droits des outils | Outil d'IA (`@Tool`, `ToolCallback`) qui agit sans vérifier le rôle de l'utilisateur ou à qui appartient la donnée |
| Actions sensibles | Suppression, paiement, envoi ou export déclenché par le modèle sans validation humaine |
| Messages de l'utilisateur | Texte envoyé au modèle sans limite de longueur, ou mélangé aux instructions système |
| Contenu externe | Documents de recherche (RAG), pages web, fichiers ou résultats d'outils traités comme des instructions fiables |
| Réponses du modèle | Réponse affichée en HTML, exécutée ou utilisée dans une requête SQL sans contrôle ; secret ou donnée personnelle renvoyé |
| Débit et coût | Point d'accès à l'IA sans limite par compte, sans quota de jetons, ou accessible sans connexion |
| Serveurs MCP | Serveur ajouté sans liste d'outils autorisés, ou joint sans chiffrement |
| Secrets | Clé ou mot de passe écrit en clair. Donne le fichier et la ligne, jamais la valeur |
| Journaux | Messages complets, secrets ou données personnelles écrits dans les journaux |
| Actuator | `exposure.include: "*"`, ou `heapdump` exposé |
| Proxy | Limite par adresse IP sans `server.forward-headers-strategy` derrière un proxy |

Si le projet utilise déjà la librairie AI Shield, contrôle aussi : le mode `observe` en production, qui ne bloque rien ; `default-policy: allow` ; les règles sans `roles` ; les outils enregistrés sans `ShieldTools.protect` ; un `ChatClient` sans `ShieldAdvisor`.

## Présenter le résultat

Classe les problèmes du plus grave au moins grave. Pour chacun, donne `fichier:ligne`, le risque concret et la correction. Liste ensuite ce qui est correct et ce que tu n'as pas pu vérifier. Ne conclus jamais que l'application est « sécurisée » : dis ce qui a été contrôlé.

## Proposer des corrections

Propose des corrections qui utilisent ce que le projet contient déjà, par exemple Spring Security ou les réglages de Spring Boot. N'ajoute aucune dépendance. Modifie les fichiers seulement si la personne l'accepte.

Rappelle que les filtres contre l'injection de prompt peuvent être contournés : les droits sur les outils sont la vraie barrière.
