package cloud.football.ingestion.game;

import cloud.football.domain.DomainException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class Fc26SnapshotImporter {
 private static final String PLAYER="data/offline/pl_players_full_from_save.csv";
 private static final String TEAM="data/offline/pl_teams_full_from_save.csv";
 private static final String ROSTER="data/runtime/pl_roster_";
 private static final long MAX_ZIP_BYTES=100L*1024*1024,MAX_ENTRY_BYTES=12L*1024*1024,MAX_EXPANDED=300L*1024*1024;

 public GameImportData importZip(Path zip,String snapshotId,String packageHash){
  if(zip==null||snapshotId==null||!snapshotId.matches("[A-Za-z0-9:_-]{1,120}")||packageHash==null||!packageHash.matches("(?i)[a-f0-9]{64}"))
   throw new DomainException("INVALID_INPUT","ZIP、快照ID或包SHA-256无效");
  try {
   if(java.nio.file.Files.size(zip)>MAX_ZIP_BYTES)throw new DomainException("SOURCE_LIMIT","ZIP过大");
   try(ZipFile archive=new ZipFile(zip.toFile())){
    byte[] players=null,teams=null,roster=null;
    String playerPath=null,teamPath=null,rosterPath=null;
    long expanded=0;int entries=0;
    java.util.Enumeration<? extends ZipEntry> all=archive.entries();
    while(all.hasMoreElements()){
     ZipEntry entry=all.nextElement();entries++;
     if(entries>5000)throw new DomainException("SOURCE_LIMIT","ZIP条目过多");
     String name=entry.getName().replace('\\','/');
     if(name.startsWith("/")||name.matches("^[A-Za-z]:.*")||name.contains("../")||name.startsWith("../"))
      throw new DomainException("SOURCE_PATH","ZIP存在不安全路径");
     if(entry.isDirectory())continue;
     if(entry.getSize()>MAX_ENTRY_BYTES && (name.endsWith(PLAYER)||name.endsWith(TEAM)||name.contains(ROSTER)))
      throw new DomainException("SOURCE_LIMIT","目标CSV过大");
     if(entry.getSize()>0){expanded+=entry.getSize();if(expanded>MAX_EXPANDED)throw new DomainException("SOURCE_LIMIT","ZIP展开总量过大");}
     if(name.endsWith(PLAYER)){if(players!=null)throw new DomainException("SOURCE_DUPLICATE","重复球员CSV");players=read(archive,entry);playerPath=name;}
     else if(name.endsWith(TEAM)){if(teams!=null)throw new DomainException("SOURCE_DUPLICATE","重复球队CSV");teams=read(archive,entry);teamPath=name;}
     else if(name.contains(ROSTER)&&name.endsWith(".csv")){if(roster!=null)throw new DomainException("SOURCE_DUPLICATE","重复运行时名单CSV");roster=read(archive,entry);rosterPath=name;}
    }
    if(players==null||teams==null||roster==null)throw new DomainException("SOURCE_MISSING","缺少G1/G2/G3 CSV");
    List<Map<String,String>> p=parse(players),t=parse(teams),r=parse(roster);
    if(p.isEmpty()||t.isEmpty()||r.isEmpty()||p.size()>100000||t.size()>5000||r.size()>100000)throw new DomainException("SOURCE_COUNT","CSV记录数量异常");
    if(p.get(0).size()!=149||t.get(0).size()!=110||r.get(0).size()!=6)throw new DomainException("SOURCE_SCHEMA","G1/G2/G3列数不符合本包审计结构");
    for(String required:new String[]{"playerid","player_name","teamid","overallrating","potential"})if(!p.get(0).containsKey(required))throw new DomainException("SOURCE_SCHEMA","G1缺少"+required);
    for(String required:new String[]{"teamid","teamname"})if(!t.get(0).containsKey(required))throw new DomainException("SOURCE_SCHEMA","G2缺少"+required);
    for(String required:new String[]{"playerid","teamid","game_date"})if(!r.get(0).containsKey(required))throw new DomainException("SOURCE_SCHEMA","G3缺少"+required);
    for(String approved:GameFieldDictionary.approved().keySet())if(!p.get(0).containsKey(approved))throw new DomainException("SOURCE_SCHEMA","G1缺少已审定字段"+approved);
    Set<String> teamIds=unique(t,"teamid"),playerIds=unique(p,"playerid"),rosterIds=unique(r,"playerid");
    if(!playerIds.equals(rosterIds))throw new DomainException("SOURCE_LINK","G1和G3球员ID集合不一致");
    for(Map<String,String> row:p)if(!teamIds.contains(row.get("teamid")))throw new DomainException("SOURCE_LINK","G1球队ID不存在");
    Map<String,String> playerTeams=new HashMap<String,String>();for(Map<String,String> row:p)playerTeams.put(row.get("playerid"),row.get("teamid"));
    String gameDate=null;
    for(Map<String,String> row:r){
     if(!teamIds.contains(row.get("teamid")))throw new DomainException("SOURCE_LINK","G3球队ID不存在");
     if(!row.get("teamid").equals(playerTeams.get(row.get("playerid"))))throw new DomainException("SOURCE_LINK","G1和G3球队ID冲突");
     if(gameDate==null)gameDate=row.get("game_date");
     if(!gameDate.equals(row.get("game_date")))throw new DomainException("SOURCE_DATE","G3日期不一致");
    }
    if(!gameDate.matches("\\d{4}-\\d{2}-\\d{2}"))throw new DomainException("SOURCE_DATE","G3日期无效");
    String exportBatch=rosterPath.substring(rosterPath.lastIndexOf('/')+1).replace("pl_roster_","").replace(".csv","");
    return new GameImportData(snapshotId,packageHash,gameDate,exportBatch,playerPath,teamPath,rosterPath,p,t,r);
   }
  }catch(IOException e){throw new DomainException("SOURCE_IO","读取FC ZIP失败: "+e.getMessage());}
 }
 private static byte[] read(ZipFile zip,ZipEntry entry)throws IOException{
  try(java.io.InputStream in=zip.getInputStream(entry);ByteArrayOutputStream out=new ByteArrayOutputStream()){
   byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>MAX_ENTRY_BYTES)throw new DomainException("SOURCE_LIMIT","目标CSV展开过大");}
   return out.toByteArray();
  }
 }
 private static Set<String> unique(List<Map<String,String>> rows,String key){
  Set<String> ids=new HashSet<String>();for(Map<String,String> row:rows){String id=row.get(key);if(id==null||id.trim().isEmpty()||!ids.add(id))throw new DomainException("SOURCE_DUPLICATE",key+"为空或重复");}return ids;
 }
 private static List<Map<String,String>> parse(byte[] bytes){
  String text=new String(bytes,StandardCharsets.UTF_8);if(text.startsWith("\uFEFF"))text=text.substring(1);
  List<List<String>> records=new ArrayList<List<String>>();List<String> row=new ArrayList<String>();StringBuilder field=new StringBuilder();boolean quoted=false;
  for(int i=0;i<text.length();i++){
   char c=text.charAt(i);
   if(c=='"'){if(quoted&&i+1<text.length()&&text.charAt(i+1)=='"'){field.append('"');i++;}else quoted=!quoted;}
   else if(c==','&&!quoted){row.add(field.toString());field.setLength(0);}
   else if((c=='\n'||c=='\r')&&!quoted){if(c=='\r'&&i+1<text.length()&&text.charAt(i+1)=='\n')i++;row.add(field.toString());field.setLength(0);records.add(row);row=new ArrayList<String>();}
   else field.append(c);
  }
  if(quoted)throw new DomainException("SOURCE_CSV","CSV引号未闭合");
  if(field.length()>0||!row.isEmpty()){row.add(field.toString());records.add(row);}
  if(records.isEmpty())throw new DomainException("SOURCE_CSV","空CSV");
  List<String> header=records.remove(0);if(new HashSet<String>(header).size()!=header.size())throw new DomainException("SOURCE_CSV","CSV列名重复");
  List<Map<String,String>> result=new ArrayList<Map<String,String>>();
  for(List<String> values:records){if(values.size()!=header.size())throw new DomainException("SOURCE_CSV","CSV列数不一致");Map<String,String> item=new LinkedHashMap<String,String>();for(int i=0;i<header.size();i++)item.put(header.get(i),values.get(i));result.add(item);}
  return result;
 }
}
