package cloud.football.contracts;
import java.io.Serializable; import java.util.LinkedHashMap; import java.util.Map;
public final class ApiRequest implements Serializable {
 private static final long serialVersionUID=1L;
 public String method,path,body,sessionToken,requestId,expectedActorId;
 public Map<String,String> query=new LinkedHashMap<String,String>();
 public String parameter(String key){return query.get(key);}
}
