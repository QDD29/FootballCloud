"""Integrate only individually approved staged portraits; preserve every prior mapping/crop."""
import argparse,hashlib,json,re,shutil
from datetime import datetime
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];WEB=ROOT/'football-portal/src/main/webapp'
OUT=ROOT/'audit/integrity-20261009/media-integration'
def main():
    parser=argparse.ArgumentParser();parser.add_argument('--group',choices=['a','b','generated'],required=True);args=parser.parse_args()
    rows=json.loads((OUT/f'{args.group}-staged.json').read_text(encoding='utf-8'))
    approval=json.loads((OUT/f'{args.group}-approved.json').read_text(encoding='utf-8'))
    mappingPath=WEB/'assets/media-display-map.js';source=mappingPath.read_text(encoding='utf-8')
    match=re.search(r'const playerPortraits = (\{.*?\n\s*\});',source,re.S);assert match
    mapping=json.loads(match.group(1))
    cropPath=WEB/'assets/portrait-crops.js';cropText=cropPath.read_text(encoding='utf-8')
    crops=json.loads(cropText[cropText.index('Object.freeze(')+14:cropText.rindex(');')])
    ledgerPath=OUT/'integrated.json';ledger=json.loads(ledgerPath.read_text(encoding='utf-8')) if ledgerPath.exists() else {}
    crossPath=ROOT/f'audit/integrity-20261009/data/portraits-{args.group}-cross-review.json'
    crossReport=json.loads(crossPath.read_text(encoding='utf-8')) if crossPath.exists() else {}
    cross={r['system_id']:r for r in crossReport.get('entries',crossReport.get('items',[]))}
    count=0
    for row in rows:
        ident=row['system_id'];review=approval.get(ident)
        if not review:continue
        assert review['source_sha256']==row['sha256'] and review['crop']==row['crop'],'Re-review changed portrait before integration'
        copy=Path(row['display_copy']);asset=row['display_asset'];dest=WEB/asset
        assert asset.startswith('assets/media/') and dest.resolve().is_relative_to(WEB.resolve())
        prior=mapping.get(ident)
        assert not prior or prior==asset,'Refusing to overwrite unrelated portrait mapping'
        if dest.exists() and ident not in ledger:raise ValueError('Existing image needs explicit replacement review: '+ident)
        dest.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(copy,dest)
        mapping[ident]=asset;crops[asset]=row['crop']
        ledger[ident]=dict(row,final_review=review,display_sha256=hashlib.sha256(dest.read_bytes()).hexdigest())
        independent=cross.get(ident)
        crossHash=independent.get('sha256',independent.get('originalSha256')) if independent else None
        if independent and crossHash==row['sha256']:
            ledger[ident]['cross_review']={'reviewer':'data_audit','status':independent['status'],'source_sha256':crossHash,'evidence':str(crossPath.relative_to(ROOT))}
        count+=1
    mappingPath.write_text(source[:match.start(1)]+json.dumps(mapping,ensure_ascii=False,indent=2)+source[match.end(1):],encoding='utf-8')
    cropPath.write_text('/* Reviewed per-image display crops; original downloads remain in audit. */\nwindow.fcPortraitCrops = Object.freeze('+json.dumps(crops,indent=2)+');\n',encoding='utf-8')
    index=WEB/'index.html';html=index.read_text(encoding='utf-8')
    version=datetime.now().strftime('%Y%m%d%H%M%S')+'-integrity'
    for name in ['media-display-map.js','portrait-crops.js','media.js','real.js']:
        html=re.sub(re.escape(name)+r'\?v=[^"\s]+',name+'?v='+version,html)
    index.write_text(html,encoding='utf-8')
    ledgerPath.write_text(json.dumps(ledger,ensure_ascii=False,indent=2),encoding='utf-8')
    print('Integrated approved portraits:',count,'total this task:',len(ledger))
if __name__=='__main__':main()
