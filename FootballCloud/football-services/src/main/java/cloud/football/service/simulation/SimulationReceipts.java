// 用途：按既有命令摘要读取和记录模拟业务幂等回执。
package cloud.football.service.simulation;

import cloud.football.contracts.Actor;
import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.domain.DomainException;
import cloud.football.domain.identity.Passwords;
import cloud.football.persistence.simulation.CommandReceipt;
import cloud.football.persistence.simulation.Scenario;
import cloud.football.persistence.simulation.SimulationRepository;
import cloud.football.service.support.Json;
import cloud.football.service.support.Requests;
import com.fasterxml.jackson.databind.JsonNode;

public final class SimulationReceipts {
    private SimulationReceipts() {}

    public static CommandReceipt lookup(SimulationRepository repository, ApiRequest request, Scenario scenario,
                                        Actor actor, JsonNode body, String command) {
        String key = Requests.text(body, "idempotencyKey");
        if (key.length() > 80) {
            throw new DomainException("INVALID_INPUT", "幂等键过长");
        }
        CommandReceipt receipt = repository.receipt(id(actor.id, scenario.id, command, key));
        if (receipt != null && !receipt.requestHash.equals(requestHash(request))) {
            throw new DomainException("IDEMPOTENCY_CONFLICT", "相同幂等键对应不同请求");
        }
        return receipt;
    }

    static String id(String actor, String scenario, String command, String key) {
        return Passwords.digest(actor + "|" + scenario + "|" + command + "|" + key);
    }

    private static String requestHash(ApiRequest request) {
        return Passwords.digest(request.method + "|" + request.path + "|" + Json.canonical(Json.body(request)));
    }

    public static void save(SimulationRepository repository, ApiRequest request, Scenario scenario, Actor actor,
                     JsonNode body, String command, ApiResponse result) {
        CommandReceipt receipt = new CommandReceipt();
        receipt.actorId = actor.id;
        receipt.scenarioId = scenario.id;
        receipt.commandType = command;
        receipt.idempotencyKey = Requests.text(body, "idempotencyKey");
        receipt.id = id(actor.id, scenario.id, command, receipt.idempotencyKey);
        receipt.requestHash = requestHash(request);
        receipt.responseJson = result.json;
        receipt.responseStatus = result.status;
        receipt.recordedAt = System.currentTimeMillis();
        repository.save(receipt);
    }
}
