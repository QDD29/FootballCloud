// 用途：查询现实比赛、版本化统计和球员出场时间线。
package cloud.football.persistence.real;

import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.TypedQuery;

@Stateless
public class RealRepository {
    @PersistenceContext(unitName="FootballPU") private EntityManager em;
    public void add(RealMatch value) { em.persist(value); }
    public void add(RealTeamMatch value) { em.persist(value); }
    public void add(RealPlayerMatch value) { em.persist(value); }
    public void add(RealPlayerSeason value) { em.persist(value); }
    public void flushClear() { em.flush(); em.clear(); }
    public long count(String publicationId) {
        return em.createQuery("select count(m) from RealMatch m where m.publicationId=:p",Long.class)
            .setParameter("p", publicationId).getSingleResult();
    }
    public RealMatch match(String publicationId,String publicId) {
        List<RealMatch> rows = em.createQuery("select m from RealMatch m where m.publicationId=:p and m.publicId=:id",RealMatch.class)
            .setParameter("p",publicationId).setParameter("id",publicId).setMaxResults(1).getResultList();
        return rows.isEmpty()?null:rows.get(0);
    }
    public List<RealMatch> matches(String publicationId,String seasonId,String stageId,String teamId,String date,String gameweek,int offset,int limit) {
        String filter="m.publicationId=:p";
        if(seasonId!=null)filter+=" and m.seasonId=:season";
        if(stageId!=null)filter+=" and m.stageId=:stage";
        if(teamId!=null)filter+=" and (m.homeTeamId=:team or m.awayTeamId=:team)";
        if(date!=null)filter+=" and m.kickoffUtc like :date";
        if(gameweek!=null)filter+=" and m.gameweek=:gw";
        TypedQuery<RealMatch> q=em.createQuery("select m from RealMatch m where "+filter+" order by m.kickoffUtc,m.publicId",RealMatch.class);
        bind(q,publicationId,seasonId,stageId,teamId,date,gameweek);
        return q.setFirstResult(offset).setMaxResults(limit).getResultList();
    }
    public long countMatches(String publicationId,String seasonId,String stageId,String teamId,String date,String gameweek) {
        String filter="m.publicationId=:p";
        if(seasonId!=null)filter+=" and m.seasonId=:season";
        if(stageId!=null)filter+=" and m.stageId=:stage";
        if(teamId!=null)filter+=" and (m.homeTeamId=:team or m.awayTeamId=:team)";
        if(date!=null)filter+=" and m.kickoffUtc like :date";
        if(gameweek!=null)filter+=" and m.gameweek=:gw";
        TypedQuery<Long> q=em.createQuery("select count(m) from RealMatch m where "+filter,Long.class);
        bind(q,publicationId,seasonId,stageId,teamId,date,gameweek);
        return q.getSingleResult();
    }
    private void bind(javax.persistence.Query q,String pub,String season,String stage,String team,String date,String gameweek) {
        q.setParameter("p",pub);
        if(season!=null)q.setParameter("season",season);
        if(stage!=null)q.setParameter("stage",stage);
        if(team!=null)q.setParameter("team",team);
        if(date!=null)q.setParameter("date",date+"%");
        if(gameweek!=null)q.setParameter("gw",Integer.parseInt(gameweek));
    }
    public List<RealMatch> allMatches(String publicationId,String seasonId,String stageId) {
        return em.createQuery("select m from RealMatch m where m.publicationId=:p and m.seasonId=:s and m.stageId=:t",RealMatch.class)
            .setParameter("p",publicationId).setParameter("s",seasonId).setParameter("t",stageId).getResultList();
    }
    public List<RealTeamMatch> teamStats(String publicationId,String matchId) {
        return em.createQuery("select s from RealTeamMatch s where s.publicationId=:p and s.matchId=:m",RealTeamMatch.class)
            .setParameter("p",publicationId).setParameter("m",matchId).getResultList();
    }
    public List<RealPlayerMatch> matchPlayers(String publicationId,String matchId) {
        return em.createQuery("select s from RealPlayerMatch s where s.publicationId=:p and s.matchId=:m",RealPlayerMatch.class)
            .setParameter("p",publicationId).setParameter("m",matchId).getResultList();
    }
    public List<RealMatch> playerMatchFacts(String publicationId,String playerId) { return em.createQuery("select m from RealMatch m, RealPlayerMatch p where m.publicationId=:pub and p.publicationId=:pub and p.playerId=:player and p.matchId=m.publicId order by m.kickoffUtc desc,m.publicId",RealMatch.class).setParameter("pub",publicationId).setParameter("player",playerId).setMaxResults(12).getResultList(); }
    public List<RealPlayerMatch> playerMatches(String publicationId,String playerId) {
        return em.createQuery("select s from RealPlayerMatch s where s.publicationId=:p and s.playerId=:id order by s.matchId",RealPlayerMatch.class)
            .setParameter("p",publicationId).setParameter("id",playerId).getResultList();
    }
    public List<RealPlayerSeason> playerSeasons(String publicationId,String playerId) {
        return em.createQuery("select s from RealPlayerSeason s where s.publicationId=:p and s.playerId=:id",RealPlayerSeason.class)
            .setParameter("p",publicationId).setParameter("id",playerId).getResultList();
    }
    public List<RealPlayerSeason> allPlayerSeasons(String publicationId,String seasonId) {
        return em.createQuery("select s from RealPlayerSeason s where s.publicationId=:p and s.seasonId=:s",RealPlayerSeason.class)
            .setParameter("p",publicationId).setParameter("s",seasonId).getResultList();
    }
    public List<RealPlayerMatch> allPlayerMatches(String publicationId) {
        return em.createQuery("select s from RealPlayerMatch s where s.publicationId=:p",RealPlayerMatch.class)
            .setParameter("p",publicationId).getResultList();
    }
    /** One grouped query for globally ordered player lists, without loading 29k raw JSON records. */
    public List<Object[]> playerTotals(String publicationId) {
        return em.createQuery("select s.playerId, sum(s.minutes), sum(s.goals), sum(s.fplAssists), sum(s.starts), "
            +"sum(s.yellowCards), sum(s.redCards), sum(s.saves), sum(s.fplCleanSheets), "
            +"sum(case when s.minutes>0 then 1 else 0 end), count(s.minutes) "
            +"from RealPlayerMatch s where s.publicationId=:p group by s.playerId",Object[].class)
            .setParameter("p",publicationId).getResultList();
    }
    public List<RealTeamMatch> teamSeasonStats(String publicationId,String teamId) {
        return em.createQuery("select s from RealTeamMatch s where s.publicationId=:p and s.teamId=:team",RealTeamMatch.class)
            .setParameter("p",publicationId).setParameter("team",teamId).getResultList();
    }
    public List<String> appearedMatches(String publicationId,List<String> playerIds) {
        if(playerIds.isEmpty())return java.util.Collections.emptyList();
        return em.createQuery("select distinct s.matchId from RealPlayerMatch s where s.publicationId=:p and s.playerId in :ids and s.minutes>0",String.class)
            .setParameter("p",publicationId).setParameter("ids",playerIds).getResultList();
    }
    /** Workload timeline of one player: {minutes, kickoffUtc, matchId, matchTeamId, gameweek}, newest first. */
    public List<Object[]> playerTimeline(String publicationId,String playerId) {
        return em.createQuery("select p.minutes, m.kickoffUtc, m.publicId, p.matchTeamId, m.gameweek from RealPlayerMatch p, RealMatch m "
            +"where p.publicationId=:p and m.publicationId=:p and p.matchId=m.publicId and p.playerId=:id "
            +"and m.kickoffUtc is not null order by m.kickoffUtc desc, m.publicId desc",Object[].class)
            .setParameter("p",publicationId).setParameter("id",playerId).getResultList();
    }
    /** 球队截面决定纳入哪些球员，球员的负荷可来自同一发布中的其他球队。 */
    public List<String> teamTimelinePlayerIds(String publicationId,String teamId,Integer gameweek) {
        String cutoff=gameweek==null?"":" and m.gameweek<=:gameweek";
        TypedQuery<String> query=em.createQuery(
            "select distinct p.playerId from RealPlayerMatch p, RealMatch m "
            +"where p.publicationId=:pub and m.publicationId=:pub and p.matchId=m.publicId and p.matchTeamId=:team "
            +"and m.kickoffUtc is not null"+cutoff+" order by p.playerId",String.class)
            .setParameter("pub",publicationId).setParameter("team",teamId);
        if(gameweek!=null)query.setParameter("gameweek",gameweek);
        return query.getResultList();
    }

    /** 多名球员的逐场分钟，按与单球员档案相同的顺序读取。 */
    public List<Object[]> playerTimelines(String publicationId,List<String> playerIds) {
        if(playerIds.isEmpty())return java.util.Collections.emptyList();
        return em.createQuery("select p.playerId, p.minutes, m.publicId, m.gameweek from RealPlayerMatch p, RealMatch m "
            +"where p.publicationId=:pub and m.publicationId=:pub and p.matchId=m.publicId and p.playerId in :players "
            +"and m.kickoffUtc is not null order by m.kickoffUtc desc, m.publicId desc",Object[].class)
            .setParameter("pub",publicationId).setParameter("players",playerIds).getResultList();
    }
}
