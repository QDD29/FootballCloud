import json,urllib.request,urllib.error,http.cookiejar,os
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
class Client:
 def __init__(self):
  self.base=os.environ.get('FOOTBALL_API_BASE_URL','http://127.0.0.1:8088/football-portal/api/v1');self.csrf=None
  self.opener=urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
 def call(self,method,path,body=None,expect=200):
  headers={'Content-Type':'application/json'}
  if self.csrf:headers['X-CSRF-Token']=self.csrf
  req=urllib.request.Request(self.base+path,data=None if body is None else json.dumps(body).encode('utf-8'),headers=headers,method=method)
  try:
   with self.opener.open(req,timeout=120) as response:status=response.status;result=json.load(response)
  except urllib.error.HTTPError as error:status=error.code;result=json.load(error)
  if status!=expect:raise AssertionError(f'{method} {path}: expected {expect}, got {status}: '+json.dumps(result,ensure_ascii=False))
  return result
 def login(self,username='admin',password=None):
  if password is None:password=(ROOT/'.local/admin-password.txt').read_text(encoding='utf-8').strip()
  result=self.call('POST','/session',{'username':username,'password':password});self.csrf=result['data']['csrfToken'];return result['data']['user']
