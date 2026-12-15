package cloud.football.persistence.club;

import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.*;

@Stateless
public class ClubRepository {
    @PersistenceContext(unitName="FootballPU") private EntityManager em;

    public void create(ClubOrganization club) { em.persist(club); }
    public void recommend(ClubRecommendation entry) { em.persist(entry); }

    public List<ClubOrganization> clubs(String userId) {
        return em.createQuery("select c from ClubOrganization c, WorkspaceMember m "
            + "where m.workspaceId=c.id and m.userId=:user and m.active=true order by c.createdAt,c.id",
            ClubOrganization.class).setParameter("user",userId).getResultList();
    }

    public ClubOrganization club(String id, boolean write) {
        return em.find(ClubOrganization.class,id,write ? LockModeType.PESSIMISTIC_WRITE : LockModeType.NONE);
    }

    public List<Object[]> members(String clubId) {
        return em.createQuery("select u.username,m.role,m.version from WorkspaceMember m, UserAccount u "
            + "where m.workspaceId=:club and m.active=true and m.userId=u.id order by m.role desc,u.username",
            Object[].class).setParameter("club",clubId).getResultList();
    }

    public List<Object[]> recommendations(String clubId) {
        return em.createQuery("select r,u.username from ClubRecommendation r, UserAccount u "
            + "where r.clubId=:club and r.recommenderId=u.id order by r.createdAt desc,r.id",
            Object[].class).setParameter("club",clubId).getResultList();
    }

    public ClubRecommendation forReview(String clubId,String id) {
        List<ClubRecommendation> found=em.createQuery(
            "select r from ClubRecommendation r where r.clubId=:club and r.id=:id",ClubRecommendation.class)
            .setParameter("club",clubId).setParameter("id",id).setLockMode(LockModeType.PESSIMISTIC_WRITE)
            .getResultList();
        return found.isEmpty() ? null : found.get(0);
    }
}
