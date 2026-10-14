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


for base in [ROOT,WORK/'FootballCloud_Codex_Handoff',WORK/'足球云数据',WORK/'球员球队联赛资源数据',WORK/'老师下发的参考资料和作业']:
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
for name in ['启动足球云.cmd','足球云启动说明.md','工作区文件与文件夹结构说明.md','项目统一进度.md']:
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

start='# 足球云完整项目与交接 · 2026-10-13\n\n完整解压后运行 python verify_package.py，确认所有清单项SHA256通过。保留源码、数据、交接目录的兄弟关系。\n\n## 优先阅读\n\n1. [完整交接说明](FootballCloud/docs/PROJECT_HANDOFF.md)：接收、产品、职责、维护和验收。\n2. [运行环境配置与启动](FootballCloud/docs/AI_SETUP_GUIDE.md)：新机软件、数据库、凭据、部署和首次数据导入。\n3. [技术架构](FootballCloud/docs/TECHNICAL_ARCHITECTURE.md)：八模块、EJB/JNDI/JPA、数据隔离、媒体和业务流程。\n4. [项目规则](FootballCloud/AGENTS.md)、[唯一进度](项目统一进度.md)。\n5. [功能说明](FootballCloud/docs/FUNCTIONAL_SPECIFICATION.md)、[人类操作手册](FootballCloud/docs/USER_MANUAL.md)。\n\n当前工作源码（含未提交成果）、本地资源、原始业务数据、参考图ZIP、老师五份原资料、工具/迁移和本轮重新构建的WAR/EAR/JDBC随包交付。各文件与排除目录在PACKAGE_CONTENTS.json中列明。\n\n本轮Maven verify -RealData -Offline成功：49测试，0失败/错误/跳过。新机配置生成、XML、Realm摘要、迁移包含及拒绝覆盖已隔离验证；新电脑实际运行尚需接收方完成。仅重新构建，不改变作者当前部署。\n\n不含作者.local/.runtime、数据库、账号/会话/私有空间、Git历史、Maven缓存和第三方JDK/Maven/容器/MySQL安装程序。依据指南使用兼容版本，生成本机凭据并从原包导入新库。历史部署与数据库恢复记录引用作者路径，不作为新机初始化步骤。\n\n日常可双击启动足球云.cmd；第一次先按AI_SETUP_GUIDE完成配置。初次发布优先使用网页管理台；319条归属规则与姓名搜索资源已随服务源码。两条AI辅助头像有标识和署名信息，资源用途与许可见原说明。\n\n当前课程审计包含工厂produce/PortalBuilder等差距及待确认项，详见audit/course-20261009_143808。当前功能与课程全部合规分开记录。\n'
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
generated={'START_HERE.md':start.encode('utf-8'),'verify_package.py':verifier.encode('utf-8')}
inventory=[{'path':n,'bytes':p.stat().st_size,'sha256':sha(p)} for n,p in sorted(files.items())]
contents={'createdAt':datetime.now(ZoneInfo('Asia/Hong_Kong')).isoformat(),'workingTreeIncluded':True,
          'originalDataAndReferencesIncluded':True,'privateRuntimeExcluded':True,
          'thirdPartyInstallersIncluded':False,'files':inventory,'excluded':exclusions,
          'generatedFiles':['START_HERE.md','verify_package.py','PACKAGE_CONTENTS.json','MANIFEST.sha256'],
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
        'knownCredentialScan':'PASS','buildTests':49,'newMachineDeployment':'NOT EXECUTED'}
(OUT/(NAME+'.verification.json')).write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(report,ensure_ascii=False,indent=2))
