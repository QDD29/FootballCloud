// 用途：从远程服务异常提取业务错误并生成既有 API 响应。
package cloud.football.service;

import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.domain.DomainException;
import cloud.football.service.support.Json;

final class FootballErrors {
    private FootballErrors() {}

    static DomainException domainCause(Exception failure) {
        Throwable cause = failure;
        for (int depth = 0; depth < 15 && cause != null; depth++, cause = cause.getCause()) {
            if (cause instanceof DomainException) {
                return (DomainException) cause;
            }
        }
        return null;
    }

    static ApiResponse response(ApiRequest request, DomainException failure) {
        return Json.error(request, status(failure.code), failure.code, failure.getMessage());
    }

    private static int status(String code) {
        switch (code) {
            case "UNAUTHENTICATED":
                return 401;
            case "FORBIDDEN":
                return 403;
            case "NOT_FOUND":
                return 404;
            case "INVALID_INPUT":
                return 400;
            case "OWNERSHIP_CHANGED":
            case "PLAYER_RESERVED":
            case "ACTIVE_LOAN":
            case "BUDGET_LOCKED":
                return 409;
            default:
                return code.contains("CONFLICT") ? 409 : 422;
        }
    }
}
