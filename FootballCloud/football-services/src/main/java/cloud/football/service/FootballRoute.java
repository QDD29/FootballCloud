// 用途：按门户接口的优先级识别业务路由。
package cloud.football.service;

import java.util.regex.Pattern;

enum FootballRoute {
    HEALTH, SYNC, TRAINING_ASSISTANT, AGENT, ANALYTICS, IDENTITY, PLAYER_PROFILES, INJURY, GAME,
    TRAINING, INJURY_ROSTER, LINEUP_SAVES, CLUBS, PERSONAL, PUBLICATION, TRADE_ROSTER, TRADE_PROFILES,
    TRADE_EXTRAS, TRANSFERS, SCENARIOS, REAL, PROVENANCE, CATALOG;

    private static final Pattern ASSISTANT_PATH = Pattern.compile("/me/lineup-saves/[^/]+/training/assistant");
    private static final Pattern TRAINING_PATH = Pattern.compile("/me/lineup-saves/[^/]+/training(/.*)?");
    private static final Pattern INJURY_PATH = Pattern.compile("/me/lineup-saves/[^/]+/injuries(/.*)?");
    private static final Pattern TRADE_ROSTER_PATH = Pattern.compile("/scenarios/[^/]+/(context|roster)");
    private static final Pattern TRADE_PROFILE_PATH = Pattern.compile("/scenarios/[^/]+/profiles/[^/]+");
    private static final Pattern TRADE_EXTRAS_PATH = Pattern.compile("/scenarios/[^/]+/extras(/.*)?");
    private static final Pattern TRANSFER_PATH = Pattern.compile(
        "/scenarios/[^/]+/(offers|transfers|clock|commands|finance|valuation|rules|obligations|loans)(/.*)?");
    private static final Pattern MEMBERSHIP_PATH = Pattern.compile("/scenarios/[^/]+/players/[^/]+/memberships");

    static FootballRoute match(String path) {
        if (path.equals("/health")) return HEALTH;
        if (path.equals("/data-status") || path.equals("/data-status/check")
                || path.equals("/admin/sync") || path.startsWith("/admin/sync/")) return SYNC;
        if (ASSISTANT_PATH.matcher(path).matches()) return TRAINING_ASSISTANT;
        if (path.startsWith("/agent/")) return AGENT;
        if (path.startsWith("/analytics/")) return ANALYTICS;
        if (path.equals("/registration") || path.equals("/session") || path.equals("/me")
                || path.equals("/me/password") || path.startsWith("/admin/users")
                || path.startsWith("/workspaces/")) return IDENTITY;
        if (path.equals("/player-profiles") || path.startsWith("/player-profiles/")) return PLAYER_PROFILES;
        if (path.startsWith("/injury/")) return INJURY;
        if (path.startsWith("/game/") || path.startsWith("/admin/game/") || path.endsWith("/game-links")) return GAME;
        if (TRAINING_PATH.matcher(path).matches()) return TRAINING;
        if (INJURY_PATH.matcher(path).matches()) return INJURY_ROSTER;
        if (path.equals("/me/lineup-saves") || path.startsWith("/me/lineup-saves/")) return LINEUP_SAVES;
        if (path.equals("/me/clubs") || path.startsWith("/me/clubs/")) return CLUBS;
        if (path.startsWith("/me/")) return PERSONAL;
        if (path.startsWith("/admin/") || path.equals("/releases/active")) return PUBLICATION;
        if (TRADE_ROSTER_PATH.matcher(path).matches()) return TRADE_ROSTER;
        if (TRADE_PROFILE_PATH.matcher(path).matches()) return TRADE_PROFILES;
        if (TRADE_EXTRAS_PATH.matcher(path).matches()) return TRADE_EXTRAS;
        if (path.startsWith("/offers/") || TRANSFER_PATH.matcher(path).matches()
                || MEMBERSHIP_PATH.matcher(path).matches()) return TRANSFERS;
        if (path.startsWith("/scenarios")) return SCENARIOS;
        if (path.startsWith("/matches") || path.equals("/standings") || path.equals("/leaderboards")
                || path.endsWith("/statistics")) return REAL;
        if (path.startsWith("/provenance/")) return PROVENANCE;
        return CATALOG;
    }
}
