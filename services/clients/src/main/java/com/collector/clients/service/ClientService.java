package com.collector.clients.service;

import com.collector.clients.dto.JetonPubliciteResponse;
import com.collector.clients.dto.ModifierConsentementPubliciteRequest;
import com.collector.clients.dto.ModifierInteretsRequest;
import com.collector.clients.dto.ModifierProfilRequest;
import com.collector.clients.dto.ProfilResponse;
import com.collector.clients.evenement.PseudoClientModifie;
import com.collector.clients.exception.CompteSuspenduException;
import com.collector.clients.exception.ConsentementPubliciteRequisException;
import com.collector.clients.exception.PseudoDejaPrisException;
import com.collector.clients.mapper.ClientMapper;
import com.collector.clients.model.Client;
import com.collector.clients.repository.ClientRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class ClientService {

    private static final String LANGUE_PAR_DEFAUT = "fr";

    private final ClientRepository clientRepository;
    private final JetonAudienceService jetonAudienceService;
    private final ApplicationEventPublisher evenements;

    public ClientService(ClientRepository clientRepository, JetonAudienceService jetonAudienceService,
                         ApplicationEventPublisher evenements) {
        this.clientRepository = clientRepository;
        this.jetonAudienceService = jetonAudienceService;
        this.evenements = evenements;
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
        boolean pseudoChange = !client.getPseudo().equals(demande.pseudo());
        client.modifierProfil(demande.pseudo(), demande.prenom(), demande.nom(), demande.langue());
        clientRepository.saveAndFlush(client);
        if (pseudoChange) {
            publierPseudo(client);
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

    @Transactional
    public ProfilResponse modifierConsentementPublicite(IdentiteConnectee identite,
                                                         ModifierConsentementPubliciteRequest demande) {
        Client client = chargerOuCreer(identite);
        client.modifierConsentementPublicite(Boolean.TRUE.equals(demande.autorise()));
        clientRepository.saveAndFlush(client);
        return ClientMapper.versProfil(client, identite);
    }

    @Transactional
    public JetonPubliciteResponse creerJetonPublicite(IdentiteConnectee identite) {
        Client client = chargerOuCreer(identite);
        if (!client.isConsentementPublicite()) {
            throw new ConsentementPubliciteRequisException();
        }
        return jetonAudienceService.creer(client.getInterets());
    }

    private Client chargerOuCreer(IdentiteConnectee identite) {
        Client client = clientRepository.findById(identite.id()).orElseGet(() -> {
            clientRepository.creerSiAbsent(
                    identite.id(),
                    pseudoParDefaut(identite.id()),
                    identite.prenom(),
                    identite.nom(),
                    langueSupportee(identite.locale()));
            Client cree = clientRepository.findById(identite.id()).orElseThrow();
            publierPseudo(cree);
            return cree;
        });
        if (client.estSuspendu()) {
            throw new CompteSuspenduException();
        }
        return client;
    }

    /** Publié sur Kafka après validation de la transaction (voir PseudoKafkaPublisher). */
    private void publierPseudo(Client client) {
        evenements.publishEvent(new PseudoClientModifie(client.getId(), client.getPseudo(), Instant.now()));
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
