from pathlib import Path
root=Path(__file__).resolve().parents[1]
p=root/'football-services/src/main/java/cloud/football/service/provenance/PublicationServiceBean.java'
s=p.read_text(encoding='utf-8').replace('public void inject(ApiRequest r){Map<String,Object> m=active();','''public void inject(ApiRequest r){
 if(r.parameter("snapshotId")!=null){if(r.parameter("gameSnapshotId")!=null&&!r.parameter("snapshotId").equals(r.parameter("gameSnapshotId")))throw new DomainException("INVALID_INPUT","快照参数冲突");r.query.put("gameSnapshotId",r.parameter("snapshotId"));}
 Map<String,Object> m=active();''')
p.write_text(s,encoding='utf-8')
p=root/'football-services/src/main/java/cloud/football/service/FootballFacade.java'
s=p.read_text(encoding='utf-8').replace('publication.inject(r);ApiResponse result;','''publication.inject(r);if(r.method.equals("POST")&&r.path.equals("/game/player-comparisons")){com.fasterxml.jackson.databind.JsonNode payload=Json.body(r);if(payload.hasNonNull("snapshotId"))publication.checkPublished(payload.get("snapshotId").asText(),"GAME");}ApiResponse result;''')
p.write_text(s,encoding='utf-8')
print('Closed explicit snapshot alias and comparison-body publication bypasses')
