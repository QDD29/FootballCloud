# Implementation contract v1 (Astra, 2026-09-25)

The handoff documents 01-12 remain normative. Java package prefix `cloud.football`.
Remote transport: `FootballRemote.execute(ApiRequest) -> ApiResponse`, EJB in an EAR.
ApiRequest carries method, path (without /api/v1), query String map, JSON body, opaque session token and requestId.
ApiResponse carries HTTP status and a JSON envelope. Business endpoints are separate stateless local EJB components implementing DomainEndpoint.handle(request, actor).
Actor is constructed exclusively by IdentityService after validating a session. Never accept actor/role from the body.
Response JSON: `{data,meta,warnings}`; errors `{error:{code,message},meta:{requestId}}`.
IDs are prefixed strings with separate REAL/GAME/SIMULATION namespaces. All facts refer to immutable batch/version IDs.
Pagination page 1, default 20, max 100. Strings UTC ISO-8601; decimal money strings; unknown is null with quality.
DomainEndpoint owns route matching and calls only its domain's repositories. No universal SQL/DAO.

Shared helpers: `service.support.Json` (Jackson parsing/envelope), `service.support.Requests` (validated input), `domain.DomainException` (code), `contracts.Actor`.
JPA unit FootballPU, JNDI java:/jdbc/FootballDS. Entities have explicit table names. Repositories do not commit; EJB transactions own boundaries.
Each domain writes migration proposals under docs/schema-proposals; root reviews and assigns actual migrations.
Public query methods must not initialize, import or change clock/state.

Ownership initially: root = foundation/identity/simulation/publication/portal transport; sol_data = audit only; luna_assets = references only; sol_catalog = supplement only. New implementation permissions are issued explicitly.
