package cloud.football.service.simulation;
import cloud.football.contracts.*;import cloud.football.domain.*;import cloud.football.domain.simulation.TransferRules;import cloud.football.persistence.simulation.*;import cloud.football.persistence.identity.*;import cloud.football.service.catalog.CatalogServiceBean;import cloud.football.service.identity.IdentityServiceBean;import cloud.football.service.support.*;
import javax.ejb.*;import com.fasterxml.jackson.databind.JsonNode;import java.util.*;import java.math.BigDecimal;
import cloud.football.persistence.catalog.CatalogEntry;import cloud.football.persistence.catalog.CatalogRepository;
import cloud.football.service.catalog.CatalogSearch;
@Stateless @LocalBean public class ScenarioServiceBean implements DomainEndpoint {
 @EJB private SimulationPlayerLinks playerLinks;
 @EJB private TrainingRepository training;
 @EJB private cloud.football.service.provenance.PublicationServiceBean publicationService;@EJB private cloud.football.service.game.GameServiceBean game;@EJB private SimulationRepository repo;@EJB private IdentityRepository identities;@EJB private IdentityServiceBean identity;@EJB private SimulationAccess access;@EJB private CatalogServiceBean catalog;@EJB private CatalogRepository catalogRepository;
 private String id(String prefix){return prefix+UUID.randomUUID();}
 public ApiResponse handle(ApiRequest r,Actor actor){Requests.authenticated(actor);JsonNode b=Json.body(r);
  if("/scenarios".equals(r.path)){if("GET".equals(r.method)){List<String> spaces=new ArrayList<String>();for(WorkspaceMember m:identities.memberships(actor.id))spaces.add(m.workspaceId);List<Object> out=new ArrayList<Object>();for(Scenario s:repo.scenarios(spaces))out.add(SimulationViews.scenario(s));return Json.ok(r,out);}Requests.method(r,"POST");return create(r,actor,b);}
  String[] p=r.path.split("/");if(p.length<3)throw new DomainException("NOT_FOUND","场景接口不存在");Scenario s=access.scenario(p[2],actor,!"GET".equals(r.method));
  if(p.length==3){Requests.method(r,"GET");return Json.ok(r,SimulationViews.scenario(s));}
  if(p[3].equals("clubs")){Requests.method(r,"GET");List<Object> out=new ArrayList<Object>();for(SimulationClub c:repo.clubs(s.id))out.add(Json.map("id",c.id,"name",c.name,"sourceTeamId",c.sourceTeamId,"leagueId",c.leagueId,"seasonId",c.seasonId,"personality",c.personality,"canManage",access.manages(c.id,actor)));return Json.ok(r,out);}
  if(p[3].equals("managers")){Requests.method(r,"POST");access.owner(s,actor);access.requireLegacySetup(s);String club=Requests.text(b,"clubId"),user=Requests.text(b,"userId");access.club(s,club);UserAccount u=identities.find(user);if(u==null||!u.active)throw new DomainException("NOT_FOUND","用户不存在");identity.requireWorkspace(new Actor(u.id,u.username,u.role,u.mustChangePassword),s.workspaceId);ClubManager m=repo.manager(club,user);if(m==null){m=new ClubManager();m.id=club+"|"+user;m.scenarioId=s.id;m.clubId=club;m.userId=user;m.active=b.path("active").asBoolean(true);repo.save(m);}else{TransferRules.version(m.version,Requests.version(b));m.active=b.path("active").asBoolean(true);}identities.audit(actor.id,"CLUB_MANAGER",m.id,r.requestId);repo.flush();return Json.ok(r,m);}
  if(p[3].equals("market")){Requests.method(r,"GET");return market(r,s,actor);}
  if(p[3].equals("players")&&p.length==6&&p[5].equals("initialize")){Requests.method(r,"POST");access.owner(s,actor);SimulationPlayer player=access.player(s,p[4]);String club=Requests.text(b,"clubId");access.manager(s,club,actor);Registration reg=repo.registration(player.id);TransferRules.version(reg.version,Requests.version(b));if(reg.owningClub!=null||reg.activeLoanId!=null||reg.reservedOfferId!=null)throw new DomainException("TRANSFER_STATE_CONFLICT","仅未初始化球员可设定归属");String reason=Requests.text(b,"reason");if(!b.path("confirmSimulationOnly").asBoolean(false))throw new DomainException("INVALID_INPUT","须确认仅为模拟设定");repo.closeHistory(s.id,player.id,cloud.football.service.support.SystemTime.now(s));reg.owningClub=club;reg.playingClub=club;MembershipHistory h=new MembershipHistory();h.id=id("membership-");h.scenarioId=s.id;h.playerId=player.id;h.owningClub=club;h.playingClub=club;h.validFrom=cloud.football.service.support.SystemTime.now(s);h.reason="MANUAL_INITIAL_SETTING";h.initializationEvidence=reason;repo.save(h);identities.audit(actor.id,"INITIALIZE_SIMULATION_MEMBERSHIP",player.id,r.requestId);repo.flush();return Json.ok(r,reg);}
  if(p[3].equals("shortlist")){String acting="GET".equals(r.method)?r.parameter("actingClub"):Requests.text(b,"actingClub");access.manager(s,acting,actor);if("GET".equals(r.method))return Json.ok(r,repo.shortlists(s.id,acting));if("POST".equals(r.method)){String player=Requests.text(b,"playerId");access.player(s,player);String key=acting+"|"+player;ShortlistEntry e=repo.shortlist(key);if(e==null){e=new ShortlistEntry();e.id=key;e.scenarioId=s.id;e.actingClub=acting;e.playerId=player;repo.save(e);}e.note=b.path("note").asText("");if(e.note.length()>1000)throw new DomainException("INVALID_INPUT","备注过长");return Json.ok(r,e);}if("DELETE".equals(r.method)&&p.length==5){ShortlistEntry e=repo.shortlist(p[4]);if(e==null||!e.scenarioId.equals(s.id)||!e.actingClub.equals(acting))throw new DomainException("NOT_FOUND","候选不存在");repo.delete(e);return Json.ok(r,Json.map("deleted",true));}}
  throw new DomainException("NOT_FOUND","场景接口不存在");
 }
 /** Recruitment excludes our owned/playing players and unavailable registrations before pagination. */
 public ApiResponse recruitmentMarket(ApiRequest request,Actor actor,String actingClub){
  return scoutingMarket(request,actor,actingClub,Collections.<String>emptyList(),true);
 }
 /** Internal projection; does not change filters, eligibility, sorting or pagination. */
 public ApiResponse scoutingMarket(ApiRequest request,Actor actor,String actingClub,Collection<String> projected,boolean recruitment){
  Requests.method(request,"GET");String[] path=request.path.split("/");
  if(path.length!=4||!"scenarios".equals(path[1])||!"market".equals(path[3]))throw new DomainException("INVALID_INPUT","球探查询路径无效");
  Scenario s=access.scenario(path[2],actor,false);access.manager(s,actingClub,actor);
  for(String code:projected)cloud.football.service.support.ApprovedAttributeRange.requireApproved(code);
  return market(request,s,actor,recruitment?actingClub:null,projected);
 }
 static boolean recruitmentEligible(Registration reg,String club,String availability){return !club.equals(reg.owningClub)&&!club.equals(reg.playingClub)&&reg.activeLoanId==null&&reg.reservedOfferId==null&&Arrays.asList("AVAILABLE","FREE_AGENT").contains(availability);}
 private ApiResponse market(ApiRequest request,Scenario scenario,Actor actor){return market(request,scenario,actor,null);}
 private ApiResponse market(ApiRequest request,Scenario scenario,Actor actor,String excludedClub){
  return market(request,scenario,actor,excludedClub,Collections.<String>emptyList());
 }
 private ApiResponse market(ApiRequest request,Scenario scenario,Actor actor,String excludedClub,Collection<String> projected){
  MarketFilters filters=new MarketFilters(request);
  if(filters.needsAttributes()&&scenario.gameSnapshotId==null)
   throw new DomainException("DATASET_INVALID","场景未固定FC快照，不能按能力筛选或排序");
  // The FC adapter only exposes approved numeric codes and confirmed REAL identity links.
  Map<String,Map<String,BigDecimal>> attributeIndex=scenario.gameSnapshotId==null
   ?Collections.<String,Map<String,BigDecimal>>emptyMap()
   :game.marketAttributes(scenario.gameSnapshotId,scenario.identityMappingVersion);
  Map<String,cloud.football.ingestion.game.GamePositionDictionary.Profile> positionIndex=scenario.gameSnapshotId==null?Collections.<String,cloud.football.ingestion.game.GamePositionDictionary.Profile>emptyMap():game.marketPositions(scenario.gameSnapshotId);
  Map<String,cloud.football.ingestion.game.GameBioDictionary.Profile> biographies=scenario.gameSnapshotId==null?Collections.emptyMap():game.marketBiographies(scenario.gameSnapshotId,scenario.identityMappingVersion);
  Map<String,Integer> gameContractYears=scenario.gameSnapshotId==null?Collections.<String,Integer>emptyMap():game.marketContractYears(scenario.gameSnapshotId);
  Map<String,CatalogEntry> realPlayers=new HashMap<String,CatalogEntry>();
  Map<String,CatalogEntry> sourceClubs=new HashMap<String,CatalogEntry>();
  for(CatalogEntry entry:catalogRepository.entries(scenario.catalogPublicationId,"PLAYER",null,null,0,Integer.MAX_VALUE))
   realPlayers.put(entry.publicId,entry);
  if(filters.keyword()!=null)for(CatalogEntry entry:catalogRepository.entries(scenario.catalogPublicationId,"TEAM",null,null,0,Integer.MAX_VALUE))
   sourceClubs.put(entry.publicId,entry);
  Map<String,SimulationClub> clubs=new HashMap<String,SimulationClub>();
  for(SimulationClub club:repo.clubs(scenario.id))clubs.put(club.id,club);
  Map<String,SimulationPlayer> playerIndex=new HashMap<String,SimulationPlayer>();
  Map<String,SimulationPlayerProfile> profiles=new HashMap<String,SimulationPlayerProfile>();
  for(SimulationPlayerProfile profile:repo.profiles(scenario.id))profiles.put(profile.playerId,profile);
  Map<String,PlayerContract> signedContracts=new HashMap<String,PlayerContract>();
  for(PlayerContract contract:repo.contracts(scenario.id))if("ACTIVE".equals(contract.status))signedContracts.put(contract.playerId,contract);
  List<Transfer> contractTransfers=signedContracts.isEmpty()?Collections.<Transfer>emptyList():repo.transfers(scenario.id);Map<String,List<OfferAsset>> contractAssets=new HashMap<String,List<OfferAsset>>();for(Transfer transfer:contractTransfers)contractAssets.put(transfer.id,repo.assets(transfer.id));List<LoanAgreement> contractLoans=signedContracts.isEmpty()?Collections.<LoanAgreement>emptyList():repo.loanHistory(scenario.id);int contractDateTotal=0,contractDateKnown=0,contractYearOnly=0;
  Map<String,Registration> registrationIndex=new HashMap<String,Registration>();
  List<SimulationPlayer> scenarioPlayers=repo.players(scenario.id);
  Map<String,Map<String,BigDecimal>> simulatedValues=cloud.football.service.training.TrainingAttributeOverlay.apply(attributeIndex,training.bonuses(scenario.id),scenarioPlayers);
  List<MarketFilters.Candidate> selected=new ArrayList<MarketFilters.Candidate>();
  Set<String> availablePositions=new TreeSet<String>();
  Map<String,String> confirmedLinks=playerLinks==null?Collections.<String,String>emptyMap():playerLinks.confirmed(scenario);
  String targetId=request.parameter("targetPlayerId"),targetSource=request.parameter("targetSource");
  if((targetId!=null||targetSource!=null) && (targetId==null||targetId.trim().isEmpty()||
      !("REAL".equals(targetSource)||"GAME".equals(targetSource))))
   throw new DomainException("INVALID_INPUT","请选择有效的球员来源和编号");
  for(SimulationPlayer player:scenarioPlayers){
   if(targetId!=null&&!SimulationPlayerLinks.matchesTarget(player,targetSource,targetId,confirmedLinks))continue;
   Registration registration=repo.registration(player.id);
   if(registration==null)throw new DomainException("DATASET_INVALID","场景球员缺少模拟注册记录: "+player.id);
   SimulationClub club=clubs.get(registration.playingClub);
   CatalogEntry real="REAL".equals(player.originType)?realPlayers.get(player.subjectRef):null;
   cloud.football.ingestion.game.GamePositionDictionary.Profile gamePosition="GAME".equals(player.originType)?positionIndex.get(player.subjectRef):null;
   String position=real!=null?real.position:gamePosition==null?null:gamePosition.display();
   if(position==null||position.trim().isEmpty())availablePositions.add("UNKNOWN");
   else for(String raw:position.split("[,/;|]"))if(!raw.trim().isEmpty())availablePositions.add(raw.trim());
   Map<String,BigDecimal> values=simulatedValues.get(player.id);
   if(values==null)values=Collections.emptyMap();
   SimulationPlayerProfile profile=profiles.get(player.id);
   String availability=registration.reservedOfferId!=null?"NEGOTIATION_LOCKED"
    :registration.activeLoanId!=null?"LOANED_OUT"
    :registration.owningClub==null?profile!=null&&"FREE_AGENT".equals(profile.contractStatus)?"FREE_AGENT":"PENDING_REVIEW":"AVAILABLE";
   if(excludedClub!=null&&!recruitmentEligible(registration,excludedClub,availability))continue;
   MarketFilters.Candidate candidate=new MarketFilters.Candidate(player.id,player.subjectRef,player.displayName,
    registration.playingClub,club==null?null:club.name,club==null?null:club.leagueId,
    player.originType,position,availability,values);
   cloud.football.ingestion.game.GameBioDictionary.Profile bio=biographies.get(player.subjectRef);
   if(bio!=null){candidate.birthDate=bio.birthDate;candidate.gameJoinDate=bio.joinDate;candidate.preferredFoot=bio.preferredFoot;}
   candidate.age=profile==null?null:profile.age;candidate.ageSource=candidate.age==null?"UNKNOWN":"SIMULATED";
   if(candidate.age==null&&bio!=null){candidate.age=bio.ageAt(cloud.football.service.support.SystemTime.now(scenario),cloud.football.service.support.SystemTime.zone(scenario));if(candidate.age!=null)candidate.ageSource="GAME_BIRTH_DATE_AT_SYSTEM_DATE";}candidate.annualSalary=profile==null?null:profile.annualSalary;
   candidate.contractStatus=profile==null?"UNKNOWN":profile.contractStatus;
   PlayerContract signed=signedContracts.get(player.id);
   candidate.gameContractEndYear="GAME".equals(player.originType)?gameContractYears.get(player.subjectRef):null;candidate.releaseClauseAmount=profile==null?null:profile.releaseClauseAmount;
   if(signed!=null&&signed.clubId.equals(registration.playingClub)){
    candidate.contractStatus="CONTRACTED";candidate.annualSalary=signed.annualSalary;
    candidate.contractYears=signed.years;candidate.squadRole=signed.squadRole;candidate.signingFee=signed.signingFee;candidate.agentFee=signed.agentFee;SimulationContractDates.Dates dates=SimulationContractDates.resolve(signed,registration.playingClub,cloud.football.service.support.SystemTime.now(scenario),contractTransfers,contractAssets,contractLoans,cloud.football.service.support.SystemTime.zone(scenario));candidate.contractStartAt=dates.startAt;candidate.contractEndAt=dates.endAt;candidate.contractDaysRemaining=dates.daysRemaining;candidate.contractDateSource=dates.source;candidate.contractDateEvidence=dates.evidenceId;
   }
   candidate.simulatedValue=profile!=null&&profile.simulatedValue!=null?profile.simulatedValue:TradeMath.valuation(values.get("overallrating"),values.get("potential"));
   CatalogEntry sourceClub=club==null?null:sourceClubs.get(club.sourceTeamId);
   if(!filters.matchesWithoutContractDays(candidate,sourceClub!=null&&CatalogSearch.nameMatches(sourceClub,filters.keyword())))continue;
   contractDateTotal++;if(candidate.contractEndAt!=null)contractDateKnown++;else if(candidate.gameContractEndYear!=null)contractYearOnly++;if(!filters.matchesContractDays(candidate))continue;
   selected.add(candidate);playerIndex.put(player.id,player);registrationIndex.put(player.id,registration);
  }
  Collections.sort(selected,filters.comparator());
  int page=Requests.page(request),size=Requests.size(request),total=selected.size();
  long offset=((long)page-1L)*size;
  int from=(int)Math.min(offset,total),to=Math.min(total,from+size);
  List<Object> out=new ArrayList<Object>();
  for(MarketFilters.Candidate candidate:selected.subList(from,to)){
   SimulationPlayer player=playerIndex.get(candidate.id);
   Registration registration=registrationIndex.get(candidate.id);
   SimulationPlayerProfile profile=profiles.get(candidate.id);
   Map<String,Object> displayed=new LinkedHashMap<String,Object>();
   for(String code:filters.codes())displayed.put(code,candidate.attributes.get(code));
   displayed.put("overallrating",candidate.attributes.get("overallrating"));
   displayed.put("potential",candidate.attributes.get("potential"));
   for(String code:projected)displayed.put(code,candidate.attributes.get(code));
   if(!displayed.containsKey(filters.sortBy)&&candidate.attributes.containsKey(filters.sortBy))
    displayed.put(filters.sortBy,candidate.attributes.get(filters.sortBy));
   Map<String,Object> missing=Json.map("position",candidate.position==null,
    "overallrating",candidate.attributes.get("overallrating")==null,
    "potential",candidate.attributes.get("potential")==null,
    "contract","UNKNOWN".equals(candidate.contractStatus),"age",candidate.age==null,"marketValue",true,"wage",candidate.annualSalary==null);
   BigDecimal overall=candidate.attributes.get("overallrating"),potential=candidate.attributes.get("potential");
   BigDecimal simulatedValuation=candidate.simulatedValue;
   cloud.football.ingestion.game.GamePositionDictionary.Profile gamePosition="GAME".equals(player.originType)?positionIndex.get(player.subjectRef):null;
   out.add(Json.map("id",player.id,"name",player.displayName,"subjectRef",player.subjectRef,
    "playerProfile",SimulationPlayerLinks.profile(scenario,player,confirmedLinks),"originType",player.originType,"owningClub",registration.owningClub,"playingClub",registration.playingClub,
    "clubName",candidate.clubName,"leagueId",candidate.leagueId,"position",candidate.position,
    "positionOrigin",candidate.position==null?"UNKNOWN":gamePosition==null?"REAL_SOURCE":"GAME_FC26",
    "primaryPosition",gamePosition==null?null:gamePosition.primary,"secondaryPositions",gamePosition==null?Collections.emptyList():gamePosition.secondary,
    "positionComplete",gamePosition==null?candidate.position!=null:gamePosition.complete,
    "unresolvedPositionCodes",gamePosition==null?Collections.emptyMap():gamePosition.unresolved,
    "positionDictionary",gamePosition==null?null:cloud.football.ingestion.game.GamePositionDictionary.VERSION,
    "positionEvidence",gamePosition==null?null:cloud.football.ingestion.game.GamePositionDictionary.EVIDENCE,
    "activeLoanId",registration.activeLoanId,"reservedOfferId",registration.reservedOfferId,
    "version",registration.version,"availability",candidate.availability,
    "contractStatus",candidate.contractStatus,"contractSource",signedContracts.containsKey(player.id)&&signedContracts.get(player.id).clubId.equals(registration.playingClub)?"SIMULATED_SIGNED_CONTRACT":profile==null?"UNKNOWN":profile.source,
    "contractStartAt",candidate.contractStartAt==null?null:java.time.Instant.ofEpochMilli(candidate.contractStartAt).toString(),"contractEndAt",candidate.contractEndAt==null?null:java.time.Instant.ofEpochMilli(candidate.contractEndAt).toString(),"contractDaysRemaining",candidate.contractDaysRemaining,"contractDateSource",candidate.contractDateSource,"contractDateEvidence",candidate.contractDateEvidence,"contractYears",candidate.contractYears,"squadRole",candidate.squadRole,"signingFee",candidate.signingFee,"agentFee",candidate.agentFee,
    "gameContractEndYear",candidate.gameContractEndYear,"gameContractYearSource",candidate.gameContractEndYear==null?"UNKNOWN":"GAME_FC26_SNAPSHOT_YEAR_ONLY",
    "age",candidate.age,"ageSource",candidate.ageSource,
    "birthDate",candidate.birthDate==null?null:candidate.birthDate.toString(),"gameJoinDate",candidate.gameJoinDate==null?null:candidate.gameJoinDate.toString(),"preferredFoot",candidate.preferredFoot,
    "biographySource",candidate.birthDate==null&&candidate.gameJoinDate==null&&candidate.preferredFoot==null?"UNKNOWN":"GAME_FC26_SNAPSHOT","biographyDictionary",cloud.football.ingestion.game.GameBioDictionary.VERSION,"biographyEvidence",cloud.football.ingestion.game.GameBioDictionary.EVIDENCE,
    "annualSalary",candidate.annualSalary,"releaseClauseAmount",profile==null?null:profile.releaseClauseAmount,
    "canEditSimulationProfile",scenario.ownerId.equals(actor.id),"evidenceRef",player.evidenceRef,
    "gameAttributes",displayed,"gameAttributeSource",scenario.gameSnapshotId,
    "simulatedValuation",simulatedValuation.toPlainString(),"valuationCurrency","GBP",
    "valuationSource",profile!=null&&profile.simulatedValue!=null?"SIMULATED_USER":overall==null?"SIMULATED_DEFAULT":"SIMULATED_FROM_GAME_RATING",
    "valuationRuleVersion","SIM_VALUATION_V1",
    "missing",missing,"context","SIMULATION"));
  }
  return Json.ok(request,out,Json.map("page",page,"pageSize",size,"total",total,
   "sortBy",filters.sortBy,"sortDirection",filters.sortDirection,
   "contractDateCoverage",Json.map("totalBeforeDaysFilter",contractDateTotal,"knownDates",contractDateKnown,"unknownDates",contractDateTotal-contractDateKnown,"gameYearOnly",contractYearOnly,"simulationClock",java.time.Instant.ofEpochMilli(cloud.football.service.support.SystemTime.now(scenario)).toString(),"currentDate",cloud.football.service.support.SystemTime.today(scenario).toString(),"timeZone",cloud.football.service.support.SystemTime.zone(scenario).getId(),"timeSource","SYSTEM","dayBasis","SYSTEM_LOCAL_CALENDAR_DAYS","note","合同起止日保留成交历史及约定年限，剩余天数按电脑系统日期计算；FC到期年份不是完整日期，不换算为6月30日或其他具体日，不自动到期执行。"),"availablePositions",availablePositions,"attributeSnapshotId",scenario.gameSnapshotId,
   "attributeDictionary","FC26-DIRECT-1","context","SIMULATION"),Collections.emptyList());
 }
 private ApiResponse create(ApiRequest r,Actor a,JsonNode b){publicationService.lockMappingRegistry();String sourceType=b.path("initializationSource").asText("REAL");if(!Arrays.asList("REAL","GAME").contains(sourceType))throw new DomainException("INVALID_INPUT","初始化来源须为REAL或GAME");String workspace=Requests.text(b,"workspaceId");identity.requireWorkspace(a,workspace);if(!b.path("confirmInitialMembership").asBoolean(false))throw new DomainException("INVALID_INPUT","须确认赛季资料仅用于设定模拟初始归属");String publication=r.parameter("catalogPublicationId");if(publication==null)throw new DomainException("DATASET_INVALID","尚无已发布目录");List<Map<String,Object>> teams=sourceType.equals("GAME")?game.simulationTeams(r.parameter("gameSnapshotId")):catalog.simulationTeams(publication);if(teams.isEmpty())throw new DomainException("DATASET_INVALID","目录无球队");Scenario s=new Scenario();s.id=id("scenario-");s.workspaceId=workspace;s.ownerId=a.id;s.name=Requests.text(b,"name");if(s.name.length()>150)throw new DomainException("INVALID_INPUT","名称过长");s.catalogPublicationId=publication;s.gameSnapshotId=r.parameter("gameSnapshotId");if(s.gameSnapshotId!=null){ApiRequest check=new ApiRequest();check.method="GET";check.path="/game/attribute-definitions";check.query.put("snapshotId",s.gameSnapshotId);check.requestId=r.requestId;game.handle(check,a);}s.identityMappingVersion=r.parameter("identityMappingVersion")==null?"UNMATCHED_V1":r.parameter("identityMappingVersion");s.simulationClock=cloud.football.service.support.SystemTime.now();cloud.football.service.support.SystemTime.capture(s);repo.save(s);Map<String,String> clubMap=new HashMap<String,String>();
  String[] personalities={"PRAGMATIC","HARDLINE","FINANCE_DRIVEN","TALENT_DEVELOPER","RELATIONSHIP_DRIVEN"};
  for(Map<String,Object> t:teams){SimulationClub c=new SimulationClub();c.id=id("club-");c.scenarioId=s.id;c.sourceTeamId=(String)t.get("id");c.name=(String)t.get("name");c.leagueId=(String)t.get("leagueId");c.seasonId=(String)t.get("seasonId");c.personality=personalities[Math.floorMod(c.sourceTeamId.hashCode(),personalities.length)];repo.save(c);clubMap.put(c.sourceTeamId,c.id);if(b.path("manageAllClubs").asBoolean(false)){ClubManager m=new ClubManager();m.id=c.id+"|"+a.id;m.scenarioId=s.id;m.clubId=c.id;m.userId=a.id;repo.save(m);}}
  for(Map<String,Object> source:sourceType.equals("GAME")?game.simulationPlayers(s.gameSnapshotId):catalog.simulationPlayers(publication)){SimulationPlayer p=new SimulationPlayer();p.id=id("sim-player-");p.scenarioId=s.id;p.subjectRef=(String)source.get("id");p.identityKey=p.subjectRef;p.displayName=(String)source.get("displayName");p.originType=sourceType;p.evidenceRef=sourceType.equals("GAME")?s.gameSnapshotId:(String)source.get("evidenceRef");repo.save(p);Registration reg=new Registration();reg.playerId=p.id;reg.scenarioId=s.id;reg.owningClub=clubMap.get(source.get("teamId"));reg.playingClub=reg.owningClub;repo.save(reg);MembershipHistory h=new MembershipHistory();h.id=id("membership-");h.scenarioId=s.id;h.playerId=p.id;h.owningClub=reg.owningClub;h.playingClub=reg.playingClub;h.validFrom=cloud.football.service.support.SystemTime.now(s);h.reason="INITIAL_SETTING";repo.save(h);}
  identities.audit(a.id,"CREATE_SCENARIO",s.id,r.requestId);return Json.ok(r,SimulationViews.scenario(s));
 }
 private ApiResponse paged(ApiRequest r,List<Object> list){int page=Requests.page(r),size=Requests.size(r),start=Math.min((page-1)*size,list.size());return Json.ok(r,list.subList(start,Math.min(start+size,list.size())),Json.map("page",page,"pageSize",size,"total",list.size(),"context","SIMULATION"),Collections.emptyList());}
}
