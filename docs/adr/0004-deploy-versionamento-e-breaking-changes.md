# ADR-0004 — Estratégia de deploy em PaaS, versionamento e política de breaking changes

- **Status**: Aceito (2026-12-02)

## Contexto

A API precisa rodar de forma reproduzível tanto localmente (`docker compose up -d --build` na porta `8090`) quanto em nuvem, com pipeline automatizado que impeça regressões na branch `main` e regras claras para evoluir o contrato público sem quebrar clientes existentes.

## Decisão

1. **Hospedagem em PaaS (Render / Railway) via Dockerfile multi-stage**: optar por PaaS com PostgreSQL gerenciado em vez de provisionar e manter máquinas virtuais (IaaS). O mesmo `Dockerfile` multi-stage usado localmente e no CI (`./mvnw -B verify` + smoke test do Compose) é o contrato de deploy, com `/actuator/health` como probe de prontidão.
2. **Versionamento explícito na URI (`/api/v1`)**: manter todas as rotas sob `/api/v1` e publicar o grupo OpenAPI em `/api-docs/v1`, usando Semantic Versioning (`MAJOR.MINOR.PATCH`) no artefato, onde `MAJOR` corresponde à versão na URL.
3. **Definição de Breaking Change**:
   - **Quebram compatibilidade (exigem `v2`)**: remover/renomear campo de resposta ou requisição; mudar tipo de campo; adicionar novo campo obrigatório no body; alterar status code ou regra de negócio que invalide chamadas válidas na `v1`.
   - **Compatíveis (entram na `v1`)**: adicionar novos endpoints sob `/api/v1`; adicionar campos opcionais na requisição; adicionar novos campos em DTOs de resposta (clientes adotam leitor tolerante).
4. **Política de Depreciação**: qualquer alteração incompatível futura abrirá `/api/v2` mantendo `/api/v1` ativa por período mínimo anunciado em changelog/documentação, com `deprecated: true` no OpenAPI, emissão dos headers `Deprecation` (RFC 9745), `Sunset` (RFC 8594) e `Link` nas respostas da `v1`, e retorno `410 Gone` apenas após a data de encerramento e confirmação pelas métricas de uso.

## Consequências

- **Positivas**: Menor carga operacional no deploy (PaaS gerencia TLS, build e restart com healthcheck) e previsibilidade contratual para consumidores da API.
- **Negativas / Custo**: Menor controle de rede/infraestrutura em comparação a IaaS e necessidade de manter duas versões em paralelo durante janelas de depreciação quando surgir a `v2`.
