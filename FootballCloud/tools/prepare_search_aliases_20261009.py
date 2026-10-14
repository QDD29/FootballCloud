"""Build search-only aliases from stable source IDs and reviewed official profiles."""
import json
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
AUDIT=ROOT/'audit/integrity-20261009'
baseline=json.loads((AUDIT/'baseline.json').read_text(encoding='utf-8'))
reviews=json.loads((AUDIT/'existing/alias-profile-reviews.json').read_text(encoding='utf-8'))
reviews+=json.loads((AUDIT/'data/existing-alias-supplement.json').read_text(encoding='utf-8'))['items']
names={p['id']:[p['name']] for p in baseline['real']}
evidence=[]
for r in reviews:
    if r.get('verified'):
        names[r['id']].append(r['source_name'])
        evidence.append({'id':r['id'],'alias':r['source_name'],'url':r['profile_url'],'evidence':r['evidence']})
names['REAL:PL:PLAYER:510281'].extend(['Savinho','Savio'])
evidence.append({'id':'REAL:PL:PLAYER:510281','alias':'Savinho|Savio','url':'https://www.mancity.com/news/mens/savinho-joins-manchester-city-63856915','evidence':'Official signing announcement explicitly gives full name Savio Moreira de Oliveira, matching PL source identity.'})
target=ROOT/'football-persistence/src/main/resources/catalog/player-search-names.tsv'
target.parent.mkdir(parents=True,exist_ok=True)
target.write_text('# Search-only aliases; provenance: audit/integrity-20261009/search-alias-evidence.json\n'+''.join(k+'\t'+'|'.join(dict.fromkeys(v))+'\n' for k,v in sorted(names.items())),encoding='utf-8')
(AUDIT/'search-alias-evidence.json').write_text(json.dumps(evidence,ensure_ascii=False,indent=2),encoding='utf-8')
repository=ROOT/'football-persistence/src/main/java/cloud/football/persistence/catalog/CatalogRepository.java'
source=repository.read_text(encoding='utf-8')
marker='    public List<CatalogEntry> players('
head,body=source.split(marker,1)
body=body.replace('        String jpql=', '        List<String> aliasIds=PlayerSearchAliases.matchingIds(keyword);\n        String jpql=')
body=body.replace('if(keyword!=null)jpql+=" and lower(e.name) like :term";', 'if(keyword!=null)jpql+=aliasIds.isEmpty()?" and lower(e.name) like :term":" and (lower(e.name) like :term or e.publicId in :aliasIds)";')
body=body.replace('        if(position!=null)q.setParameter', '        if(!aliasIds.isEmpty())q.setParameter("aliasIds",aliasIds);\n        if(position!=null)q.setParameter')
if 'List<String> aliasIds=' not in source:repository.write_text(head+marker+body,encoding='utf-8')
print('Saved search names:',len(names),'verified alias evidence:',len(evidence))
