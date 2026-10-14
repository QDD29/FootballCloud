from pathlib import Path
root=Path(__file__).resolve().parents[1]
p=root/'football-services/src/main/java/cloud/football/service/provenance/PublicationServiceBean.java'
s=p.read_text(encoding='utf-8')
old='if(r.parameter("mappingVersion")==null&&r.parameter("identityMappingVersion")!=null)r.query.put("mappingVersion",r.parameter("identityMappingVersion"));}'
new=old[:-1]+'''if(!r.path.startsWith("/admin/")){
 checkPublished(r.parameter("realPublicationId"),"REAL");checkPublished(r.parameter("catalogPublicationId"),"REAL","CATALOG");
 checkPublished(r.parameter("gameSnapshotId"),"GAME");checkPublished(r.parameter("snapshotId"),"GAME");
 }}'''
assert old in s;s=s.replace(old,new)
# External code can validate a lineup's stored context as well as request-level versions.
s=s.replace('private void checkPublished(', 'public void checkPublished(')
p.write_text(s,encoding='utf-8')
p=root/'football-services/src/main/java/cloud/football/service/personal/PersonalServiceBean.java'
s=p.read_text(encoding='utf-8').replace('@EJB private PersonalRepository repo;', '@EJB private cloud.football.persistence.identity.IdentityRepository identities;@EJB private cloud.football.service.provenance.PublicationServiceBean publication;@EJB private PersonalRepository repo;')
s=s.replace('Requests.method(r,"POST");String type=', 'Requests.method(r,"POST");identities.lock(identities.find(actor.id));String type=')
needle='Scenario scenario=null;if(p.contextType.equals("SIMULATION"))'
s=s.replace(needle,'if(p.contextType.equals("REAL"))publication.checkPublished(p.contextId,"REAL","CATALOG");else if(p.contextType.equals("GAME"))publication.checkPublished(p.contextId,"GAME");'+needle)
p.write_text(s,encoding='utf-8')
p=root/'football-persistence/src/main/java/cloud/football/persistence/identity/IdentityRepository.java'
s=p.read_text(encoding='utf-8').replace('em.lock(u,LockModeType.PESSIMISTIC_WRITE);','em.refresh(u,LockModeType.PESSIMISTIC_WRITE);')
p.write_text(s,encoding='utf-8')
print('Applied publication, personal context and user locking fixes')
