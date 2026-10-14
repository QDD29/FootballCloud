package cloud.football.ingestion.game;

import cloud.football.domain.DomainException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.Test;
import static org.junit.Assert.*;

public class Fc26SnapshotImporterTest {
 private static final String PREFIX="FC26_Test/";
 private static String hash(){StringBuilder b=new StringBuilder();for(int i=0;i<64;i++)b.append('a');return b.toString();}
 private static String[] playerCsv(){
  List<String> headers=new ArrayList<String>();headers.add("leagueid");headers.add("teamid");headers.add("team_name");headers.add("playerid");headers.add("player_name");
  headers.addAll(GameFieldDictionary.approved().keySet());headers.add("preferredfoot");
  while(headers.size()<149)headers.add("rawfield"+headers.size());
  List<String> values=new ArrayList<String>();for(String h:headers){
   if("leagueid".equals(h))values.add("13");else if("teamid".equals(h))values.add("201");
   else if("team_name".equals(h))values.add("Sample FC");else if("playerid".equals(h))values.add("101");
   else if("player_name".equals(h))values.add("Sample Player");else if("preferredfoot".equals(h))values.add("2");else values.add("77");
  }
  return new String[]{String.join(",",headers)+"\n",String.join(",",values)+"\n"};
 }
 private static Path zip(boolean duplicate,boolean traversal)throws IOException{
  Path file=Files.createTempFile("fc-import-test-",".zip");
  try(ZipOutputStream out=new ZipOutputStream(Files.newOutputStream(file))){
   if(traversal)write(out,"../escape.txt","bad");
   String[] p=playerCsv();write(out,PREFIX+"data/offline/pl_players_full_from_save.csv",p[0]+p[1]+(duplicate?p[1]:""));
   List<String> teamHeader=new ArrayList<String>();teamHeader.add("teamid");teamHeader.add("teamname");while(teamHeader.size()<110)teamHeader.add("rawteamfield"+teamHeader.size());
   List<String> teamValue=new ArrayList<String>();for(String h:teamHeader)teamValue.add("teamid".equals(h)?"201":"teamname".equals(h)?"Sample FC":"0");
   write(out,PREFIX+"data/offline/pl_teams_full_from_save.csv",String.join(",",teamHeader)+"\n"+String.join(",",teamValue)+"\n");
   write(out,PREFIX+"data/runtime/pl_roster_20260925_082335.csv","game_date,leagueid,teamid,team_name,playerid,player_name\n2026-05-25,13,201,Sample FC,101,Sample Player\n");
  }
  return file;
 }
 private static void write(ZipOutputStream out,String name,String content)throws IOException{out.putNextEntry(new ZipEntry(name));out.write(content.getBytes("UTF-8"));out.closeEntry();}
 @Test public void preservesUnknownRawAndApprovedOriginal()throws Exception{
  Path file=zip(false,false);try{
   GameImportData data=new Fc26SnapshotImporter().importZip(file,"test-snapshot",hash());
   assertEquals(149,data.players.get(0).size());assertEquals("2",data.players.get(0).get("preferredfoot"));
   assertEquals("77",data.players.get(0).get("overallrating"));assertEquals("2026-05-25",data.gameDate);
   assertFalse(GameFieldDictionary.approved().containsKey("preferredfoot"));
  }finally{Files.delete(file);}
 }
 @Test public void rejectsDuplicatePlayerId()throws Exception{
  Path file=zip(true,false);try{
   try{new Fc26SnapshotImporter().importZip(file,"test-snapshot",hash());fail("duplicate accepted");}
   catch(DomainException e){assertEquals("SOURCE_DUPLICATE",e.code);}
  }finally{Files.delete(file);}
 }
 @Test public void rejectsTraversalEntry()throws Exception{
  Path file=zip(false,true);try{
   try{new Fc26SnapshotImporter().importZip(file,"test-snapshot",hash());fail("traversal accepted");}
   catch(DomainException e){assertEquals("SOURCE_PATH",e.code);}
  }finally{Files.delete(file);}
 }
 @Test public void realArchiveKeepsAllOriginalColumns()throws Exception{
  String path=System.getProperty("fc.zip");org.junit.Assume.assumeTrue(path!=null&&Files.isRegularFile(java.nio.file.Paths.get(path)));
  GameImportData data=new Fc26SnapshotImporter().importZip(java.nio.file.Paths.get(path),"real-snapshot",hash());
  assertEquals(546,data.players.size());assertEquals(20,data.teams.size());assertEquals(546,data.roster.size());
  assertEquals(149,data.players.get(0).size());assertEquals("2026-05-25",data.gameDate);
  for(String code:GameFieldDictionary.approved().keySet())assertTrue(data.players.get(0).containsKey(code));
 }
}
