package cloud.football.ingestion.game;

import java.util.*;

/** Categorical FC26 positions. Kept separate from the approved numeric attributes. */
public final class GamePositionDictionary {
 public static final String VERSION="FC26-POSITIONS-1";
 public static final String EVIDENCE="https://github.com/Alexy-Lin/FC26-Squads-Editor/blob/33853b782c881ae9b5b652daccde74faeb16999d/config/positions.txt";
 private static final Map<String,String> CODES;
 static {
  Map<String,String> codes=new LinkedHashMap<String,String>();
  String[] ids={"0","3","5","7","10","12","14","16","18","23","25","27"};
  String[] names={"GK","RB","CB","LB","CDM","RM","CM","LM","CAM","RW","ST","LW"};
  for(int i=0;i<ids.length;i++)codes.put(ids[i],names[i]);
  CODES=Collections.unmodifiableMap(codes);
 }
 private GamePositionDictionary(){}
 public static Collection<String> positions(){return CODES.values();}
 public static boolean supports(String product,String rawDictionary){return "FC26".equals(product)&&GameFieldDictionary.VERSION.equals(rawDictionary);}
 public static final class Profile {
  public final String primary;
  public final List<String> secondary,positions;
  public final Map<String,String> unresolved;
  public final boolean supported,complete;
  private Profile(String primary,Set<String> secondary,Map<String,String> unresolved,boolean supported){
   this.primary=primary;this.secondary=Collections.unmodifiableList(new ArrayList<String>(secondary));
   List<String> all=new ArrayList<String>();if(primary!=null)all.add(primary);all.addAll(secondary);
   this.positions=Collections.unmodifiableList(all);this.unresolved=Collections.unmodifiableMap(unresolved);
   this.supported=supported;this.complete=supported&&primary!=null&&unresolved.isEmpty();
  }
  public String display(){return positions.isEmpty()?null:String.join("/",positions);}
 }
 public static Profile decode(String product,String rawDictionary,Map<String,String> raw){
  boolean supported=supports(product,rawDictionary);String primary=null;Set<String> secondary=new LinkedHashSet<String>();Map<String,String> unresolved=new LinkedHashMap<String,String>();
  for(int i=1;i<=7;i++){
   String field="preferredposition"+i,value=raw.get(field);value=value==null?null:value.trim();
   if(value==null||value.isEmpty()||"-1".equals(value))continue;
   String label=supported?CODES.get(value):null;
   if(label==null)unresolved.put(field,value);else if(i==1)primary=label;else secondary.add(label);
  }
  secondary.remove(primary);return new Profile(primary,secondary,unresolved,supported);
 }
}
