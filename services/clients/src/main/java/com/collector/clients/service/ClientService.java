package com.collector.clients.service;

import com.collector.clients.dto.ModifierInteretsRequest;
import com.collector.clients.evenement.Outbox;
import com.collector.clients.evenement.ProfilMisAJour;
import com.collector.clients.dto.ModifierProfilRequest;
import com.collector.clients.dto.ProfilResponse;
import com.collector.clients.exception.CompteSuspenduException;
import com.collector.clients.exception.PseudoDejaPrisException;
import com.collector.clients.mapper.ClientMapper;
import com.collector.clients.model.Client;
import com.collector.clients.repository.ClientRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class ClientService {

    private static final String LANGUE_PAR_DEFAUT = "fr";

    private final ClientRepository clientRepository;
    private final Outbox outbox;

    public ClientService(ClientRepository clientRepository, Outbox outbox) {
        this.clientRepository = clientRepository;
        this.outbox = outbox;
    }

    /** Renvoie le profil de la personne connectée, créé automatiquement à sa première visite. */
    @Transactional
    public ProfilResponse monProfil(IdentiteConnectee identite) {
        Client client = chargerOuCreer(identite);
        return ClientMapper.versProfil(client, identite);
    }

    @Transactional
    public ProfilResponse modifierProfil(IdentiteConnectee identite, ModifierProfilRequest demande) {
        Client client = chargerOuCreer(identite);
        if (clientRepository.existsByPseudoIgnoreCaseAndIdNot(demande.pseudo(), client.getId())) {
            throw new PseudoDejaPrisException(demande.pseudo());
        }
        boolean pseudoChange = !demande.pseudo().equals(client.getPseudo());
        client.modifierProfil(demande.pseudo(), demande.prenom(), demande.nom(), demande.langue());
        clientRepository.saveAndFlush(client);
        if (pseudoChange) {
            // Même transaction : si l'enregistrement échoue, l'événement n'existe pas non plus
            publierProfil(client);
        }
        return ClientMapper.versProfil(client, identite);
    }

    @Transactional
    public ProfilResponse modifierInterets(IdentiteConnectee identite, ModifierInteretsRequest demande) {
        Client client = chargerOuCreer(identite);
        client.remplacerInterets(demande.interets());
        clientRepository.saveAndFlush(client);
        return ClientMapper.versProfil(client, identite);
    }

    private Client chargerOuCreer(IdentiteConnectee identite) {
        Client client = clientRepository.findById(identite.id()).orElseGet(() -> {
            int cree = clientRepository.creerSiAbsent(
                    identite.id(),
                    pseudoParDefaut(identite.id()),
                    identite.prenom(),
                    identite.nom(),
                    langueSupportee(identite.locale()));
            Client nouveau = clientRepository.findById(identite.id()).orElseThrow();
            if (cree == 1) {
                // Seule la requête qui a réellement créé le profil publie l'événement
                publierProfil(nouveau);
            }
            return nouveau;
        });
        if (client.estSuspendu()) {
            throw new CompteSuspenduException();
        }
        return client;
    }

    private void publierProfil(Client client) {
        outbox.profilMisAJour(new ProfilMisAJour(client.getId(), client.getPseudo(), Instant.now()));
    }

    /**
     * Pseudo provisoire, dérivé de l'identifiant (jamais de l'email, qui ne doit pas
     * être visible des autres membres). Uniquement des lettres, pour respecter
     * la règle "pas de suite de 6 chiffres" du pseudo.
     */
    static String pseudoParDefaut(UUID id) {
        long bits = id.getMostSignificantBits();
        StringBuilder suffixe = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            suffixe.append((char) ('a' + Math.floorMod(bits, 26)));
            bits /= 26;
        }
        return "collector-" + suffixe;
    }

    private static String langueSupportee(String locale) {
        return locale != null && locale.startsWith("en") ? "en" : LANGUE_PAR_DEFAUT;
    }
}
