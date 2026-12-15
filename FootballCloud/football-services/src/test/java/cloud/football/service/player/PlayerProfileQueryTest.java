package cloud.football.service.player;
import cloud.football.domain.DomainException;
import cloud.football.service.support.Json;
import java.util.*;
import java.math.BigDecimal;
import org.junit.Test;
import static org.junit.Assert.*;
public class PlayerProfileQueryTest {
 private Map<String,Object> row(String id,String name,Integer rating){return Json.map("id",id,"name",name,"fcAttributes",Json.map("overallrating",rating==null?null:BigDecimal.valueOf(rating)));}
 private PlayerProfileQuery.Query query(String... fields){Map<String,String> p=new HashMap<>();for(int i=0;i<fields.length;i+=2)p.put(fields[i],fields[i+1]);return PlayerProfileQuery.parse(p,new HashSet<>(Arrays.asList("goals")),new HashSet<>(Arrays.asList("overallrating","acceleration")));}
 @Test public void mergeOnlyUniqueConfirmedPairs(){
  Map<String,Object> real=row("r1","Same",null),game=row("g1","Same",80),other=row("g2","Same",90);
  Map<String,String> links=new HashMap<>();links.put("g1","r1");
  List<Map<String,Object>> rows=PlayerProfileQuery.merge(Arrays.asList(real),Arrays.asList(game,other),links);
  assertEquals(2,rows.size());assertEquals("r1",rows.get(0).get("id"));assertEquals("g1",rows.get(0).get("gamePlayerId"));assertEquals("LINKED",rows.get(0).get("source"));
  links.put("g2","r1");assertEquals(3,PlayerProfileQuery.merge(Arrays.asList(real),Arrays.asList(game,other),links).size());
  assertEquals(3,PlayerProfileQuery.merge(Arrays.asList(real),Arrays.asList(game,other),Collections.<String,String>emptyMap()).size());
 }
 @Test public void bothNamesFindTheSameConfirmedProfile(){
  List<Map<String,Object>> rows=PlayerProfileQuery.merge(Collections.singletonList(row("r","Sávio Moreira",null)),
      Collections.singletonList(row("g","Savinho",80)),Collections.singletonMap("g","r"));
  for(String name:Arrays.asList("Savio","Savinho"))
   assertEquals("r",PlayerProfileQuery.select(rows,query("keyword",name)).items.get(0).get("id"));
 }
 @Test public void sortBeforePaginationAndKeepNullLast(){
  List<Map<String,Object>> rows=Arrays.asList(row("g0","Z",0),row("g1","A",null),row("g3","B",100),row("g2","C",100));
  PlayerProfileQuery.Page desc=PlayerProfileQuery.select(rows,query("sortBy","fc.overallrating","sortDirection","desc","pageSize","1"));
  assertEquals("g2",desc.items.get(0).get("id"));assertEquals(4,desc.total);
  assertEquals("g0",PlayerProfileQuery.select(rows,query("sortBy","fc.overallrating","pageSize","1")).items.get(0).get("id"));
  for(String d:Arrays.asList("asc","desc"))assertEquals("g1",PlayerProfileQuery.select(rows,query("sortBy","fc.overallrating","sortDirection",d,"pageSize","1","page","4")).items.get(0).get("id"));
  assertTrue(PlayerProfileQuery.select(rows,query("page","99")).items.isEmpty());
 }
 @Test public void filtersAndIntersections(){
  List<Map<String,Object>> rows=PlayerProfileQuery.merge(Collections.<Map<String,Object>>emptyList(),Arrays.asList(row("g1","Alvaro Nunez",0),row("g2","Other",90)),Collections.<String,String>emptyMap());
  assertEquals(1,PlayerProfileQuery.select(rows,query("source","GAME","keyword","nunez alvaro","ranges","[{\"code\":\"overallrating\",\"min\":0,\"max\":0}]")).total);
 }
 @Test public void rejectUnknownSortAndInvalidRanges(){
  for(String[] p:new String[][]{{"sortBy","fc.preferredfoot"},{"sortDirection","sideways"},{"page","0"},{"pageSize","101"},{"teamId","t"},{"ranges","[{\"code\":\"overallrating\",\"min\":90},{\"code\":\"overallrating\",\"max\":80}]"}}){try{query(p);fail(Arrays.toString(p));}catch(DomainException expected){}}
 }
}
