from pathlib import Path
import shutil, hashlib, json, re, datetime, xml.etree.ElementTree as ET
root=Path(r'D:\云服务工程项目\FootballCloud')
out=root/'audit/course-20261009_143808/agents/B'
isolated=out/'isolated-src'
modules=['football-contracts','football-domain','football-ingestion','football-persistence','football-services','football-portal','football-paas','football-integration-tests']
inputs=[]
for file in [root/'pom.xml']+[p for m in modules for p in (root/m).rglob('*') if p.is_file() and ('src' in p.relative_to(root/m).parts or p.name=='pom.xml')]+list((root/'tools').glob('test_*.cjs')):
    rel=file.relative_to(root); target=isolated/rel
    target.parent.mkdir(parents=True,exist_ok=True); shutil.copyfile(file,target)
    inputs.append({'path':str(rel),'bytes':file.stat().st_size,'sha256':hashlib.sha256(file.read_bytes()).hexdigest()})
cache=Path(r'C:\Users\19148\AppData\Local\Temp\footballcloud-m2')
shutil.copytree(cache,out/'m2-cache',dirs_exist_ok=True)
inventory=[]; numbered=[]
for m in modules:
    for f in sorted((root/m).rglob('*.java')):
        if 'target' in f.relative_to(root/m).parts: continue
        text=f.read_text(encoding='utf-8-sig'); rel=str(f.relative_to(root)); production='src\\main' in rel
        inventory.append({'path':rel,'production':production,'lines':len(text.splitlines()),'sha256':hashlib.sha256(f.read_bytes()).hexdigest(),'declared_types':re.findall(r'\b(?:class|interface|enum)\s+(\w+)',text),'local_EJB':bool(re.search('@(?:Stateless|Singleton)',text)),'EJB_refs':re.findall(r'@EJB\s+private\s+([\w.<>]+)\s+(\w+)',text),'persistence_context':'@PersistenceContext' in text,'test_count':text.count('@Test')})
        numbered.append('\n## '+rel+'\n'+ '\n'.join(f'{i:4}: {line}' for i,line in enumerate(text.splitlines(),1)))
(out/'source-inventory.json').write_text(json.dumps({'timestamp':datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=8))).isoformat(),'actual_execution_config':{'model':'gpt-6.1-sol','reasoning_effort':'high','source':'spawn tool settings as communicated by parent; subagent tool runtime does not expose independent model introspection'},'modules':modules,'snapshot_inputs':inputs,'java_inventory':inventory},ensure_ascii=False,indent=2),encoding='utf-8')
(out/'source-numbered.txt').write_text('\n'.join(numbered),encoding='utf-8')
print(json.dumps({'source_files':len(inputs),'bytes':sum(x['bytes'] for x in inputs),'java_files':len(inventory),'production_java':sum(x['production'] for x in inventory),'test_methods':sum(x['test_count'] for x in inventory),'cache_files':sum(p.is_file() for p in (out/'m2-cache').rglob('*'))},ensure_ascii=False))
