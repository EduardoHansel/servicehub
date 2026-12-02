# ServiceHub API

API REST desenvolvida com **Spring Boot 4 (Java 21)**, **PostgreSQL 15**, **Flyway** e **Spring Security (JWT)** para conectar clientes que precisam de serviços a prestadores que os oferecem.

---

## Como rodar

### 1. Com Docker Compose (recomendado)

1. Copie o arquivo de exemplo de ambiente e ajuste os segredos:
   ```bash
   cp .env.example .env
   ```
2. Suba o PostgreSQL e a API (a API ficará disponível em `http://localhost:8090`):
   ```bash
   docker compose up -d --build
   ```
3. Verifique a saúde da aplicação:
   ```bash
   curl http://localhost:8090/actuator/health
   curl http://localhost:8090/api/v1/info
   ```
4. Documentação interativa (Swagger UI) e OpenAPI JSON:
   - Swagger UI: `http://localhost:8090/docs`
   - OpenAPI JSON: `http://localhost:8090/api-docs`

Os dados do PostgreSQL são persistidos no volume Docker `pg_data`, sobrevivendo a `docker compose down` e `docker compose up`.

### 2. Localmente com Maven Wrapper

Exige Java 21 e PostgreSQL acessível, além de `JWT_SECRET` configurado (mínimo 32 bytes):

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

Os testes de integração com PostgreSQL real (`PostgreSqlTestcontainersTest`) são executados automaticamente via Testcontainers quando o daemon do Docker está ativo.

---

## Variáveis de ambiente

| Variável | Obrigatória | Padrão (`.env.example` / Compose) | Descrição |
| :--- | :---: | :--- | :--- |
| `SERVER_PORT` | Não | `8090` | Porta exposta no host pelo Docker Compose (interno `8080`) |
| `DB_HOST` | Não | `postgres` (`localhost` local) | Host do PostgreSQL |
| `DB_PORT` | Não | `5432` | Porta do PostgreSQL |
| `DB_NAME` / `POSTGRES_DB` | Não | `servicehub` | Nome do banco |
| `DB_USER` / `POSTGRES_USER` | Não | `servicehub_user` | Usuário do banco |
| `DB_PASSWORD` / `POSTGRES_PASSWORD` | Não | — | Senha do banco |
| `JWT_SECRET` | **Sim** | — | Chave HMAC-SHA256 com pelo menos 32 bytes (aplicação não sobe sem ela) |
| `JWT_EXPIRATION_MS` | Não | `86400000` (24h) | Tempo de expiração do JWT em milissegundos |
| `CORS_ALLOWED_ORIGINS` | Não | `http://localhost:5173,...` | Origens permitidas no CORS (separadas por vírgula) |
| `ADMIN_EMAIL` | Não | `admin@servicehub.com` | E-mail do `ADMIN` inicial criado no startup |
| `ADMIN_PASSWORD` | Não | — | Senha do `ADMIN` inicial criado no startup (armazenada em BCrypt) |
| `ADMIN_FULL_NAME` | Não | `Administrador ServiceHub` | Nome completo do `ADMIN` inicial |

---

## Endpoints principais (`/api/v1`)

- **Autenticação**: `POST /auth/register`, `POST /auth/login`, `GET /auth/me`
- **Usuários**: `GET /users`, `GET /users/{id}`, `PUT /users/{id}`, `DELETE /users/{id}`, `PATCH /users/{id}/role`, `PATCH /users/{id}/active`
- **Serviços**: `GET /services`, `GET /services/{id}`, `POST /services`, `PUT /services/{id}`, `DELETE /services/{id}`, `GET /services/{id}/reviews`
- **Ordens de Serviço**: `POST /service-requests`, `GET /service-requests`, `GET /service-requests/{id}`, `PATCH /service-requests/{id}/status`, `POST /service-requests/{id}/reviews`
- **Avaliações e Operação**: `GET /reviews/{id}`, `GET /info`, `/actuator/health` (público), `/actuator/metrics` e `/actuator/prometheus` (`ADMIN`), `/docs`, `/api-docs`

---

## Decisões Técnicas

### 1. Exclusão lógica (`is_active`), `ON DELETE RESTRICT` e validação do usuário ativo por requisição
- **Problema**: A exclusão física de usuários ou serviços destruiria o histórico de ordens de serviço (`service_requests`) e avaliações (`reviews`) de outros participantes, e a exclusão lógica isolada ainda permitiria que um usuário desativado continuasse usando um JWT válido até a expiração.
- **Decisão**: Substituir `DELETE` físico por exclusão lógica (`is_active = false`), trocar `ON DELETE CASCADE` por `ON DELETE RESTRICT` via migração Flyway `V6`, bloquear desativação quando houver ordens ativas (`PENDING`, `ACCEPTED`, `IN_PROGRESS`) e consultar o estado ativo do usuário no banco a cada requisição no `JwtAuthFilter` (respondendo `401` se inativo).
- **Consequência**: O histórico financeiro e de avaliações permanece íntegro no PostgreSQL, o banco atua como segunda linha de defesa contra exclusões acidentais e a revogação de acesso de usuários desativados é imediata mesmo com JWT stateless.

### 2. HTTP `409 Conflict` com `ProblemDetail` (RFC 9457) para regras de negócio e máquina de estados
- **Problema**: O projeto anterior usava formato de erro próprio (`StandardError`) e retornava `422` para violações de regra de negócio, dificultando a distinção entre erros de validação sintática (`400`), falta de permissão (`403`) e conflitos de estado do domínio (`409`).
- **Decisão**: Adotar `ProblemDetail` (RFC 9457, `application/problem+json`) com URNs `urn:servicehub:problem:*` e `X-Request-Id` em todas as respostas, mapeando conflitos de domínio (e-mail duplicado, contratação do próprio serviço, exclusão com ordens ativas, avaliação duplicada e transições proibidas na máquina de estados) para `409 Conflict`, enquanto falhas de permissão/titularidade retornam `403 Forbidden` antes da avaliação de transição.
- **Consequência**: Clientes e testes automatizados recebem contratos de erro padronizados e semanticamente corretos, com rastreabilidade ponta a ponta via `X-Request-Id` sem expor stack traces.

### 3. Congelamento de `totalPrice` na ordem e remoção de campos sensíveis nos DTOs de entrada
- **Problema**: Permitir o envio de `provider` nos DTOs de serviço possibilitava *Mass Assignment* (OWASP API3), e calcular o valor da ordem dinamicamente a partir do serviço faria reajustes futuros alterarem ordens passadas.
- **Decisão**: Remover `providerId`/`role`/`status` dos DTOs de serviço e ordem, vinculando `provider` e `client` exclusivamente a partir do principal autenticado no token JWT, e copiar `services.price` para `service_requests.total_price` no momento da criação da ordem.
- **Consequência**: Impede falsificação de identidade na criação de recursos e garante imutabilidade contábil do valor acordado em cada contratação.

---

Consulte também o diagnóstico inicial da refatoração em [`docs/diagnostico.md`](docs/diagnostico.md).
