package cloud.football.portal;
import cloud.football.contracts.*;
import com.fasterxml.jackson.databind.*;
import javax.servlet.*;
import javax.servlet.http.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class RegistrationServletTest {
 static final ObjectMapper JSON=new ObjectMapper();
 static Object value(Class<?> type){if(type==boolean.class)return false;if(type==int.class)return 0;if(type==long.class)return 0L;return null;}
 static class Exchange {
  Map<String,Object> attributes=new HashMap<String,Object>();Map<String,String> headers=new HashMap<String,String>();
  boolean sessionExists;int status=200;StringWriter output=new StringWriter();String method="GET",body="{}",path="/registration";
  Map<String,String[]> parameters=Collections.emptyMap();
  int writerFailures;
  HttpSession session=(HttpSession)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{HttpSession.class},(p,m,a)->{
   if(m.getName().equals("getAttribute"))return attributes.get(a[0]);if(m.getName().equals("setAttribute")){attributes.put((String)a[0],a[1]);return null;}return value(m.getReturnType());
  });
  HttpServletRequest request(){return (HttpServletRequest)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{HttpServletRequest.class},(p,m,a)->{
   switch(m.getName()){
    case "getMethod":return method;case "getPathInfo":return path;case "getScheme":return "http";case "getServerName":return "localhost";case "getServerPort":return 8088;case "getRemoteAddr":return "127.0.0.1";
    case "getHeader":return headers.get(a[0]);case "getParameterMap":return parameters;
    case "getSession":if(a==null||a.length==0||(Boolean)a[0])sessionExists=true;return sessionExists?session:null;
    case "getInputStream":final ByteArrayInputStream bytes=new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8));return new ServletInputStream(){public int read(){return bytes.read();}public boolean isFinished(){return bytes.available()==0;}public boolean isReady(){return true;}public void setReadListener(ReadListener listener){}};
    default:return value(m.getReturnType());
   }
  });}
  HttpServletResponse response() {
   return (HttpServletResponse) Proxy.newProxyInstance(getClass().getClassLoader(),
       new Class<?>[]{HttpServletResponse.class}, (proxy, method, args) -> {
        if (method.getName().equals("getWriter")) {
         if (writerFailures > 0) {
          writerFailures--;
          throw new IOException("fixture");
         }
         return new PrintWriter(output);
        }
        if (method.getName().equals("setStatus")) status = (Integer) args[0];
        return value(method.getReturnType());
       });
  }
 }
 static void set(Object object,String field,Object value)throws Exception{Field f=object.getClass().getDeclaredField(field);f.setAccessible(true);f.set(object,value);}
 static ApiServlet servlet(final List<ApiRequest> calls)throws Exception{
  Path file=Files.createTempFile("football-registration-fixture-",".properties");String previous=System.getProperty("football.client.config");
  try{System.setProperty("football.client.config",file.toString());ICloud cloud=CloudServiceFactory.produce("football");set(cloud.connection(),"remote",(FootballRemote)r->{calls.add(r);return new ApiResponse(200,"{\"data\":{\"registered\":true},\"meta\":{}}");});ApiServlet servlet=new ApiServlet();servlet.initialize(cloud);return servlet;}
  finally{if(previous==null)System.clearProperty("football.client.config");else System.setProperty("football.client.config",previous);Files.delete(file);}
 }
 @Test public void anonymousBootstrapSuppliesCsrfAndSignupDoesNotLogIn()throws Exception{
  List<ApiRequest> calls=new ArrayList<ApiRequest>();ApiServlet servlet=servlet(calls);Exchange e=new Exchange();servlet.service(e.request(),e.response());
  String csrf=JSON.readTree(e.output.toString()).path("meta").path("csrfToken").asText();assertFalse(csrf.isEmpty());assertTrue(e.sessionExists);assertNull(e.attributes.get("token"));
  e.method="POST";e.headers.put("Origin","http://localhost:8088");e.headers.put("X-CSRF-Token",csrf);e.body="{\"username\":\"fixture-user\"}";e.output=new StringWriter();servlet.service(e.request(),e.response());
  assertEquals(200,e.status);assertEquals(2,calls.size());assertEquals(e.body,calls.get(1).body);assertNull(e.attributes.get("token"));assertEquals(csrf,e.attributes.get("csrf"));
 }
 @Test public void missingTokenOrForeignOriginNeverReachesTheBusinessService()throws Exception{
  List<ApiRequest> calls=new ArrayList<ApiRequest>();ApiServlet servlet=servlet(calls);Exchange e=new Exchange();e.method="POST";servlet.service(e.request(),e.response());assertEquals(403,e.status);assertTrue(calls.isEmpty());
  e.sessionExists=true;e.attributes.put("csrf","fixture-token");e.headers.put("X-CSRF-Token","fixture-token");e.headers.put("Origin","http://foreign.invalid");servlet.service(e.request(),e.response());assertEquals(403,e.status);assertTrue(calls.isEmpty());
 }

 @Test public void duplicateParametersAreRejectedBeforeBodyDecoding() throws Exception {
  List<ApiRequest> calls = new ArrayList<>();
  ApiServlet servlet = servlet(calls);
  Exchange exchange = new Exchange();
  exchange.path = "/players";
  exchange.parameters = Collections.singletonMap("page", new String[]{"1", "2"});

  servlet.service(exchange.request(), exchange.response());

  assertEquals(400, exchange.status);
  assertTrue(calls.isEmpty());
  assertEquals("重复查询参数", JSON.readTree(exchange.output.toString()).path("error").path("message").asText());

  exchange.output = new StringWriter();
  exchange.writerFailures = 1;
  servlet.service(exchange.request(), exchange.response());
  assertEquals(503, exchange.status);
  assertTrue(calls.isEmpty());
 }

 @Test public void comparisonAllowsAnonymousBodyUpToTheByteLimit() throws Exception {
  List<ApiRequest> calls = new ArrayList<>();
  ApiServlet servlet = servlet(calls);
  Exchange exchange = new Exchange();
  exchange.path = "/game/player-comparisons";
  exchange.method = "POST";
  char[] contents = new char[1048576 / 2];
  Arrays.fill(contents, 'é');
  exchange.body = new String(contents);

  servlet.service(exchange.request(), exchange.response());
  assertEquals(200, exchange.status);
  assertEquals(1, calls.size());
  assertEquals(exchange.body, calls.get(0).body);

  exchange.body += "x";
  exchange.output = new StringWriter();
  servlet.service(exchange.request(), exchange.response());
  assertEquals(400, exchange.status);
  assertEquals(1, calls.size());
  assertEquals("JSON请求超过1MB限制", JSON.readTree(exchange.output.toString()).path("error").path("message").asText());
 }
}
