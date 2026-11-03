package cloud.football.service.game;

import cloud.football.contracts.ApiRequest;
import java.math.BigDecimal;
import java.util.Map;

/** Test-only access to the package-private directory query for cross-query parity checks. */
public final class GameQueryProbe {
 private GameQueryProbe(){}
 public static boolean matches(ApiRequest request,Map<String,BigDecimal> attributes){
  return new GamePlayerQuery(request).matches(new GamePlayerQuery.Entry("same-id","Same player","same-club","Same club",attributes));
 }
}
