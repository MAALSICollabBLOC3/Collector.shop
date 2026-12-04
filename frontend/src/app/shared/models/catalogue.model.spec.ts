import { formaterPrix, libelleEtat, versCentimes } from './catalogue.model';

describe('Prix', () => {
  it('convertit une saisie en euros en centimes', () => {
    expect(versCentimes('49,90')).toBe(4990);
    expect(versCentimes('49.9')).toBe(4990);
    expect(versCentimes(' 1 200 ')).toBe(120000);
    expect(versCentimes('15')).toBe(1500);
  });

  it('refuse une saisie qui n’est pas un prix', () => {
    expect(versCentimes('')).toBeNull();
    expect(versCentimes('abc')).toBeNull();
    expect(versCentimes('12,345')).toBeNull();
    expect(versCentimes('-5')).toBeNull();
  });

  it('affiche un prix en euros', () => {
    expect(formaterPrix(18990)).toMatch(/189,90\s€/);
  });

  it('traduit l’état d’un article', () => {
    expect(libelleEtat('TRES_BON')).toBe('Très bon état');
  });
});
