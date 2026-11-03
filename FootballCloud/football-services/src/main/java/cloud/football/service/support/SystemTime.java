package cloud.football.service.support;

import cloud.football.persistence.simulation.Scenario;
import java.time.*;
import java.util.Map;

/** Server OS clock is the only runtime clock. Captured fields are transient, never persisted. */
public final class SystemTime {
 private SystemTime(){}
 public static void capture(Scenario scenario){capture(scenario,Clock.systemDefaultZone());}
 public static void capture(Scenario scenario,Clock clock){scenario.currentTimeMillis=clock.millis();scenario.currentTimeZone=clock.getZone().getId();}
 public static long now(){return System.currentTimeMillis();}
 public static long now(Scenario s){return s!=null&&s.currentTimeMillis!=null?s.currentTimeMillis:now();}
 public static ZoneId zone(Scenario s){return s!=null&&s.currentTimeZone!=null?ZoneId.of(s.currentTimeZone):ZoneId.systemDefault();}
 public static LocalDate today(Scenario s){return Instant.ofEpochMilli(now(s)).atZone(zone(s)).toLocalDate();}
 public static Map<String,Object> facts(){return facts(now(),ZoneId.systemDefault());}
 public static Map<String,Object> facts(Scenario s){return facts(now(s),zone(s));}
 public static Map<String,Object> facts(long time,ZoneId zone){ZonedDateTime local=Instant.ofEpochMilli(time).atZone(zone);return Json.map("currentTime",local.toInstant().toString(),"currentDate",local.toLocalDate().toString(),"localTime",local.toOffsetDateTime().toString(),"timeZone",zone.getId(),"timeSource","SYSTEM");}
 public static String prompt(){Map<String,Object> f=facts();return "当前电脑系统时间："+f.get("localTime")+"；时区："+f.get("timeZone")+"；今天："+f.get("currentDate")+"。每轮均由服务器重新读取操作系统时钟；所有存档共用该时间，旧模拟日期不代表今天。旧合同与历史记录的日期保留，未知日期不猜，现实数据赛季仍按已导入资料判断，系统日期不会生成新赛季数据。";}
 public static String dateKey(String instant,String zone){try{return Instant.parse(instant).atZone(zone==null||zone.isEmpty()?ZoneOffset.UTC:ZoneId.of(zone)).toLocalDate().toString();}catch(RuntimeException e){return "UNKNOWN";}}
}
