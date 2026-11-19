// 用途：读取私有门户配置，通过 JNDI 定位远程业务服务。
package cloud.football.portal;
import cloud.football.contracts.*;import javax.naming.*;import java.nio.file.*;import java.io.*;import java.util.*;
/** Adapter boundary for the course's factory pattern. No teacher source was available. */
public final class CloudServiceFactory {
 private final Properties configuration=new Properties();private volatile FootballRemote remote;
 public CloudServiceFactory(){String path=System.getProperty("football.client.config");if(path==null)throw new IllegalStateException("Portal client configuration required");try(InputStream in=Files.newInputStream(Paths.get(path))){configuration.load(in);}catch(IOException e){throw new IllegalStateException("Cannot load portal client configuration",e);}}
 public synchronized FootballRemote service() throws NamingException {if(remote==null){Properties env=new Properties();env.put(Context.INITIAL_CONTEXT_FACTORY,"org.jboss.naming.remote.client.InitialContextFactory");env.put(Context.PROVIDER_URL,configuration.getProperty("provider.url","http-remoting://127.0.0.1:8080"));env.put(Context.SECURITY_PRINCIPAL,configuration.getProperty("username"));env.put(Context.SECURITY_CREDENTIALS,configuration.getProperty("password"));env.put("jboss.naming.client.ejb.context",true);env.put("jboss.naming.client.connect.options.org.xnio.Options.SASL_POLICY_NOANONYMOUS","true");env.put("jboss.naming.client.connect.options.org.xnio.Options.SASL_POLICY_NOPLAINTEXT","false");env.put("remote.connectionprovider.create.options.org.xnio.Options.SSL_ENABLED","false");remote=(FootballRemote)new InitialContext(env).lookup("football-paas/football-services/FootballFacade!cloud.football.contracts.FootballRemote");}return remote;}
 public void invalidate(){remote=null;}
 public String uploadDirectory(){return configuration.getProperty("uploads");}
 public List<Map<String,String>> navigation(boolean signedIn,boolean maintainer,boolean administrator){List<Map<String,String>> items=new ArrayList<Map<String,String>>();add(items,"real","英超赛事","REAL");add(items,"game","FC 26 能力中心","GAME");if(signedIn){add(items,"personal","我的空间","PERSONAL");add(items,"simulation","模拟转会","SIMULATION");}if(maintainer)add(items,"admin","数据管理","PLATFORM");if(administrator)add(items,"users","账号管理","PLATFORM");return items;}
 private void add(List<Map<String,String>> list,String id,String title,String context){Map<String,String> item=new LinkedHashMap<String,String>();item.put("id",id);item.put("title",title);item.put("context",context);list.add(item);}
}
