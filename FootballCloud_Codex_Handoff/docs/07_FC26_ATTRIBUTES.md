# 07 · FC 26 属性导入、关联与可视化

## 1. 必须完成，不能降为可选

FC能力值是首期实质功能：真实CSV解析、持久化、字段字典、独立游戏目录、详情、筛选、原始属性图表、最多3名球员比较及来源说明。

完成条件不包括“只归档ZIP”“只提供空接口”“只做文字表格”“用硬编码数值画图”。未匹配现实球员也必须能在独立FC目录查看能力。

## 2. 来源与基线

本地ZIP路径见04号。主要输入为`data/offline/pl_players_full_from_save.csv`，上轮审计基线546行、149列。球队来自`pl_teams_full_from_save.csv`，名单及姓名可联合运行时roster和图片索引，必须按游戏ID核对。

游戏产品FC26，game_date为2026-05-25，导出批次20260925_082335。构建号/补丁版本未确认时留空；Live Editor版本不是游戏版本。数字和范围必须本地重新核验。

runtime的587名英超统计球员不等于都有完整属性；不能为没有G1属性记录的41名球员复制其他人的能力。

## 3. 字段解释审批

属性定义包括rawCode、显示名、值类型、单位、适用对象、解释状态、解释证据、dictionaryVersion。状态分APPROVED/PENDING/UNSUPPORTED。

Astra审定含义、ID和快照规则。能解析成数字不代表已理解含义；非直观编码必须有同版本字典、可信说明或原图核对证据。子Agent不得自行补足未知解释。

直接数值字段按以下候选白名单审定；这里给出业务显示映射，不宣称掌握游戏引擎计算权重。

| 组 | 原始字段 | 显示名称 |
|---|---|---|
| 总览 | overallrating、potential | 综合能力、潜力 |
| 速度/动作 | acceleration、sprintspeed、agility、balance、reactions、composure | 加速、冲刺速度、敏捷、平衡、反应、沉着 |
| 射门 | finishing、shotpower、longshots、volleys、penalties | 终结、射门力量、远射、凌空射门、点球 |
| 传球 | shortpassing、longpassing、vision、crossing、freekickaccuracy、curve | 短传、长传、视野、传中、任意球精度、弧线 |
| 控球 | ballcontrol、dribbling | 控球、盘带 |
| 防守 | interceptions、defensiveawareness、standingtackle、slidingtackle | 拦截、防守意识、站立抢断、滑铲 |
| 身体 | stamina、strength、jumping、aggression | 耐力、力量、弹跳、侵略性 |
| 门将 | gkdiving、gkhandling、gkkicking、gkreflexes、gkpositioning | 扑救、接球、开球、反应、站位 |

上轮观测举例：overallrating 57—91，potential 62—93，acceleration 19—95，sprintspeed 20—95，finishing 5—96，shortpassing 16—92，dribbling 8—92，stamina 18—95。它们只是本包观测范围，不是百分比或合法值域定义，不能用作全局硬编码校验。

## 4. 未确认字段

| 字段 | 已知形式 | 首期默认处理 |
|---|---|---|
| preferredposition1…7 | 数值位置编码 | 保留原码，得到字典才用中文位置筛选 |
| preferredfoot | 出现1/2 | 不猜左脚/右脚对应 |
| skillmoves | 出现0—4 | 不未经确认加1变星级 |
| weakfootabilitytypecode | 出现1—5 | 星级含义待核对 |
| nationality | 国家/地区编码 | 不当ISO码，不凭数字翻译 |
| birthdate/playerjointeamdate | 整数日期码 | 未知日期基准不解码、不充当现实转会日期 |
| pacdiv/shohan/paskic/driref/defspe/phypos | 缩写或复合字段 | 默认不用于标准六维总分图 |
| role、trait、icontrait等 | 枚举/位值 | 不猜角色职责或PlayStyles |
| 美术/体型/动画字段 | 游戏内部属性 | 原始保留，不进入能力图 |

部分未知字段不能成为取消FC模块的理由。先完整实现已解释直接属性；字典补齐后只扩展game域，不改变现实统计。

## 5. 独立模型与导入

数据表职责见05号，至少需要GamePlayer、GameSnapshot、GameAttributeDefinition、GameAttributeValue、GameRosterSnapshot和PlayerIdentityMatch。

流程：读取原始字节并校验 → 检查playerid唯一 → 绑定快照 → 保存原值 → 用已审定定义解析 → 非空/类型/异常值报告 → 生成可发布游戏快照 → 查询与图表。

属性唯一键为(gamePlayer, snapshot, definition)。重复导入同规则不重复写；新快照不覆盖旧快照。未知字段保存原值和PENDING，不填到numericValue冒充评分。

现实数据重导入、发布和模拟转会不能写game属性表。图片关联按游戏主体ID，不以现实ID数字碰撞。

## 6. 现实关联

状态：UNMATCHED、CANDIDATE、CONFIRMED、REJECTED。标准化姓名仅生成候选；同名、重音、简称、球队变动和来源不完整都可能造成歧义。

已确认需要证据记录、审查人和映射版本。现实数据缺出生日期时，不假设已做出生日期匹配。一个游戏身份不能同时确认到多个现实主体。

现实资料页只通过CONFIRMED关联读取独立游戏区块，且保留“现实统计/FC游戏属性”分区。未匹配仍有独立URL、头像占位、数值与来源。撤销确认后现实页不再挂接，但游戏资料不消失。

已活动模拟场景固定初始化时的身份映射，不因后来确认匹配而悄悄合并两个场景球员或删除历史。

## 7. 必做页面与图表

### 独立FC目录

入口“FC 26能力中心”。显示快照选择、关键词、游戏球队、综合/潜力范围、已确认位置、属性筛选和比较选择。未知位置过滤选项不可伪造；可提供“位置待确认”。

### 能力详情

顶部显示姓名、游戏头像/占位、FC26标识、游戏内日期、导出批次、现实匹配状态。核心区为综合能力和潜力卡片，下面按属性组给出条形图及原始数值。

### 雷达图

默认六轴仅使用六个直接字段：加速acceleration、终结finishing、短传shortpassing、盘带dribbling、站立抢断standingtackle、耐力stamina。轴名称就是字段含义，不称作游戏原生“六大总分”，不求平均重新生成PAC/SHO等。

门将位置确认后可以使用五个门将直接字段专用图。所有球员有门将字段不等于所有球员都是门将，不用属性大小猜位置。

### 球员比较

最多3人，同一gameSnapshot和字典版本；对齐相同原字段，以并列条形图、雷达系列和数据表展示。非空差值可直接计算并标明“游戏属性数值差”，不能称现实能力差异或未来成长预测。

### 坐标与缺失

图表展示原始评分，不做逐球员min-max归一化。首选统一0—100显示刻度作为视觉尺度，不解释为百分比或评分合法范围；若数据超出该范围，不能截断，应由Astra决定一致扩轴或阻止该异常图发布。

缺失值与未知编码显示“未提供/待解释”，不能补0形成雷达点。缺轴时优先降为可用项条形图与说明，而非造完整多边形。

鼠标提示提供字段代码、显示名、原值、来源、快照；同时提供表格用于数值核验与无障碍访问。组标题不能暗示该组存在一个未提供的综合评分。

## 8. 游戏属性在市场中的用途

市场可提供显式“FC游戏综合能力/潜力”筛选，仅对当前场景基准中具备已确认游戏关联或原生GAME身份的球员生效。无游戏值的现实球员标未提供，不按0排序。

不能依据OVR自动报价、算真实身价、决定现实比赛结果或修改归属。游戏能力作为用户参考，不驱动隐藏自动接受策略。

## 9. 测试与负责人

Astra：字典、来源、身份规则和隔离审查。Sol-Game：解析/持久化/查询。Sol-Visual与Luna：按契约和原图实现图表及组件。

必测：CSV原值到数据库到DTO到图表逐点一致；未知枚举不解码；重复导入；多快照隔离；未匹配正常详情；错误匹配不可见；比较不补0；无字段无法筛选时明确报错；现实重导入与模拟转会不改变属性。

页面原图必须本地实际查看，见09号与workflow/UI_REFERENCE_MAP.md。
