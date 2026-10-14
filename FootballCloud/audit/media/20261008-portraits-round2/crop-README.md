# 官方头像显示裁切

原始 `assets/media/real-heads/*.png` 不修改、不覆盖。`fcMedia.image()` 将已分析头像放入与原页面 class 同尺寸的 span 裁窗；内部原始 img 通过一个共享 ResizeObserver 做等比缩放和平移。所有页面使用同一原图裁框，包括首页、目录、详情、榜单、阵容和模拟市场。原有 lazy、async decoding、alt、加载失败后姓名首字 fallback 保留。

原有 FC 180px 头颈图无裁切；无可靠自动参数的图须人工查看后设置专用裁框。无元数据图，以及不支持 ResizeObserver 的浏览器保留原图显示。`crop-analysis.json` 逐图记录原因与原图 SHA-256，`crop-summary.json` 列出未裁切文件。

第二轮人工覆核已经覆盖自动分析保留的49张半身/全躯干图；`crop-overrides.json` 存储逐图像素裁框、真实视觉理由和原图 SHA-256，当前243张官方图全部有显示裁框。7张720×981 MU不透明图、1000×940 MU门将、Chelsea 600×900及3333×5000青年图、Palace抱臂图均按头发/脸/颈/领口的位置逐图取景，并未使用统一顶部50%。49图原图与裁窗缩略对照保存在 `crop-original-review-1..3.png` 与 `crop-window-review-1..3.png`，只作内部视觉审查；前端仍引用原始PNG。

## 补充/替换头像后重新生成

```powershell
& 'C:/Users/19148/.cache/codex-runtimes/codex-primary-runtime/dependencies/python/python.exe' tools/analyze_portrait_crops.py --overrides audit/media/20261008-portraits-round2/crop-overrides.json
node --check football-portal/src/main/webapp/assets/media.js
node --check football-portal/src/main/webapp/assets/portrait-crops.js
```

脚本只读取 PNG、写生成的 `assets/portrait-crops.js` 和本目录 `crop-analysis.json`、`crop-summary.json`。下载/补图任务完成后必须重跑，确保元数据与最终原图一致。脚本也会默认读取已保存的 `crop-overrides.json`；带 SHA-256 的人工覆核图如被替换，会明确报错并要求重新查看原图，防止旧框误套新图。

## 人工覆核裁框

创建 JSON 文件，key 为文件名，rect 为原始图片像素 `[left, top, width, height]`。`reason` 写真实覆核依据，`null` 可明确保持原图：

```json
{
  "p622758.png": {"rect": [108, 0, 290, 290], "reason": "已查看原图，保留完整头发、脸、颈部和少量领口"},
  "p649240.png": null
}
```

```powershell
& 'C:/Users/19148/.cache/codex-runtimes/codex-primary-runtime/dependencies/python/python.exe' tools/analyze_portrait_crops.py --overrides audit/media/20261008-portraits-round2/crop-overrides.json
```

工具验证覆核裁框在原图内；重新生成时需再次传入同一覆核文件。未查看原图的人工参数不可凭空填写。

## 已执行检查

- 已打开并查看 `p622758.png` 官方半身图及原有 `heads/p246669.png` 180px 头颈参考。
- 额外打开并查看 `p176297.png`、`p156074.png`、`p69752.png`、`p105717.png`、`p111452.png`、`p211975.png`，检查宽头、头发及不同分辨率半身轮廓。
- `node --check` 两份 JS 返回退出码 0；Python `py_compile` 返回退出码 0。
- 已逐图查看49张自动未裁切原图缩略和49张人工裁窗缩略，保留完整头发、颈部及少量领口。
- 已单独打开7张MU 720×981图、MU 1000×940门将图、两张500×500长发图、6张600×900 Chelsea图、两张3333×5000青年图和Palace 626×929抱臂图，按实际内容覆核参数。
- 裁框适配宽卡片时按 `min(容器宽/裁框宽, 容器高/裁框高)` 等比缩放，裁框在容器中水平居中、底部对齐；长方形裁框会有可预测的左右留白，图片不拉伸，宽度不挤占卡片布局。
- 部署后页面视觉验收由主 Agent 执行，本记录不将语法检查表述为浏览器验收。
