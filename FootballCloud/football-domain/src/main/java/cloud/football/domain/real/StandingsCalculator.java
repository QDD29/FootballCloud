package cloud.football.domain.real;

import cloud.football.domain.DomainException;
import java.util.*;

/** 3-1-0, then goal difference and goals scored. Unresolved equality remains tied. */
public final class StandingsCalculator {
    public static final class MatchResult {
        public String id, homeTeamId, awayTeamId;
        public Integer homeGoals, awayGoals;
        public boolean finished;
        public MatchResult() {}
        public MatchResult(String id,String home,String away,Integer hg,Integer ag,boolean finished) {
            this.id=id;homeTeamId=home;awayTeamId=away;homeGoals=hg;awayGoals=ag;this.finished=finished;
        }
    }
    public static final class Entry {
        public String teamId;
        public int played,wins,draws,losses,goalsFor,goalsAgainst,goalDifference,points,rank;
        public boolean tied;
        Entry(String id){teamId=id;}
    }
    public List<Entry> calculate(List<MatchResult> matches) {
        Map<String,Entry> table=new LinkedHashMap<String,Entry>();Set<String> seen=new HashSet<String>();
        for(MatchResult m:matches) {
            if(m.id==null||!seen.add(m.id))throw new DomainException("DATASET_INVALID","Duplicate match ID");
            if(m.homeTeamId==null||m.awayTeamId==null||m.homeTeamId.equals(m.awayTeamId))throw new DomainException("DATASET_INVALID","Invalid participants");
            Entry h=table.get(m.homeTeamId),a=table.get(m.awayTeamId);
            if(h==null){h=new Entry(m.homeTeamId);table.put(h.teamId,h);}if(a==null){a=new Entry(m.awayTeamId);table.put(a.teamId,a);}
            if(!m.finished)continue;
            if(m.homeGoals==null||m.awayGoals==null||m.homeGoals<0||m.awayGoals<0)throw new DomainException("DATASET_INVALID","Finished result missing score");
            h.played++;a.played++;h.goalsFor+=m.homeGoals;h.goalsAgainst+=m.awayGoals;a.goalsFor+=m.awayGoals;a.goalsAgainst+=m.homeGoals;
            if(m.homeGoals>m.awayGoals){h.wins++;h.points+=3;a.losses++;}else if(m.homeGoals<m.awayGoals){a.wins++;a.points+=3;h.losses++;}else{h.draws++;a.draws++;h.points++;a.points++;}
        }
        List<Entry> result=new ArrayList<Entry>(table.values());for(Entry e:result)e.goalDifference=e.goalsFor-e.goalsAgainst;
        Collections.sort(result,new Comparator<Entry>(){public int compare(Entry a,Entry b){int c=Integer.compare(b.points,a.points);if(c==0)c=Integer.compare(b.goalDifference,a.goalDifference);if(c==0)c=Integer.compare(b.goalsFor,a.goalsFor);return c;}});
        for(int i=0;i<result.size();i++){Entry e=result.get(i);e.rank=i+1;if(i>0){Entry p=result.get(i-1);if(e.points==p.points&&e.goalDifference==p.goalDifference&&e.goalsFor==p.goalsFor){e.rank=p.rank;e.tied=true;p.tied=true;}}}
        return result;
    }
}
