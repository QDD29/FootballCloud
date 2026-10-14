package cloud.football.service.support;
import cloud.football.contracts.*;
public interface DomainEndpoint { ApiResponse handle(ApiRequest request, Actor actor); }
