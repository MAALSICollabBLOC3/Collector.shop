# Publicité ciblée sur les sites partenaires

## Fonctionnement

L'intégration utilise les articles réellement en vente dans le catalogue. Le service génère à la demande de petites créations publicitaires à partir du titre, de la description, du prix et de la catégorie publique de chaque article.

Le ciblage par centres d'intérêt est **désactivé par défaut**. Il n'est utilisé qu'après le choix explicite de l'acheteur dans **Mon profil → Publicité personnalisée sur les sites partenaires**.

1. L'acheteur choisit les catégories qui l'intéressent dans son profil et peut activer ou retirer séparément son consentement publicitaire.
2. Après consentement, le frontend connecté peut demander un jeton temporaire à `POST /api/clients/me/jeton-publicite`.
3. Le site partenaire transmet ce jeton au serveur Collector.shop dans l'en-tête `X-Collector-Audience-Token`.
4. Le serveur du partenaire appelle l'API server-to-server avec sa clé `X-Partner-Key`.
5. Le catalogue privilégie les articles en vente dont la catégorie correspond aux intérêts consentis, puis complète avec des annonces contextuelles si nécessaire.

Sans jeton d'audience, l'API renvoie uniquement des annonces contextuelles récentes. Aucun cookie tiers, identifiant publicitaire persistant ou historique de navigation n'est utilisé.

## Données transmises

Le jeton d'audience est signé en HMAC-SHA256, limité à 10 minutes et contient uniquement :
- l'émetteur et le destinataire du jeton ;
- sa date d'expiration et un identifiant aléatoire non réutilisé ;
- les codes de catégories expressément consentis (par exemple `baskets`, `vinyles`).

Il ne contient ni identifiant Keycloak, ni identifiant de profil, ni e-mail, ni pseudo, ni nom, ni adresse, ni historique de navigation. Le jeton est lisible par le serveur partenaire qui le reçoit : les codes de catégories constituent donc les seules données de préférence partagées avec le partenaire. Le partenaire ne reçoit pas l'identité de la personne.

Le jeton est temporaire ; aucun consentement ne signifie aucun ciblage individuel. Le retrait du consentement empêche la création de nouveaux jetons. Un jeton déjà émis peut rester utilisable jusqu'à son expiration, pendant 10 minutes au maximum.

Les réponses partenaires contiennent seulement des champs d'annonce publics : identifiant d'article, titre, description, prix, catégorie, libellé et URL de destination. L'identifiant du vendeur n'est pas exposé. Les réponses portent `Cache-Control: no-store`.

## API pour le frontend Collector.shop

Demander un jeton uniquement après que le profil indique `consentementPublicite=true` :

```http
POST /api/clients/me/jeton-publicite
Authorization: Bearer <access-token>
```

Réponse :
```json
{
  "jeton": "<JWT signé de courte durée>",
  "expireLe": "2026-12-06T15:00:00Z"
}
```

Si le consentement est absent ou retiré, le service répond `403 Forbidden`. Le token est à conserver uniquement le temps de l'intégration en cours et à supprimer à son expiration.

## API server-to-server du partenaire

Le POC configure un partenaire de démonstration nommé `collector-demo`. Son identifiant et sa clé sont configurés côté serveur. Un seul partenaire est activé dans cette configuration ; attribuer une clé distincte à chaque futur partenaire.

```http
GET /api/publicite/partenaires/collector-demo/annonces?limite=3
X-Partner-Key: <clé privée du partenaire>
X-Collector-Audience-Token: <jeton optionnel obtenu après consentement>
```

Exemple de réponse :
```json
{
  "partenaire": "collector-demo",
  "modeCiblage": "CENTRES_INTERET",
  "annonces": [
    {
      "articleId": "00000000-0000-0000-0000-000000000000",
      "titre": "Exemple d'article",
      "description": "Description publique de l'article.",
      "prixCentimes": 18990,
      "categorie": "baskets",
      "categorieLibelle": "Baskets en édition limitée",
      "callToAction": "Voir l'article",
      "urlDestination": "https://collector.example/catalogue"
    }
  ]
}
```

Le champ `modeCiblage` vaut `CENTRES_INTERET` lorsqu'au moins un article correspond aux catégories du jeton, sinon `CONTEXTUEL`. `limite` est compris entre 1 et 10.

**Ne jamais intégrer `X-Partner-Key` dans du JavaScript, du HTML ou une application mobile.** L'appel doit être réalisé depuis le backend du partenaire. Le jeton d'audience peut être communiqué par l'intégration après consentement, mais ne doit pas être écrit dans les logs.

Erreurs :
- `401` : clé partenaire manquante/invalide ou jeton d'audience invalide/expiré ;
- `404` : partenaire non configuré ;
- `503` : secrets requis absents ou trop faibles.

## Configuration locale

Copier `docker/.env.example` dans `docker/.env`, puis définir deux secrets aléatoires et distincts d'au moins 32 caractères :

- `PUBLICITE_TOKEN_SECRET` : partagé par les services clients et catalogue pour signer et vérifier les jetons ;
- `PUBLICITE_PARTNER_API_KEY` : clé privée du serveur partenaire.

`PUBLICITE_PARTNER_ID` vaut `collector-demo` pour le POC. `PUBLICITE_FRONTEND_URL` définit le domaine de redirection.

Les secrets sont injectés par Docker Compose ou le Secret Kubernetes `collector-secrets`. Ils ne doivent jamais être ajoutés au dépôt.

Génération locale :
```bash
openssl rand -hex 32
```

## Vérifications

Les tests automatisés couvrent :
- consentement désactivé par défaut et refus de création du jeton sans accord ;
- activation, retrait et horodatage du consentement ;
- absence d'identifiant ou d'e-mail dans le contenu du jeton ;
- vérification de la signature et de l'expiration ;
- clé partenaire obligatoire, partenaire non autorisé et réponse `no-store` ;
- priorité aux articles dont la catégorie correspond aux intérêts, puis remplissage contextuel.

La fonctionnalité ne repose pas sur des données de carte bancaire ni sur un identifiant de suivi inter-sites.
