from pathlib import Path
root=Path(__file__).resolve().parents[1]
p=root/'football-services/src/main/java/cloud/football/service/provenance/PublicationServiceBean.java'
s=p.read_text(encoding='utf-8').replace('public Map<String,Object> active(){','public void lockMappingRegistry(){repo.active(true);}\n public Map<String,Object> active(){')
s=s.replace('Requests.method(r,"POST");ReleaseManifest m=new ReleaseManifest();','Requests.method(r,"POST");lockMappingRegistry();ReleaseManifest m=new ReleaseManifest();')
p.write_text(s,encoding='utf-8')
p=root/'football-services/src/main/java/cloud/football/service/simulation/ScenarioServiceBean.java'
s=p.read_text(encoding='utf-8').replace('@EJB private cloud.football.service.game.GameServiceBean game;','@EJB private cloud.football.service.provenance.PublicationServiceBean publicationService;@EJB private cloud.football.service.game.GameServiceBean game;')
start=s.index('if(r.parameter("overallMin")!=null')
end=s.index('List<Object> out=',start)
s=s[:start]+'''MarketFilters filters=new MarketFilters(r);if(filters.hasAttributes()&&s.gameSnapshotId==null)throw new DomainException("DATASET_INVALID","场景未固定FC快照");'''+s[end:]
needle='if(origin!=null&&!origin.equals(player.originType))continue;out.add('
replacement='''if(origin!=null&&!origin.equals(player.originType))continue;Map<String,Object> attributes=new LinkedHashMap<String,Object>();boolean matched=true;for(String code:filters.codes()){java.math.BigDecimal value=player.originType.equals("GAME")?game.approvedAttribute(s.gameSnapshotId,player.subjectRef,code):game.approvedAttributeForReal(s.gameSnapshotId,player.subjectRef,s.identityMappingVersion,code);attributes.put(code,value);if(!filters.accepts(code,value))matched=false;}if(!matched)continue;out.add('''
assert needle in s;s=s.replace(needle,replacement).replace('"gameAttributes",null','"gameAttributes",attributes.isEmpty()?null:attributes')
# Explicitly set previously ambiguous simulation membership without changing source observations.
needle='if(p[3].equals("shortlist"))'
insert='''if(p[3].equals("players")&&p.length==6&&p[5].equals("initialize")){Requests.method(r,"POST");access.owner(s,actor);SimulationPlayer player=access.player(s,p[4]);String club=Requests.text(b,"clubId");access.manager(s,club,actor);Registration reg=repo.registration(player.id);TransferRules.version(reg.version,Requests.version(b));if(reg.owningClub!=null||reg.activeLoanId!=null||reg.reservedOfferId!=null)throw new DomainException("TRANSFER_STATE_CONFLICT","仅未初始化球员可设定归属");String reason=Requests.text(b,"reason");if(!b.path("confirmSimulationOnly").asBoolean(false))throw new DomainException("INVALID_INPUT","须确认仅为模拟设定");repo.closeHistory(s.id,player.id,s.simulationClock);reg.owningClub=club;reg.playingClub=club;MembershipHistory h=new MembershipHistory();h.id=id("membership-");h.scenarioId=s.id;h.playerId=player.id;h.owningClub=club;h.playingClub=club;h.validFrom=s.simulationClock;h.reason="MANUAL_INITIAL_SETTING";h.eventRef=reason;repo.save(h);identities.audit(actor.id,"INITIALIZE_SIMULATION_MEMBERSHIP",player.id,r.requestId);repo.flush();return Json.ok(r,reg);}
  '''
assert needle in s;s=s.replace(needle,insert+needle)
s=s.replace('private ApiResponse create(ApiRequest r,Actor a,JsonNode b){','private ApiResponse create(ApiRequest r,Actor a,JsonNode b){publicationService.lockMappingRegistry();String sourceType=b.path("initializationSource").asText("REAL");if(!Arrays.asList("REAL","GAME").contains(sourceType))throw new DomainException("INVALID_INPUT","初始化来源须为REAL或GAME");')
s=s.replace('List<Map<String,Object>> teams=catalog.simulationTeams(publication);','List<Map<String,Object>> teams=sourceType.equals("GAME")?game.simulationTeams(r.parameter("gameSnapshotId")):catalog.simulationTeams(publication);')
s=s.replace('for(Map<String,Object> source:catalog.simulationPlayers(publication))','for(Map<String,Object> source:sourceType.equals("GAME")?game.simulationPlayers(s.gameSnapshotId):catalog.simulationPlayers(publication))')
s=s.replace('p.originType="REAL";p.evidenceRef=(String)source.get("evidenceRef");','p.originType=sourceType;p.evidenceRef=sourceType.equals("GAME")?s.gameSnapshotId:(String)source.get("evidenceRef");')
p.write_text(s,encoding='utf-8')
# A safe bounded synchronous clock operation, no partial commits.
p=root/'football-services/src/main/java/cloud/football/service/simulation/TransferServiceBean.java'
s=p.read_text(encoding='utf-8').replace('TransferRules.clock(s.simulationClock,next);s.simulationClock=next;','TransferRules.clock(s.simulationClock,next);if(repo.loans(s.id).size()+openOffers(s).size()>10000)throw new DomainException("CLOCK_BATCH_LIMIT","待处理交易超过单次上限，请先处理报价");s.simulationClock=next;')
p.write_text(s,encoding='utf-8')
print('Extended fixed-source simulations, FC filters and mapping freeze lock')
