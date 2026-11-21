package cloud.football.service.player;

import cloud.football.contracts.Actor;
import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.domain.DomainException;
import cloud.football.service.support.DomainEndpoint;
import cloud.football.service.support.Json;
import cloud.football.service.support.Requests;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;

@Stateless
@LocalBean
public class PlayerProfileServiceBean implements DomainEndpoint {
    private static final String PROFILES_PATH = "/player-profiles";
    private static final String DETAIL_PREFIX = PROFILES_PATH + "/";

    @EJB private PlayerProfileLoader loader;

    @Override
    public ApiResponse handle(ApiRequest request, Actor actor) {
        Requests.method(request, "GET");
        PlayerProfileLoader.Data data = loader.load(request);
        if (PROFILES_PATH.equals(request.path)) {
            PlayerProfileQuery.Query query = PlayerProfileQuery.parse(
                request.query, data.allowedRealMetrics, data.allowedFcCodes);
            PlayerProfileQuery.Page page = PlayerProfileQuery.select(
                PlayerProfileQuery.merge(data.realRows, data.gameRows, data.confirmedGameToReal), query);
            return Json.ok(request, PlayerProfileView.list(data, page));
        }
        if (request.path.startsWith(DETAIL_PREFIX)) {
            String profile = request.path.substring(DETAIL_PREFIX.length());
            if (profile.indexOf('/') < 0) {
                return Json.ok(request, loader.detail(data, profile));
            }
        }
        throw new DomainException("NOT_FOUND", "球员资料接口不存在");
    }
}
