package cloud.football.service.agent;

import cloud.football.domain.DomainException;
import cloud.football.persistence.agent.AgentSettings;
import cloud.football.domain.identity.Passwords;
import cloud.football.service.support.Json;
import java.net.*;
import java.util.*;

public final class AgentProviders {
 private AgentProviders(){}
 public static final Map<String,String> BASES;
 static {Map<String,String> b=new LinkedHashMap<String,String>();b.put("DEEPSEEK","https://api.deepseek.com");b.put("OPENAI","https://api.openai.com/v1");b.put("OPENAI_CHAT","https://api.openai.com/v1");b.put("ANTHROPIC","https://api.anthropic.com/v1");b.put("GEMINI","https://generativelanguage.googleapis.com/v1beta");b.put("COMPATIBLE","");BASES=Collections.unmodifiableMap(b);}
 public static List<Object> catalog(){List<Object> out=new ArrayList<Object>();String[] labels={"DeepSeek","OpenAI Responses","OpenAI Chat Completions","Anthropic Claude","Google Gemini","自定义 OpenAI 兼容接口"};int i=0;for(Map.Entry<String,String> e:BASES.entrySet())out.add(Json.map("id",e.getKey(),"name",labels[i++],"baseUrl",e.getValue(),"suggestedModel","DEEPSEEK".equals(e.getKey())?"deepseek-flash":"","webSearch","DEEPSEEK".equals(e.getKey()),"customUrl","COMPATIBLE".equals(e.getKey())));return out;}
 public static String base(String provider,String supplied){
  if(!BASES.containsKey(provider))throw new DomainException("INVALID_INPUT","不支持的模型接口类型");
  String base="COMPATIBLE".equals(provider)?supplied:BASES.get(provider);
  if(base==null||base.trim().isEmpty())throw new DomainException("INVALID_INPUT","自定义服务需要填写 API 地址");
  base=base.trim().replaceAll("/+$","");validateUrl(base,false);return base;
 }
 public static void validateUrl(String text,boolean resolve){
  try{URI u=new URI(text);String host=u.getHost();
   if(!"https".equalsIgnoreCase(u.getScheme())||host==null||u.getUserInfo()!=null||u.getRawQuery()!=null||u.getFragment()!=null||u.getPort()!=-1&&u.getPort()!=443)throw new IllegalArgumentException();
   String h=host.toLowerCase(Locale.ROOT);
   if(h.equals("localhost")||h.endsWith(".localhost")||h.endsWith(".local")||h.endsWith(".internal")||!h.contains(".")||h.matches("[0-9.]+")||h.contains(":"))throw new IllegalArgumentException();
   if(resolve)for(InetAddress address:InetAddress.getAllByName(host))if(address.isAnyLocalAddress()||address.isLoopbackAddress()||address.isLinkLocalAddress()||address.isSiteLocalAddress()||address.isMulticastAddress()||(address.getAddress().length==16&&(address.getAddress()[0]&0xfe)==0xfc))throw new IllegalArgumentException();
  }catch(Exception e){throw new DomainException("INVALID_INPUT","API 地址须为公开 HTTPS 域名，且不能包含凭据、查询参数或非标准端口");}
 }
 public static String scope(AgentSettings s){return s.ownerId+"|"+s.provider+"|"+s.baseUrl;}
 public static String fingerprint(AgentSettings s){return Passwords.digest(s.provider+"|"+s.modelName+"|"+s.baseUrl+"|"+s.version);}
}
