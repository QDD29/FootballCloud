package cloud.football.service.support;
import cloud.football.contracts.*; import cloud.football.domain.DomainException; import com.fasterxml.jackson.databind.JsonNode;
public final class Requests {
 private Requests(){}
 public static String text(JsonNode n,String key){JsonNode v=n.get(key);if(v==null||!v.isTextual()||v.asText().trim().isEmpty())throw new DomainException("INVALID_INPUT",key+"不能为空");String s=v.asText().trim();if(s.length()>1000)throw new DomainException("INVALID_INPUT",key+"过长");return s;}
 public static long version(JsonNode n){if(!n.has("expectedVersion")||!n.get("expectedVersion").canConvertToLong())throw new DomainException("INVALID_INPUT","expectedVersion必填");return n.get("expectedVersion").asLong();}
 public static int page(ApiRequest r){return integer(r,"page",1,1,1000000);} public static int size(ApiRequest r){return integer(r,"pageSize",20,1,100);}
 public static int integer(ApiRequest r,String k,int def,int min,int max){String s=r.parameter(k);if(s==null)return def;try{int v=Integer.parseInt(s);if(v<min||v>max)throw new NumberFormatException();return v;}catch(NumberFormatException e){throw new DomainException("INVALID_INPUT",k+"范围无效");}}
 public static Actor authenticated(Actor a){if(a==null)throw new DomainException("UNAUTHENTICATED","请先登录");return a;}
 public static void maintainer(Actor a){if(!authenticated(a).maintainer())throw new DomainException("FORBIDDEN","需要数据维护权限");}
 public static void admin(Actor a){if(!authenticated(a).admin())throw new DomainException("FORBIDDEN","需要管理员权限");}
 public static void method(ApiRequest r,String expected){if(!expected.equals(r.method))throw new DomainException("INVALID_INPUT","不支持的请求方法");}
}
