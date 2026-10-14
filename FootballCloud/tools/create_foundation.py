from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
def write(path, text):
    p = ROOT / path
    p.parent.mkdir(parents=True, exist_ok=True)
    if p.exists():
        raise RuntimeError('Refusing to overwrite ' + str(p))
    p.write_text(text, encoding='utf-8')

modules = ['contracts','domain','ingestion','persistence','services','portal','paas','integration-tests']
write('pom.xml', '''<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
<modelVersion>4.0.0</modelVersion><groupId>cloud.football</groupId><artifactId>football-cloud</artifactId><version>1.0.0-SNAPSHOT</version><packaging>pom</packaging>
<properties><project.build.sourceEncoding>UTF-8</project.build.sourceEncoding><maven.compiler.source>1.8</maven.compiler.source><maven.compiler.target>1.8</maven.compiler.target><jackson.version>2.17.3</jackson.version></properties>
<modules>''' + ''.join('<module>football-'+m+'</module>' for m in modules) + '''</modules>
<dependencyManagement><dependencies>
<dependency><groupId>javax</groupId><artifactId>javaee-api</artifactId><version>7.0</version><scope>provided</scope></dependency>
<dependency><groupId>com.fasterxml.jackson.core</groupId><artifactId>jackson-databind</artifactId><version>${jackson.version}</version></dependency>
<dependency><groupId>junit</groupId><artifactId>junit</artifactId><version>4.13.2</version><scope>test</scope></dependency>
</dependencies></dependencyManagement>
<build><pluginManagement><plugins>
<plugin><groupId>org.apache.maven.plugins</groupId><artifactId>maven-compiler-plugin</artifactId><version>3.13.0</version></plugin>
<plugin><groupId>org.apache.maven.plugins</groupId><artifactId>maven-surefire-plugin</artifactId><version>3.5.2</version></plugin>
<plugin><groupId>org.apache.maven.plugins</groupId><artifactId>maven-war-plugin</artifactId><version>3.4.0</version><configuration><failOnMissingWebXml>false</failOnMissingWebXml></configuration></plugin>
<plugin><groupId>org.apache.maven.plugins</groupId><artifactId>maven-ear-plugin</artifactId><version>3.3.0</version></plugin>
<plugin><groupId>org.apache.maven.plugins</groupId><artifactId>maven-ejb-plugin</artifactId><version>3.2.1</version><configuration><ejbVersion>3.2</ejbVersion></configuration></plugin>
</plugins></pluginManagement></build></project>''')

def dependency(m, type=None):
    return '<dependency><groupId>cloud.football</groupId><artifactId>football-'+m+'</artifactId><version>${project.version}</version>'+('<type>'+type+'</type>' if type else '')+'</dependency>'
javaee='<dependency><groupId>javax</groupId><artifactId>javaee-api</artifactId></dependency>'
jackson='<dependency><groupId>com.fasterxml.jackson.core</groupId><artifactId>jackson-databind</artifactId></dependency>'
junit='<dependency><groupId>junit</groupId><artifactId>junit</artifactId></dependency>'
deps={'contracts':javaee,'domain':'','ingestion':dependency('domain')+jackson,'persistence':dependency('domain')+javaee,'services':''.join(dependency(m) for m in ['contracts','domain','ingestion','persistence'])+javaee+jackson,'portal':dependency('contracts')+javaee+jackson+'<dependency><groupId>org.wildfly</groupId><artifactId>wildfly-ejb-client-bom</artifactId><version>10.0.0.Final</version><type>pom</type></dependency>','paas':dependency('services','ejb')+''.join(dependency(m) for m in ['contracts','domain','ingestion','persistence'])+jackson,'integration-tests':dependency('contracts')+dependency('domain')+jackson}
for m in modules:
    packaging={'services':'ejb','portal':'war','paas':'ear'}.get(m,'jar')
    build=''
    if m=='paas': build='<build><finalName>football-paas</finalName><plugins><plugin><groupId>org.apache.maven.plugins</groupId><artifactId>maven-ear-plugin</artifactId><configuration><version>7</version><defaultLibBundleDir>lib</defaultLibBundleDir><modules><ejbModule><groupId>cloud.football</groupId><artifactId>football-services</artifactId><bundleFileName>football-services.jar</bundleFileName></ejbModule></modules></configuration></plugin></plugins></build>'
    if m=='portal': build='<build><finalName>football-portal</finalName></build>'
    write('football-'+m+'/pom.xml','<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion><parent><groupId>cloud.football</groupId><artifactId>football-cloud</artifactId><version>1.0.0-SNAPSHOT</version></parent><artifactId>football-'+m+'</artifactId><packaging>'+packaging+'</packaging><dependencies>'+deps[m]+junit+'</dependencies>'+build+'</project>')

write('football-contracts/src/main/java/cloud/football/contracts/ApiRequest.java','''package cloud.football.contracts;
import java.io.Serializable; import java.util.LinkedHashMap; import java.util.Map;
public final class ApiRequest implements Serializable {
 private static final long serialVersionUID=1L;
 public String method,path,body,sessionToken,requestId;
 public Map<String,String> query=new LinkedHashMap<String,String>();
 public String parameter(String key){return query.get(key);}
}
''')
write('football-contracts/src/main/java/cloud/football/contracts/ApiResponse.java','''package cloud.football.contracts;
import java.io.Serializable;
public final class ApiResponse implements Serializable {
 private static final long serialVersionUID=1L;
 public int status; public String json;
 public ApiResponse(){} public ApiResponse(int status,String json){this.status=status;this.json=json;}
}
''')
write('football-contracts/src/main/java/cloud/football/contracts/FootballRemote.java','''package cloud.football.contracts;
import javax.ejb.Remote;
@Remote public interface FootballRemote { ApiResponse execute(ApiRequest request); }
''')
write('football-contracts/src/main/java/cloud/football/contracts/Actor.java','''package cloud.football.contracts;
import java.io.Serializable;
public final class Actor implements Serializable {
 private static final long serialVersionUID=1L;
 public final String id,username,role; public final boolean mustChangePassword;
 public Actor(String id,String username,String role,boolean mustChangePassword){this.id=id;this.username=username;this.role=role;this.mustChangePassword=mustChangePassword;}
 public boolean admin(){return "ADMIN".equals(role);} public boolean maintainer(){return admin()||"MAINTAINER".equals(role);}
}
''')
write('football-domain/src/main/java/cloud/football/domain/DomainException.java','''package cloud.football.domain;
public class DomainException extends RuntimeException {
 private static final long serialVersionUID=1L; public final String code;
 public DomainException(String code,String message){super(message);this.code=code;}
}
''')
write('football-services/src/main/java/cloud/football/service/support/DomainEndpoint.java','''package cloud.football.service.support;
import cloud.football.contracts.*;
public interface DomainEndpoint { ApiResponse handle(ApiRequest request, Actor actor); }
''')
write('football-services/src/main/java/cloud/football/service/support/Json.java','''package cloud.football.service.support;
import cloud.football.contracts.*; import cloud.football.domain.DomainException;
import com.fasterxml.jackson.databind.*; import java.util.*;
public final class Json {
 public static final ObjectMapper MAPPER=new ObjectMapper();
 private Json(){}
 public static Map<String,Object> map(Object... pairs){Map<String,Object> m=new LinkedHashMap<String,Object>();for(int i=0;i<pairs.length;i+=2)m.put((String)pairs[i],pairs[i+1]);return m;}
 public static JsonNode body(ApiRequest r){try{return MAPPER.readTree(r.body==null||r.body.trim().isEmpty()?"{}":r.body);}catch(Exception e){throw new DomainException("INVALID_INPUT","JSON格式无效");}}
 public static String stringify(Object o){try{return MAPPER.writeValueAsString(o);}catch(Exception e){throw new IllegalStateException("JSON serialization failed",e);}}
 public static ApiResponse ok(ApiRequest r,Object data){return ok(r,data,Collections.<String,Object>emptyMap(),Collections.emptyList());}
 public static ApiResponse ok(ApiRequest r,Object data,Map<String,Object> meta,List<?> warnings){Map<String,Object> md=new LinkedHashMap<String,Object>(meta);md.put("requestId",r.requestId);return new ApiResponse(200,stringify(map("data",data,"meta",md,"warnings",warnings)));}
 public static ApiResponse error(ApiRequest r,int status,String code,String msg){return new ApiResponse(status,stringify(map("error",map("code",code,"message",msg),"meta",map("requestId",r.requestId))));}
}
''')
write('football-services/src/main/java/cloud/football/service/support/Requests.java','''package cloud.football.service.support;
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
''')
print('Created Maven modules and contract v1')
