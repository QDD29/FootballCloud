from pathlib import Path
root=Path(__file__).resolve().parents[1]
p=root/'football-services/src/main/java/cloud/football/service/support/Json.java'
s=p.read_text(encoding='utf-8').replace('public static final ObjectMapper MAPPER=new ObjectMapper();','public static final ObjectMapper MAPPER=new ObjectMapper().enable(com.fasterxml.jackson.core.JsonParser.Feature.STRICT_DUPLICATE_DETECTION);')
s=s.replace('return MAPPER.readTree(r.body==null||r.body.trim().isEmpty()?"{}":r.body);','JsonNode node=MAPPER.readTree(r.body==null||r.body.trim().isEmpty()?"{}":r.body);if(node==null||!node.isObject())throw new IllegalArgumentException("object required");return node;')
p.write_text(s,encoding='utf-8')
p=root/'football-services/src/main/java/cloud/football/service/simulation/SimulationViews.java'
s=p.read_text(encoding='utf-8').replace('"simulationClock",time(s.simulationClock),','"identityMappingVersion",s.identityMappingVersion,"ruleVersion",s.ruleVersion,"simulationClock",time(s.simulationClock),')
s=s.replace('依据版本化赛季资料建立模拟初始归属，不代表该日现实合同','依据固定现实赛季或游戏快照建立模拟初始归属，不代表该日现实合同')
p.write_text(s,encoding='utf-8')
p=root/'football-services/src/main/java/cloud/football/service/simulation/TransferServiceBean.java'
s=p.read_text(encoding='utf-8').replace('SimulationViews.offer(o,','offerView(o,')
needle='private String id(String p){return p+UUID.randomUUID();}'
repl=needle+'''\n private Map<String,Object> offerView(TransferOffer o,boolean from,boolean to){Map<String,Object> view=SimulationViews.offer(o,from,to);SimulationPlayer p=repo.player(o.playerId);SimulationClub source=repo.club(o.fromClub),target=repo.club(o.toClub);view.put("playerName",p==null?null:p.displayName);view.put("fromClubName",source==null?null:source.name);view.put("toClubName",target==null?null:target.name);return view;}'''
assert needle in s;s=s.replace(needle,repl)
s=s.replace('"playerId",t.playerId,"fromClub",t.fromClub,"toClub",t.toClub,','"playerId",t.playerId,"playerName",repo.player(t.playerId).displayName,"fromClub",t.fromClub,"fromClubName",repo.club(t.fromClub).name,"toClub",t.toClub,"toClubName",repo.club(t.toClub).name,')
p.write_text(s,encoding='utf-8')
print('JSON boundary rejects nonobjects/duplicate fields; simulation views include readable names and fixed rules')
