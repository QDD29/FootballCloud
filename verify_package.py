from pathlib import Path
import hashlib
root=Path(__file__).resolve().parent
failures=[]; checked=0
for line in (root/'MANIFEST.sha256').read_text(encoding='utf-8').splitlines():
    expected,name=line.split('  ',1)
    path=(root/name).resolve()
    if not path.is_relative_to(root) or not path.is_file(): failures.append(name); continue
    digest=hashlib.sha256()
    with path.open('rb') as stream:
        for block in iter(lambda:stream.read(1048576),b''): digest.update(block)
    if digest.hexdigest()!=expected: failures.append(name)
    checked+=1
print('Checked:',checked,'Failures:',len(failures))
for name in failures: print('FAILED:',name)
raise SystemExit(1 if failures else 0)
