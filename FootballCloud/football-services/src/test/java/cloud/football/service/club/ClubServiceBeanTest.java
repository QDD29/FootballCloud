package cloud.football.service.club;

import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.persistence.catalog.*;
import cloud.football.persistence.club.*;
import cloud.football.persistence.identity.*;
import cloud.football.service.identity.IdentityServiceBean;
import cloud.football.service.provenance.PublicationServiceBean;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import org.junit.*;
import static org.junit.Assert.*;

public class ClubServiceBeanTest {
    private final ClubServiceBean api=new ClubServiceBean();
    private final Map<String,ClubOrganization> orgs=new HashMap<>();
    private final Map<String,WorkspaceMember> members=new HashMap<>();
    private final Map<String,ClubRecommendation> entries=new HashMap<>();
    private String a,b;

    @Before public void setup() throws Exception {
        api.clubs=new ClubRepository() {
            public void create(ClubOrganization c){orgs.put(c.id,c);}
            public ClubOrganization club(String id,boolean write){return orgs.get(id);}
            public void recommend(ClubRecommendation r){entries.put(r.id,r);}
            public List<Object[]> members(String id){return Collections.emptyList();}
            public List<Object[]> recommendations(String id){
                List<Object[]> rows=new ArrayList<>();
                for(ClubRecommendation r:entries.values()) if(id.equals(r.clubId)) rows.add(new Object[]{r,r.recommenderId});
                return rows;
            }
            public ClubRecommendation forReview(String club,String id){
                ClubRecommendation r=entries.get(id);
                return r!=null && club.equals(r.clubId)?r:null;
            }
        };
        api.identities=new IdentityRepository(){
            public UserAccount byName(String name){UserAccount u=new UserAccount();u.id=u.username=name;return u;}
            public WorkspaceMember member(String ws,String user){return members.get(ws+"|"+user);}
            public void save(WorkspaceMember m){members.put(m.id,m);}
            public void audit(String a,String op,String obj,String req){}
        };
        api.publication=new PublicationServiceBean(){
            public Map<String,Object> resolveProfileSources(ApiRequest req){
                req.query.put("releaseId","release1");
                return Collections.emptyMap();
            }
        };
        api.catalog=new CatalogRepository(){
            public CatalogEntry entry(String ver,String id,String kind){
                CatalogEntry p=new CatalogEntry();p.name="Player";return "p1".equals(id)?p:null;
            }
        };
        a="/"+call("alice","","name","A").get("id").asText();
        b="/"+call("bob","","name","B").get("id").asText();
        call("alice",a+"/members","username","scout","active",true);
        call("bob",b+"/members","username","scout","active",true);
    }

    private JsonNode call(String user,String path,Object... kv) throws Exception {
        ApiRequest req=new ApiRequest();req.path="/me/clubs"+path;
        req.method=kv.length==0?"GET":"POST";req.body=Json.stringify(Json.map(kv));
        return Json.MAPPER.readTree(api.handle(req,new Actor(user,user,"USER",false)).json).get("data");
    }
    private void denied(String code,String user,String path,Object... kv) throws Exception {
        try{call(user,path,kv);fail("Unexpected access to "+path);}
        catch(DomainException e){assertEquals(code,e.code);}
    }
    @Test public void twoClubsOneScout() throws Exception {
        String id=call("scout",a+"/recommendations","playerId","p1","sourceType","REAL","reason","Speed","playerName","fake").get("id").asText();
        assertEquals("Player",entries.get(id).playerName);
        assertEquals(1,call("alice",a).get("recommendations").size());
        assertEquals(0,call("scout",b).get("recommendations").size());
        denied("NOT_FOUND","bob",a);
        denied("NOT_FOUND","bob",b+"/review","id",id,"status","ACCEPTED");
        denied("FORBIDDEN","scout",a+"/review","id",id,"status","ACCEPTED");
        denied("FORBIDDEN","scout",a+"/members","username","bob","active",true);
        denied("INVALID_INPUT","alice",a+"/review","id",id,"status","OTHER");
        call("alice",a+"/review","id",id,"status","ACCEPTED");
        assertEquals("alice",entries.get(id).reviewerId);
        denied("VERSION_CONFLICT","alice",a+"/review","id",id,"status","REJECTED");
        assertEquals("ACCEPTED",entries.get(id).status);
    }
    @Test public void revocationIsLocalAndOwnerProtected() throws Exception {
        denied("FORBIDDEN","alice",a+"/members","username","alice","active",false,"expectedVersion",0);
        call("alice",a+"/members","username","scout","active",false,"expectedVersion",0);
        denied("NOT_FOUND","scout",a);
        denied("NOT_FOUND","scout",a+"/recommendations","playerId","p1","sourceType","REAL","reason","Speed");
        assertFalse(call("scout",b).get("owner").asBoolean());
        call("alice",a+"/members","username","scout","active",true);
        assertFalse(call("scout",a).get("owner").asBoolean());
        denied("NOT_FOUND","scout",a+"/recommendations","playerId","unknown","sourceType","REAL","reason","Speed");
    }
    @Test public void clubDoesNotGrantPersonalAccess() throws Exception {
        IdentityServiceBean identity=new IdentityServiceBean();
        java.lang.reflect.Field f=IdentityServiceBean.class.getDeclaredField("repo");
        f.setAccessible(true);f.set(identity,api.identities);
        try{identity.requireWorkspace(new Actor("alice","alice","USER",false),a.substring(1));fail();}
        catch(DomainException e){assertEquals("FORBIDDEN",e.code);}
    }
}
