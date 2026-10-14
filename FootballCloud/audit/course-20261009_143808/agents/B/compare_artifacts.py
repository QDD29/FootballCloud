from pathlib import Path
import zipfile,io,hashlib,json,struct,datetime,xml.etree.ElementTree as ET
base=Path(__file__).parent;project=base.parents[3]
def digest(data):return hashlib.sha256(data).hexdigest()
def inspect(path):
    classes={};projectclasses={};resources={};contents=[]
    def walk(z,prefix=''):
        for name in z.namelist():
            if name.endswith('.jar'):
                with zipfile.ZipFile(io.BytesIO(z.read(name))) as nested:walk(nested,prefix+name+'!/')
            elif name.endswith('.class'):
                data=z.read(name);key=prefix+name;classes[key]=digest(data)
                if name.startswith('cloud/football/') or name.startswith('WEB-INF/classes/cloud/football/'):
                    projectclasses[key]={'sha256':digest(data),'major':struct.unpack('>H',data[6:8])[0]}
            elif name.endswith('persistence.xml') or name.endswith('web.xml') or name.endswith('context.xml') or name.endswith('historical-attribution.tsv'):
                resources[prefix+name]=digest(z.read(name))
    with zipfile.ZipFile(path) as z:
        contents=z.namelist();walk(z)
    return {'path':str(path),'size':path.stat().st_size,'sha256':digest(path.read_bytes()),'class_count':len(classes),'project_class_count':len(projectclasses),'classes':classes,'project_classes':projectclasses,'resources':resources,'top_level_entries':contents}
def compare(a,b,key):
    left,right=a[key],b[key]
    return {'left_only':sorted(set(left)-set(right)),'right_only':sorted(set(right)-set(left)),'different':[k for k in left if k in right and left[k]!=right[k]],'equal_count':sum(k in right and left[k]==right[k] for k in left)}
results={}
for label,module,filename,deploy in [('portal','football-portal','football-portal.war','.runtime/tomcat/webapps/football-portal.war'),('paas','football-paas','football-paas.ear','.runtime/wildfly/deployments/football-paas.ear')]:
    current=inspect(base/'isolated-src'/module/'target'/filename);deployed=inspect(project/deploy)
    results[label]={'current':{k:v for k,v in current.items() if k!='classes'},'deployed':{k:v for k,v in deployed.items() if k not in ['classes','project_classes','top_level_entries']},'class_comparison':compare(current,deployed,'classes'),'project_class_comparison':compare(current,deployed,'project_classes'),'resource_comparison':compare(current,deployed,'resources')}
snapshot=json.loads((base/'source-inventory.json').read_text(encoding='utf-8'))
changed=[str(x['path']) for x in snapshot['snapshot_inputs'] if digest((project/x['path']).read_bytes())!=x['sha256']]
testsets=[]
for module in snapshot['modules']:
    for p in (base/'isolated-src'/module/'target/surefire-reports').glob('TEST-*.xml'):
        r=ET.parse(p).getroot();testsets.append({'module':module,'suite':r.get('name'),'tests':int(r.get('tests')),'failures':int(r.get('failures')),'errors':int(r.get('errors')),'skipped':int(r.get('skipped')),'file':str(p.relative_to(base)),'separate_live_IT':r.get('name','').endswith('RealApiIT')})
out={'timestamp':datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=8))).isoformat(),'scope':'New isolated build vs currently deployed archives; project source snapshot guard; no DB writes or deployment','artifacts':results,'source_snapshot_guard':{'count':len(snapshot['snapshot_inputs']),'changed':changed},'test_sets':testsets,'default_suite_totals':{k:sum(x[k] for x in testsets if not x['separate_live_IT']) for k in ['tests','failures','errors','skipped']},'separate_live_IT_totals':{k:sum(x[k] for x in testsets if x['separate_live_IT']) for k in ['tests','failures','errors','skipped']}}
(base/'artifact-comparison.json').write_text(json.dumps(out,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps({'artifacts':{label:{key:v[key] for key in ['class_comparison','project_class_comparison','resource_comparison']} for label,v in results.items()},'source_changes':changed,'default_suite_totals':out['default_suite_totals'],'live_IT_totals':out['separate_live_IT_totals']},ensure_ascii=False))
