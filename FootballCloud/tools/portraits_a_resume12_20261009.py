from portraits_a_20261009 import *
import shutil
sys.stdout.reconfigure(encoding='utf8')
data=rows()
specs={
'Zain Silcott-Duberry':('https://www.olympiacos.org/wp-content/uploads/2025/09/10/BK5I6681.jpg','https://www.olympiacos.org/2025/09/10/o-zein-silkot-ntioumperi-ston-olympiako/',['Official Olympiacos10September2025 signing individually namesZain, Englishattacker born9July2005 fromBournemouth January2025Chelsea, exactimgalt Greek namedheadline and bodyDOB match PL530121. Saved A/pages/zain-olympiacos.html.']),
'Callan McKenna':('https://ichef.bbci.co.uk/ace/standard/1600/cpsprodpb/286c/live/a6997540-4451-11f0-b6e6-4ddb91039da1.png','https://www.bbc.co.uk/sport/football/articles/c20q4l3dzn2o',['BBC8June2025 caption RossDoohan and CallanMcKenna, SNScredit; body Bournemouth18yo McKenna exQueensPark Feb2024transfer, correspondsPL568791; composite needsidentifyCallan via officialBournemouth/QueensPark photo comparison not positionalguess.']),
'Jenson Jones':('https://cdn-img.zerozero.pt/img/jogadores/new/52/49/945249_jenson_jones_20251121160741.png','https://www.playmakerstats.com/player/jenson-jones/945249',['Parent exact namedPlaymakerStats945249 Sunderland publicprofile index; officialSunderland July2025Portugal squad namesJensonJones; local exactPL232356 JensonSunderland remains distinct from providerID; DOBconfirmation pending.']),
'Jaydon Jones':('https://cdn-img.zerozero.pt/img/jogadores/new/09/37/1070937_jaydon_jones_20251121161205.png','https://www.playmakerstats.com/player/jaydon-jones/1070937',['Parent exact namedPlaymakerStats1070937 Sunderland index; official7July2025 Jaydonfirstprofessionalcontract; PL571087 separate from providerID; distinguishHarrisonJonesbrother and JensonJones, DOBconfirmation pending.']),
'Michael Laffey':('https://images.ctfassets.net/rm6ms1yxue4m/2JNY0TgOtqcUIyq20cE4u1/cb1f7933629f5ea01ac6eb6348574c7b/michael-laffey-liverpool-fc-131025.jpg','https://www.liverpoolfc.com/teams/academy/michael-laffey',['Official individuallynamedAcademy MichaelLaffeypage exposes this exactsame-namephoto filename in original cachedHTML. Local exactPL514515. Alternative to croppedhero; oldfiles retained.'])}
for r in data:
 if r['name'] not in specs:continue
 u,p,e=specs[r['name']]
 try:
  if r.get('local_original_path'):
   old=Path(r['local_original_path']);shutil.copy2(old,OUT/'originals'/(old.stem+'-previous-resume12'+old.suffix))
  image(r,u,p,e);print(r['name'],r['size'],r['local_original_path'],flush=True)
 except Exception as ex:r['search_log'].append({'url':u,'result':str(ex)});print(r['name'],str(ex),flush=True)
save(data);contact()
