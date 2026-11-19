package cloud.football.service.agent;
import cloud.football.service.support.Json;
import cloud.football.persistence.agent.AgentSettings;
import cloud.football.domain.DomainException;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class AgentModelCatalogTest {
 private JsonNode json(String s)throws Exception{return Json.MAPPER.readTree(s);}
 @Test public void preservesIdsAndFiltersGeminiGenerationCapability()throws Exception{
  assertEquals("vendor/model:1",AgentModelCatalog.items("COMPATIBLE",json("{\"data\":[{\"id\":\"vendor/model:1\"},{\"id\":\"bad id\"}]}")).get(0).get("id"));
  assertEquals(1,AgentModelCatalog.items("COMPATIBLE",json("{\"data\":[{\"id\":\"vendor/model:1\"},{\"id\":\"bad id\"}]}")).size());
  assertEquals("gemini-fixture",AgentModelCatalog.items("GEMINI",json("{\"models\":[{\"name\":\"models/gemini-fixture\",\"supportedGenerationMethods\":[\"generateContent\"]},{\"name\":\"models/embedding\",\"supportedGenerationMethods\":[\"embedContent\"]}]}")).get(0).get("id"));
 }
 @Test public void invalidCatalogIsNotReportedAsEmptySuccess()throws Exception{try{AgentModelCatalog.items("OPENAI",json("{\"error\":{}}"));fail();}catch(DomainException e){assertEquals("AGENT_MODELS_INVALID",e.code);}}
 @Test public void paginatesOnlySelectedOriginAndDeduplicatesWithoutExposingKey()throws Exception{
  java.nio.file.Path dir=java.nio.file.Files.createTempDirectory("catalog-key-");String previous=System.getProperty("football.agent.keyFile");System.setProperty("football.agent.keyFile",dir.resolve("master.key").toString());
  try{AgentSettings s=new AgentSettings();s.ownerId="fixture";s.provider="ANTHROPIC";s.baseUrl="https://api.anthropic.com/v1";s.encryptedKey=AgentSecrets.encrypt("fixture-private-key",AgentProviders.scope(s));List<String> urls=new ArrayList<>();
   AgentHttp fake=new AgentHttp(){public JsonNode get(String url,Map<String,String> headers){urls.add(url);assertEquals("fixture-private-key",headers.get("x-api-key"));return Json.MAPPER.valueToTree(urls.size()==1?Json.map("data",Arrays.asList(Json.map("id","a")),"has_more",true,"last_id","a"):Json.map("data",Arrays.asList(Json.map("id","a"),Json.map("id","b")),"has_more",false));}};
   Map<?,?> result=(Map<?,?>)AgentModelCatalog.load(s,fake);assertEquals(2,((List<?>)result.get("items")).size());assertEquals(false,result.get("partial"));assertEquals("https://api.anthropic.com/v1/models?after_id=a",urls.get(1));assertFalse(result.toString().contains("fixture-private-key"));
  }finally{if(previous==null)System.clearProperty("football.agent.keyFile");else System.setProperty("football.agent.keyFile",previous);java.nio.file.Files.deleteIfExists(dir.resolve("master.key"));java.nio.file.Files.deleteIfExists(dir);}
 }
}
