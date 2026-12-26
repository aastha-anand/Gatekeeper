# GateKeeper

A custom API gateway, multi-tenant management control plane and event-driven analytics platform.
Java 21 · Spring Boot 4 · MySQL + Flyway · Redis (Lua) · Kafka (KRaft) · MongoDB.
No Spring Cloud Gateway / Eureka / Config Server, no circuit breakers or service mesh: routing, auth, rate limiting,
idempotency and proxying are implemented here.

```
                       ┌──────────────────────── control plane ────────────────────────┐
  Platform Admin ────▶ │ api-management-service  (MySQL + Flyway, JWT issuer, @Auditable) │
  Tenant Admin   ────▶ └───────┬───────────────────────────────────────────▲─────────────┘
                               │ RouteConfigChangedEvent                   │ GET /api/gateway/routes
                               ▼ (gatekeeper.route.updates)                │ (startup, reload, reconcile: never per request)
 Client ──▶ ┌────────────────────────────── smart-gateway-service ───────────────────────────────┐ ──▶ catalog-service
  (JWT)     │ correlation ▶ route match ▶ JWT/RBAC ▶ rate limit ▶ idempotency ▶ rewrite+proxy      │ ──▶ order-service
            │   in-memory registry        local        Redis Lua    Redis SETNX     java.net.http   │
            └───────────────┬─────────────────────────────┬───────────────────────────────────────┘
                            │ ApiAccessEvent (async)      │ counters gk:stats:*   Redis: rate-limit, idempotency, counters
                            ▼ gatekeeper.access.events    ▼
                  ┌──────── analytics-service ────────┐
                  │ consumer group + manual commits   │──▶ gatekeeper.access.events.DLT (poison pills)
                  │ MongoDB: raw events + hourly aggs │
                  │ REST: totals, error mix, p50/95/99│
                  └───────────────────────────────────┘
```

## Quick start

```bash
docker compose up --build -d      # MySQL, MongoDB, Redis, Kafka (KRaft), 3 services, 2 mock backends
docker compose ps                 # wait for "healthy"
```

Credentials (override in `.env`, see `.env.example`): control-plane `platform-admin` / `ChangeMe!123`.

```bash
MGMT=http://localhost:8081 GW=http://localhost:8083 AN=http://localhost:8082
json() { python3 -c "import sys,json;print(json.load(sys.stdin)$1)"; }

# 1. platform admin: register + approve a tenant, give it an admin
PA=$(curl -s $MGMT/api/auth/login -H 'Content-Type: application/json' \
      -d '{"username":"platform-admin","password":"ChangeMe!123"}' | json "['token']")
ORG=$(curl -s $MGMT/api/platform/organizations -H "Authorization: Bearer $PA" -H 'Content-Type: application/json' \
      -d '{"name":"Acme","slug":"acme"}' | json "['id']")
curl -s $MGMT/api/platform/organizations/$ORG/tenant-admin -H "Authorization: Bearer $PA" -H 'Content-Type: application/json' \
      -d '{"username":"acme-admin","password":"acme-admin-pw"}' >/dev/null
curl -s -X PATCH $MGMT/api/platform/organizations/$ORG/status -H "Authorization: Bearer $PA" -H 'Content-Type: application/json' \
      -d '{"status":"ACTIVE"}' >/dev/null

# 2. tenant admin: define a route (hot-reloaded into the gateway through Kafka) and mint a client token
TA=$(curl -s $MGMT/api/auth/login -H 'Content-Type: application/json' \
      -d '{"username":"acme-admin","password":"acme-admin-pw"}' | json "['token']")
curl -s $MGMT/api/tenant/routes -H "Authorization: Bearer $TA" -H 'Content-Type: application/json' -d '{
  "routeId":"catalog","name":"Catalog","pathPattern":"/acme/catalog/**",
  "targetBaseUrl":"http://catalog-service:9000","targetPathPrefix":"/catalog",
  "requestsPerMinute":60,"responseTimeoutMs":2000,"active":true,"idempotencyEnabled":false,
  "allowedMethods":["GET"],"allowedRoles":["CUSTOMER"],"headerRules":[]}' >/dev/null
CT=$(curl -s $MGMT/api/tenant/client-tokens -H "Authorization: Bearer $TA" -H 'Content-Type: application/json' \
      -d '{"subject":"customer-1","roles":["CUSTOMER"]}' | json "['token']")

# 3. a client calls the gateway
sleep 2; curl -i $GW/acme/catalog/items -H "Authorization: Bearer $CT"

# 4. analytics
sleep 3; curl -s "$AN/api/analytics/summary?orgId=$ORG" -H "Authorization: Bearer $TA"
```

## Services

| Service | Port | Owns | Notes |
|---|---|---|---|
| `api-management-service` | 8081 | MySQL (Flyway `V1`-`V4`), JWT issuing, Kafka producer | tenants, routes + versions, client tokens, `@Auditable` audit trail |
| `smart-gateway-service` | 8083 | in-memory routes, Redis, Kafka producer | **never** touches MySQL or calls the control plane per request |
| `analytics-service` | 8082 | MongoDB, Kafka consumer (`analytics-consumer-group`) | tenant-scoped REST API |
| `mock-downstream-service` | 9001 / 9002 | | runs as `catalog-service` and `order-service`; call counters at `/__stats` |

### Control plane API (all JWT; `PLATFORM_ADMIN` / `TENANT_ADMIN`)
`POST /api/auth/login` · `/api/platform/organizations` (create, update, `PATCH .../status` = approve/suspend, delete) ·
`/api/platform/organizations/{id}/tenant-admin` · `/api/tenant/routes` (CRUD, `PATCH .../status` = activate) ·
`/api/tenant/route-versions/{routeId}` · `/api/tenant/audit-records` · `POST /api/tenant/client-tokens` ·
`GET /api/gateway/routes` (`GATEWAY_SERVICE` only).

A route carries: path pattern, target base URL + path prefix, allowed methods, **allowed roles**, requests/minute,
idempotency toggle, **read and connect timeouts**, optional **regex path rewrite**, request/response header add/remove rules.

### Gateway pipeline (fixed order, first failure short-circuits)
1. **Correlation ID**: reuse a well-formed `X-Correlation-ID` or generate a UUIDv4; MDC + response header + upstream header.
2. **Route match**: `404` if no route matches path **and** method.
3. **Local JWT + RBAC**: HS256 signature, expiry, issuer, `orgId == route org`, `roles ∩ route.allowedRoles` → `401` / `403`.
4. **Rate limit**: sliding-window log in one atomic Redis Lua script, key `orgId:routeId:clientId` → `429` + `Retry-After`.
5. **POST idempotency**: `SET NX` state machine `IN_PROGRESS → COMPLETED`; replay cached response, `409` while in flight, `422` for a reused key with a different payload.
6. **Transform + proxy**: path rewrite, header rules, `X-Tenant-Id`/`X-Client-Id`/`X-Forwarded-*` (client-supplied identity headers are discarded); `504` on timeout, `502` on connection failure.
7. **Error envelope**: `{timestamp, status, error, message, path, correlationId}` for everything the gateway itself rejects.
8. **Access event**: published asynchronously (virtual thread + Kafka callback), together with Redis counters; the client never waits for it.

### Analytics API (`/api/analytics/…`, optional `orgId`, `routeId`, `from`, `to`)
`summary` (total, 2xx/4xx/5xx counts + rates, **p50/p95/p99** latency and gateway overhead, rate-limited, replays) ·
`routes` · `top-routes` · `organizations` (platform admin) · `rate-limits` · `timeseries?granularity=HOUR|DAY`.
Tenant admins are pinned to their own organization.

## Design decisions (and the trade-offs behind them)

* **Zero-DB hot path.** Routes live in an immutable `RouteSnapshot` behind an `AtomicReference`; a reload builds a new snapshot and swaps it, so in-flight requests finish on the old one and no traffic is dropped. Routes are bucketed by tenant segment and ordered by pattern specificity.
* **Three ways to stay in sync:** startup load (retried), Kafka event (coalesced: 50 events ⇒ ~1 reload), and a 30 s reconciliation. Kafka publishing is `AFTER_COMMIT` and best-effort (no outbox), so reconciliation is the safety net; a lost event delays a change by at most one interval.
* **Rate limiter = sliding-window log (ZSET), not token bucket.** Slightly more memory, but exact: *never more than N admissions in any 60 s window*, which makes the benchmark's "exactly 100 of 500" assertion deterministic. Redis `TIME` is the single clock. **Fail-open** if Redis is down (availability over quota).
* **Idempotency fails closed** (`503`) if Redis is down: silently double-executing a payment is worse than a rejected request. Keys are scoped per org + route + client and hashed. 5xx and gateway-generated errors are *not* cached, so the client can retry.
* **Exact analytics counts despite at-least-once Kafka.** The gateway assigns `eventId`; MongoDB uses it as `_id`, so redelivery inserts nothing. If the aggregate update fails after the raw insert, the raw document is removed and the Kafka retry starts clean. Offsets are committed manually, after the write; non-retryable poison pills go straight to `…DLT`.
* **Exact figures from raw events, cheap figures from hourly aggregates.** `summary`/`routes` aggregate raw events (percentiles via MongoDB 7 `$percentile`, *approximate* method); list/time-series endpoints read `metrics_hourly` (hour granularity). Raw events have a TTL (`ANALYTICS_RETENTION_DAYS`, 30).
* **Auditing via AOP.** `@Auditable` + one `@Around` aspect records actor, action, resource, correlation id, before/after JSON (before-state comes from a named provider bean), outcome and duration, including failures. Endpoints that return secrets use `captureAfter=false`. Audit persistence never fails the business call.
* **Tenant isolation / privilege separation.** Client tokens (`token_type=client`) can carry only tenant-defined roles (reserved platform roles refused) and get *no* authorities in the control plane or analytics; a token from another org is `403` at the gateway.
* **Virtual threads** (`spring.threads.virtual.enabled`) keep the blocking Redis/HTTP code simple without a reactive stack.

## Tests

```bash
./mvnw verify -DskipITs                 # unit tests (JUnit 5 + Mockito) + JaCoCo gate (>= 75% lines)
./mvnw verify -DskipUnitTests=true -Djacoco.skip=true            # per-service Testcontainers ITs
./mvnw verify -Pe2e -DskipUnitTests=true -Djacoco.skip=true      # + cross-service end-to-end (needs Docker)
```

| Layer | What it proves |
|---|---|
| Unit | route matching edge cases; JWT/RBAC; rate-limit & idempotency logic; transformation; error envelope; AOP audit (success, failure, secrets); event publishing; ingestion idempotency; query pipelines |
| `RedisScriptsIT` | Lua limiter admits **exactly** N of 400 concurrent callers; 1 of 100 concurrent duplicates proceeds; counters atomic |
| `ControlPlaneIT` | Flyway V1-V4 + Hibernate `validate` against real MySQL; RBAC; versions; audit rows with before/after |
| `AnalyticsPipelineIT` | real Kafka + MongoDB: duplicate delivery, poison pill → DLT, manual commits, `$percentile`, tenant isolation |
| `GatekeeperEndToEndIT` | admin → org → routes → **Kafka hot reload** → gateway → Redis limit/idempotency → analytics; every response tallied and compared 1:1 with Redis counters and the analytics API |

Benchmark and accuracy proof: [`benchmarks/README.md`](benchmarks/README.md).
CI: [`.github/workflows/ci-cd.yml`](.github/workflows/ci-cd.yml) (build+unit+JaCoCo → Testcontainers ITs → Trivy/OWASP → GHCR images tagged with the Git SHA).

## Known limitations / honest notes

* **No transactional outbox** for config events (see above), **no mTLS or key rotation** (HS256 shared secret; asymmetric keys / JWKS is the natural next step), **upstream response bodies are buffered** (streaming is out of scope), connect timeout is per-client so one HTTP client is cached per distinct value.
* **SSRF:** tenants choose upstream URLs. Only `169.254.169.254` / `metadata.google.internal` are blocked by default (`GATEKEEPER_BLOCKED_UPSTREAM_HOSTS`); put the gateway in a network segment that cannot reach internal-only services.
* Rate limiting and idempotency scope per **client** = JWT `sub`; requests without an `Idempotency-Key` on an idempotent route pass through un-deduplicated.
* Defaults for the JWT secret and DB password are demo values; change them (`.env`) outside local use.
