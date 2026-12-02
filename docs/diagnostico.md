# Diagnóstico de Refatoração — ServiceHub API vs. Mapa de Construção

Este documento compara o estado inicial do repositório (`servicehubapi`) com a especificação do **Mapa de Construção (v1.2)**.

---

## 1. O que já atende ao Mapa

- **Stack base**: Spring Boot 4.1.1 (Java 21), Spring Data JPA, Flyway, PostgreSQL, Spring Security stateless com JWT (`jjwt` HS256), Bean Validation, OpenAPI (`springdoc`), JaCoCo e Testcontainers configurados no `pom.xml`.
- **Migrações iniciais (`V1` a `V5`)**: Tabelas `users`, `services`, `service_requests`, `reviews` e coluna `role` em `users` criadas com tipos principais compatíveis (`BIGSERIAL`, `NUMERIC(10,2)`, `CHECK` em `role`, `status` e `rating`, `UNIQUE` em `reviews.request_id` e `users.email`).
- **Sanitização e prevenção de SQL Injection**: `InputSanitizer` utilizando Apache Commons Text (escape idempotente de HTML) na camada de serviço e consultas JPA parametrizadas (`@Query` com `:param`).
- **Senhas seguras**: `BCryptPasswordEncoder` via `DelegatingPasswordEncoder` (suportando também migração transparente de hashes legados SHA-256) e `@JsonIgnore` / `@ToString.Exclude` em `User.passwordHash`.
- **Paginação via DTO**: `@EnableSpringDataWebSupport(pageSerializationMode = VIA_DTO)` já gera o envelope `{ content, page: { size, number, totalElements, totalPages } }`.
- **Rate Limiting**: `RateLimitFilter` com Bucket4j e Caffeine protegendo rotas de login e API.
- **Docker multi-stage e Compose**: `Dockerfile` com build multi-stage e usuário não-root; `docker-compose.yml` com PostgreSQL 15, volume nomeado `pg_data`, rede `app-network` e `healthcheck` (`pg_isready`).

---

## 2. O que falta implementar

- **Rotas de Autenticação (`/api/v1/auth/...`)**:
  - `POST /api/v1/auth/register` (hoje o cadastro estava em `POST /api/v1/users`).
  - `GET /api/v1/auth/me` para retornar os dados do usuário autenticado.
- **Gestão de Usuários (`/api/v1/users/...`)**:
  - `PATCH /api/v1/users/{id}/role` (alteração de papel por ADMIN, bloqueando própria conta e último ADMIN).
  - `PATCH /api/v1/users/{id}/active` (ativação/desativação lógica por ADMIN com cascata para serviços e bloqueio com ordens ativas).
- **Filtros e Reviews em Serviços**:
  - Filtros `category`, `providerId`, `minPrice`, `maxPrice` e `q` (busca case-insensitive no título) em `GET /api/v1/services`.
  - `GET /api/v1/services/{id}/reviews` (listagem paginada pública das avaliações de um serviço).
- **Ordens de Serviço (`/api/v1/service-requests`)**:
  - Módulo completo ausente: DTOs, `ServiceRequestService`, `ServiceRequestController` (`POST`, `GET` paginado com filtros `status` e `role`, `GET /{id}`, `PATCH /{id}/status` com máquina de estados, `POST /{id}/reviews`).
- **Avaliações e Operação**:
  - `GET /api/v1/reviews/{id}` (público).
  - `GET /api/v1/info` (público, retornando `{ status, version, message }`).
  - Spring Boot Actuator + Micrometer Prometheus (`/actuator/health` público; `/actuator/metrics` e `/actuator/prometheus` restritos a `ADMIN`).
- **Rastreio e Bootstrap**:
  - Header `X-Request-Id` em todas as respostas via filtro HTTP dedicado (preservando ID válido enviado pelo cliente ou gerando UUID).
  - Bootstrap do primeiro `ADMIN` no startup da aplicação a partir de variáveis de ambiente (`ADMIN_EMAIL`, `ADMIN_PASSWORD`, `ADMIN_FULL_NAME`).
- **CI e Documentação**:
  - Workflow `.github/workflows/ci.yml` executando `./mvnw verify`.
  - `README.md` com instruções de execução, testes, variáveis de ambiente e registro de decisões técnicas.

---

## 3. O que contraria o Mapa (adaptações necessárias)

| Aspecto | Estado Atual | Especificação do Mapa | Ação |
| :--- | :--- | :--- | :--- |
| **Banco (`V2`, `V3`, `V4`)** | `services.provider_id` com `ON DELETE CASCADE`, sem `updated_at` em `services`, sem `CHECK (price > 0)`, sem `CHECK` de 21 categorias, `is_active` anulável. | `ON DELETE RESTRICT` em todas as FKs, `updated_at` em `services`, `CHECK` em `price` e `category` (21 valores), `is_active NOT NULL`. | Criar migração `V6` sem editar `V1`–`V5`. |
| **Entidades JPA** | `User.phone` com `nullable = false`, `User.updatedAt` com `updatable = false`, `Service_` sem `updatedAt` e enum `ServiceCategory` com apenas 2 valores placeholders. | `phone` opcional, `updatedAt` atualizável, `Service_` com `updatedAt` e 21 valores de `ServiceCategory` (incluindo `ELETRICA`). | Ajustar `User` e `Service_`. |
| **Formato de Erro** | `StandardError`/`ValidationError` customizados; `BusinessRuleException` retorna `422`. | `ProblemDetail` (RFC 9457, `application/problem+json`) com `type` `urn:servicehub:problem:*`, `title`, `status`, `detail`, `instance`, `timestamp`; violações de regra retornam **409**. | Refatorar `GlobalExceptionHandler` e `JsonErrorResponseWriter`. |
| **Prefixo de Auth e Rotas Públicas** | `AuthController` em `/api/auth`; `GET /services` exige autenticação; `POST /api/v1/users` público. | Tudo sob `/api/v1`; `POST /auth/register`, `POST /auth/login`, `GET /services`, `GET /services/{id}`, `GET /services/{id}/reviews`, `GET /reviews/{id}`, `GET /info`, `/actuator/health`, `/docs`, `/api-docs` públicos. | Atualizar `AuthController`, `UserController`, `ServiceController`, `RateLimitFilter` e `SecurityConfig`. |
| **Swagger UI** | Paths padrão (`/swagger-ui.html`, `/v3/api-docs`). | `/docs` e `/api-docs`. | Configurar `springdoc.*` em `application.properties`. |
| **JWT** | Claim `role` singular; fallback hardcoded para `JWT_SECRET`; sem checagem de usuário ativo no banco por requisição. | Claims `sub`, `uid`, `roles`, `iat`, `exp`; `JWT_SECRET` obrigatório (>= 32 bytes); checar no banco se o usuário está ativo a cada requisição (401 se inativo). | Atualizar `JwtService`, `JwtAuthFilter`, `UserPrincipal` e `application.properties`. |
| **DTOs e Mass Assignment** | `CreateServiceDTO`/`UpdateServiceDTO` possuem campo `provider`; `UpdateUserDTO` permite alterar `email`; `ResponseServiceDTO` aninha `ResponseUserDTO`; `ResponseUserDTO` sem `createdAt`/`updatedAt`; `CreateUserDTO` aceita senha sem maiúscula e `role` nulo; `description` obrigatório no serviço. | Sem `providerId`/`clientId`/`role` nos DTOs de serviço/atualização; `UpdateUserDTO` altera só nome, telefone, bio e avatar; `ResponseServiceDTO` com `providerId`, `providerName`, `updatedAt`; `password` exige maiúscula + número; `description` opcional. | Refatorar todos os DTOs e mapeamentos. |
| **Paginação & Headers** | Padrão `size=10, sort=id`; sem limite máximo de 100; sem header `Location` no `201 Created`. | Padrão `size=20, sort=createdAt,desc`, máximo 100 (`size=500` -> 100); `Location: /api/v1/<recurso>/{id}` no `201 Created`. | Atualizar controllers e `application.properties`. |
| **Exclusão Lógica** | `UserService.deleteUser` e `ServiceService.deleteService` fazem `DELETE` físico; `DELETE /users/{id}` permite `ADMIN_OR_SELF`. | Exclusão lógica (`is_active = false`); `DELETE /users/{id}` restrito a `ADMIN`; bloqueia se houver ordens ativas (409); desativar usuário desativa seus serviços. | Refatorar `UserService` e `ServiceService`. |
| **CORS & Docker** | CORS sem `PATCH`, sem `Location` e `X-Request-Id` expostos, origem padrão sem `http://localhost:5173`; `docker-compose.yml` expõe porta 8080 e tem conflito `SERVER_PORT` vs `:8080`. | CORS com `http://localhost:5173`, métodos incluindo `PATCH`, expondo `Location` e `X-Request-Id`; API acessível em `http://localhost:8090`. | Atualizar `SecurityConfig`, `.env.example`, `docker-compose.yml`. |

---

## 4. Lista de Tarefas de Refatoração

1. Criar migração `V6__Align_schema_with_map.sql` e alinhar entidades `User` e `Service_`.
2. Padronizar erros para `ProblemDetail` (RFC 9457), `409 Conflict` para regras de negócio/transições, `X-Request-Id`, paginação (`20`/`100`) e CORS.
3. Atualizar JWT (`roles`), verificação de usuário ativo por requisição, `JWT_SECRET` obrigatório, bootstrap de `ADMIN` e rotas públicas/protegidas.
4. Refatorar `AuthController`, `UserController`/`UserService` e `ServiceController`/`ServiceService` (DTOs, `Location`, filtros, exclusão lógica, RN01–RN05, RN10–RN13).
5. Implementar `ServiceRequest` (máquina de estados, RN06–RN08, RN13) e `Review` (RN09), além de `InfoController` e Actuator.
6. Atualizar GraphQL para compatibilidade com os novos DTOs e configurar OpenAPI em `/docs` e `/api-docs`.
7. Atualizar `docker-compose.yml`, `.env.example` e criar pipeline `.github/workflows/ci.yml` (`mvn verify`).
8. Implementar testes unitários, `@WebMvcTest`, integração (cobrindo RN01–RN13 e rotas 401 sem token) e Testcontainers com Flyway + `ddl-auto=validate`.
