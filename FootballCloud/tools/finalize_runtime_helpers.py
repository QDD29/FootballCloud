from pathlib import Path
p=Path(__file__).resolve().parents[1]/'tools/prepare_runtime.py'
s=p.read_text(encoding='utf-8');start=s.index("standalone=RUN/");end=s.index('# Tomcat project base',start)
s=s[:start]+"# Preserve default XML namespaces for WildFly 10 compatibility.\nimport runpy\nrunpy.run_path(str(ROOT/'tools/write_wildfly_config.py'))\n"+s[end:]
s=s.replace("print('Project runtime configuration created; secret values not printed.')",'''def prop(v):return ''.join('\\\\u%04x'%ord(ch) if ord(ch)>127 else ch.replace('\\\\','\\\\\\\\') for ch in v)
(LOCAL/'portal.properties').write_text('provider.url=http-remoting://127.0.0.1:8080\\nusername='+config['ejbUser']+'\\npassword='+config['ejbPassword']+'\\nuploads='+prop(config['uploads'])+'\\n',encoding='ascii')
print('Project runtime configuration created; secret values not printed.')''')
p.write_text(s,encoding='utf-8')
root=p.parents[1]
p=root/'football-services/src/main/java/cloud/football/service/provenance/PublicationServiceBean.java'
s=p.read_text(encoding='utf-8');needle='TransferRules.version(i.version,Requests.version(b));i.decision='
repl='ImportBatch reviewBatch=repo.batch(i.batchId);if(!"REVIEW_REQUIRED".equals(reviewBatch.status)||!"OPEN".equals(i.status))throw new DomainException("VERSION_CONFLICT","此批次或审查项已不在待审查状态");TransferRules.version(i.version,Requests.version(b));i.decision='
assert needle in s;s=s.replace(needle,repl);p.write_text(s,encoding='utf-8')
p=root/'football-services/src/main/java/cloud/football/service/simulation/ScenarioServiceBean.java'
s=p.read_text(encoding='utf-8')
s=s.replace('List<Object> out=new ArrayList<Object>();for(SimulationPlayer player:', 'Map<String,Map<String,java.math.BigDecimal>> attributeIndex=filters.hasAttributes()?game.marketAttributes(s.gameSnapshotId,s.identityMappingVersion):Collections.<String,Map<String,java.math.BigDecimal>>emptyMap();List<Object> out=new ArrayList<Object>();for(SimulationPlayer player:')
old='java.math.BigDecimal value=player.originType.equals("GAME")?game.approvedAttribute(s.gameSnapshotId,player.subjectRef,code):game.approvedAttributeForReal(s.gameSnapshotId,player.subjectRef,s.identityMappingVersion,code);'
new='Map<String,java.math.BigDecimal> values=attributeIndex.get(player.subjectRef);java.math.BigDecimal value=values==null?null:values.get(code);'
assert old in s;s=s.replace(old,new);p.write_text(s,encoding='utf-8')
print('Hardened reusable setup, conflict review state and batched market attributes')
