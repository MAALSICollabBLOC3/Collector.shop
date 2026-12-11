import http from 'k6/http';
import { check, sleep } from 'k6';
import { Rate } from 'k6/metrics';

const gatewayUrl = __ENV.GATEWAY_URL || 'http://localhost:8080';
const keycloakUrl = __ENV.KEYCLOAK_URL || 'http://localhost:8180';
const apiHost = __ENV.API_HOST || '';
const publicVUs = Number(__ENV.PUBLIC_VUS || 20);
const authVUs = Number(__ENV.AUTH_VUS || 5);
const duration = __ENV.LOAD_DURATION || '1m';
const apiHeaders = apiHost ? { Host: apiHost } : {};

const publicFailures = new Rate('public_failures');
const authFailures = new Rate('auth_failures');

export const options = {
  scenarios: {
    public_reads: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '30s', target: publicVUs },
        { duration, target: publicVUs },
        { duration: '30s', target: 0 },
      ],
      gracefulRampDown: '10s',
    },
    authenticated_reads: {
      executor: 'constant-vus',
      vus: authVUs,
      duration,
      gracefulStop: '10s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<1000'],
    checks: ['rate>0.99'],
  },
};

export function setup() {
  const response = http.post(
    `${keycloakUrl}/realms/collector/protocol/openid-connect/token`,
    {
      client_id: 'collector-dev-cli',
      grant_type: 'password',
      username: __ENV.LOAD_USER || 'acheteur@collector.test',
      password: __ENV.LOAD_PASSWORD || 'Acheteur#2026',
    },
    { headers: { 'Content-Type': 'application/x-www-form-urlencoded' } },
  );

  if (!check(response, { 'Keycloak login succeeded': (r) => r.status === 200 })) {
    throw new Error(`Unable to authenticate load-test user (HTTP ${response.status})`);
  }

  return { token: response.json('access_token') };
}

export default function (data) {
  const categories = http.get(`${gatewayUrl}/api/catalogue/categories`, {
    headers: apiHeaders,
  });
  publicFailures.add(categories.status !== 200);
  check(categories, {
    'categories are public': (r) => r.status === 200,
  });

  const articles = http.get(`${gatewayUrl}/api/catalogue/articles?page=0&taille=20`, {
    headers: apiHeaders,
  });
  publicFailures.add(articles.status !== 200);
  check(articles, {
    'articles are public': (r) => r.status === 200,
  });

  const profile = http.get(`${gatewayUrl}/api/clients/me`, {
    headers: { ...apiHeaders, Authorization: `Bearer ${data.token}` },
  });
  authFailures.add(profile.status !== 200);
  check(profile, {
    'profile requires a valid token': (r) => r.status === 200,
  });

  sleep(1);
}

export function handleSummary(summary) {
  if (summary.setup_data) {
    delete summary.setup_data.token;
  }

  return {
    '/tmp/results/summary.json': JSON.stringify(summary, null, 2),
  };
}
