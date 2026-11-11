"""Publish source attribution and retained license links for integrated portraits."""
import html,json
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];WEB=ROOT/'football-portal/src/main/webapp'
ledger=json.loads((ROOT/'audit/integrity-20261009/media-integration/integrated.json').read_text(encoding='utf-8'))
esc=lambda value:html.escape(str(value or ''),quote=True)
items=[]
for ident,row in sorted(ledger.items(),key=lambda item:item[1]['name']):
    license=row.get('license') or {};credit=license.get('author') or row.get('attribution')
    links='<a href="'+esc(license.get('file_page') or row['profile_url'])+'">人物与图片来源</a>'
    if license.get('url'):links+=' · <a href="'+esc(license['url'])+'">'+esc(license.get('name'))+'</a>'
    description='展示副本：保留原始照片，按页面使用头颈裁切；可能调整尺寸、格式与 EXIF 朝向。原有许可适用于展示副本。'
    if row.get('media_kind')=='AI_DERIVED':
        description='AI辅助头像：基于已确认本人的真实参考照片生成或修复头颈图像，不是未经处理的摄影照片。参考原图、提示词与生成记录另行保留；生成细节可能与本人有所差异。'
    items.append('<article><img src="'+esc(row['display_asset'])+'" alt="'+esc(row['name'])+'"><div><h2>'+esc(row['name'])+'</h2><p>'+esc(credit)+'</p><p>'+links+'</p><p>'+description+'</p><small>'+esc(ident)+'</small></div></article>')
# Chat avatars have separate provenance from real player portraits.
chat_avatars=json.loads((WEB/'assets/chat-avatars/sources.json').read_text(encoding='utf-8'))
chat_items=['<article><img src="'+esc(row['asset'])+'" alt="'+esc(row['name'])+'"><div><h2>'+esc(row['name'])+'</h2><p>'+esc(row['description'])+'</p><small>'+esc(row['id'])+'</small></div></article>' for row in chat_avatars]
page='''<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>图片来源与署名 · 绿茵云</title><style>body{font:16px/1.7 system-ui,sans-serif;color:#292236;background:#f7f6fa;max-width:1100px;margin:40px auto;padding:0 24px}a{color:#6544b8}h1{font-size:32px}h2{font-size:20px;margin:0}article{display:flex;gap:24px;border-top:1px solid #ded8e8;padding:24px 0}img{width:100px;height:140px;object-fit:contain}p{margin:8px 0}small{color:#6a6177}</style><a href="index.html#home">← 返回绿茵云</a><h1>图片来源与署名</h1><p>本页列出本轮新增球员照片的来源、作者及已明确的许可。照片中的历史球衣不代表当前球队归属。未标注开放许可的照片，其权利仍归原发布方。</p>'''+''.join(chat_items)+''.join(items)+'</html>'
(WEB/'media-credits.html').write_text(page,encoding='utf-8')
print('Portrait credit entries:',len(items))
