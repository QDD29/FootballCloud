package cloud.football.service.provenance;
import cloud.football.ingestion.real.FplSnapshot;
import com.fasterxml.jackson.databind.*;import com.fasterxml.jackson.databind.node.*;
import java.net.*;import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;
import javax.ejb.*;
/** Fixed official origin, bounded bodies, timeouts and no redirects. Never called inside a DB transaction. */
@Stateless @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED) public class FplClient {
 public JsonNode get(String path)throws IOException{
  if(!path.matches("(bootstrap-static/|fixtures/|element-summary/[0-9]+/)"))throw new IOException("Invalid source path");
  IOException last=null;for(int attempt=0;attempt<3;attempt++){
   HttpURLConnection c=(HttpURLConnection)new URL("https://fantasy.premierleague.com/api/"+path).openConnection();
   c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(20000);c.setRequestProperty("Accept","application/json");c.setRequestProperty("User-Agent","FootballCloud-Academic/1.0");
   try{int code=c.getResponseCode();if(code!=200){if(code>=400&&code<500&&code!=429)throw new FileNotFoundException("FPL HTTP "+code);throw new IOException("FPL HTTP "+code);}
    try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>8*1024*1024)throw new IOException("FPL response too large");out.write(buffer,0,n);}return FplSnapshot.JSON.readTree(new String(out.toByteArray(),StandardCharsets.UTF_8));}
   }catch(FileNotFoundException e){throw e;}catch(IOException e){last=e;}finally{c.disconnect();}
   pause(1000L*(attempt+1));
  }throw last;
 }
 public ObjectNode download(Progress progress)throws IOException{
  JsonNode bootstrap=get("bootstrap-static/"),fixtures=get("fixtures/");Map<Integer,JsonNode> histories=new LinkedHashMap<Integer,JsonNode>();
  int done=0,total=bootstrap.path("elements").size();if(total<1||total>3000)throw new IOException("FPL player list invalid");
  for(JsonNode player:bootstrap.path("elements")){pause(200);int id=player.path("id").asInt();histories.put(id,get("element-summary/"+id+"/"));if(++done%10==0||done==total)progress.update(done,total);}
  // Refuse a season rollover or roster mutation during the fetch; match updates are captured on the next run.
  JsonNode latest=get("bootstrap-static/");List<Integer> before=new ArrayList<Integer>(),after=new ArrayList<Integer>();
  for(JsonNode p:bootstrap.path("elements"))before.add(p.path("code").asInt());for(JsonNode p:latest.path("elements"))after.add(p.path("code").asInt());
  if(!before.equals(after)||!bootstrap.path("events").path(0).path("deadline_time").equals(latest.path("events").path(0).path("deadline_time")))throw new IOException("FPL roster changed during sync; retry next run");
  return FplSnapshot.assemble(bootstrap,fixtures,histories);
 }
 private static void pause(long millis)throws IOException{try{Thread.sleep(millis);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("Sync interrupted",e);}}
 public interface Progress{void update(int done,int total);}
}
