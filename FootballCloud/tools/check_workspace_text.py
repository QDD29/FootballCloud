"""Strict UTF-8 and suspicious replacement text scan for changed source files."""
import argparse,json,subprocess
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
def main():
 p=argparse.ArgumentParser();p.add_argument('--baseline',required=True);args=p.parse_args()
 prefix=['git','-c','safe.directory='+ROOT.as_posix(),'-C',str(ROOT)]
 changed=subprocess.check_output(prefix+['diff','--name-only',args.baseline],text=True,encoding='utf-8').splitlines()
 changed+=subprocess.check_output(prefix+['ls-files','--others','--exclude-standard'],text=True,encoding='utf-8').splitlines()
 errors=[];warnings=[];count=0
 for name in sorted(set(changed)):
  f=ROOT/name
  if not f.is_file() or f.suffix not in {'.html','.js','.css','.md','.java','.cjs','.py','.ps1'}:continue
  count+=1
  try:text=f.read_text(encoding='utf-8-sig',errors='strict')
  except UnicodeError:errors.append({'path':name,'error':'invalid UTF-8'});continue
  if chr(0xfffd) in text:errors.append({'path':name,'error':'Unicode replacement character'})
  suspicious=['\u951f\u65a4\u62f7','\u00c3\u00a9','\u00e2\u20ac\u2122','\u5a34\u5b2d\u762f']
  for line_number,line in enumerate(text.splitlines(),1):
   if any(fragment in line for fragment in suspicious):warnings.append({'path':name,'line':line_number,'warning':'Check possible mojibake manually'})
 print(json.dumps({'checked':count,'errors':errors,'warnings':warnings,'result':'FAIL' if errors else 'PASS'},ensure_ascii=False,indent=2))
 if errors:raise SystemExit(1)
if __name__=='__main__':main()
