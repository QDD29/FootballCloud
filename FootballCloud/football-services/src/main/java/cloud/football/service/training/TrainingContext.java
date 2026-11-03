package cloud.football.service.training;
import java.util.Collection;
import java.util.Map;

/** Resolve only source identities and fixed publications that are unambiguous. */
public final class TrainingContext {
 private TrainingContext() { }
 public static String realPlayer(String origin,String subject,Map<String,String> confirmed){
  if(subject==null||subject.isEmpty())return null;
  if("REAL".equals(origin))return subject;
  return "GAME".equals(origin)&&confirmed!=null?confirmed.get(subject):null;
 }
 public static String uniquePublication(Collection<String> ids){
  String selected=null;
  if(ids==null)return null;
  for(String id:ids){
   if(id==null||id.trim().isEmpty())continue;
   if(selected!=null&&!selected.equals(id))return null;
   selected=id;
  }
  return selected;
 }
}
