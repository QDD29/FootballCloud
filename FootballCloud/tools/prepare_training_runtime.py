"""Stage isolated WildFly and Tomcat bases for the player-training acceptance database."""
import html
import json
import re
import secrets
import shutil
from pathlib import Path


def replace_datasource(xml, dev_schema, test_schema, test_user, test_password):
    blocks = list(re.finditer(r'<datasource\b.*?</datasource>', xml, re.S))
    matches = [m for m in blocks if '/' + dev_schema + '?' in m.group()]
    if len(matches) != 1 or '/' + test_schema + '?' in xml:
        raise ValueError('Expected exactly one development datasource')
    match = matches[0]
    block = match.group().replace('/' + dev_schema + '?', '/' + test_schema + '?', 1)
    security = re.compile(r'(<security>\s*<user-name>)[^<]+(</user-name>\s*<password>)[^<]+(</password>\s*</security>)')
    block, count = security.subn(lambda m: m[1] + html.escape(test_user) + m[2] + html.escape(test_password) + m[3], block)
    if count != 1:
        raise ValueError('Expected exactly one datasource credential block')
    return xml[:match.start()] + block + xml[match.end():]


def property_path(path):
    return ''.join('\\u%04x' % ord(char) if ord(char) > 127 else '\\\\' if char == '\\' else char for char in str(path))


def main():
    project = Path(__file__).resolve().parents[1]
    metadata_path = project / '.local/training-test-runtime.json'
    meta = json.loads(metadata_path.read_text(encoding='utf-8'))
    dev = json.loads((project / '.local/runtime.json').read_text(encoding='utf-8-sig'))
    root = (project / '.runtime/training-test').resolve()
    if meta.get('state') != 'sources-seeded' or Path(meta['testRoot']).resolve() != root or root.drive.upper() != 'E:':
        raise ValueError('Isolated database metadata or E: runtime root is invalid')
    if meta['schema'] == dev['database'] or meta['dbUser'] == dev['dbUser'] or meta['tomcatHttpPort'] == int(dev['tomcatHttpPort']):
        raise ValueError('Test and development runtime overlap')
    wf, tc = root / 'wildfly', root / 'tomcat'
    if wf.exists() or tc.exists():
        raise ValueError('Test server base already exists; no overwrite')
    source_wf, source_tc = Path(dev['wildflyBase']), Path(dev['tomcatBase'])
    ear = project / 'football-paas/target/football-paas.ear'
    war = project / 'football-portal/target/football-portal.war'
    driver = source_wf / 'deployments/mysql-connector-java-5.1.49.jar'
    for path in (ear, war, driver, source_wf / 'configuration/standalone.xml', source_tc / 'conf/server.xml'):
        if not path.is_file():
            raise FileNotFoundError('Required build or runtime artifact missing: ' + str(path))
    xml = (source_wf / 'configuration/standalone.xml').read_text(encoding='utf-8')
    xml = replace_datasource(xml, dev['database'], meta['schema'], meta['dbUser'], meta['dbPassword'])
    tc_xml = (source_tc / 'conf/server.xml').read_text(encoding='utf-8')
    old_port, new_port = 'port="' + str(dev['tomcatHttpPort']) + '"', 'port="' + str(meta['tomcatHttpPort']) + '"'
    if tc_xml.count(old_port) != 1:
        raise ValueError('Expected exactly one development Tomcat connector')
    portal = (project / '.local/portal.properties').read_text(encoding='ascii')
    old_provider = 'provider.url=http-remoting://127.0.0.1:' + str(dev['wildflyHttpPort'])
    if portal.count(old_provider) != 1:
        raise ValueError('Unexpected development EJB provider')
    shutil.copytree(source_wf / 'configuration', wf / 'configuration')
    shutil.copytree(source_tc / 'conf', tc / 'conf')
    for base, names in ((wf, ('deployments', 'log', 'data', 'tmp')), (tc, ('logs', 'temp', 'work', 'webapps'))):
        for name in names:
            (base / name).mkdir(parents=True, exist_ok=True)
    (wf / 'configuration/standalone.xml').write_text(xml, encoding='utf-8')
    (tc / 'conf/server.xml').write_text(tc_xml.replace(old_port, new_port, 1), encoding='utf-8')
    uploads, staging = root / 'uploads', root / 'staging'
    uploads.mkdir(); staging.mkdir()
    portal = portal.replace(old_provider, 'provider.url=http-remoting://127.0.0.1:' + str(meta['wildflyHttpPort']), 1)
    portal = re.sub(r'(?m)^uploads=.*$', lambda _: 'uploads=' + property_path(uploads), portal)
    portal_file = project / '.local/training-test-portal.properties'
    if portal_file.exists():
        raise ValueError('Test portal configuration already exists')
    portal_file.write_text(portal, encoding='ascii')
    shutil.copy2(ear, wf / 'deployments/football-paas.ear')
    shutil.copy2(war, tc / 'webapps/football-portal.war')
    shutil.copy2(driver, wf / 'deployments' / driver.name)
    (wf / 'deployments/football-paas.ear.dodeploy').write_text('', encoding='ascii')
    (wf / 'deployments' / (driver.name + '.dodeploy')).write_text('', encoding='ascii')
    admin_file = root / 'test-admin-password.txt'
    admin_file.write_text(secrets.token_urlsafe(24), encoding='ascii')
    meta.update(state='server-staged', wildflyBase=str(wf), tomcatBase=str(tc), uploads=str(uploads), staging=str(staging),
                portalProperties=str(portal_file), adminPasswordFile=str(admin_file))
    metadata_path.write_text(json.dumps(meta, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('Isolated training servers staged on E:; development runtime unchanged.')


if __name__ == '__main__':
    main()
