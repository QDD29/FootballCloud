# 用途：验证目录说明、静态资源、数据路径与迁移文件。
"""Check maintained documentation, resources and immutable repository inputs offline.

Run from any directory. --baseline REF additionally verifies every retained module,
raw-data, course and output blob against that Git revision. No SQL or services run.
Historical audit transcripts, generated design prompts and original data documents
are evidence rather than maintained manuals; their historical links are not checked.
--refactor-baseline REF checks protected inputs for the behavior-preserving refactor.
"""
import argparse
import hashlib
import json
import re
import subprocess
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import unquote, urlsplit
from xml.etree import ElementTree as ET

PROJECT = Path(__file__).resolve().parents[1]
ROOT = PROJECT.parent
NS = {'m': 'http://maven.apache.org/POM/4.0.0'}
# Old paths are used only to locate blobs in the original Git snapshot.
DATA_RELOCATIONS = {
    '球员球队联赛资源数据/': '原始数据/FC数据/',
    '足球云数据/': '原始数据/英超现实数据/',
}


def relocated_path(name):
    for old, new in DATA_RELOCATIONS.items():
        if name.startswith(old):
            return new + name[len(old):]
    return name


def expected_path_update(name, content):
    # Only these wrappers/configuration change; every source ZIP/CSV stays exact.
    if name in (prefix+'README.md' for prefix in DATA_RELOCATIONS):
        return content.replace(b'../RESOURCE_USAGE.md', '../../资源使用说明.md'.encode('utf-8'))
    if name == 'FootballCloud/config/runtime.example.json':
        for old, new in DATA_RELOCATIONS.items():
            content = content.replace(old[:-1].encode(), new[:-1].encode())
    return content

# Explicit user-requested course removals (2026-10-24). Other baseline files
# under output/ or the course directory remain protected against accidental loss.
APPROVED_COURSE_REMOVALS = {
    'output/实验二/01_PaaS服务模式环境图/'+name for name in (
        '01_绘图依据与工程对应.md', '01_足球云_PaaS服务模式环境图.png',
        '01_足球云_PaaS服务模式环境图.svg', '取证记录.json', 'layout-check.json',
        'render_diagram.py', 'svg-render-check.png')
} | {
    '老师下发的参考资料和作业/'+name for name in (
        '1 云计算平台和环境的搭建、配置、与部署机制20260924 (1).pdf',
        'C0云服务工程概述（Overview）20260910.pdf',
        'C1+2SOA设计基础和云计算开发环境与平台20261001.pptx',
        'C1云服务工程概述与基础20260917 (1).pdf',
        '学号_姓名_班级一Cloud Service Enginee (1).doc')
}


def check_refactor_baseline(baseline, modules, check):
    revision = subprocess.check_output(
        ['git', 'rev-parse', '--verify', '--end-of-options', baseline+'^{commit}'], cwd=ROOT
    ).decode().strip()
    project = 'FootballCloud/'
    web = project + 'football-portal/src/main/webapp/'
    persistence = project + 'football-persistence/src/main/resources/'
    protected_roots = (
        '原始数据/', project+'data/', project+'config/', project+'football-contracts/',
        persistence+'db/migration/', persistence+'META-INF/', web,
    )
    poms = {project+'pom.xml'} | {project+module+'/pom.xml' for module in modules}
    editable_scripts = {web+'assets/app.js', web+'assets/simulation.js'}

    def protected(name):
        return name in poms or (name.startswith(protected_roots) and name not in editable_scripts)

    reference = {}
    tree = subprocess.check_output(['git', 'ls-tree', '-rz', revision], cwd=ROOT)
    for row in tree.split(b'\0'):
        if row:
            header, encoded_name = row.split(b'\t', 1)
            name = encoded_name.decode('utf-8')
            if protected(name):
                reference[name] = header.split()[2].decode()
    known = subprocess.check_output(
        ['git', 'ls-files', '-z', '--cached', '--others', '--exclude-standard'], cwd=ROOT
    ).decode('utf-8').split('\0')
    for name in sorted({name for name in known if protected(name)} - reference.keys()):
        check(False, 'Added protected refactor path: '+name)
    for name, expected in reference.items():
        file = ROOT/name
        check(file.is_file(), 'Missing protected refactor file: '+name)
        if not file.is_file():
            continue
        size = file.stat().st_size
        digest = hashlib.sha1(f'blob {size}\0'.encode('ascii'))
        with file.open('rb') as stream:
            for chunk in iter(lambda: stream.read(1024 * 1024), b''):
                digest.update(chunk)
        check(digest.hexdigest() == expected, 'Changed protected refactor file: '+name)
    return len(reference)


def check_course_entrypoints(check):
    portal = PROJECT/'football-portal/src/main'
    package = portal/'java/cloud/football/portal'
    servlet = (package/'PortalServlet.java').read_text(encoding='utf-8')
    api = (package/'ApiServlet.java').read_text(encoding='utf-8')
    index = (portal/'webapp/index.html').read_text(encoding='utf-8')
    app = (portal/'webapp/assets/app.js').read_text(encoding='utf-8')
    expected = [
        ('CloudServiceFactory.forApplication(' in servlet and 'CloudServiceFactory.forApplication(' in api,
         '两处门户入口使用领域云工厂'),
        ('cloud.portal().assemble(template)' in servlet, '门户通过建造者组装页面'),
        ('profiles.execute(' in api and 'profiles.updateSession(' in api, '用户请求通过资料外观处理'),
        ('bootstrap-utilities-scoped.css' in index, '页面加载限定作用范围的 Bootstrap CSS'),
        ('jquery-3.7.1.slim.min.js' in index and "window.jQuery(link).on('click'" in app,
         '页面加载 jQuery 并用于导航事件'),
    ]
    for matches, description in expected:
        check(matches, description)
    return len(expected)


def run(baseline=None, refactor_baseline=None):
    errors, counts = [], {}

    def check(ok, message):
        if not ok:
            errors.append(message)

    docs = [ROOT/'README.md', ROOT/'资源使用说明.md', PROJECT/'README.md',
            PROJECT/'AGENTS.md', PROJECT/'tools/README.md', PROJECT/'audit/README.md',
            PROJECT/'design/README.md', PROJECT/'design/FRONTEND_DESIGN_SYSTEM_20261009.md']
    docs += [ROOT/'原始数据/README.md', ROOT/'原始数据/FC数据/README.md',
             ROOT/'原始数据/英超现实数据/README.md', PROJECT/'audit/media/README.md']
    docs += sorted((PROJECT/'docs').glob('*.md'))
    docs += sorted((PROJECT/'docs').glob('*/README.md'))
    docs += sorted(PROJECT.glob('football-*/README.md'))
    docs += [PROJECT/'config/README.md', PROJECT/'data/catalog-supplement-v1/README.md',
             PROJECT/'football-portal/src/main/webapp/assets/vendor/README.md', ROOT/'release/README.md']
    docs += [PROJECT/'football-portal/src/main/webapp/assets/README.md',
             PROJECT/'football-persistence/src/main/resources/catalog/README.md',
             PROJECT/'football-persistence/src/main/resources/db/migration/README.md']
    links = 0
    for doc in docs:
        check(doc.is_file(), 'Missing maintained document: '+str(doc.relative_to(ROOT)))
        if not doc.is_file():
            continue
        source = re.sub(r'```[\s\S]*?```', '', doc.read_text(encoding='utf-8-sig'))
        for match in re.finditer(r'!?\[[^\]\n]*\]\((<[^>]*>|[^\s)]+)(?:\s+"[^"]*")?\)', source):
            target = match.group(1).strip('<>')
            if not target or target.startswith('#') or urlsplit(target).scheme:
                continue
            path = (doc.parent/unquote(urlsplit(target).path)).resolve()
            links += 1
            check(path.is_relative_to(ROOT) and path.exists(),
                  'Broken local link: '+str(doc.relative_to(ROOT))+' -> '+target)
    counts.update(documents=len(docs), localLinks=links)
    for old in DATA_RELOCATIONS:
        check(not (ROOT/old).exists(), 'Obsolete raw-data directory remains: '+old)
    active = docs + [PROJECT/'config/runtime.example.json', ROOT/'.gitattributes']
    active += [p for p in (PROJECT/'tools').iterdir()
               if p.suffix in ('.py', '.ps1') and p.name != Path(__file__).name]
    for path in active:
        if not path.is_file():
            continue
        source = path.read_text(encoding='utf-8-sig')
        # Historical name mapping is documented in the audit/data entry points.
        if path not in (PROJECT/'audit/README.md', ROOT/'原始数据/README.md'):
            for old in DATA_RELOCATIONS:
                check(not re.search(re.escape(old.rstrip('/'))+r'''(?=[/\\'"\s`]|$)''', source),
                      'Obsolete active data path: '+str(path.relative_to(ROOT)))
    config = json.loads((PROJECT/'config/runtime.example.json').read_text(encoding='utf-8-sig'))
    for key in ('realDirectory', 'realZip', 'gameZip'):
        path = (PROJECT/config[key]).resolve()
        check(path.is_relative_to(ROOT/'原始数据') and path.exists(),
              'Invalid example data path: '+key)
    counts['exampleDataPaths'] = 3

    pom = ET.parse(PROJECT/'pom.xml').getroot()
    modules = [e.text for e in pom.findall('m:modules/m:module', NS)]
    check(len(modules)==8 and len(set(modules))==8, 'Expected eight distinct Maven modules')
    graph = {}
    for module in modules:
        module_pom = PROJECT/module/'pom.xml'
        check(module_pom.is_file(), 'Missing module POM: '+module)
        if not module_pom.is_file():
            continue
        node = ET.parse(module_pom).getroot()
        graph[module] = [d.findtext('m:artifactId', namespaces=NS)
                         for d in node.findall('m:dependencies/m:dependency', NS)
                         if d.findtext('m:groupId', namespaces=NS)=='cloud.football']
    visited, visiting = set(), set()

    def visit(name):
        check(name not in visiting, 'Circular module dependency: '+name)
        if name in visited or name in visiting:
            return
        visiting.add(name)
        for dependency in graph.get(name, []):
            check(dependency in modules, 'Unknown module dependency: '+dependency)
            visit(dependency)
        visiting.remove(name)
        visited.add(name)
    for module in modules:
        visit(module)
    check(set(graph.get('football-portal', [])) <= {'football-contracts'},
          'Portal depends on a business/persistence module')
    counts['modules'] = len(modules)

    web = PROJECT/'football-portal/src/main/webapp'
    resources = set()

    def asset(base, value):
        value = value.strip().strip('"\'')
        if not value or value.startswith(('#', '/', '${')) or urlsplit(value).scheme:
            return
        resources.add((base/unquote(urlsplit(value).path)).resolve())

    class Assets(HTMLParser):
        def __init__(self, base):
            super().__init__()
            self.base = base

        def handle_starttag(self, tag, attrs):
            attrs = dict(attrs)
            if tag in ('script', 'img', 'source') and attrs.get('src'):
                asset(self.base, attrs['src'])
            if tag=='link' and attrs.get('href'):
                asset(self.base, attrs['href'])
    for path in web.rglob('*.html'):
        Assets(path.parent).feed(path.read_text(encoding='utf-8-sig'))
    for path in (web/'assets').rglob('*.css'):
        for value in re.findall(r'url\(([^)]+)\)', path.read_text(encoding='utf-8-sig')):
            asset(path.parent, value)
    for name in ('media-index.js', 'media-display-map.js', 'media.js'):
        for value in re.findall(r'["\'](assets/media/[^"\'\s]+\.(?:png|jpg|jpeg|webp|svg))["\']',
                                (web/'assets'/name).read_text(encoding='utf-8-sig')):
            asset(web, value)
    for path in resources:
        check(path.is_relative_to(web) and path.is_file(), 'Missing web asset: '+str(path))
    counts['webAssets'] = len(resources)
    vendor = web/'assets/vendor'
    metadata = json.loads((vendor/'plotly-source.json').read_text(encoding='utf-8-sig'))
    library = vendor/'plotly.min.js'
    check(library.is_file(), 'Missing pinned Plotly library')
    if library.is_file():
        check(hashlib.sha256(library.read_bytes()).hexdigest()==metadata['sha256'], 'Plotly checksum mismatch')
    check((vendor/'plotly-LICENSE.txt').is_file(), 'Missing Plotly license')
    for name in ('bootstrap', 'jquery'):
        metadata = json.loads((vendor/f'{name}-source.json').read_text(encoding='utf-8-sig'))
        library = vendor/metadata['file']
        check(library.is_file(), 'Missing pinned portal library: '+name)
        if library.is_file():
            check(hashlib.sha256(library.read_bytes()).hexdigest()==metadata['sha256'], name+' checksum mismatch')
        check((vendor/metadata['license']).is_file(), 'Missing library license: '+name)

    catalog = PROJECT/'data/catalog-supplement-v1'
    manifest = json.loads((catalog/'manifest.json').read_text(encoding='utf-8-sig'))
    for name, entry in manifest['files'].items():
        path = (catalog/name).resolve()
        check(path.is_relative_to(catalog) and path.is_file(), 'Missing catalog input: '+name)
        if path.is_relative_to(catalog) and path.is_file():
            check(hashlib.sha256(path.read_bytes()).hexdigest()==entry['sha256'], 'Catalog checksum mismatch: '+name)
    counts['catalogChecksums'] = len(manifest['files'])
    migrations = sorted((PROJECT/'football-persistence/src/main/resources/db/migration').glob('V*.sql'))
    numbers = [int(p.name[1:4]) for p in migrations]
    check(numbers==list(range(1,20)), '迁移应按 V001–V019 连续排列，每个版本只出现一次')
    counts['migrations'] = len(migrations)
    if refactor_baseline:
        counts['refactorProtectedFiles'] = check_refactor_baseline(refactor_baseline, modules, check)
        counts['courseEntrypoints'] = check_course_entrypoints(check)

    if baseline:
        tree = subprocess.check_output(['git','ls-tree','-rz',baseline], cwd=ROOT)
        protected = ['FootballCloud/'+module+'/' for module in modules]
        protected += list(DATA_RELOCATIONS) + ['原始数据/', '老师下发的参考资料和作业/',
                      'output/', 'FootballCloud/data/', 'FootballCloud/config/']
        n, approved_removals, moved, path_updates = 0, 0, 0, 0
        for row in tree.split(b'\0'):
            if not row:
                continue
            meta, encoded = row.split(b'\t',1)
            name = encoded.decode('utf-8')
            if not any(name.startswith(prefix) for prefix in protected):
                continue
            current_name = relocated_path(name)
            file = ROOT/current_name
            if name in APPROVED_COURSE_REMOVALS and not file.exists():
                approved_removals += 1
                continue
            check(file.is_file(), 'Missing protected baseline file: '+name)
            if not file.is_file():
                continue
            content = file.read_bytes()
            digest = hashlib.sha1(('blob '+str(len(content))+'\0').encode()+content).hexdigest()
            old_digest = meta.split()[2].decode()
            if digest != old_digest:
                original = subprocess.check_output(['git','cat-file','blob',old_digest], cwd=ROOT)
                expected = expected_path_update(name, original)
                check(expected != original and content == expected,
                      'Protected baseline bytes changed: '+name)
                path_updates += 1
            else:
                n += 1
            moved += current_name != name
        counts['unchangedProtectedFiles'] = n
        counts['approvedRemovedCourseFiles'] = approved_removals
        counts['relocatedDataFiles'] = moved
        counts['approvedPathOnlyUpdates'] = path_updates
        legacy = ['MANIFEST.sha256','PACKAGE_CONTENTS.json','UPLOAD_CONTENTS.json',
                  'parts-manifest.json','merge_release.py']
        for name in legacy:
            old = subprocess.check_output(['git','rev-parse',baseline+':'+name], cwd=ROOT).decode().strip()
            file = ROOT/'release/20261013'/name
            check(file.is_file(), 'Missing original Release metadata: '+name)
            if file.is_file():
                content = file.read_bytes()
                digest = hashlib.sha1(('blob '+str(len(content))+'\0').encode()+content).hexdigest()
                check(digest==old, 'Original Release metadata changed: '+name)
        counts['unchangedReleaseFiles'] = len(legacy)
    print(json.dumps({'result':'FAIL' if errors else 'PASS','checks':counts,'errors':errors}, ensure_ascii=False, indent=2))
    return 1 if errors else 0


if __name__=='__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--baseline', help='Git revision to compare immutable inputs against')
    parser.add_argument('--refactor-baseline', help='Git revision used to verify protected paths and course wiring')
    args = parser.parse_args()
    raise SystemExit(run(args.baseline, args.refactor_baseline))
