# ADR-0003 — Observabilidade com X-Request-Id, Micrometer/Prometheus e validação com PostgreSQL real

- **Status**: Aceito (2026-12-02)

## Contexto

Em produção, logs sem identificador de correlação dificultam investigar falhas reportadas por usuários, e métricas apenas de infraestrutura (CPU/memória) não mostram como o domínio se comporta (quantas ordens estão sendo abertas, concluídas ou canceladas). Além disso, migrações Flyway com DDL específico do PostgreSQL (`BIGSERIAL`, `CHECK`, `ON DELETE RESTRICT`) não são totalmente validadas por bancos em memória como H2.

## Decisão

1. Implementar o filtro `RequestIdFilter` (`Ordered.HIGHEST_PRECEDENCE`) que valida ou gera um UUID no header `X-Request-Id`, injeta `requestId` no MDC do SLF4J (com `finally { MDC.remove(...) }`) e devolve o mesmo header em toda resposta HTTP.
2. Emitir logs legíveis em desenvolvimento e logs estruturados JSON no formato ECS (`logging.structured.format.console=ecs`) quando `SPRING_PROFILES_ACTIVE=prod`, sem nunca logar senhas ou tokens.
3. Registrar a métrica de negócio `servicehub.service_requests.transitions` (Micrometer `Counter` com tag `to` de baixa cardinalidade) exposta em `/actuator/prometheus` apenas para `ADMIN`, mantendo `/actuator/health` e `/actuator/info` públicos.
4. Configurar `PostgreSqlTestcontainersTest` para executar Flyway (`V1`–`V6`) e `spring.jpa.hibernate.ddl-auto=validate` contra um container `postgres:15` real quando o Docker estiver disponível.

## Consequências

- **Positivas**: Correlação ponta a ponta de requisições nos logs e respostas `ProblemDetail`; visibilidade operacional do funil de ordens de serviço no Prometheus; garantia de paridade entre migrações SQL e entidades JPA.
- **Negativas / Custo**: A suíte completa com `Testcontainers` requer o daemon do Docker ativo na máquina ou no runner do CI (no ambiente local sem Docker, o teste específico é pulado automaticamente com `@EnabledIf`).
