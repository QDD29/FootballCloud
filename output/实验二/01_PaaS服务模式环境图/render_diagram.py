from pathlib import Path
import ctypes
import hashlib
import json
import shutil
import winreg
from html import escape
from PIL import Image, ImageDraw, ImageFont

OUT = Path(__file__).resolve().parent
OUT.mkdir(parents=True, exist_ok=True)

class MemoryStatus(ctypes.Structure):
    _fields_ = [('length', ctypes.c_ulong), ('load', ctypes.c_ulong)] + [
        (key, ctypes.c_ulonglong) for key in
        ['total', 'available', 'pageTotal', 'pageAvailable', 'virtualTotal', 'virtualAvailable', 'extendedAvailable']]

memory = MemoryStatus()
memory.length = ctypes.sizeof(memory)
if not ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(memory)):
    raise OSError('GlobalMemoryStatusEx failed')
ram = round(memory.total / 1024**3, 1)
with winreg.OpenKey(winreg.HKEY_LOCAL_MACHINE, r'HARDWARE\DESCRIPTION\System\CentralProcessor\0') as key:
    cpu = winreg.QueryValueEx(key, 'ProcessorNameString')[0].strip()
with winreg.OpenKey(winreg.HKEY_LOCAL_MACHINE, r'SOFTWARE\Microsoft\Windows NT\CurrentVersion') as key:
    os_evidence = {k:winreg.QueryValueEx(key,k)[0] for k in ['ProductName','DisplayVersion','CurrentBuildNumber']}
disk = shutil.disk_usage('X:/')
sources = [
    Path(r'C:\Users\王朝阳\OneDrive\Desktop\云服务工程\文档\01_课程云服务开发环境与架构说明.md'),
    Path(r'C:\Users\王朝阳\OneDrive\Desktop\云服务工程\文档\02_实验二图模型与工程文档制作清单.md'),
    Path(r'X:\FootballCloud\FootballCloud\pom.xml'),
    Path(r'X:\FootballCloud\FootballCloud\config\runtime.example.json'),
]
evidence = {
    'date':'2026-10-15', 'timeZone':'Asia/Shanghai',
    'diagramKind':'01 PaaS 服务模式环境图',
    'hardware': {'cpu':cpu,'physicalMemoryBytes':memory.total,'physicalMemoryGiB':ram,
                 'projectVolume':'X:','volumeCapacityBytes':disk.total,
                 'volumeCapacityGiB':round(disk.total/1024**3,1)},
    'osRegistry':os_evidence,
    'osLabelReason':'Use Windows x64 only: registry ProductName is a legacy string, exact marketing edition not independently verified.',
    'cim':'Unavailable to this client; CPU read from registry, RAM via GlobalMemoryStatusEx, logical volume via disk_usage.',
    'sources':[{'path':str(p),'sha256':hashlib.sha256(p.read_bytes()).hexdigest()} for p in sources],
    'status':'Course baseline plus source configuration; not a current deployment proof',
}
(OUT/'取证记录.json').write_text(json.dumps(evidence,ensure_ascii=False,indent=2),encoding='utf-8')

W,H,SCALE=1800,1600,2
im=Image.new('RGB',(W*SCALE,H*SCALE),'white')
draw=ImageDraw.Draw(im)
svg=[f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}" role="img" aria-labelledby="title desc">',
     '<title id="title">足球云 PaaS 服务模式环境图</title>',
     '<desc id="desc">课程成果01。五类环境由上到下为中间件、软件开发平台、运行时环境、设计环境和基础设施。区分课程基线、源码配置与本机核验；不表示已完成部署。</desc>',
     '<rect width="1800" height="1600" fill="white"/>']
font_regular=r'C:\Windows\Fonts\msyh.ttc'
font_bold=r'C:\Windows\Fonts\msyhbd.ttc'
palette={'ink':'#142B45','muted':'#4E6177','line':'#7995B2','blue':'#215B91','fill':'#F2F6FA','pale':'#F7F9FC','amber':'#965B08'}
records=[]

def rect(x,y,w,h,fill='white',stroke=None,width=1):
    draw.rectangle((x*SCALE,y*SCALE,(x+w)*SCALE,(y+h)*SCALE),fill=fill,
                   outline=stroke,width=int(width*SCALE))
    svg.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="{fill}"'+
               (f' stroke="{stroke}" stroke-width="{width}"' if stroke else '')+'/>')

def line(x1,y1,x2,y2,color,width=1):
    draw.line((x1*SCALE,y1*SCALE,x2*SCALE,y2*SCALE),fill=color,width=int(width*SCALE))
    svg.append(f'<line x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}" stroke="{color}" stroke-width="{width}"/>')

def text(x,y,value,size=29,bold=False,color=None,maxwidth=None):
    color=color or palette['ink']
    font=ImageFont.truetype(font_bold if bold else font_regular,size*SCALE)
    length=draw.textlength(value,font=font)/SCALE
    if maxwidth and length>maxwidth:raise ValueError(f'Text overflow: {value}: {length}>{maxwidth}')
    draw.text((x*SCALE,y*SCALE),value,font=font,fill=color,anchor='lt')
    # Font ascent offset from Pillow's top anchor, translated to an SVG baseline.
    bbox=font.getbbox(value)
    ascent=font.getmetrics()[0]
    baseline=y+(ascent-bbox[1])/SCALE
    svg.append(f'<text x="{x}" y="{baseline}" font-family="Microsoft YaHei, sans-serif" font-size="{size}" font-weight="{700 if bold else 400}" fill="{color}">{escape(value)}</text>')
    records.append({'text':value,'x':x,'y':y,'width':round(length,2),'size':size})

text(72,38,'足球云 PaaS 服务模式环境图',size=49,bold=True)
text(74,105,'实验二 · 成果 01  |  Java / J2EE 路线  |  课程基线与项目配置',size=26,color=palette['muted'])
rect(72,160,1656,1194,fill='white',stroke=palette['blue'],width=2)
rect(73,161,1654,68,fill='#E8F0F8')
text(104,179,'PaaS 服务模式环境',size=32,bold=True)
text(1042,184,'环境组成视图 · 本机部署待验证',size=25,color=palette['blue'],maxwidth=650)

def row(y,h,label,status,content,notes=None):
    x,w=104,1592
    rect(x,y,w,h,fill='white',stroke=palette['line'],width=1.5)
    rect(x+1,y+1,268,h-2,fill=palette['fill'])
    line(373,y,373,y+h,palette['line'])
    text(128,y+27,label,size=31,bold=True,maxwidth=238)
    # Status is textual, so meaning never depends on color alone.
    for i,value in enumerate(status):text(128,y+81+i*32,value,size=23,color=palette['muted'],maxwidth=236)
    for i,value in enumerate(content):text(403,y+28+i*48,value,size=29,maxwidth=1260)
    if notes:text(403,y+h-44,notes,size=24,color=palette['muted'],maxwidth=1260)

row(251,210,'中间件',['源码配置','本机部署待核验'],[
    'Tomcat 9.0.24：SaaS 门户  /  football-portal.war',
    'WildFly 10.0.0.Final：PaaS 业务组件  /  football-paas.ear',
    '配套数据资源：MySQL 5.7.44；由 WildFly 经 JNDI / JPA 访问',
],notes='项目端口约定：Tomcat 8088  ·  WildFly 8080  ·  MySQL 3306')
row(480,164,'软件开发平台',['课程基线 / 本机核验'],[
    'MyEclipse 2017：Java / J2EE 开发与容器集成（课程基线）',
    'Maven 3.9.x：八模块构建；本机已核验为 3.9.9',
],notes='IDE 安装、工程导入、JDK 8 构建及 IDE 发布操作待核验')
row(663,176,'运行时环境',['课程基线 / 源码目标'],[
    'Java 8：JDK 1.8、JRE / JVM；源码与字节码目标均为 1.8',
    'Java EE 7（javax）：Servlet 3.1  ·  EJB 3.2  ·  JPA 2.1  ·  JTA / JNDI',
],notes='Tomcat 与 WildFly 使用各自 JVM；当前 PATH 的 JDK 21 不能视为目标环境已验证')
row(858,164,'设计环境',['课程基线','原生模型 / 实操待核验'],[
    'PowerDesigner 16.5：建立“足球云”云服务工程项目',
    '需求、架构、流程与数据建模：RQM / EAM / BPM / CDM / PDM',
],notes='本图是可编辑布局参考；PowerDesigner 原生模型与真实操作截图另行取证')
row(1041,280,'基础设施',['本机硬件只读核验','网络为工程约定'],[
    f'开发主机：Windows x64；CPU：Intel Core i9-14900HX',
    f'系统可见物理内存：{ram:.1f} GiB；项目盘 X:（逻辑卷）：{disk.total/1024**3:.1f} GiB',
    '项目位置：X:\\FootballCloud\\FootballCloud',
    '网络：TCP/IP，本机回环 127.0.0.1（本地联调约定）',
],notes='当前按单机本地联调描述；物理 / 虚拟部署属性、独立服务器及集群规模待核验')

text(74,1381,'图例：课程基线＝教学目标；源码配置＝工程约定；本机核验＝本轮只读取证。',size=25,color=palette['muted'],maxwidth=1650)
text(74,1422,'五类矩形表示环境组成；纵向排列沿用课程示例，不表示请求执行顺序。',size=25,color=palette['muted'],maxwidth=1650)
text(74,1463,'差异：本机 PATH 为 JDK 21.0.11；MySQL 5.7 替代早期 5.6 示例的口径待确认。',size=25,color=palette['amber'],maxwidth=1650)
text(74,1504,'依据：制作清单 01、操作指导第 7 / 11 页、项目 POM 与配置；此图不是部署证明。',size=25,color=palette['muted'],maxwidth=1650)
text(74,1551,'2026-10-15  ·  Football Cloud',size=22,color=palette['muted'])
text(1230,1551,'可编辑参考图 / 非软件窗口截图',size=22,color=palette['muted'],maxwidth=496)

svg.append('</svg>')
(OUT/'01_足球云_PaaS服务模式环境图.svg').write_text('\n'.join(svg)+'\n',encoding='utf-8')
im.save(OUT/'01_足球云_PaaS服务模式环境图.png',dpi=(300,300))
(OUT/'layout-check.json').write_text(json.dumps({'canvas':[W,H],'pngPixels':list(im.size),'labels':records,'allTextWidthChecksPassed':True},ensure_ascii=False,indent=2),encoding='utf-8')
print('Rendered',im.size,'labels',len(records),'RAM GiB',ram,'X GiB',round(disk.total/1024**3,1))
