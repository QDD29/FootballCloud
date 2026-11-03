package cloud.football.ingestion.game;

import java.time.*;
import java.util.Map;

/** FC26 decoded CSV values, not packed one-bit values. Never applies to other products. */
public final class GameBioDictionary {
 public static final String VERSION="FC26-BIO-1";
 public static final String EVIDENCE="FC26-Squads-Editor@33853b782c881ae9b5b652daccde74faeb16999d;fc26-save-parser@6c4e89a8ec15bf5aa23c11e58182500d8fb71f3d";
 private static final LocalDate EPOCH=LocalDate.of(1582,10,14);
 private GameBioDictionary(){}
 public static final class Profile {
  public final LocalDate birthDate,joinDate;public final String preferredFoot;
  Profile(LocalDate birth,LocalDate join,String foot){birthDate=birth;joinDate=join;preferredFoot=foot;}
  public Integer ageAt(long clock){return ageAt(clock,ZoneOffset.UTC);}
  public Integer ageAt(long clock,ZoneId zone){LocalDate today=Instant.ofEpochMilli(clock).atZone(zone).toLocalDate();if(birthDate==null||birthDate.isAfter(today))return null;int years=Period.between(birthDate,today).getYears();return years<=120?years:null;}
 }
 public static Profile decode(String product,String dictionary,Map<String,String> raw){
  if(!"FC26".equals(product)||!GameFieldDictionary.VERSION.equals(dictionary))return new Profile(null,null,null);
  LocalDate birth=date(raw.get("birthdate")),join=date(raw.get("playerjointeamdate"));
  if(birth!=null&&join!=null&&join.isBefore(birth))join=null;
  String foot=raw.get("preferredfoot");foot=foot==null?"":foot.trim();
  return new Profile(birth,join,"1".equals(foot)?"RIGHT":"2".equals(foot)?"LEFT":null);
 }
 static LocalDate date(String raw){try{if(raw==null||!raw.trim().matches("[0-9]{1,7}"))return null;long days=Long.parseLong(raw.trim());if(days<=0||days>1048575)return null;LocalDate date=EPOCH.plusDays(days);return date.getYear()<1900||date.getYear()>2200?null:date;}catch(RuntimeException e){return null;}}
}
