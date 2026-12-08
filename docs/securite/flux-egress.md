# Matrice des flux réseau sortants — Collector.shop

Cette matrice décrit les flux egress nécessaires au déploiement Kubernetes courant (k8s/app). Les règles sont appliquées par Calico via les objets Kubernetes NetworkPolicy. Tout flux non listé est refusé pour les pods sélectionnés.

## Règles communes

| Source | Destination | Protocole / port | Motif |
|---|---|---|---|
| Pods du namespace collector | CoreDNS (kube-system, pods k8s-app=kube-dns) | UDP/TCP 53 | Résolution des Services Kubernetes |
| Pods Traefik (traefik) | CoreDNS (kube-system, pods k8s-app=kube-dns) | UDP/TCP 53 | Résolution interne |

## Flux applicatifs autorisés

| Source | Destination | Protocole / port | Motif |
|---|---|---|---|
| Clients | PostgreSQL | TCP 5432 | Base clients |
| Clients | Keycloak | TCP 8080 | JWKS/backchannel OIDC |
| Catalogue | PostgreSQL | TCP 5432 | Base catalogue |
| Catalogue | Keycloak | TCP 8080 | JWKS/backchannel OIDC |
| Keycloak | PostgreSQL | TCP 5432 | Base keycloak |
| Traefik | Frontend | TCP 8080 | Routage HTTP public |
| Traefik | Clients | TCP 8081 | Routage API Clients |
| Traefik | Catalogue | TCP 8082 | Routage API Catalogue et partenaires |
| Traefik | Keycloak | TCP 8080 | Routage OIDC public |

## Refus explicites / absence de dépendance

- Frontend et PostgreSQL n'ont pas de flux applicatif sortant ; ils ne conservent que DNS.
- Clients et Catalogue ne peuvent pas joindre directement les ports de management Keycloak (9000), ni l'autre service métier.
- Aucun pod applicatif sélectionné ne peut initier de connexion Internet directe (les règles ne contiennent aucun ipBlock ouvert à 0.0.0.0/0 ou ::/0).
- PostgreSQL n'accepte les connexions entrantes que depuis Clients, Catalogue et Keycloak sur TCP 5432 ; cette restriction est portée par les policies ingress existantes.
- Prometheus initie les scrapes vers les pods ; ce trafic est couvert par les règles ingress des services et n'exige pas d'egress depuis les applications.
- Kafka (`k8s/app/kafka.yaml`, label `app.kubernetes.io/name: kafka`, TCP 9092) n'accepte que Clients (producteur) et Catalogue (consommateur), via `kafka-ingress` et les règles egress de ces deux services. Le quorum KRaft reste en localhost dans le pod : le broker n'a besoin que du DNS en sortie. Les autres pods (frontend, chat, keycloak...) sont bloqués.
- cert-manager, monitoring et kube-system ne sont pas isolés globalement par cette série de policies ; le périmètre est limité aux pods applicatifs collector et aux pods Traefik ciblés. Leur egress doit faire l'objet d'une analyse dédiée avant une politique cluster-wide.

## Cas particulier du plan de contrôle Kubernetes

Traefik utilise l'API Kubernetes pour observer les Ingress, Services, Endpoints et Secrets TLS. La spécification NetworkPolicy Kubernetes prévoit que le trafic vers et depuis le nœud hébergeant un pod reste autorisé ; le comportement des pods hostNetwork reste toutefois dépendant du CNI. Le smoke test vérifie donc explicitement la connectivité vers kubernetes.default.svc:443 et le script HTTPS/Ingress après application des policies. Ne pas considérer le routage validé sur la seule base du rendu YAML.

## Vérification

Sur un cluster Minikube démarré avec Calico et après déploiement, exécuter :

    bash scripts/test-k8s-security.sh
    bash scripts/smoke-test-k8s-egress.sh
    bash scripts/smoke-test-k8s.sh

Le test runtime crée puis supprime des pods BusyBox temporaires portant les labels réseau des workloads. Il vérifie les flux autorisés vers PostgreSQL/JWKS et les backends Traefik, puis l'échec attendu des connexions interdites. Il ne modifie ni les données applicatives ni les Deployments.
