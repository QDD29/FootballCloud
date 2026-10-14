package cloud.football.ingestion.game;

import java.util.List;
import java.util.Map;

/** Validated source rows. Raw maps preserve all input columns and textual values. */
public final class GameImportData {
 public final String snapshotId,packageHash,gameDate,exportBatch,playerPath,teamPath,rosterPath;
 public final List<Map<String,String>> players,teams,roster;
 public GameImportData(String snapshotId,String packageHash,String gameDate,String exportBatch,
  String playerPath,String teamPath,String rosterPath,List<Map<String,String>> players,
  List<Map<String,String>> teams,List<Map<String,String>> roster){
  this.snapshotId=snapshotId;this.packageHash=packageHash;this.gameDate=gameDate;
  this.exportBatch=exportBatch;this.playerPath=playerPath;this.teamPath=teamPath;
  this.rosterPath=rosterPath;this.players=players;this.teams=teams;this.roster=roster;
 }
}
