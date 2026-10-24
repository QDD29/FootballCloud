"""Reproducible share bundle: working source + original resources; never private runtime state."""
import hashlib, json, re, zipfile
from datetime import datetime
from zoneinfo import ZoneInfo
import argparse, os
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
WORK=ROOT.parent
OUT=WORK/'交付包'; OUT.mkdir(exist_ok=True)
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('--name', default='FootballCloud_完整项目与交接_'+datetime.now(ZoneInfo('Asia/Hong_Kong')).strftime('%Y%m%d_%H%M%S'))
args=parser.parse_args()
NAME=args.name
if not re.fullmatch(r'[\w-]+',NAME): raise SystemExit('Use a simple bundle name without directory separators.')
PREFIX=NAME+'/'
TARGET=OUT/(NAME+'.zip')
if TARGET.exists(): raise SystemExit('Bundle already exists; choose a new delivery name instead of overwriting.')

def sha(path):
    h=hashlib.sha256()
    with path.open('rb') as f:
        for b in iter(lambda:f.read(1024*1024),b''): h.update(b)
    return h.hexdigest()

blocked={'.git','.local','.runtime','.m2','target','__pycache__','node_modules'}
integration_reports={'real-api.json','real-api-acceptance.json','game-api.json','security-api.json',
 'simulation-api.json','transfer-edges.json','publication-api.json','publication-rollback.json',
 'import-restart-qa.json','service-restart.json','mapping-boundary.json','architecture.json','browser-e2e.json','delivery-audit.json'}
files={}; exclusions=[]

def iter_files(base):
    repeat={'isolated-src','isolated-build','isolated-project','isolated-test','extracted','rendered_pages','pages','ocr_pages','previews','rendered','ocr'}
    for folder, dirs, names in os.walk(base, followlinks=False):
        kept=[]
        for name in dirs:
            path=Path(folder)/name
            if name in blocked or path.is_symlink() or ('audit' in path.parts and name in repeat):
                exclusions.append({'path':path.relative_to(WORK).as_posix()+'/', 'reason':'private/build/cache or repeat-render directory; descendants omitted'})
            else: kept.append(name)
        dirs[:]=kept
        for name in names: yield Path(folder)/name


for base in [ROOT,WORK/'output',WORK/'release',WORK/'足球云数据',WORK/'球员球队联赛资源数据',WORK/'老师下发的参考资料和作业']:
    for path in iter_files(base):
        rel=path.relative_to(WORK)
        if not path.is_file(): continue
        reason=None
        if path.is_symlink(): reason='symbolic link'
        elif base==ROOT and 'audit' in rel.parts and re.search(r'password|private|cookie|session|credential',path.name,re.I): reason='private authentication or session evidence'
        elif base==ROOT and 'audit' in rel.parts and path.suffix.lower()=='.sql': reason='database dump or isolated SQL; migrations provided in source'
        elif blocked.intersection(rel.parts): reason='private/build/cache directory'
        elif path.suffix.lower() in ('.pyc','.pid'): reason='cache/process file'
        elif path.suffix.lower()=='.log' and 'delivery-20261013' not in rel.parts: reason='runtime/build log'
        elif base==ROOT and 'audit' in rel.parts:
            a=path.relative_to(ROOT/'audit')
            if a.parts[0]=='integration' and path.name not in integration_reports: reason='private or transient integration state'
            elif a.parts[0]=='references' and path.suffix.lower() not in ('.md','.json','.csv','.txt','.py','.ps1'): reason='derived reference media; originals included in fc界面.zip'
            elif any(x in a.parts for x in ('extracted','rendered_pages','pages','ocr_pages')): reason='derived extraction; original documents included'
            elif a.parts[0]=='course-20260928' and path.suffix.lower() in ('.png','.jpg','.jpeg','.pdf'): reason='rendered course copy; original documents included'
        if reason:
            exclusions.append({'path':rel.as_posix(),'reason':reason})
        else: files[rel.as_posix()]=path
for name in ['启动足球云.cmd','README.md','RESOURCE_USAGE.md','.gitignore','.gitattributes']:
    files[name]=WORK/name
files['artifacts/football-portal.war']=ROOT/'football-portal/target/football-portal.war'
files['artifacts/football-paas.ear']=ROOT/'football-paas/target/football-paas.ear'
cfg=json.loads((ROOT/'.local/runtime.json').read_text(encoding='utf-8'))
files['artifacts/mysql-connector-java-5.1.49.jar']=Path(cfg['wildflyBase'])/'deployments/mysql-connector-java-5.1.49.jar'

# Scan known private values without logging the values themselves.
secret_values=set()
def collect(obj):
    if isinstance(obj,dict):
        for k,v in obj.items():
            if re.search(r'password|secret|token',k,re.I) and not k.lower().endswith('file') and isinstance(v,str) and len(v)>=12:
                secret_values.add(v.encode())
            else: collect(v)
    elif isinstance(obj,list):
        for v in obj: collect(v)
for f in (ROOT/'.local').glob('*.json'):
    try: collect(json.loads(f.read_text(encoding='utf-8-sig')))
    except (ValueError,UnicodeError): pass
for f in (ROOT/'.local').glob('*password*.txt'):
    v=f.read_text(encoding='utf-8-sig').strip()
    if len(v)>=12: secret_values.add(v.encode())
def check_bytes(name,data):
    if any(value in data for value in secret_values):
        raise RuntimeError('Private credential detected in '+name+'; package aborted')
for name,path in list(files.items()):
    if path.suffix.lower() in ('.md','.json','.csv','.txt','.py','.ps1','.xml','.java','.js','.html','.properties','.log','.sql','.ini','.yml','.yaml'):
        data=path.read_bytes()
        if any(value in data for value in secret_values) and '/audit/' in name:
            exclusions.append({'path':name,'reason':'known private credential detected in audit evidence'})
            del files[name]
            continue
        check_bytes(name,data)
    elif name.startswith('artifacts/'):
        with zipfile.ZipFile(path) as z:
            for member in z.namelist():
                if not member.endswith('/'):
                    check_bytes(name+'!'+member,z.read(member))

verifier='''from pathlib import Path
import hashlib
root=Path(__file__).resolve().parent
failures=[]; checked=0
for line in (root/'MANIFEST.sha256').read_text(encoding='utf-8').splitlines():
    expected,name=line.split('  ',1)
    path=(root/name).resolve()
    if not path.is_relative_to(root) or not path.is_file(): failures.append(name); continue
    digest=hashlib.sha256()
    with path.open('rb') as stream:
        for block in iter(lambda:stream.read(1048576),b''): digest.update(block)
    if digest.hexdigest()!=expected: failures.append(name)
    checked+=1
print('Checked:',checked,'Failures:',len(failures))
for name in failures: print('FAILED:',name)
raise SystemExit(1 if failures else 0)
'''
generated={'verify_package.py':verifier.encode('utf-8')}
inventory=[{'path':n,'bytes':p.stat().st_size,'sha256':sha(p)} for n,p in sorted(files.items())]
missing_references=[n for n in ['球员球队联赛资源数据/fc界面.zip'] if not (WORK/n).is_file()]
contents={'createdAt':datetime.now(ZoneInfo('Asia/Hong_Kong')).isoformat(),'workingTreeIncluded':True,
          'originalDataAndReferencesIncluded':not missing_references,
          'missingOptionalReferenceArchives':missing_references,'privateRuntimeExcluded':True,
          'thirdPartyInstallersIncluded':False,'files':inventory,'excluded':exclusions,
          'generatedFiles':['verify_package.py','PACKAGE_CONTENTS.json','MANIFEST.sha256'],
          'knownCredentialScan':'PASS; no known local private values in included text or deployable contents'}
generated['PACKAGE_CONTENTS.json']=json.dumps(contents,ensure_ascii=False,indent=2).encode('utf-8')
hashes={v['path']:v['sha256'] for v in inventory}
hashes.update({n:hashlib.sha256(b).hexdigest() for n,b in generated.items()})
generated['MANIFEST.sha256']=''.join(h+'  '+n+'\n' for n,h in sorted(hashes.items())).encode('utf-8')
print('Packing',len(files),'files;',round(sum(p.stat().st_size for p in files.values())/1024**2,1),'MiB inputs',flush=True)
with zipfile.ZipFile(TARGET,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=6,allowZip64=True) as z:
    for n,p in sorted(files.items()):
        compressed=p.suffix.lower() in ('.zip','.png','.jpg','.jpeg','.war','.ear','.jar','.pptx','.docx')
        z.write(p,PREFIX+n,compress_type=zipfile.ZIP_STORED if compressed else zipfile.ZIP_DEFLATED)
    for n,b in generated.items(): z.writestr(PREFIX+n,b)
print('Verifying every member against SHA-256 manifest...',flush=True)
with zipfile.ZipFile(TARGET) as z:
    assert len(z.namelist())==len(files)+len(generated)
    assert z.testzip() is None
    for n,expected in hashes.items():
        digest=hashlib.sha256()
        with z.open(PREFIX+n) as stream:
            for b in iter(lambda:stream.read(1024*1024),b''): digest.update(b)
        assert digest.hexdigest()==expected,n
    assert not any(blocked.intersection(Path(n).parts) for n in z.namelist())
checksum=sha(TARGET)
(OUT/(NAME+'.zip.sha256')).write_text(checksum+'  '+TARGET.name+'\n',encoding='utf-8')
report={'file':TARGET.name,'bytes':TARGET.stat().st_size,'sha256':checksum,
        'archiveMembers':len(files)+len(generated),'hashVerifiedFiles':len(hashes),
        'crc':'PASS','allManifestHashes':'PASS','privateDirectoryCheck':'PASS',
        'knownCredentialScan':'PASS','buildTests':'NOT ASSERTED; inspect current Surefire reports and PROJECT_STATUS.md','newMachineDeployment':'NOT EXECUTED'}
(OUT/(NAME+'.verification.json')).write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(report,ensure_ascii=False,indent=2))
