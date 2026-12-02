# ADR-0002 — Padronização de erros com ProblemDetail (RFC 9457) e máquina de estados com HTTP 409

- **Status**: Aceito (2026-12-02)

## Contexto

A versão inicial da API utilizava DTOs de erro próprios (`StandardError` / `ValidationError`) e retornava HTTP `422` para violações de regras de negócio. Com a introdução do ciclo de vida das ordens de serviço (`PENDING`, `ACCEPTED`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED`) e da bancada automatizada de testes, tornou-se necessário distinguir claramente erro sintático (`400`), ausência de autenticação (`401`), falta de permissão/titularidade (`403`) e conflito de regra ou transição (`409`).

## Decisão

1. Adotar `ProblemDetail` (RFC 9457, `Content-Type: application/problem+json`) em toda a API — tanto no `@RestControllerAdvice` (`GlobalExceptionHandler`) quanto nos filtros de segurança (`JsonErrorResponseWriter`) — com `type` no prefixo `urn:servicehub:problem:*`, `title`, `status`, `detail`, `instance` e `timestamp`.
2. Mapear violações de regra de negócio e transições proibidas na máquina de estados para **HTTP `409 Conflict`** (`urn:servicehub:problem:business-rule` e `urn:servicehub:problem:invalid-transition`).
3. Na transição de status (`PATCH /api/v1/service-requests/{id}/status`), verificar primeiro se o ator pertence à ordem (ou é `ADMIN`) retornando `403 Forbidden` antes mesmo de avaliar a transição, garantindo isolamento (BOLA / OWASP API1).

## Consequências

- **Positivas**: Contrato único e previsível para clientes e testes automatizados; nenhuma exceção interna vaza stack trace ao cliente; respostas `500` trazem o `X-Request-Id` para diagnóstico rápido.
- **Negativas / Custo**: Clientes anteriores que esperavam `StandardError` ou `422` precisam consumir o formato RFC 9457 (`detail`, `type`, `errors`).
