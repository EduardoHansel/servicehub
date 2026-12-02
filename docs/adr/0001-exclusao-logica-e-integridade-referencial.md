# ADR-0001 — Exclusão lógica, integridade referencial e revogação de usuário inativo

- **Status**: Aceito (2026-12-02)

## Contexto

Na plataforma ServiceHub, usuários (clientes e prestadores) e serviços possuem vínculos históricos em `service_requests` e `reviews`. Excluir fisicamente um prestador ou serviço (`DELETE` no banco) apagaria ordens e avaliações de terceiros (violando auditoria e histórico) ou deixaria referências órfãs. Além disso, o schema legado tinha `ON DELETE CASCADE` em `services.provider_id`, e a autenticação JWT stateless continuaria aceitando tokens de um usuário desativado até a expiração de 24h.

## Decisão

1. Substituir a exclusão física de `users` e `services` por **exclusão lógica** (`is_active = false`), bloqueando a desativação com HTTP `409 Conflict` quando houver ordens ativas (`PENDING`, `ACCEPTED`, `IN_PROGRESS`) — RN10.
2. Desativar um usuário desativa automaticamente todos os seus serviços (RN11) e oculta serviços inativos do catálogo público (`404` ao público; visíveis apenas ao dono e ao `ADMIN` — RN12).
3. Alterar as chaves estrangeiras em `V6__Align_schema_with_map.sql` para `ON DELETE RESTRICT` como segunda linha de defesa no PostgreSQL.
4. Consultar o status ativo do usuário no banco a cada requisição autenticada no `JwtAuthFilter`, negando acesso com HTTP `401` se inativo (RN11).

## Consequências

- **Positivas**: Preserva integralmente o histórico de ordens e avaliações; o banco impede exclusões físicas acidentais; a desativação de um usuário revoga imediatamente o acesso de tokens JWT já emitidos.
- **Negativas / Custo**: Cada requisição autenticada executa uma leitura leve por ID em `users` no banco, trocando parte da independência pura de estado do JWT por revogação imediata de contas desativadas.
