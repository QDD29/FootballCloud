from pathlib import Path
import hashlib, json, re, zipfile, xml.etree.ElementTree as ET
from datetime import datetime
from urllib.request import urlopen

out = Path(__file__).resolve().parent
project = out.parents[1]
ns = {'m': 'http://maven.apache.org/POM/4.0.0'}
manifest = json.loads((out / 'manifest.json').read_text(encoding='utf-8'))
hashes = [{'file': x['file'], 'unchanged': hashlib.sha256(Path(x['file']).read_bytes()).hexdigest() == x['sha256']} for x in manifest]
tests = []
for f in project.glob('*/target/surefire-reports/TEST-*.xml'):
    e = ET.parse(f).getroot()
    tests.append({'suite': e.get('name'), **{k: int(e.get(k, 0)) for k in ['tests', 'failures', 'errors', 'skipped']}, 'reportModified': datetime.fromtimestamp(f.stat().st_mtime).isoformat()})
modules = [x.text for x in ET.parse(project / 'pom.xml').findall('m:modules/m:module', ns)]
graph = {}
for module in modules:
    e = ET.parse(project / module / 'pom.xml')
    graph[module] = [d.find('m:artifactId', ns).text for d in e.findall('m:dependencies/m:dependency', ns) if d.find('m:groupId', ns).text == 'cloud.football']
def cycle(node, trail):
    if node in trail: return True
    return any(cycle(d, trail + [node]) for d in graph.get(node, []))
portal_files = list((project / 'football-portal/src/main/java').rglob('*.java'))
forbidden = ['javax.persistence', 'jakarta.persistence', 'EntityManager', 'Repository', 'DAO']
matches = [{'file': str(f.relative_to(project)), 'token': token} for f in portal_files for token in forbidden if token in f.read_text(encoding='utf-8')]
java = list(project.glob('*/src/main/java/**/*.java'))
patterns = {name: [str(f.relative_to(project)) for f in java if re.search(r'\b(?:class|interface)\s+' + name + r'\b', f.read_text(encoding='utf-8'))] for name in ['ICloudService', 'CloudServiceFactory', 'PortalBuilder', 'UserFacade']}
with urlopen('http://127.0.0.1:8088/football-portal/api/v1/health', timeout=15) as r:
    data = json.load(r)['data']
    health = {'http': r.status, 'status': data['status'], 'layer': data['layer']}
prior_report = Path(r'C:\Users\19148\Desktop\云服务器\云服务工程实验一报告_待填写信息.docx')
draft = {'path': str(prior_report), 'exists': prior_report.exists()}
if prior_report.exists():
    with zipfile.ZipFile(prior_report) as z:
        root = ET.fromstring(z.read('word/document.xml'))
        text = '\n'.join(e.text or '' for e in root.iter() if e.tag.endswith('}t'))
        draft['textCharacters'] = len(text)
        draft['embeddedImages'] = len([n for n in z.namelist() if n.startswith('word/media/')])
        # Record evidence gaps without copying possible credentials from the old report.
        draft['pendingParagraphs'] = [line for line in text.splitlines() if any(k in line for k in ['待补', '待填', '未完成', '未安装', '尚未', '占位']) and not any(k in line.lower() for k in ['密码', 'password'])]
result = {'checkedAt': datetime.now().astimezone().isoformat(), 'scope': 'Read-only source/hash/test-report checks and live health GET; no deployment, database mutation, IDE or full browser acceptance', 'sourceHashes': hashes, 'tests': tests, 'testTotals': {k: sum(t[k] for t in tests) for k in ['tests', 'failures', 'errors', 'skipped']}, 'moduleDependencies': graph, 'moduleGraphAcyclic': not any(cycle(n, []) for n in graph), 'portalBoundaryMatches': matches, 'coursePatternDeclarations': patterns, 'health': health, 'existingLabReport': draft}
(out / 'verification.json').write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding='utf-8')
print(json.dumps(result, ensure_ascii=False, indent=2))
