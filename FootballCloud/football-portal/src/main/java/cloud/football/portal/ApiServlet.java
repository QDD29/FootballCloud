// 用途：接收浏览器请求，校验会话和 CSRF 后调用远程 EJB。
package cloud.football.portal;
import cloud.football.contracts.*;import com.fasterxml.jackson.databind.*;import com.fasterxml.jackson.databind.node.*;
import javax.servlet.*;import javax.servlet.annotation.*;import javax.servlet.http.*;import java.io.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.security.MessageDigest;import java.util.*;import java.util.logging.*;
@WebServlet(urlPatterns="/api/v1/*",loadOnStartup=1) @MultipartConfig(maxFileSize=83886080,maxRequestSize=85000000,fileSizeThreshold=1048576)
public class ApiServlet extends HttpServlet {
 private final ObjectMapper json=new ObjectMapper();
 private FootballServiceConnection connection;
 private ServicePortalDirector portal;
 private UserProfileServiceFacade profiles;
 @Override public void init(){initialize(CloudServiceFactory.forApplication(getServletContext()));}
 void initialize(ICloud cloud){
  connection=cloud.connection();
  connection.configure();
  portal=cloud.portal();
  profiles=new UserProfileServiceFacade(connection);
 }
 @Override protected void service(HttpServletRequest http,HttpServletResponse out)throws IOException{out.setContentType("application/json;charset=UTF-8");out.setHeader("Cache-Control","no-store");out.setHeader("X-Content-Type-Options","nosniff");String requestId=UUID.randomUUID().toString();out.setHeader("X-Request-ID",requestId);String path=http.getPathInfo();if(path==null)path="/";try{HttpSession session=http.getSession(false);boolean write=!http.getMethod().equals("GET")&&!http.getMethod().equals("HEAD");boolean login=path.equals("/session")&&http.getMethod().equals("POST");boolean comparison=path.equals("/game/player-comparisons")&&http.getMethod().equals("POST");
  String origin=http.getHeader("Origin");if(write&&origin!=null&&!origin.equals(http.getScheme()+"://"+http.getServerName()+(http.getServerPort()==80||http.getServerPort()==443?"":":"+http.getServerPort()))){error(out,403,"FORBIDDEN","请求来源不匹配",requestId);return;}
  if(write&&!login&&!comparison&&(session==null||session.getAttribute("csrf")==null||!MessageDigest.isEqual(String.valueOf(session.getAttribute("csrf")).getBytes(StandardCharsets.UTF_8),String.valueOf(http.getHeader("X-CSRF-Token")).getBytes(StandardCharsets.UTF_8)))){error(out,403,"CSRF_MISMATCH","CSRF校验失败，请刷新后重试",requestId);return;}
  if(path.equals("/registration")&&http.getMethod().equals("POST")&&!profiles.allowRegistration(http.getRemoteAddr(),System.currentTimeMillis())){out.setHeader("Retry-After","60");error(out,429,"RATE_LIMITED","注册尝试过于频繁，请一分钟后重试",requestId);return;}
  ApiRequest r=new ApiRequest();r.method=http.getMethod();r.path=path;r.requestId=requestId;r.expectedActorId=http.getHeader("X-Actor-Id");if(session!=null)r.sessionToken=(String)session.getAttribute("token");for(Map.Entry<String,String[]> e:http.getParameterMap().entrySet()){if(e.getValue().length!=1){error(out,400,"INVALID_INPUT","重复查询参数",requestId);return;}r.query.put(e.getKey(),e.getValue()[0]);}
  if(path.equals("/admin/artifacts")&&http.getContentType()!=null&&http.getContentType().startsWith("multipart/form-data")){ApiResponse auth=profiles.readProfile(r);JsonNode data=json.readTree(auth.json).path("data");if(auth.status!=200||!(data.path("role").asText().equals("ADMIN")||data.path("role").asText().equals("MAINTAINER"))){error(out,403,"FORBIDDEN","需要数据维护权限",requestId);return;}Part file=http.getPart("file");if(file==null||file.getSize()==0)throw new IllegalArgumentException("请选择ZIP文件");String upload=UUID.randomUUID().toString();Path target=Paths.get(connection.uploadDirectory()).resolve(upload+".zip");try(InputStream in=file.getInputStream()){Files.copy(in,target);}ObjectNode b=json.createObjectNode();b.put("uploadId",upload);b.put("type",http.getParameter("type"));r.body=b.toString();}
  else{try(InputStream in=http.getInputStream();ByteArrayOutputStream buffer=new ByteArrayOutputStream()){byte[] bytes=new byte[8192];int count;while((count=in.read(bytes))!=-1){if(buffer.size()+count>1048576)throw new IllegalArgumentException("JSON请求超过1MB限制");buffer.write(bytes,0,count);}r.body=new String(buffer.toByteArray(),StandardCharsets.UTF_8);}}
  if(path.equals("/navigation")){
   ApiResponse info=profiles.readProfile(r);
   String role=json.readTree(info.json).path("data").path("role").asText();
   ObjectNode envelope=json.createObjectNode();
   envelope.set("data",json.valueToTree(portal.navigation(info.status==200,role)));
   out.getWriter().write(envelope.toString());return;
  }
  ApiResponse response=profiles.handles(path)?profiles.execute(r):connection.execute(r);
  JsonNode envelope=json.readTree(response.json);
  profiles.updateSession(http,session,path,r,response,envelope);
  out.setStatus(response.status);out.getWriter().write(envelope.toString());Logger.getLogger(getClass().getName()).info("requestId="+requestId+" method="+r.method+" path="+path+" status="+response.status);
 }catch(IllegalArgumentException e){error(out,400,"INVALID_INPUT",e.getMessage(),requestId);}catch(Exception e){connection.invalidate();Logger.getLogger(getClass().getName()).log(Level.SEVERE,"requestId="+requestId+" remote failure",e);error(out,503,"SERVICE_UNAVAILABLE","业务服务暂不可用，请稍后重试",requestId);}}
 private void error(HttpServletResponse response,int status,String code,String message,String request)throws IOException{response.setStatus(status);ObjectNode root=json.createObjectNode();root.putObject("error").put("code",code).put("message",message);root.putObject("meta").put("requestId",request);response.getWriter().write(root.toString());}
}
