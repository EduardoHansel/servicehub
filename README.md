# ServiceHub API

API REST desenvolvida com **Spring Boot 4 (Java 21)**, **PostgreSQL 15**, **Flyway** e **Spring Security (JWT)** para conectar clientes que precisam de serviços a prestadores que os oferecem.

- **URL pública (PaaS / produção)**: _a preencher após deploy (ex.: `https://servicehub-api.onrender.com`)_
- **Diagnóstico inicial**: [`docs/diagnostico.md`](docs/diagnostico.md)
- **ADRs (Decisões de Arquitetura)**: [`docs/adr/`](docs/adr/)

---

## Arquitetura (Visão de Containers — C4 Nível 2)

- **Clientes** (Bancada em `http://localhost:5173`, Swagger UI em `/docs`, Postman) -> comunicam via **HTTP + JSON + Bearer JWT** com a **API ServiceHub**.
- **API ServiceHub** (`Java 21`, `Spring Boot 4`, container na porta `8080` exposta em `http://localhost:8090`, rotas `/api/v1/**`, saúde em `/actuator/health`) -> comunica via **JDBC + Flyway** com o **PostgreSQL 15**.
- **PostgreSQL 15** (`users`, `services`, `service_requests`, `reviews`) -> persistido no volume nomeado `pg_data`.

---

## Como rodar

### 1. Com Docker Compose (recomendado — clone limpo sem passos manuais)

```bash
docker compose up -d --build
```

Verifique se a API e o banco estão saudáveis:

```bash
docker compose ps
curl http://localhost:8090/actuator/health
curl http://localhost:8090/api/v1/info
```

- **Swagger UI**: `http://localhost:8090/docs`
- **OpenAPI JSON**: `http://localhost:8090/api-docs` e `http://localhost:8090/api-docs/v1`

Os dados do PostgreSQL são persistidos no volume Docker `pg_data`, sobrevivendo a `docker compose down` e `docker compose up -d` (não use `down -v` se quiser manter os dados).

> Para sobrescrever credenciais locais sem alterar arquivos versionados, copie `cp .env.example .env`. Em produção, utilize também `-f docker-compose.prod.yml` com `JWT_SECRET` explícito.

### 2. Localmente com Maven Wrapper

Exige Java 21, PostgreSQL acessível e `JWT_SECRET` configurado (mínimo 32 bytes; a aplicação não sobe sem ele):

```bash
export JWT_SECRET="c2VydmljZWh1Yi1zZWNyZXQta2V5LWZvci1qd3Qtc2lnbmluZy1hbmQtdmFsaWRhdGlvbi10ZXN0LTEyMzQ1Ng=="
export ADMIN_EMAIL="admin@servicehub.com"
export ADMIN_PASSWORD="Admin1234"
./mvnw spring-boot:run
```

---

## Como testar

- Executar toda a suíte de testes:
  ```bash
  ./mvnw test
  ```
- Executar testes + verificação de cobertura JaCoCo (mínimo 80% global e 95% no pacote `service`):
  ```bash
  ./mvnw verify
  ```

Os testes de integração com PostgreSQL real ([`PostgreSqlTestcontainersTest`](src/test/java/com/servicehub/servicehubapi/integration/PostgreSqlTestcontainersTest.java)) executam todas as migrações Flyway (`V1`–`V6`) e validam com `ddl-auto=validate` automaticamente sempre que o daemon do Docker estiver em execução.

---

## Variáveis de ambiente

| Variável | Obrigatória | Padrão (Compose / `.env.example`) | Descrição |
| :--- | :---: | :--- | :--- |
| `SERVER_PORT` | Não | `8090` (host Compose) / `8080` (PaaS) | Porta HTTP da API |
| `SPRING_PROFILES_ACTIVE` | Não | `prod` (no `Dockerfile`) | Ativa logs estruturados JSON (ECS) no perfil `prod` |
| `DB_URL` | Não | `jdbc:postgresql://${DB_HOST}:${DB_PORT}/${DB_NAME}` | URL JDBC completa (ideal em PaaS) |
| `DB_HOST` / `DB_PORT` / `DB_NAME` | Não | `postgres` / `5432` / `servicehub` | Conexão por partes quando `DB_URL` não é informada |
| `DB_USER` | Não | `servicehub_user` | Usuário do PostgreSQL |
| `DB_PASS` / `DB_PASSWORD` | Não | — | Senha do PostgreSQL |
| `JWT_SECRET` | **Sim** (app) | Fallback dev apenas no `docker-compose.yml` local | Chave HMAC-SHA256 (>= 32 bytes); sem ela o Spring Boot não sobe |
| `JWT_EXPIRATION_MS` | Não | `86400000` (24h) | Validade do JWT em milissegundos |
| `CORS_ALLOWED_ORIGINS` | Não | `http://localhost:5173,...` | Origens explícitas liberadas no CORS (separadas por vírgula) |
| `SERVICEHUB_ADMIN_EMAIL` / `ADMIN_EMAIL` | Não | `admin@servicehub.com` | E-mail do `ADMIN` inicial provisionado no startup |
| `SERVICEHUB_ADMIN_PASSWORD` / `ADMIN_PASSWORD` | Não | — | Senha do `ADMIN` inicial (persistida apenas em BCrypt) |
| `SERVICEHUB_ADMIN_FULL_NAME` / `ADMIN_FULL_NAME` | Não | `Administrador ServiceHub` | Nome completo do `ADMIN` inicial |

---

## Endpoints principais (`/api/v1`)

- **Autenticação**: `POST /auth/register`, `POST /auth/login`, `GET /auth/me`
- **Usuários**: `GET /users`, `GET /users/{id}`, `PUT /users/{id}`, `DELETE /users/{id}`, `PATCH /users/{id}/role`, `PATCH /users/{id}/active`
- **Serviços**: `GET /services`, `GET /services/{id}`, `POST /services`, `PUT /services/{id}`, `DELETE /services/{id}`, `GET /services/{id}/reviews`
- **Ordens de Serviço**: `POST /service-requests`, `GET /service-requests`, `GET /service-requests/{id}`, `PATCH /service-requests/{id}/status`, `POST /service-requests/{id}/reviews`
- **Avaliações e Operação**: `GET /reviews/{id}`, `GET /info`, `/actuator/health` e `/actuator/info` (públicos), `/actuator/metrics` e `/actuator/prometheus` (`ADMIN`), `/docs`, `/api-docs`, `/api-docs/v1`

---

## Observabilidade e Governança

- **Rastreio (`X-Request-Id`)**: toda requisição recebe/propaga `X-Request-Id` no header de resposta e no `MDC` (`requestId`) de todas as linhas de log (`application.properties` em texto legível e `application-prod.properties` em JSON ECS).
- **Métrica de negócio**: contador Micrometer `servicehub.service_requests.transitions` (exposto em `/actuator/prometheus` como `servicehub_service_requests_transitions_total` com tag `to`) contabilizando criações (`PENDING`) e transições válidas de ordens de serviço (acesso restrito a `ADMIN`).
- **ADRs (Decisões Técnicas registradas)**:
  - [ADR-0001 — Exclusão lógica, integridade referencial e revogação de usuário inativo](docs/adr/0001-exclusao-logica-e-integridade-referencial.md)
  - [ADR-0002 — Padronização de erros com ProblemDetail (RFC 9457) e máquina de estados com HTTP 409](docs/adr/0002-problemdetail-e-maquina-de-estados.md)
  - [ADR-0003 — Observabilidade com X-Request-Id, Micrometer/Prometheus e validação com PostgreSQL real](docs/adr/0003-observabilidade-e-testes-com-postgres-real.md)
  - [ADR-0004 — Estratégia de deploy em PaaS, versionamento e política de breaking changes](docs/adr/0004-deploy-versionamento-e-breaking-changes.md)

---

## Política de Versionamento e Depreciação

- **Versionamento**: explícito na URI (`/api/v1`), com o contrato publicado em `/api-docs/v1`. Mudanças compatíveis (novos campos em respostas, novos endpoints sob `/api/v1`) permanecem na `v1`; *breaking changes* (remover/renomear campos, mudar tipos, exigir novos campos no body ou mudar status codes/regras) exigem `/api/v2`.
- **Política de depreciação**:
  1. **Anunciar**: registrar em changelog, documentação e marcar operações como `deprecated: true` no OpenAPI, informando a data de desligamento.
  2. **Conviver**: manter `v1` e `v2` no ar em paralelo pelo prazo mínimo de **90 dias** após o anúncio.
  3. **Avisar**: emitir nas respostas HTTP da `v1` os cabeçalhos `Deprecation` (RFC 9745), `Sunset` (RFC 8594) e `Link` (`rel="deprecation"`) apontando para o guia de migração.
  4. **Desligar**: somente após a data do `Sunset` e validação por métricas de tráfego, responder `410 Gone` com link para a `v2`.

---

## Limitações conhecidas declaradas

| Limitação | Por que ficou assim | Impacto | Caminho de evolução |
| :--- | :--- | :--- | :--- |
| Apenas versão `v1` ativa, sem headers `Deprecation`/`Sunset` emitidos | Ainda não houve mudança incompatível que exigisse `/api/v2` | Nenhum hoje; risco se surgir `v2` sem filtro de aviso | Adicionar filtro HTTP para emitir `Deprecation`, `Sunset` e `Link` na `v1` ao lançar `v2` |
| Sem alertas automáticos configurados | Escopo do semestre cobre exposição de métricas via Actuator/Prometheus | Alguém precisa consultar `/actuator/prometheus` ou painel para notar anomalias | Adicionar regras de alerta no Prometheus/Alertmanager baseadas em SLO (taxa de 5xx e latência p95) |
| Sem rastreamento distribuído (trace/span entre múltiplos serviços) | Arquitetura atual é uma API única monolítica | Não correlaciona chamadas para serviços externos futuros | Adotar OpenTelemetry (`micrometer-tracing`) quando surgirem novos serviços |
| Rate limiting em memória local (Caffeine + Bucket4j) | Simplicidade para instância única na disciplina | Contadores não são compartilhados entre múltiplas réplicas | Migrar o bucket para Redis distribuído ou API Gateway em escala horizontal |
