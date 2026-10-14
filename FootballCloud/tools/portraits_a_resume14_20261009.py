from portraits_a_20261009 import *
sys.stdout.reconfigure(encoding='utf8')
data=rows()
specs={
'Joe Knight':('https://cdn.suttonunited.net/wp-content/uploads/2026/09/11201221/Joe-Knight-240x300.webp','https://www.suttonunited.net/player/joe-knight/',['Official Sutton individuallynamedprofile imagealtJoeKnight exactpublished240x300URL viaweb; Brighton->Stevenage->Suttonloan chain same PL567121.']),
'Callan McKenna':('https://ichef.bbci.co.uk/ace/standard/1600/cpsprodpb/286c/live/a6997540-4451-11f0-b6e6-4ddb91039da1.png','https://www.bbc.co.uk/sport/football/articles/c20q4l3dzn2o',['BBC namedcomposite RossDoohan/CallanMcKenna, SNScredit8June2025. BodyBournemouth18QueensParkFeb2024; identityphoto-comparisonrequired.']),
'Harrison Dudziak':('https://arsenalyouth.wordpress.com/wp-content/uploads/2025/12/img_6350.jpg?w=1024','https://arsenalyouth.wordpress.com/2025/12/21/confirmed-arsenal-midfielder-harrison-dudziak-joins-braintree-town-on-one-month-loan-deal/',['JeorgeBird namedloanreport21December2025 ArsenalU21HarrisonDudziak19toBraintree, exactarticlemainimg; linkedofficialArsenal /news/harrison-dudziak-joins-braintree-town-loan forconfirmation. LocalPL499173namesArsenalHarrison distinctproviderIDs.'])}
for r in data:
 if r['name'] not in specs:continue
 u,p,e=specs[r['name']]
 try:image(r,u,p,e);print(r['name'],r['size'],r['local_original_path'],flush=True)
 except Exception as ex:r['search_log'].append({'url':u,'result':str(ex)});print(r['name'],str(ex),flush=True)
save(data);contact()
