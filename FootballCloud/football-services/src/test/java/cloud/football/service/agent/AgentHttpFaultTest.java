package cloud.football.service.agent;
import cloud.football.domain.DomainException;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static org.junit.Assert.*;
public class AgentHttpFaultTest {
 static final java.util.concurrent.ScheduledExecutorService SCHEDULER=java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"provider-test-clock");t.setDaemon(true);return t;});
 @org.junit.AfterClass public static void stopScheduler(){SCHEDULER.shutdownNow();}

 static class Connection extends HttpURLConnection {
  int code=200,disconnects;String retry;byte[] payload="{\"ok\":true}".getBytes(StandardCharsets.UTF_8);boolean bodyRead;
  Connection()throws Exception{super(new URL("https://api.example.com/test"));}
  public void connect(){}public void disconnect(){disconnects++;}public boolean usingProxy(){return false;}
  public OutputStream getOutputStream(){return new ByteArrayOutputStream();}
  public int getResponseCode()throws IOException{return code;}
  public String getHeaderField(String name){return "Retry-After".equals(name)?retry:null;}
  public InputStream getInputStream(){bodyRead=true;return new ByteArrayInputStream(payload);}
 }
 static AgentHttp client(Connection c){return new AgentHttp(20,50,500){protected HttpURLConnection open(String url){return c;}protected HttpURLConnection openGet(String url){return c;}protected java.util.concurrent.ScheduledFuture<?> schedule(Runnable work,int delay){return SCHEDULER.schedule(work,delay,TimeUnit.MILLISECONDS);}};}
 @Test public void modelListGetHasNoRequestBodyAndUsesSameFailureProtection()throws Exception{Connection c=new Connection(){public OutputStream getOutputStream(){throw new AssertionError("GET has no body");}};assertTrue(client(c).get("https://api.example.com/models?after_id=a",Collections.emptyMap()).path("ok").asBoolean());assertEquals("GET",c.getRequestMethod());assertTrue(c.disconnects>0);}
 static JsonNode body(){return Json.MAPPER.createObjectNode().put("fixture",true);}
 @Test public void distinctQuotaAndRateErrorsDoNotReadRemoteErrorBody()throws Exception{
  for(int status:new int[]{402,429,500,503,401,504}){Connection c=new Connection();c.code=status;c.retry="3";try{client(c).post("https://api.example.com",Collections.emptyMap(),body());fail();}catch(AgentProviderFailure e){assertEquals(status,e.httpStatus);assertFalse(c.bodyRead);if(status==402)assertEquals("AGENT_PROVIDER_BALANCE",e.code);if(status==429){assertEquals("AGENT_PROVIDER_RATE_LIMITED",e.code);assertTrue(e.retryAt>System.currentTimeMillis()+2000);}}assertTrue(c.disconnects>0);}
 }
 @Test public void invalidJsonEmptyAndDuplicateResponsesAreRejected()throws Exception{
  for(String raw:new String[]{"","null","[]","<html>bad</html>","{\"a\":1} {}","{\"a\":1,\"a\":2}","{\"choices\":["}){Connection c=new Connection();c.payload=raw.getBytes(StandardCharsets.UTF_8);try{client(c).post("https://api.example.com",Collections.emptyMap(),body());fail(raw);}catch(AgentProviderFailure e){assertEquals("AGENT_PROVIDER_RESPONSE_INVALID",e.code);}}
 }
 @Test public void responseLimitAndSocketTimeoutFailClosed()throws Exception{
  Connection c=new Connection();c.payload=new byte[2*1024*1024+1];try{client(c).post("https://api.example.com",Collections.emptyMap(),body());fail();}catch(AgentProviderFailure e){assertEquals("AGENT_PROVIDER_RESPONSE_INVALID",e.code);}
  Connection timeout=new Connection(){public int getResponseCode()throws IOException{throw new SocketTimeoutException();}};
  try{client(timeout).post("https://api.example.com",Collections.emptyMap(),body());fail();}catch(AgentProviderFailure e){assertEquals("AGENT_PROVIDER_TIMEOUT",e.code);}
 }
 @Test public void overallDeadlineStopsAnEndlessTrickle()throws Exception{
  Connection c=new Connection(){public InputStream getInputStream(){return new InputStream(){public int read()throws IOException{try{Thread.sleep(10);}catch(InterruptedException e){throw new IOException();}return ' ';}public int read(byte[] b,int off,int len)throws IOException{b[off]=(byte)read();return 1;}};}};
  long start=System.nanoTime();try{new AgentHttp(20,100,60){protected HttpURLConnection open(String url){return c;}protected HttpURLConnection openGet(String url){return c;}protected java.util.concurrent.ScheduledFuture<?> schedule(Runnable work,int delay){return SCHEDULER.schedule(work,delay,TimeUnit.MILLISECONDS);}}.post("https://api.example.com",Collections.emptyMap(),body());fail();}catch(AgentProviderFailure e){assertEquals("AGENT_PROVIDER_TIMEOUT",e.code);}assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)<1000);assertTrue(c.disconnects>0);
 }
 @Test public void retryHeaderDatesAndExcessiveValuesAreBounded(){long now=System.currentTimeMillis();assertEquals(now+3000,AgentProviderFailure.retryAt("3",now,30));assertEquals(now+3600000,AgentProviderFailure.retryAt("99999999",now,30));assertEquals(now+30000,AgentProviderFailure.retryAt("not-a-date",now,30));assertTrue(AgentProviderFailure.retryAt(java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC).plusSeconds(20).format(java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME),now,30)>now+18000);}
 @Test public void validJsonUsesOneAttemptAndClosesConnection()throws Exception{Connection c=new Connection();assertTrue(client(c).post("https://api.example.com",Collections.emptyMap(),body()).path("ok").asBoolean());assertFalse(c.getInstanceFollowRedirects());assertEquals(1,c.disconnects);}
}
