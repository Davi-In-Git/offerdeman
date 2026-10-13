# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Stack

- Java 18, Spring Boot 2.7.18 (Web, Data JPA, Validation, Security), Maven (no wrapper — use system `mvn`)
- Auth: stateless JWT (`jjwt` 0.12.5), no sessions
- Persistence: H2 in-memory by default, PostgreSQL via the `dev` profile (compose service `offerdeman-db`)
- Lombok for boilerplate (`@Getter/@Setter/@Builder/@RequiredArgsConstructor`)
- Frontend: static HTML/CSS/vanilla JS under `src/main/resources/static`, served directly by Spring — no separate frontend build/toolchain
- Optional AI integration: Anthropic Messages API (`IaService`), used to auto-generate provider/order descriptions

## Commands

```bash
mvn spring-boot:run                          # run with default profile (H2 in-memory, auto-seeded)
mvn spring-boot:run -Dspring-boot.run.profiles=dev   # run against Postgres (requires docker-compose up -d first)
mvn test                                     # run all tests
mvn test -Dtest=OfferdemanApplicationTests   # run a single test class
mvn clean package                            # build the jar (src/main/resources -> target/*.jar)
docker-compose up -d                         # start Postgres for the dev profile
```

There is only one test class today (`OfferdemanApplicationTests`, a context-load smoke test) — no test conventions/fixtures are established yet.

## Architecture

Standard layered structure per feature: `controller` → `service` → `repository` (+ `dto`, `model`). Each domain area (Prestador, Pedido, Proposta, Agendamento, Conversation/Message, Notification, VideoCall, Review, Disponibilidade) follows this same four-layer pattern.

**Auth flow**: `JwtAuthenticationFilter` (registered before `UsernamePasswordAuthenticationFilter`) reads the `Authorization: Bearer` header, validates the token via `JwtService`, loads the `User` by id, and sets it as the Spring Security principal. Controllers read the caller with `@AuthenticationPrincipal User`.

**Authorization pattern**: there is no `@PreAuthorize`/`hasRole` anywhere in the codebase — `ROLE_ADMIN` exists on `User.Role` but is currently unused/unchecked. Instead, ownership is enforced manually inside each controller method by comparing `authenticatedUser.getId()` against the resource's owner and throwing `BusinessException` on mismatch (see `UserController`, `MessageService`, and most other controllers). Follow this same manual-ownership-check pattern when adding new endpoints on user-owned resources; there is no framework-level guard to fall back on.

**Public (unauthenticated) endpoints** are whitelisted explicitly in `SecurityConfig` (`/api/auth/**`, read-only GETs on `/api/prestadores*`, `/api/categorias/**`, static assets, `/h2-console/**`). Everything else requires a valid bearer token (`anyRequest().authenticated()`).

**Role model**: `User.Role` is `CONSUMIDOR` (client) or `PRESTADOR` (service provider), 1:1 with an optional `Prestador` profile entity (categoria + região de atendimento + availability). `UserService.update` has a one-way business rule: once a user is `PRESTADOR` they cannot self-downgrade back to `CONSUMIDOR`; switching the other direction creates/reactivates the linked `Prestador` row.

**Profiles/config**: default `application.yml` targets H2 in-memory (`DB_CLOSE_DELAY=-1` so data survives across connections within a run) with `DataSeeder` (a `CommandLineRunner`) auto-populating demo prestadores/pedidos/reviews/conversations/notifications — it no-ops if `userRepository.count() > 0`, so it only ever seeds a fresh empty DB. The `dev` profile (`application-dev.yml`) switches to Postgres with `ddl-auto: validate` (schema must already exist / match entities — no auto-migration in that profile).

**IA integration**: `IaService` calls the Anthropic API only if `app.anthropic.api-key` (env var `ANTHROPIC_API_KEY`) is set; otherwise it falls back to locally-templated descriptions (`fallbackPrestador`/`fallbackPedido`). Treat the Anthropic call as best-effort/optional, not a hard dependency.

**File uploads**: served back statically via `WebConfig`'s resource handler mapping `/uploads/**` to the `upload.dir` filesystem path (default `uploads/`), not through a controller.

**CORS**: `WebConfig` only allows `http://localhost:3000` — update this if the frontend origin changes.

**Services (categories)**: `Prestador.Categoria` is the single source of truth for the services the site offers (`label`, emoji `icone`, `destaque` = shown as a quick chip/menu item; the rest only in "Mostrar todos os serviços" on `explorar.html`). Pages must NOT hardcode service lists: they use `GET /api/categorias` via `carregarCategorias()` / `preencherCategorias(select)` / `acharServicoPorTexto(texto)` in `js/api.js`, and show `categoriaLabel` (sent by `PrestadorResponseDTO`/`PedidoResponseDTO`) instead of the raw enum name. To add a service, add one line to the enum (keep `OUTROS` last). The "Explorar" hover menu in the header is filled at runtime by `preencherMenuExplorar()` (the static HTML in each page is only a fallback).

**Regions and coverage (places in the DF)**: `Prestador.RegiaoAtendimento` is the single source of truth — every Região Administrativa plus sub-areas of the big ones (Taguatinga Norte/Sul/Centro, Ceilândia, Samambaia...), each with a `label` and a `grupo`. Pages must NOT hardcode place lists: `<select>`s are filled by `preencherRegioes(select)` and the provider's checkbox picker by `montarSeletorAreas` (both in `js/api.js`), from the public `GET /api/regioes`. To add a place, edit only the enum (keep constants of the same `grupo` adjacent and groups alphabetical; never rename an existing `grupo` — its derived `grupoKey` is stored on providers).

Who sees whom: a **provider** chooses where he serves — any mix of `atendeTodoDf`, whole regions (`regioesInteiras`, by `grupoKey`) and specific `locais` — and `Prestador.atende(local)` answers "does this provider cover this place?". A **client** informs where he lives at sign-up (`User.regiao`, required for `CONSUMIDOR`). The UI has no region filter: public `GET /api/prestadores` filters server-side by the logged client's `User.regiao` (visitors and providers see everyone). A `Pedido` takes its `regiao` from the client's account, and providers only list/answer open orders whose region they cover (`PedidoService.listarAbertos`, `PropostaService.criar`).

## Conventions

- Domain/business classes and DTO fields use Portuguese names matching the product domain (`Pedido`, `Proposta`, `Agendamento`, `Disponibilidade`, `regiaoAtendimento`, `categoria`), while infrastructure layers use standard English suffixes (`*Controller`, `*Service`, `*Repository`, `*RequestDTO`/`*ResponseDTO`).
- Entities extend `BaseEntity` and use `UUID` primary keys stored as `BINARY(16)`.
- Errors are centralized in `GlobalExceptionHandler`: validation errors (`MethodArgumentNotValidException`) return field-level messages, `ResourceNotFoundException` → 404, `BusinessException` for domain rule violations, anything else falls through to a generic logged 500.
- Enum-backed fields (`Role`, `Categoria`, `RegiaoAtendimento`) are validated by catching `IllegalArgumentException` from `Enum.valueOf(...)` in the service layer rather than via `@Pattern`/bean validation.
