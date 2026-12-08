/** Modèles de l'API du service catalogue (via la gateway : /api/catalogue). */

export interface Categorie {
  code: string;
  libelle: string;
}

export type EtatArticle = 'NEUF' | 'TRES_BON' | 'BON' | 'CORRECT';
export type StatutArticle = 'EN_VENTE' | 'RETIRE';

export interface Article {
  id: string;
  titre: string;
  description: string;
  /** Prix en centimes (jamais de nombre à virgule pour de l'argent) */
  prixCentimes: number;
  categorie: string;
  categorieLibelle: string;
  /** Pseudo public du vendeur ; null tant que le catalogue ne l'a pas reçu du service clients */
  vendeurPseudo: string | null;
  etat: EtatArticle;
  statut: StatutArticle;
  creeLe: string;
  modifieLe: string;
}

export interface PageArticles {
  contenu: Article[];
  page: number;
  taille: number;
  totalElements: number;
  totalPages: number;
}

export interface ArticleDemande {
  titre: string;
  description: string;
  prixCentimes: number;
  categorie: string;
  etat: EtatArticle;
}

export const ETATS: ReadonlyArray<{ code: EtatArticle; libelle: string }> = [
  { code: 'NEUF', libelle: 'Neuf' },
  { code: 'TRES_BON', libelle: 'Très bon état' },
  { code: 'BON', libelle: 'Bon état' },
  { code: 'CORRECT', libelle: 'État correct' },
];

export function libelleEtat(etat: EtatArticle): string {
  return ETATS.find((e) => e.code === etat)?.libelle ?? etat;
}

const FORMAT_PRIX = new Intl.NumberFormat('fr-FR', { style: 'currency', currency: 'EUR' });

/** 18990 → « 189,90 € » */
export function formaterPrix(centimes: number): string {
  return FORMAT_PRIX.format(centimes / 100);
}

/** « 189,9 » ou « 189.90 » → 18990 ; null si le texte n'est pas un prix valide. */
export function versCentimes(saisie: string): number | null {
  const texte = saisie.trim().replace(/\s/g, '').replace(',', '.');
  if (!/^\d+(\.\d{1,2})?$/.test(texte)) {
    return null;
  }
  return Math.round(Number(texte) * 100);
}
