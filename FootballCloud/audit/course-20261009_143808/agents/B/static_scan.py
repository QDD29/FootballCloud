from pathlib import Path
import json,re,xml.etree.ElementTree as E,hashlib,datetime
base=Path(__file__).parent;root=base/'isolated-src'
ns={'m':'http://maven.apache.org/POM/4.0.0'}
modules=json.loads((base/'source-inventory.json').read_text(encoding='utf-8'))['modules']
dependencies={};facts=[]
for m in modules:
    pom=E.parse(root/m/'pom.xml').getroot()
    dependencies[m]=[d.find('m:artifactId',ns).text for d in pom.findall('m:dependencies/m:dependency',ns) if d.find('m:groupId',ns).text=='cloud.football']
    for f in sorted((root/m/'src/main').rglob('*')):
        if f.suffix not in ('.java','.js','.xml','.html','.sql'):continue
        text=f.read_text(encoding='utf-8-sig'); lines=text.splitlines()
        for i,line in enumerate(lines,1):
            flags=[]
            if f.suffix=='.java':
                for marker in ['@EJB','@Stateless','@Remote','@PersistenceContext','@TransactionAttribute','@Asynchronous','PESSIMISTIC_WRITE','@Version']:
                    if marker in line:flags.append(marker)
            if re.search(r'\b(Cloud|ICloudService|produce|PortalBuilder|UserFacade)\b',line):flags.append('course_pattern_name')
            if m=='football-portal' and re.search(r'cloud\.football\.(persistence|domain|service)|java\.sql|EntityManager|DriverManager|Repository|jdbc:',line):flags.append('portal_forbidden_dependency_candidate')
            if flags:facts.append({'path':str(f.relative_to(root)),'line':i,'markers':flags,'text':line})
cycle=[]
def walk(m,stack):
    if m in stack:cycle.append(stack+[m]);return
    for d in dependencies.get(m,[]):walk(d,stack+[m])
for m in modules:walk(m,[])
classes=[p for m in modules for p in (root/m/'src/main').rglob('*.java')]
patterns={term:[str(p.relative_to(root)) for p in classes if re.search(r'\b(?:class|interface)\s+'+term+r'\b',p.read_text(encoding='utf-8-sig'))] for term in ['Cloud','ICloudService','CloudServiceFactory','PortalBuilder','UserFacade']}
produce=[str(p.relative_to(root)) for p in classes if re.search(r'\bproduce\s*\(',p.read_text(encoding='utf-8-sig'))]
front=[p for p in (root/'football-portal/src/main/webapp').rglob('*') if p.suffix in ['.js','.html']]
nav=[str(p.relative_to(root)) for p in front if re.search(r'[/]navigation\b',p.read_text(encoding='utf-8-sig'))]
tests=[p for m in modules for p in (root/m/'src/test').rglob('*.java')]
testinfo=[{'path':str(p.relative_to(root)),'test_methods':p.read_text(encoding='utf-8-sig').count('@Test'),'database_or_network_candidates':bool(re.search('DriverManager|InitialContext|HttpURLConnection|java.sql|Jdbc|executeUpdate',p.read_text(encoding='utf-8-sig')))} for p in tests]
result={'timestamp':datetime.datetime.now().astimezone().isoformat(),'scope':'Eight modules source snapshot, excludes original target/.runtime/audit/docs and external installation libraries','module_dependencies':dependencies,'dependency_cycles':cycle,'course_types':patterns,'produce_method_candidates':produce,'frontend_navigation_endpoint_consumers':nav,'portal_forbidden_dependency_candidates':[x for x in facts if 'portal_forbidden_dependency_candidate' in x['markers']],'facts':facts,'test_inventory':testinfo,'jpa_entity_count':sum('@Entity' in p.read_text(encoding='utf-8-sig') for p in classes),'repository_count':sum(p.stem.endswith('Repository') for p in classes)}
(base/'static-results.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps({k:result[k] for k in ['module_dependencies','dependency_cycles','course_types','produce_method_candidates','frontend_navigation_endpoint_consumers','portal_forbidden_dependency_candidates','jpa_entity_count','repository_count']},ensure_ascii=False))
