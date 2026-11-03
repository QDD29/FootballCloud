package cloud.football.persistence.catalog;

import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.TypedQuery;

@Stateless
public class CatalogRepository {
    @PersistenceContext(unitName="FootballPU") private EntityManager em;
    public void add(CatalogEntry value) { em.persist(value); }
    public void add(CatalogMembership value) { em.persist(value); }
    public void add(CatalogSource value) { em.persist(value); }
    public void flushClear() { em.flush(); em.clear(); }
    public long count(String publicationId) {
        return em.createQuery("select count(e) from CatalogEntry e where e.publicationId=:p",Long.class).setParameter("p",publicationId).getSingleResult();
    }
    public List<CatalogEntry> entries(String publicationId,String kind,String parentId,String keyword,int offset,int limit) {
        String jpql="select e from CatalogEntry e where e.publicationId=:p and e.kind=:k";
        if(parentId!=null)jpql+=" and e.parentId=:parent";
        if(keyword!=null)jpql+=" and lower(e.name) like :term";
        TypedQuery<CatalogEntry> q=em.createQuery(jpql+" order by e.name,e.publicId",CatalogEntry.class)
            .setParameter("p",publicationId).setParameter("k",kind);
        if(parentId!=null)q.setParameter("parent",parentId);
        if(keyword!=null)q.setParameter("term","%"+keyword.toLowerCase()+"%");
        return q.setFirstResult(offset).setMaxResults(limit).getResultList();
    }
    public long countEntries(String publicationId,String kind,String parentId,String keyword) {
        String jpql="select count(e) from CatalogEntry e where e.publicationId=:p and e.kind=:k";
        if(parentId!=null)jpql+=" and e.parentId=:parent";
        if(keyword!=null)jpql+=" and lower(e.name) like :term";
        TypedQuery<Long> q=em.createQuery(jpql,Long.class).setParameter("p",publicationId).setParameter("k",kind);
        if(parentId!=null)q.setParameter("parent",parentId);
        if(keyword!=null)q.setParameter("term","%"+keyword.toLowerCase()+"%");
        return q.getSingleResult();
    }
    public CatalogEntry entry(String publicationId,String publicId,String kind) {
        List<CatalogEntry> rows=em.createQuery("select e from CatalogEntry e where e.publicationId=:p and e.publicId=:id and e.kind=:k",CatalogEntry.class)
            .setParameter("p",publicationId).setParameter("id",publicId).setParameter("k",kind).setMaxResults(1).getResultList();
        return rows.isEmpty()?null:rows.get(0);
    }
    public List<CatalogMembership> membershipsByTeam(String publicationId,String teamId,String seasonId,String associationType,int offset,int limit) {
        String jpql="select m from CatalogMembership m where m.publicationId=:p and m.teamId=:team";
        if(seasonId!=null)jpql+=" and m.seasonId=:season";
        if(associationType!=null)jpql+=" and m.associationType=:type";
        TypedQuery<CatalogMembership> q=em.createQuery(jpql+" order by m.playerId",CatalogMembership.class)
            .setParameter("p",publicationId).setParameter("team",teamId);
        if(seasonId!=null)q.setParameter("season",seasonId);
        if(associationType!=null)q.setParameter("type",associationType);
        return q.setFirstResult(offset).setMaxResults(limit).getResultList();
    }
    public long countMembershipsByTeam(String publicationId,String teamId,String seasonId,String associationType) {
        String jpql="select count(m) from CatalogMembership m where m.publicationId=:p and m.teamId=:team";
        if(seasonId!=null)jpql+=" and m.seasonId=:season";
        if(associationType!=null)jpql+=" and m.associationType=:type";
        TypedQuery<Long> q=em.createQuery(jpql,Long.class).setParameter("p",publicationId).setParameter("team",teamId);
        if(seasonId!=null)q.setParameter("season",seasonId);
        if(associationType!=null)q.setParameter("type",associationType);
        return q.getSingleResult();
    }
    public List<CatalogMembership> membershipsByPlayer(String publicationId,String playerId) {
        return em.createQuery("select m from CatalogMembership m where m.publicationId=:p and m.playerId=:id",CatalogMembership.class)
            .setParameter("p",publicationId).setParameter("id",playerId).getResultList();
    }
    public List<CatalogMembership> allMemberships(String publicationId) {
        return em.createQuery("select m from CatalogMembership m where m.publicationId=:p",CatalogMembership.class)
            .setParameter("p",publicationId).getResultList();
    }
    public List<CatalogEntry> players(String publicationId,String keyword,String teamId,String seasonId,String competitionId,String position,int offset,int limit) {
        List<String> aliasIds=PlayerSearchAliases.matchingIds(keyword);
        String jpql="select e from CatalogEntry e where e.publicationId=:p and e.kind='PLAYER'";
        if(keyword!=null)jpql+=aliasIds.isEmpty()?" and lower(e.name) like :term":" and (lower(e.name) like :term or e.publicId in :aliasIds)";
        if(position!=null)jpql+=" and e.position=:position";
        if(teamId!=null||seasonId!=null||competitionId!=null) {
            jpql+=" and exists (select m.id from CatalogMembership m where m.publicationId=e.publicationId and m.playerId=e.publicId";
            if(teamId!=null)jpql+=" and m.teamId=:team";
            if(seasonId!=null)jpql+=" and m.seasonId=:season";
            if(competitionId!=null)jpql+=" and exists (select s.id from CatalogEntry s where s.publicationId=e.publicationId and s.publicId=m.seasonId and s.kind='SEASON' and s.parentId=:competition)";
            jpql+=")";
        }
        TypedQuery<CatalogEntry> q=em.createQuery(jpql+" order by e.name,e.publicId",CatalogEntry.class).setParameter("p",publicationId);
        if(keyword!=null)q.setParameter("term","%"+keyword.toLowerCase()+"%");
        if(!aliasIds.isEmpty())q.setParameter("aliasIds",aliasIds);
        if(position!=null)q.setParameter("position",position);
        if(teamId!=null)q.setParameter("team",teamId);
        if(seasonId!=null)q.setParameter("season",seasonId);
        if(competitionId!=null)q.setParameter("competition",competitionId);
        return q.setFirstResult(offset).setMaxResults(limit).getResultList();
    }
    public long countPlayers(String publicationId,String keyword,String teamId,String seasonId,String competitionId,String position) {
        List<String> aliasIds=PlayerSearchAliases.matchingIds(keyword);
        String jpql="select count(e) from CatalogEntry e where e.publicationId=:p and e.kind='PLAYER'";
        if(keyword!=null)jpql+=aliasIds.isEmpty()?" and lower(e.name) like :term":" and (lower(e.name) like :term or e.publicId in :aliasIds)";
        if(position!=null)jpql+=" and e.position=:position";
        if(teamId!=null||seasonId!=null||competitionId!=null) {
            jpql+=" and exists (select m.id from CatalogMembership m where m.publicationId=e.publicationId and m.playerId=e.publicId";
            if(teamId!=null)jpql+=" and m.teamId=:team";
            if(seasonId!=null)jpql+=" and m.seasonId=:season";
            if(competitionId!=null)jpql+=" and exists (select s.id from CatalogEntry s where s.publicationId=e.publicationId and s.publicId=m.seasonId and s.kind='SEASON' and s.parentId=:competition)";
            jpql+=")";
        }
        TypedQuery<Long> q=em.createQuery(jpql,Long.class).setParameter("p",publicationId);
        if(keyword!=null)q.setParameter("term","%"+keyword.toLowerCase()+"%");
        if(!aliasIds.isEmpty())q.setParameter("aliasIds",aliasIds);
        if(position!=null)q.setParameter("position",position);
        if(teamId!=null)q.setParameter("team",teamId);
        if(seasonId!=null)q.setParameter("season",seasonId);
        if(competitionId!=null)q.setParameter("competition",competitionId);
        return q.getSingleResult();
    }
}
