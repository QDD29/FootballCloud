// 用途：接收远程调用，解析身份、注入发布版本并分派到业务模块。
package cloud.football.service;

import cloud.football.contracts.Actor;
import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.contracts.FootballRemote;
import cloud.football.domain.DomainException;
import cloud.football.service.agent.AgentServiceBean;
import cloud.football.service.analytics.AnalyticsServiceBean;
import cloud.football.service.catalog.CatalogServiceBean;
import cloud.football.service.club.ClubServiceBean;
import cloud.football.service.game.GameServiceBean;
import cloud.football.service.identity.IdentityServiceBean;
import cloud.football.service.injury.InjuryRosterServiceBean;
import cloud.football.service.injury.InjuryServiceBean;
import cloud.football.service.personal.LineupSaveServiceBean;
import cloud.football.service.personal.PersonalServiceBean;
import cloud.football.service.player.PlayerProfileServiceBean;
import cloud.football.service.provenance.PublicationServiceBean;
import cloud.football.service.provenance.SyncServiceBean;
import cloud.football.service.real.RealServiceBean;
import cloud.football.service.simulation.ScenarioServiceBean;
import cloud.football.service.simulation.TradeExtrasServiceBean;
import cloud.football.service.simulation.TradeProfileServiceBean;
import cloud.football.service.simulation.TradeRosterServiceBean;
import cloud.football.service.simulation.TransferServiceBean;
import cloud.football.service.support.Json;
import cloud.football.service.support.Requests;
import cloud.football.service.training.TrainingAssistant;
import cloud.football.service.training.TrainingServiceBean;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;

@Stateless(name = "FootballFacade")
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class FootballFacade implements FootballRemote {
    private static final Logger LOG = Logger.getLogger(FootballFacade.class.getName());

    @EJB private SyncServiceBean sync;
    @EJB private TrainingAssistant trainingAssistant;
    @EJB private AgentServiceBean agent;
    @EJB private LineupSaveServiceBean lineupSaves;
    @EJB private TrainingServiceBean training;
    @EJB private AnalyticsServiceBean analytics;
    @EJB private IdentityServiceBean identity;
    @EJB private CatalogServiceBean catalog;
    @EJB private RealServiceBean real;
    @EJB private GameServiceBean game;
    @EJB private ClubServiceBean clubs;
    @EJB private PersonalServiceBean personal;
    @EJB private ScenarioServiceBean scenarios;
    @EJB private TransferServiceBean transfers;
    @EJB private TradeExtrasServiceBean tradeExtras;
    @EJB private TradeProfileServiceBean tradeProfiles;
    @EJB private TradeRosterServiceBean tradeRoster;
    @EJB private PublicationServiceBean publication;
    @EJB private PlayerProfileServiceBean playerProfiles;
    @EJB private InjuryServiceBean injury;
    @EJB private InjuryRosterServiceBean injuryRoster;

    @Override
    public ApiResponse execute(ApiRequest request) {
        long started = System.currentTimeMillis();
        if (request == null) {
            return new ApiResponse(400, "{\"error\":{\"code\":\"INVALID_INPUT\"}}");
        }
        if (request.requestId == null) {
            request.requestId = UUID.randomUUID().toString();
        }
        try {
            if (request.path == null || request.method == null || request.path.length() > 1000) {
                throw new DomainException("INVALID_INPUT", "请求路径无效");
            }
            Actor actor = identity.resolve(request.sessionToken);
            validateActor(request, actor);
            publication.inject(request, actor);
            validateComparisonRelease(request);
            ApiResponse result = dispatch(request, actor);
            LOG.info("requestId=" + request.requestId + " method=" + request.method + " path=" + request.path
                + " status=" + result.status + " ms=" + (System.currentTimeMillis() - started));
            return result;
        } catch (Exception failure) {
            DomainException domainFailure = FootballErrors.domainCause(failure);
            if (domainFailure != null) {
                return FootballErrors.response(request, domainFailure);
            }
            LOG.log(Level.SEVERE, "requestId=" + request.requestId + " failed", failure);
            return Json.error(request, 503, "SERVICE_UNAVAILABLE", "业务服务暂不可用，请凭请求号检查服务日志");
        }
    }

    private static void validateActor(ApiRequest request, Actor actor) {
        if (request.expectedActorId != null && !request.expectedActorId.isEmpty()
                && !request.path.equals("/session") && !request.path.equals("/me")
                && (actor == null || !request.expectedActorId.equals(actor.id))) {
            throw new DomainException("UNAUTHENTICATED", "账号已切换，请重新读取登录状态");
        }
        if (actor != null && actor.mustChangePassword && !request.method.equals("GET")
                && !request.path.equals("/me/password") && !request.path.equals("/session")
                && !request.path.equals("/data-status/check")) {
            throw new DomainException("FORBIDDEN", "初始密码须先修改");
        }
    }

    private void validateComparisonRelease(ApiRequest request) {
        if (request.method.equals("POST") && request.path.equals("/game/player-comparisons")) {
            JsonNode payload = Json.body(request);
            if (payload.hasNonNull("snapshotId")) {
                publication.checkPublished(payload.get("snapshotId").asText(), "GAME");
            }
        }
    }

    private ApiResponse dispatch(ApiRequest request, Actor actor) throws IOException {
        switch (FootballRoute.match(request.path)) {
            case HEALTH:
                return Json.ok(request, Json.map("status", "UP", "layer", "WildFly EJB / JPA / MySQL",
                    "release", publication.active()));
            case SYNC:
                return sync.handle(request, actor);
            case TRAINING_ASSISTANT:
                return trainingAssistant.handle(request, actor);
            case AGENT:
                return agent.handle(request, actor);
            case ANALYTICS:
                return analytics.handle(request, actor);
            case IDENTITY:
                return identity.handle(request, actor);
            case PLAYER_PROFILES:
                return playerProfiles.handle(request, actor);
            case INJURY:
                return injury.handle(request, actor);
            case GAME:
                return game.handle(request, actor);
            case TRAINING:
                return training.handle(request, actor);
            case INJURY_ROSTER:
                return injuryRoster.handle(request, actor);
            case LINEUP_SAVES:
                return lineupSaves.handle(request, actor);
            case CLUBS:
                return clubs.handle(request, actor);
            case PERSONAL:
                return personal.handle(request, actor);
            case PUBLICATION:
                return publish(request, actor);
            case TRADE_ROSTER:
                return tradeRoster.handle(request, actor);
            case TRADE_PROFILES:
                return tradeProfiles.handle(request, actor);
            case TRADE_EXTRAS:
                return tradeExtras.handle(request, actor);
            case TRANSFERS:
                return transfers.handle(request, actor);
            case SCENARIOS:
                return scenarios.handle(request, actor);
            case REAL:
                return real.handle(request, actor);
            case PROVENANCE:
                return provenance(request, actor);
            case CATALOG:
            default:
                return catalog.handle(request, actor);
        }
    }

    private ApiResponse publish(ApiRequest request, Actor actor) throws IOException {
        ApiResponse result = publication.handle(request, actor);
        if (result.status == 200 && request.method.equals("POST") && request.path.equals("/admin/imports")) {
            JsonNode data = Json.MAPPER.readTree(result.json).path("data");
            if ("VALIDATING".equals(data.path("status").asText())) {
                ApiRequest start = new ApiRequest();
                start.method = "POST";
                start.path = "/admin/imports/" + data.get("id").asText() + "/start";
                start.requestId = request.requestId;
                result = publication.handle(start, actor);
                publication.dispatchImport(data.get("id").asText());
            }
        }
        return result;
    }

    private ApiResponse provenance(ApiRequest request, Actor actor) {
        Requests.method(request, "GET");
        String ref = request.path.substring(12);
        if (ref.startsWith("GAME:")) {
            request.path = "/game/players/" + ref + "/attributes";
            return game.handle(request, actor);
        }
        if (ref.contains(":MATCH:")) {
            request.path = "/matches/" + ref;
            return real.handle(request, actor);
        }
        request.path = ref.contains(":TEAM:") ? "/teams/" + ref : "/players/" + ref;
        return catalog.handle(request, actor);
    }
}
