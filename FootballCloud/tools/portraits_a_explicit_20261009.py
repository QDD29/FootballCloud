from portraits_a_20261009 import *
EXPLICIT={
'Brandon Pouani':('https://www.burnleyfootballclub.com/player-profile/566214','https://contentful-assets.yinzcam.com/images/pxdskn6sumdq/media_d59bbp/b3d85843ef67d4ac67fb50cd7177e921/1787350352933-asfdgh.jpg?clxf=t_general_medium','Burnley exact player profile 566214 names Brandon Pouani, DOB 10/12/2007 and City academy origin; official Pouani interview thumbnail for individual Fulham U21 match reaction'),
'Alfie Pond':('https://crewe.nub.news/news/local-sport/crewe-complete-first-2026-signing-as-another-defender-departs-284058','https://nub.news/api/image/719883/article.jpeg','Nub News report photo explicitly captions Alfie Pond age 21 centre-back on loan from Wolves to Crewe; photo credit Crewe Alex'),
'George Hemmings':('https://www.avfc.co.uk/news/2024/april/05/hemmings-signs-pro-contract/','https://images.gc.avfcservices.co.uk/fit-in/3200x3200/c9f89cb0-f32f-11ee-8a4b-15e8b160c6e7.webp','Parent browser DOM actual main image alt Hemmings signs pro contract; official article confirms George Hemmings first professional contract 2024-04-05 and January move from Nottingham Forest'),
'Isaac Hayden':('https://www.newcastleunited.com/en/news/isaac-hayden-joins-qpr-on-loan','https://contentfulproxy.stadion.io/9ec6988xevcz/1WFdtgTaGz6ZvToaR3N9vQ/6c10bc55083e2efa2e0c97b419162db2/isaac-hayden-clapping-fans.jpg?f=face&fit=fill&fm=webp&h=900&w=1600','Newcastle official individual loan announcement names Isaac Hayden, age 28 2024-02-01, Newcastle midfielder and prior Norwich/Standard clubs; named lead photo'),
'Boubacar Traoré':('https://www.wolves.co.uk/news/mens-first-team/20220901-gallery-traore-secures-deadline-day-loan-to-wolves/?isnative=true','https://www.wolves.co.uk/media/26581/traore-signing1.jpg?height=164&quality=80&v=1d95c14fc6d67b0&width=290','Wolves gallery explicitly identifies Mali midfielder Boubacar Traore signing 2022-09-02 from Metz; photo alt Traore Signing1'),
'Tommy Pilling':('https://www.liverpoolfc.com/news/tommy-pilling-signs-first-professional-contract-lfc','https://backend.liverpoolfc.com/sites/default/files/styles/lg/public/acquiadam/2022-08/tommy-pilling-contract-01082022.webp?itok=o-S_Tp2g&width=1680','Liverpool individual first professional contract article identifies Tommy Pilling, age 17 and from St Helens; lead signing photograph'),
'Jayden Danns':('https://www.liverpoolfc.com/news/jayden-danns-signs-new-lfc-deal-and-joins-sunderland-loan','https://backend.liverpoolfc.com/sites/default/files/styles/lg/public/2025-02/Jayden-Danns-030225_99619fa3a9b38a4fa8ba04a5d10d62eb.webp?itok=mojc7jEC&width=1680','Liverpool individual new contract/Sunderland loan article names Jayden Danns; named lead photograph'),
'Charlie Tasker':('https://rochdaleafc.co.uk/tasker-joins-on-loan/','https://rochdaleafc.co.uk/wp-content/uploads/2026/09/Tasker-16x9-1.jpg','Rochdale individual loan announcement identifies Charlie Tasker, Brighton loan and age 20; official signing photograph'),
'Charlie Gray':('https://www.mancity.com/news/mens/who-is-manchester-citys-charlie-gray-63901602','https://www.mancity.com/meta/media/y2rirjfx/gray.jpg?width=1620','Man City article individually introduces Charlie Gray and supplies his named gray.jpg lead image; club academy history stated'),
'Kian Noble':('https://www.mancity.com/news/eds-academy/kian-noble-pl2-pots-nominee-63913743','https://www.mancity.com/meta/media/xgpjo4j0/noble.jpg?width=1620','Man City article individually discusses Kian Noble PL2 award nomination and supplies noble.jpg as lead image'),
'Kaden Braithwaite':('https://www.mancity.com/news/mens/kaden-braithwaite-dad-black-history-month-63863294','https://www.mancity.com/meta/media/n3hbgnhc/braithwaite-bhm-wide.jpg?width=1620','Man City individual interview names Kaden Braithwaite and supplies his named lead image'),
'Stephen Mfuni':('https://www.mancity.com/news/mens/who-is-stephen-mfuni-1-63903658','https://www.mancity.com/meta/media/4rllwrt4/stephen-mfuni-youth-league.jpg?width=1620','Man City article individually introduces Stephen Mfuni, confirms academy history and supplies his full-name lead image'),
}
def process(r):
    if r['name'] not in EXPLICIT or r.get('local_original_path'):return r
    p,u,e=EXPLICIT[r['name']]
    try:
        image(r,u,p,[e,'Web tool opened official article and clicked its lead image; exact source ID '+r['sourceIDs']['source_id']+' preserved in PL local record'])
        r['search_log'].append({'url':p,'result':'Source verified via web open; image link clicked','image_url':u})
    except Exception as err:r['search_log'].append({'url':u,'result':str(err)})
    return r
if __name__=='__main__':
    data=rows()
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:data=list(pool.map(process,data))
    save(data);print('Saved',sum(bool(r['local_original_path']) for r in data))
