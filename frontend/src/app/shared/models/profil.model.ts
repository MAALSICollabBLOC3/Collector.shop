/** Profil renvoyé par GET /api/clients/me */
export interface Profil {
  id: string;
  pseudo: string;
  prenom: string | null;
  nom: string | null;
  email: string;
  langue: 'fr' | 'en';
  interets: string[];
  roles: string[];
  estVendeur: boolean;
  dateInscription: string;
  consentementPublicite: boolean;
  dateConsentementPublicite: string | null;
}

/** Jeton d'audience éphémère remis à l'intégration partenaire après consentement. */
export interface JetonPublicite {
  jeton: string;
  expireLe: string;
}

export interface ModifierProfil {
  pseudo: string;
  prenom: string | null;
  nom: string | null;
  langue: 'fr' | 'en';
}

/**
 * Même règle que le backend : 3 à 30 caractères (lettres, chiffres, _ ou -),
 * sans suite de 6 chiffres. Empêche d'afficher un email ou un téléphone en public.
 */
export const REGLE_PSEUDO = /^(?!.*\d{6})[A-Za-z0-9_-]{3,30}$/;

/**
 * Catégories proposées comme centres d'intérêt : mêmes codes que les catégories du
 * service catalogue (migration Flyway V1). Provisoire : à lire depuis
 * GET /api/catalogue/categories.
 */
export const CATEGORIES: ReadonlyArray<{ code: string; libelle: string }> = [
  { code: 'baskets', libelle: 'Baskets en édition limitée' },
  { code: 'figurines', libelle: 'Figurines' },
  { code: 'star-wars', libelle: 'Star Wars' },
  { code: 'posters', libelle: 'Posters dédicacés' },
  { code: 'vinyles', libelle: 'Vinyles' },
  { code: 'cassettes-video', libelle: 'Cassettes vidéo' },
  { code: 'jeux-video', libelle: 'Jeux vidéo rétro' },
  { code: 'bandes-dessinees', libelle: 'Bandes dessinées' },
  { code: 'cartes-a-collectionner', libelle: 'Cartes à collectionner' },
  { code: 'lego', libelle: 'LEGO' },
];
