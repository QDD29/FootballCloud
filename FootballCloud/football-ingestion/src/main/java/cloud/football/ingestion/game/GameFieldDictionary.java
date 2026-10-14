package cloud.football.ingestion.game;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Only directly named numeric attributes approved by the project's FC26 dictionary. */
public final class GameFieldDictionary {
 public static final String VERSION="FC26-DIRECT-1";
 public static final class Definition {
  public final String code,label,group;
  Definition(String code,String label,String group){this.code=code;this.label=label;this.group=group;}
 }
 private static final Map<String,Definition> APPROVED;
 static {
  Map<String,Definition> m=new LinkedHashMap<String,Definition>();
  add(m,"Overview","overallrating","综合能力","potential","潜力");
  add(m,"Movement","acceleration","加速","sprintspeed","冲刺速度","agility","敏捷","balance","平衡","reactions","反应","composure","沉着");
  add(m,"Shooting","finishing","终结","shotpower","射门力量","longshots","远射","volleys","凌空射门","penalties","点球");
  add(m,"Passing","shortpassing","短传","longpassing","长传","vision","视野","crossing","传中","freekickaccuracy","任意球精度","curve","弧线");
  add(m,"Control","ballcontrol","控球","dribbling","盘带");
  add(m,"Defending","interceptions","拦截","defensiveawareness","防守意识","standingtackle","站立抢断","slidingtackle","滑铲");
  add(m,"Physical","stamina","耐力","strength","力量","jumping","弹跳","aggression","侵略性");
  add(m,"Goalkeeping","gkdiving","扑救","gkhandling","接球","gkkicking","开球","gkreflexes","反应","gkpositioning","站位");
  APPROVED=Collections.unmodifiableMap(m);
 }
 private static void add(Map<String,Definition> m,String group,String... codesAndLabels){
  for(int i=0;i<codesAndLabels.length;i+=2)m.put(codesAndLabels[i],new Definition(codesAndLabels[i],codesAndLabels[i+1],group));
 }
 public static Map<String,Definition> approved(){return APPROVED;}
 private GameFieldDictionary(){}
}
