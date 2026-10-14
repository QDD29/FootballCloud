from pathlib import Path
import json,re,hashlib,collections,datetime
R=Path(__file__).resolve().parents[1];P=R.parents[1]
read=lambda p:json.loads((R/p).read_text(encoding='utf-8-sig'))
rows=read('05_TRACEABILITY_MATRIX.json');base=read('agents/A/requirement-candidates.json');issues=[]
required=['requirement_id','source_file','locator','quote','attribute','applicable_stage','acceptance','current_implementation','source_code','configuration_evidence','runtime_evidence','model_report_evidence','verdict','severity','gap','minimal_remediation','verification_after_remediation','teacher_question']
for r in rows:
    for k in required:
        if k not in r or not str(r[k]).strip():issues.append([r['requirement_id'],'empty',k])
    for ref in r['source_code'].split('; '):
        m=re.match(r'^(.*):(\d+)$',ref)
        if m:
            f=Path(m[1]);n=int(m[2]);valid=f.exists() and n<=len(f.read_text(encoding='utf8').splitlines())
            if not valid:issues.append([r['requirement_id'],'invalid source',ref])
ids=[r['requirement_id'] for r in rows]
if len(ids)!=len(set(ids)):issues.append('duplicate IDs')
for r in base:
    if r['requirement_id'] not in ids:issues.append(['missing baseline',r['requirement_id']])
for r in rows:
    if r['requirement_id'].startswith('REQ-MODEL') and r['verdict'] not in ['D','E']:issues.append(['excluded model misclassified',r['requirement_id']])
coverage=read('03_READING_COVERAGE.json')
if len(coverage)!=368:issues.append('coverage count')
inventory=read('agents/B/source-inventory.json')['snapshot_inputs'];changed=[]
for item in inventory:
    f=P/item['path']
    if not f.exists() or hashlib.sha256(f.read_bytes()).hexdigest()!=item['sha256']:changed.append(item['path'])
files=[]
for n in range(1,15):
    matches=list(R.glob(f'{n:02}_*'))
    if not matches:issues.append(['missing deliverable',n])
    files += [str(p.relative_to(R)) for p in matches]
graphs=(R/'07_ARCHITECTURE.md').read_text(encoding='utf8').count('```mermaid')
if graphs!=5:issues.append(['diagram count',graphs])
result=dict(time=datetime.datetime.now().astimezone().isoformat(),rows=len(rows),baseline=len(base),columns=len(rows[0]),coverage=len(coverage),coverage_by_source=dict(collections.Counter(c['source_id'] for c in coverage)),source_files_checked=len(inventory),source_files_changed=changed,original_hashes_unchanged=all(m['original_unchanged'] for m in read('02_SOURCE_MANIFEST.json')),diagrams=graphs,deliverables=files,issues=issues)
(R/'evidence/deliverable-validation.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf8')
print(json.dumps(result,ensure_ascii=False,indent=2))
