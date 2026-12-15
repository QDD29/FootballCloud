package cloud.football.service;

import cloud.football.contracts.Actor;
import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.domain.DomainException;
import cloud.football.service.identity.IdentityServiceBean;
import cloud.football.service.provenance.PublicationServiceBean;
import cloud.football.service.support.Json;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class FootballRouteTest {
    @Test
    public void specificRoutesKeepPriorityOverBroaderPrefixesAndSuffixes() {
        Object[][] cases = {
            {"/health", FootballRoute.HEALTH},
            {"/me/clubs", FootballRoute.CLUBS},
            {"/me/clubs/org-x/members", FootballRoute.CLUBS},
            {"/admin/sync", FootballRoute.SYNC},
            {"/admin/sync/fixture/game-links", FootballRoute.SYNC},
            {"/admin/users-legacy", FootballRoute.IDENTITY},
            {"/admin/game/imports", FootballRoute.GAME},
            {"/admin/imports", FootballRoute.PUBLICATION},
            {"/agent/example/statistics", FootballRoute.AGENT},
            {"/analytics/player/game-links", FootballRoute.ANALYTICS},
            {"/player-profiles/example/game-links", FootballRoute.PLAYER_PROFILES},
            {"/injury/example/statistics", FootballRoute.INJURY},
            {"/me/lineup-saves/save/training/assistant", FootballRoute.TRAINING_ASSISTANT},
            {"/me/lineup-saves/save/training/assistant/", FootballRoute.TRAINING},
            {"/me/lineup-saves/save/injuries/player", FootballRoute.INJURY_ROSTER},
            {"/me/lineup-saves/save/injuries/game-links", FootballRoute.GAME},
            {"/me/lineup-saves/save", FootballRoute.LINEUP_SAVES},
            {"/me/favorites", FootballRoute.PERSONAL},
            {"/scenarios/save/context", FootballRoute.TRADE_ROSTER},
            {"/scenarios/save/profiles/player", FootballRoute.TRADE_PROFILES},
            {"/scenarios/save/extras", FootballRoute.TRADE_EXTRAS},
            {"/scenarios/save/players/player/memberships", FootballRoute.TRANSFERS},
            {"/scenarios/save/clock", FootballRoute.TRANSFERS},
            {"/scenarios/save", FootballRoute.SCENARIOS},
            {"/offers/fixture", FootballRoute.TRANSFERS},
            {"/provenance/example/statistics", FootballRoute.REAL},
            {"/provenance/example", FootballRoute.PROVENANCE},
            {"/teams/example", FootballRoute.CATALOG}
        };
        for (Object[] fixture : cases) {
            String path = (String) fixture[0];
            assertEquals(path, fixture[1], FootballRoute.match(path));
        }
    }

    @Test
    public void importKeepsValidationStartAndDispatchInOrder() throws Exception {
        FootballFacade facade = new FootballFacade();
        List<String> calls = new ArrayList<>();
        inject(facade, "identity", new IdentityServiceBean() {
            @Override public Actor resolve(String token) {
                calls.add("resolve");
                return null;
            }
        });
        ApiResponse started = new ApiResponse(200, "{}");
        inject(facade, "publication", new PublicationServiceBean() {
            @Override public void inject(ApiRequest request, Actor actor) {
                calls.add("publication");
            }

            @Override public ApiResponse handle(ApiRequest request, Actor actor) {
                calls.add(request.path);
                assertEquals("fixed-id", request.requestId);
                assertEquals("POST", request.method);
                if ("/admin/imports".equals(request.path)) {
                    return Json.ok(request, Json.map("status", "VALIDATING", "id", "import-fixture"));
                }
                return started;
            }

            @Override public void dispatchImport(String id) {
                calls.add("dispatch " + id);
            }
        });
        ApiRequest request = new ApiRequest();
        request.method = "POST";
        request.path = "/admin/imports";
        request.requestId = "fixed-id";

        assertSame(started, facade.execute(request));
        assertEquals(Arrays.asList("resolve", "publication", "/admin/imports", "/admin/imports/import-fixture/start",
            "dispatch import-fixture"), calls);
    }

    @Test
    public void errorMappingKeepsCauseDepthAndConflictStatuses() {
        DomainException conflict = new DomainException("OWNERSHIP_CHANGED", "归属已变更");
        Exception nested = conflict;
        for (int depth = 0; depth < 14; depth++) {
            nested = new IllegalStateException(nested);
        }
        assertSame(conflict, FootballErrors.domainCause(nested));
        assertNull(FootballErrors.domainCause(new IllegalStateException(nested)));
        ApiRequest request = new ApiRequest();
        request.requestId = "fixed-id";
        assertEquals(409, FootballErrors.response(request, conflict).status);
        assertEquals(409, FootballErrors.response(request, new DomainException("VERSION_CONFLICT", "冲突")).status);
        assertEquals(422, FootballErrors.response(request, new DomainException("NOT_READY", "未就绪")).status);
    }

    private static void inject(FootballFacade facade, String fieldName, Object value) throws Exception {
        Field field = FootballFacade.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(facade, value);
    }
}
