package cloud.football.service.agent;
import cloud.football.domain.DomainException;
import java.time.*;
import java.time.format.DateTimeFormatter;
/** Public-safe provider failure metadata. Remote bodies and credentials are never retained. */
public final class AgentProviderFailure extends DomainException {
 public final int httpStatus;public final long retryAt;
 public AgentProviderFailure(String code,String hint,int status,long retryAt){super(code,hint);this.httpStatus=status;this.retryAt=retryAt;}
 static boolean stops(String code){return code!=null&&(code.startsWith("AGENT_PROVIDER_")||"AGENT_WEB_TIMEOUT".equals(code));}
 static AgentProviderFailure invalid(String hint){return new AgentProviderFailure("AGENT_PROVIDER_RESPONSE_INVALID",hint,0,0);}
 static AgentProviderFailure timeout(){return new AgentProviderFailure("AGENT_PROVIDER_TIMEOUT","模型请求超时，本轮已停止，原交易条件保留；可稍后手动继续",0,0);}
 static long retryAt(String header,long now,int fallbackSeconds){
  long seconds=fallbackSeconds;
  if(header!=null)try{seconds=Long.parseLong(header.trim());}catch(Exception ignored){try{seconds=(ZonedDateTime.parse(header.trim(),DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()-now+999)/1000;}catch(Exception invalid){seconds=fallbackSeconds;}}
  return now+Math.max(1,Math.min(3600,seconds))*1000;
 }
}
