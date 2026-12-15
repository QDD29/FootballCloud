package cloud.football.service.club;

import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.persistence.catalog.*;
import cloud.football.persistence.club.*;
import cloud.football.persistence.game.*;
import cloud.football.persistence.identity.*;
import cloud.football.service.provenance.PublicationServiceBean;
import cloud.football.service.support.*;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import javax.ejb.*;

@Stateless @LocalBean
public class ClubServiceBean implements DomainEndpoint {
    @EJB ClubRepository clubs;
    @EJB IdentityRepository identities;
    @EJB CatalogRepository catalog;
    @EJB GameRepository games;
    @EJB PublicationServiceBean publication;

    @Override
    public ApiResponse handle(ApiRequest request, Actor actor) {
        Requests.authenticated(actor);
        boolean read="GET".equals(request.method);
        if (!read) Requests.method(request,"POST");
        String[] path=request.path.split("/",-1);
        if (path.length==3) {
            if (read) return Json.ok(request,clubs.clubs(actor.id));
            String name=limited(Json.body(request),"name",80);
            ClubOrganization club=new ClubOrganization();
            club.id="org-"+UUID.randomUUID();
            club.name=name;
            club.createdAt=System.currentTimeMillis();
            clubs.create(club);
            addMember(club.id,actor.id,"OWNER");
            return saved(request,actor,"CLUB_CREATE",club.id);
        }
        if (path.length>5 || !path[3].matches("org-[a-f0-9-]{36}")) throw missing();
        // Serialize writes for this club before checking membership, including revocation.
        ClubOrganization club=clubs.club(path[3],!read);
        if (club==null) throw missing();
        WorkspaceMember me=identities.member(club.id,actor.id);
        if (me==null || !me.active) throw missing();
        boolean owner="OWNER".equals(me.role);
        if (read && path.length==4) return detail(request,club,owner);
        if (read || path.length!=5) throw missing();
        if (!owner && !"recommendations".equals(path[4]))
            throw new DomainException("FORBIDDEN","仅俱乐部经理可操作");
        JsonNode body=Json.body(request);
        switch (path[4]) {
            case "members": return changeMember(request,actor,club.id,body);
            case "recommendations": return recommend(request,actor,club.id,body);
            case "review": return review(request,actor,club.id,body);
            default: throw missing();
        }
    }

    private ApiResponse detail(ApiRequest request,ClubOrganization club,boolean owner) {
        List<Object> members=new ArrayList<>(), entries=new ArrayList<>();
        for (Object[] row:clubs.members(club.id))
            members.add(Json.map("username",row[0],"role",row[1],"version",row[2]));
        for (Object[] row:clubs.recommendations(club.id)) {
            ClubRecommendation r=(ClubRecommendation)row[0];
            entries.add(Json.map("id",r.id,"playerId",r.playerId,"playerName",r.playerName,
                "releaseId",r.releaseId,"sourceType",r.sourceType,"reason",r.reason,"status",r.status,
                "recommender",row[1],"createdAt",r.createdAt));
        }
        return Json.ok(request,Json.map("club",club,"owner",owner,"members",members,"recommendations",entries));
    }

    private void addMember(String club,String user,String role) {
        WorkspaceMember m=new WorkspaceMember();
        m.workspaceId=club;
        m.userId=user;
        m.id=club+"|"+user;
        m.role=role;
        identities.save(m);
    }

    private ApiResponse changeMember(ApiRequest request,Actor actor,String club,JsonNode body) {
        if (!body.path("active").isBoolean()) throw new DomainException("INVALID_INPUT","请选择成员操作");
        boolean active=body.get("active").asBoolean();
        UserAccount user=identities.byName(limited(body,"username",80));
        if (user==null || (active && !user.active)) throw new DomainException("NOT_FOUND","找不到可用的注册账号");
        WorkspaceMember m=identities.member(club,user.id);
        if (m!=null && "OWNER".equals(m.role)) throw new DomainException("FORBIDDEN","经理不能移除自己或重复加入");
        if (active) {
            if (m==null) addMember(club,user.id,"MEMBER");
            else if (m.active) throw new DomainException("VERSION_CONFLICT","该用户已是俱乐部成员");
            else m.active=true;
        } else {
            if (m==null || !m.active || m.version!=Requests.version(body)) throw changed();
            m.active=false;
        }
        return saved(request,actor,active?"CLUB_ADD":"CLUB_REMOVE",club+"|"+user.id);
    }

    private ApiResponse recommend(ApiRequest request,Actor actor,String club,JsonNode body) {
        ClubRecommendation r=new ClubRecommendation();
        r.id=UUID.randomUUID().toString();
        r.clubId=club;
        r.reason=limited(body,"reason",500);
        r.sourceType=Requests.text(body,"sourceType");
        r.playerId=limited(body,"playerId",90);
        // Use the same published release as the profile. Never accept a client-supplied player name.
        publication.resolveProfileSources(request);
        r.releaseId=request.parameter("releaseId");
        if ("REAL".equals(r.sourceType)) {
            CatalogEntry player=catalog.entry(request.parameter("catalogPublicationId"),r.playerId,"PLAYER");
            if (player!=null) r.playerName=player.name;
        } else if ("GAME".equals(r.sourceType)) {
            GamePlayerSnapshot player=games.playerSnapshot(request.parameter("gameSnapshotId"),r.playerId);
            if (player!=null) r.playerName=gameName(player.rawJson);
        }
        if (r.playerName==null || r.playerName.trim().isEmpty()) throw new DomainException("NOT_FOUND","所选发布中没有此球员");
        r.createdAt=System.currentTimeMillis();
        r.recommenderId=actor.id;
        r.status="PENDING";
        clubs.recommend(r);
        return saved(request,actor,"CLUB_RECOMMEND",r.id);
    }

    private static String gameName(String rawJson) {
        try { return Json.MAPPER.readTree(rawJson).path("player_name").asText(null); }
        catch (java.io.IOException e) { throw new DomainException("DATASET_INVALID","球员资料读取失败"); }
    }

    private ApiResponse review(ApiRequest request,Actor actor,String club,JsonNode body) {
        String status=Requests.text(body,"status");
        if (!"ACCEPTED".equals(status) && !"REJECTED".equals(status))
            throw new DomainException("INVALID_INPUT","请选择审核结果");
        ClubRecommendation r=clubs.forReview(club,Requests.text(body,"id"));
        if (r==null) throw missing();
        if (!"PENDING".equals(r.status)) throw changed();
        r.status=status;
        r.reviewerId=actor.id;
        r.reviewedAt=System.currentTimeMillis();
        return saved(request,actor,"CLUB_"+status,r.id);
    }

    private ApiResponse saved(ApiRequest request,Actor actor,String action,String id) {
        identities.audit(actor.id,action,id,request.requestId);
        return Json.ok(request,Json.map("id",id));
    }
    private static String limited(JsonNode body,String key,int max) {
        String value=Requests.text(body,key);
        if (value.length()>max) throw new DomainException("INVALID_INPUT","输入内容过长");
        return value;
    }
    private static DomainException missing() { return new DomainException("NOT_FOUND","俱乐部或记录不可用"); }
    private static DomainException changed() { return new DomainException("VERSION_CONFLICT","记录已更新，请刷新后重试"); }
}
