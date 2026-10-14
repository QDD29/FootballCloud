"""Create reviewable display copies/crop metadata; originals remain in agent audit folders."""
import argparse,hashlib,json
from pathlib import Path
from PIL import Image,ImageDraw,ImageFont,ImageOps
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'audit/integrity-20261009/media-integration'
# Fractions reviewed against the original contact sheets; final crops are separately inspected.
CROPS={
'Kaden Rodney':[.17,0,.66,.38],'Callum Olusesi':[.12,0,.76,.43],
'Tom Edozie':[.53,.02,.32,.70],'Shumaira Mheuka':[.18,.01,.64,.40],
'Harry Howell':[.17,0,.48,.24],'Rio Cardines':[.16,0,.68,.40],
'Nehemiah Oriola':[.43,.25,.29,.49],'James Rowswell':[.12,0,.76,.44],
'George Hemmings':[.33,.02,.34,.49],'Bendito Mantato':[.12,.01,.76,.67],
'Souza':[.1,0,.8,.46],'Jesse Derry':[.16,0,.68,.39],
'Isaac Hayden':[.65,.01,.22,.38],'Darko Churlinov':[.43,.12,.21,.48],
'Ollie Shield':[.30,.16,.40,.48],'Josh Nichols':[.49,.0,.28,.43],
'Jaden Dixon':[.265625,0,.40625,.6373],'Jayden Danns':[.32,.045,.34,.54],
'Danny Imray':[.14,0,.72,.42],'Alfie McNally':[0,0,1,1],
'Temple Ojinnaka':[.53,.02,.34,.53],'Michael Laffey':[.315,.025,.16,.30],
'Charlie Gray':[.24,.01,.43,.72],'Kian Noble':[.26,.0,.45,.73],
'Keyrol Figueroa':[.30,.0,.35,.60],'Tommy Pilling':[.35,.0,.35,.56],
'Jackson Izquierdo':[.15,0,.7,.44],'Riley Owen':[.28,.15,.44,.50],
'Charlie Tasker':[.3,.0,.24,.35],'Kaden Braithwaite':[.43,.07,.20,.28],
'Luka Bentt':[.30,.14,.4,.49],'Stephen Mfuni':[.51,0,.20,.32],
'Jack Whittaker':[.32,.05,.3,.48],
'Bradley Burrowes':[.31,0,.39,.54],'Alysson':[.27,0,.48,.58],
'Reece Welch':[.32,0,.36,.51],'Boubacar Traoré':[.34,0,.32,.61],
'Isaac Heath':[.42,.08,.20,.40],'Ronnie Hollingshead':[.51,.04,.14,.27],
'Justin Hanks':[.44,.05,.28,.42],'Bastien Meupiyou Menadjou':[.23,.04,.35,.66],
'Sam Proctor':[.23,.17,.14,.25],'Brandon Pouani':[.43,.01,.34,.78],
'Triston Rowe':[.39,.12,.22,.46],
'Lino da Cruz Sousa':[.42,.10,.16,.39],'Kadan Young':[.33,0,.34,.54],
'Alexei Rojas':[.34,0,.30,.44],'Brayden Clarke':[.42,.025,.19,.43],
'Garang Kuol':[.30,0,.20,.53],
'Travis Patterson':[.30,0,.39,.55],'Dominic Sadi':[.38,0,.28,.64],
'Aaron Bott':[.28,.01,.47,.67],'Luis Eduardo Soares da Silva':[.40,.055,.36,.44],
'Archie Whitehall':[.10,.035,.39,.43],'Keehan Willows':[.34,.01,.36,.51],
'Coby Ebere':[.405,.08,.20,.48],'Callum Bates':[.425,.09,.15,.43],
'Jenson Jones':[.415,.275,.15,.36],'Harrison Dudziak':[.30,0,.4,.65],
'Zain Silcott-Duberry':[.40,.07,.18,.47],'Jaydon Jones':[.29,.01,.44,.72],
'Joe Knight':[.25,.015,.40,.49],'Callan McKenna':[.395,.04,.20,.41],
'Martin Sherif':[.29,0,.27,.97]}
BCROPS={
'576323':[.45,0,.36,.65],'576980':[.38,.03,.27,.46],
'577722':[.35,.045,.30,.80],'578512':[.28,0,.44,1],
'579075':[.57,.26,.19,.30],'587178':[.31,.08,.53,.37],
'587433':[.28,.0,.4,.62],'588793':[.22,0,.58,.55],
'589100':[.38,0,.33,.59],'590014':[.16,0,.68,.4],
'591384':[.16,0,.68,.4],'604988':[.28,0,.35,.65],
'605319':[.35,0,.35,.61],'611926':[.26,0,.27,.52],
'617719':[.39,.08,.22,.52],'619536':[.18,.06,.64,.83],
'627550':[.3,0,.45,.62],'631106':[.13,0,.75,.42],
'643473':[.35,0,.25,.49],'666607':[.42,.20,.25,.42],
'672492':[.1,0,.8,.46],'677945':[.34,0,.36,.74],
'685628':[.4,0,.34,.76],
'576756':[.24,.03,.53,.44],'580921':[.38,.02,.2,.51],
'588796':[.09,.02,.82,.55],'589121':[.48,.01,.27,.43],
'590035':[.01,0,.57,.57],'590760':[.39,0,.25,.52],
'591385':[.24,.1,.52,.79],'595480':[.42,.01,.23,.44],
'596054':[.53,.02,.32,.70],'613232':[.38,.08,.24,.48],
'616059':[.09,.02,.82,.55],'616068':[.09,.02,.82,.55],
'616074':[.09,.02,.82,.55],'645618':[.31,0,.39,.54],
'718875':[.34,0,.25,.73],
'580919':[.43,.16,.19,.4],'589507':[.44,.13,.18,.42],
'608028':[.18,.015,.66,.48],'616957':[.34,0,.32,.41],
'627888':[.43,0,.255,.56],'640108':[.44,.09,.20,.49],
'606796':[.44,0,.16,.25],'629068':[.40,.02,.21,.48],
'645551':[.16,.02,.70,.56],'647960':[.4,.05,.21,.37],
'680832':[.65,0,.12,.33],'704232':[.33,0,.27,.65],
'577731':[.30,0,.42,.57],'664015':[.32,0,.36,.56],
'704962':[.30,.02,.15,.45],'643000':[.32,0,.35,.55],
'644593':[.38,0,.16,.39],'659290':[.37,.16,.25,.46],
'589117':[.545,.05,.13,.26],'601956':[.46,.10,.10,.23],
'618027':[.30,0,.39,.55],'658013':[.45,.12,.22,.23],
'574398':[.38,.05,.14,.24],'590040':[.24,.02,.35,.50],
'623095':[.42,0,.20,.27],'630668':[.49,.18,.23,.46],
'687076':[.32,.05,.38,.50],'610818':[.355,.095,.14,.305],
'591894':[.12,.02,.48,.64],'678552':[.385,.06,.20,.25]}
def main():
    parser=argparse.ArgumentParser();parser.add_argument('--group',choices=['a','b'],default='a');args=parser.parse_args()
    manifest=ROOT/f'audit/integrity-20261009/portraits_{args.group}/ready-manifest.json'
    rows=json.loads(manifest.read_text(encoding='utf-8'));rows=rows['entries'] if isinstance(rows,dict) else rows
    OUT.mkdir(parents=True,exist_ok=True)
    stage=OUT/'display-copies';stage.mkdir(exist_ok=True)
    reviewed=[]
    for row in rows:
        fractions=BCROPS.get(row['system_id'].rsplit(':',1)[-1]) if args.group=='b' else CROPS.get(row['name'])
        if fractions is None:continue
        source=Path(row['local_original_path']);assert hashlib.sha256(source.read_bytes()).hexdigest()==row['sha256']
        ident=row['system_id'];namespace='game' if ident.startswith('GAME:') else 'real'
        filename=namespace+'-p'+ident.rsplit(':',1)[-1]+'.png'
        with Image.open(source) as im:
            im=ImageOps.exif_transpose(im).convert('RGBA');im.thumbnail((1600,1600));size=list(im.size)
            x,y,w,h=fractions;rect=[round(x*im.width),round(y*im.height),round(w*im.width),round(h*im.height)]
            assert rect[0]+rect[2]<=im.width and rect[1]+rect[3]<=im.height
            im.save(stage/filename,compress_level=3)
        reviewed.append(dict(row,display_copy=str(stage/filename),display_asset=f'assets/media/{namespace}-heads/p'+ident.rsplit(':',1)[-1]+'.png',crop={'size':size,'rect':rect},final_review='pending'))
    font=ImageFont.truetype('C:/Windows/Fonts/arial.ttf',15)
    for start in range(0,len(reviewed),24):
        page=reviewed[start:start+24];sheet=Image.new('RGB',(1200,960),'#ececf3');draw=ImageDraw.Draw(sheet)
        for n,r in enumerate(page):
            x=n%6*200;y=n//6*240
            with Image.open(r['display_copy']) as im:
                a,b,w,h=r['crop']['rect'];im=im.crop((a,b,a+w,b+h));im.thumbnail((180,185));sheet.paste(im,(x+(200-im.width)//2,y),im)
            draw.text((x+4,y+188),r['name'].encode('ascii','replace').decode()[:25],font=font,fill='#222')
            draw.text((x+4,y+211),r['system_id'].replace(':PLAYER:',' ').replace('REAL:PL','PL').replace('GAME:FC26','FC'),font=font,fill='#333')
        sheet.save(OUT/f'{args.group}-crop-review-{start//24+1}.jpg',quality=94)
    (OUT/f'{args.group}-staged.json').write_text(json.dumps(reviewed,ensure_ascii=False,indent=2),encoding='utf-8')
    print('Staged',len(reviewed),'for final crop review; shared media unchanged')
if __name__=='__main__':main()
