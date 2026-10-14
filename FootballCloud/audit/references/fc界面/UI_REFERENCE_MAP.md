# FC 游戏界面原图审计

来源包：`球员球队联赛资源数据/fc界面.zip`；安全解压副本位于 `FootballCloud/audit/references/fc界面/originals/`。枚举67个包内文件（66张JXR与1个CSV），包内文件不执行。JXR使用Windows WPF `BitmapDecoder`转为副本，PNG写到`previews/`，不覆盖JXR。以`previews/conversion_manifest.csv`和磁盘文件交叉核对，共44张全尺寸2560×1440 PNG；其余22张JXR没有全尺寸PNG。部分未转PNG的JXR另有供查看用的`review/*.jpg`副本；这些JPEG不计入44张PNG转换数。具体图片查看状态仍以表格`图像检查`列为准。

| # | 原始包内路径 | SHA-256 | 页面映射 | 预览副本 | 图像检查 | 观察/状态 |
|---:|---|---|---|---|---|---|
| 1 | `fc界面/01_主页面_01_联赛赛程与待办.jxr` | `349df346287f922649cd72c924185418a9ddf018239d753485a055d5b79f54ad` | UI01 | `previews/fc界面/01_主页面_01_联赛赛程与待办.png` | VIEWED | 已看：页面顶部导航与曼城赛程、倒计时和待办在左，新闻卡在右；底部显示消息与待办入口。 |
| 2 | `fc界面/01_主页面_02_新闻卡片.jxr` | `b49f64a1b53f74935c3458e3ba37d50d43a3e5bc5ca69563bbdd71fcec9e10ed` | UI01 | `previews/fc界面/01_主页面_02_新闻卡片.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 3 | `fc界面/01_主页面_03_欧冠比赛日与待办.jxr` | `4fe003a00ad00cb2fb90bb251dc5280dc5bf88d8d6c3dfd40a8de01f6323ecd2` | UI01 | `previews/fc界面/01_主页面_03_欧冠比赛日与待办.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 4 | `fc界面/02_通知页面_收件箱与球员消息.jxr` | `8c1366fa519a44de8fb42df9dfe2825a097fe4f8cc829c79f101a3a0e37445de` | UI11 / UI14 | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 5 | `fc界面/03_球队阵容管理页面_01_首发阵容与球员资料.jxr` | `d5ecddd4d2a4054f5b10af2a2c91749ddc6af0d47383fd122e58b0cfad754e13` | UI03 / UI12 | `previews/fc界面/03_球队阵容管理页面_01_首发阵容与球员资料.png` | VIEWED | 已看：阵型球场、替补列表和所选球员属性面板同屏；能力项分组显示原值。 |
| 6 | `fc界面/03_球队阵容管理页面_02_替补与预备队球员资料.jxr` | `f35ad7e7c4e41fa9b93c6e7e1ca54370722c57c292b80d61a7828ace68ea32d1` | UI03 / UI12 | `previews/fc界面/03_球队阵容管理页面_02_替补与预备队球员资料.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 7 | `fc界面/04_战术与阵型页面_01_战术预设与阵型.jxr` | `ffba701030a27860e6915193171ef0a2a92e3bfc2a4b7fe23160b11fcf91a55d` | UI12 | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 8 | `fc界面/04_战术与阵型页面_02_球员角色与职责.jxr` | `4665b9b8875fdceec1ec07165415265f004ce323ba3b32e7dd117c2163db0c01` | UI12 | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 9 | `fc界面/04_战术与阵型页面_03_阵型选择_4231紧凑.jxr` | `796f3ecfc21dd6371a26ae69c9454d159b1fc9219ea2ab9bd1a94a9cc006895a` | UI12 | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 10 | `fc界面/04_战术与阵型页面_04_阵型选择_4141.jxr` | `eb3e02197692462cdf2bdda0c3158b83e865f8d17a5ab9c4f6fa637d4d8d9ab9` | UI12 | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 11 | `fc界面/04_战术与阵型页面_05_阵型选择_4132.jxr` | `693fd343ab2300df570894b16b12b2854d943ad7b14f053a4f158a813c84ffde` | UI12 | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 12 | `fc界面/05_球队中心页面_01_球员状态_贝蒂内利.jxr` | `93eae37c871ca9ae791fd22c5b5b06742613b898efae1334c05b289850ce04be` | UI03 / UI06 | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 13 | `fc界面/05_球队中心页面_02_球员状态_姆巴马.jxr` | `0468ee095b30bc3b40ebb8395502181e2b836aaa6ecd51a71b90e126f20c5308` | UI03 / UI06 | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 14 | `fc界面/05_球队中心页面_03_统计数据_哈兰德.jxr` | `ec6e3942a56c6125fb507cba57be189e6f88fea3d683af9853e922e6d8f473ef` | UI03 / UI06 | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 15 | `fc界面/05_球队中心页面_04_球员属性_哈兰德.jxr` | `b9d8c929823dfd74bd05e2a86c89101818ca042d592c0a3d7a24b4aad4e7e477` | UI03 / UI06 | `review/33.jpg`（查看副本；无全尺寸PNG） | VIEWED | 已看：左侧球员名单，右侧能力卡；顶部位置分布徽标，下方速度/射门/传球/盘带/防守/体能及细项。属性卡和球员资料同页。 |
| 16 | `fc界面/05_球队中心页面_05_球员财务_哈兰德.jxr` | `7de852c5088082de2638e0c22205e4dcb21aac1fa9ab5447ec4c137b6ada84ad` | UI03 / UI06 | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 17 | `fc界面/06_发展计划页面_01_守门员能力_奥尔特加.jxr` | `c55d3146719f92f011eeb0386a18ac3f035fd0682e667cb91452edf595eec91a` | UI06 | `review/35.jpg`（查看副本；无全尺寸PNG） | VIEWED | 已看：门将训练能力使用扑救、控球、开球、反应、速度、站位六个直接类目及对应细项。 |
| 18 | `fc界面/06_发展计划页面_02_后卫能力_奥赖利.jxr` | `2058bb21b179ea73d77f871ad88e5beff74dc52fcfaec1e5afb5ecf7cf80d6c2` | UI06 | `review/36.jpg`（查看副本；无全尺寸PNG） | VIEWED | 已看：非门将属性依速度、射门、传球、盘带、防守、体能六组展示细项；左侧球员列表。 |
| 19 | `fc界面/07_转会页面_01_全球转会网络与球探报告.jxr` | `93102ba35a3e495ec2bd15faf23926f0e14ea20c30f12a84cd86da649f496902` | UI13 / UI14 / UI15 | `previews/fc界面/07_转会页面_01_全球转会网络与球探报告.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 20 | `fc界面/07_转会页面_02_候选名单.jxr` | `76dc60e37b0513078e30d1a6c35240e6aaf928b76396a5ebfee8ae3f85c27f12` | UI13 / UI14 / UI15 | `previews/fc界面/07_转会页面_02_候选名单.png` | VIEWED | 实现后补充原图复核（负责人/Astra，2026-09-25；查看副本`review/shortlist-final.jpg`）：左侧候选名单，右侧所选球员属性与游戏财务信息。 |
| 21 | `fc界面/07_转会页面_03_我的报价.jxr` | `71ce9913d8ed33740c497bb25ba9137731c3c920231be90d26a7dd2166f51766` | UI13 / UI14 / UI15 | `previews/fc界面/07_转会页面_03_我的报价.png` | VIEWED | 已看：已发报价表格与详情并排；含来源、报价、谈判状态、类型、代表球员。 |
| 22 | `fc界面/07_转会页面_04_搜索球员与筛选条件.jxr` | `c0961e9f5a0df1531e7b52ce0bcbcc7bb763bf73be3d0fe1613f90f0f149e241` | UI13 / UI14 / UI15 | `previews/fc界面/07_转会页面_04_搜索球员与筛选条件.png` | VIEWED | 已看：筛选卡含球员姓名、位置、国籍/地区、转会状态、年龄范围、联赛与球队。未知候选留“任意”。 |
| 23 | `fc界面/07_转会页面_05_转会历史记录_所有俱乐部.jxr` | `4c1252ccdde66a3cba161d79e751c1173e3a6957dca6e5ffeb9e4e1cb8a54645` | UI13 / UI14 / UI15 | `previews/fc界面/07_转会页面_05_转会历史记录_所有俱乐部.png` | VIEWED | 已看：转会历史日期排序，显示球员、来源和目标队、交易类型或费用；顶部按我的/全部俱乐部切换。 |
| 24 | `fc界面/07_转会页面_06_转会历史记录_我的俱乐部.jxr` | `5c296795ce04e9e49aa18e37e799eb02933e3b6235f6917556691609bb1d8d43` | UI13 / UI14 / UI15 | `previews/fc界面/07_转会页面_06_转会历史记录_我的俱乐部.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 25 | `fc界面/08_赛事积分与赛程页面_01_卡拉宝杯第4轮赛程.jxr` | `048f33a2127a764238d28e6f5c7c41b4bc2ea37e36333fc9d4c16a0a7fc5cd56` | UI02 / UI09 | `previews/fc界面/08_赛事积分与赛程页面_01_卡拉宝杯第4轮赛程.png` | VIEWED | 已看：赛事/轮次标签、赛季日期和按行赛程；双方队徽、球队名、时间、选中行状态。 |
| 26 | `fc界面/08_赛事积分与赛程页面_02_卡拉宝杯第3轮赛果.jxr` | `b22e79a0a354908289602407c5da58cf21a417e279e12fb711d910fd637faca3` | UI02 / UI09 | `previews/fc界面/08_赛事积分与赛程页面_02_卡拉宝杯第3轮赛果.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 27 | `fc界面/08_赛事积分与赛程页面_03_卡拉宝杯第1轮赛果.jxr` | `355b7a665183a947478e95ccb7ec663fc12c69e2d78bcdbc6f30f33273671ed2` | UI02 / UI09 | `previews/fc界面/08_赛事积分与赛程页面_03_卡拉宝杯第1轮赛果.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 28 | `fc界面/08_赛事积分与赛程页面_04_欧冠比赛结果.jxr` | `c300ab410d3638cb8667be2d7c194ebdfed803bf0e76749fc0ce57cd8774e86d` | UI02 / UI09 | `previews/fc界面/08_赛事积分与赛程页面_04_欧冠比赛结果.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 29 | `fc界面/09_联赛排名页面_01_德甲.jxr` | `7f88d6678c8601caa6ae853af804ad1ffb399f33c0ec2109a2fa6633e843c2e5` | UI02 / UI10 | `previews/fc界面/09_联赛排名页面_01_德甲.png` | VIEWED | 已看：按赛事分组的积分表，展示位置、球队、赛、胜平负、进失球、净胜球、积分和下一轮。 |
| 30 | `fc界面/09_联赛排名页面_02_意甲.jxr` | `091fd0d72f9a50c450f700934cea84254943942734564e3d723c1644e9a71f29` | UI02 / UI10 | `previews/fc界面/09_联赛排名页面_02_意甲.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 31 | `fc界面/09_联赛排名页面_03_西甲.jxr` | `56c15322b810ea037085e85b722b75de6667032a8125465821291a6245792150` | UI02 / UI10 | `previews/fc界面/09_联赛排名页面_03_西甲.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 32 | `fc界面/09_联赛排名页面_04_英超.jxr` | `004797f28cfd63a03e1c53102f6803bf58ece45d7d3ea6b873fcdc131f7ea485` | UI02 / UI10 | `previews/fc界面/09_联赛排名页面_04_英超.png` | VIEWED | 实现后补充原图复核（负责人/Astra，2026-09-25；查看副本`review/epl-standings-final.jpg`）：积分表列出位置、球队、赛、胜平负、进失球、净胜球、积分和下一轮。 |
| 33 | `fc界面/09_联赛排名页面_05_欧冠联赛阶段.jxr` | `4ec5f875a31f91d66667a61d4d701d0aaac11a7bbd1797855d45482504d95768` | UI02 / UI10 | `previews/fc界面/09_联赛排名页面_05_欧冠联赛阶段.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 34 | `fc界面/10_日程表页面_01_10月26日月历.jxr` | `b92adc8174f86611befd6b03698535ba77bdbc2a6e089434b5b04409ff959e19` | UI08 | `previews/fc界面/10_日程表页面_01_10月26日月历.png` | VIEWED | 已看：月历方格与比赛标签，左侧选中日期赛事摘要和转会窗口倒计时。 |
| 35 | `fc界面/10_日程表页面_02_10月29日月历.jxr` | `06402aeb72d48f93294b1d821fa654eeaf6fa6be9c689a6bc7bd6094aea936d7` | UI08 | `previews/fc界面/10_日程表页面_02_10月29日月历.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 36 | `fc界面/11_财务状况页面_01_收支概览.jxr` | `c0886424c1309b0e9559486cf1a04ff3f8bc0cdf577a7f42f52dac5cb825c656` | 无直接页面映射（经营财务）；不将其作为模拟费用/估值规则来源 | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 37 | `fc界面/11_财务状况页面_02_球衣销量.jxr` | `2f7f0d036aa8da19c7396f270092b4de70f20114c99043817e8aa9fb881909da` | 无直接页面映射（经营财务）；不将其作为模拟费用/估值规则来源 | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 38 | `fc界面/11_财务状况页面_03_预算明细.jxr` | `f437803848c3a6f91183234f28aa6c4db6edf3beb800d47e0f80f5663c70b752` | 无直接页面映射（经营财务）；不将其作为模拟费用/估值规则来源 | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 39 | `fc界面/12_职业生涯摘要页面_经理履历.jxr` | `bb30569be05442caf8435763c7021e7067e3c53e9650b5caa480e6879cab995c` | UI01（俱乐部摘要） | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 40 | `fc界面/13_球员数据页面_01_欧冠最佳射手.jxr` | `20348c27ace0e5d52355a199c4b73c6e5e809bc3d5afc254164b8bbee53dd31a` | UI10 | `previews/fc界面/13_球员数据页面_01_欧冠最佳射手.png` | VIEWED | 已看：赛事筛选标签和射手榜，球员、当前球队、进球与出场次数。 |
| 41 | `fc界面/13_球员数据页面_02_欧冠助攻榜.jxr` | `08a6a0d819e03565267e318853e91cbbce1f0a6cadb8e08db04a39a239e0d25e` | UI10 | `previews/fc界面/13_球员数据页面_02_欧冠助攻榜.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 42 | `fc界面/13_球员数据页面_03_欧冠零封榜.jxr` | `e3e8ad160665dd19ddbe9acb903d6a3fe4380543add5f7e33d0a3b1ac48062ff` | UI10 | `previews/fc界面/13_球员数据页面_03_欧冠零封榜.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 43 | `fc界面/13_球员数据页面_04_欧冠黄牌榜.jxr` | `cb43aaeca10e3168bbe848bc1974af2238c9dd0d2c8ad4708b5c802c6905f22d` | UI10 | `previews/fc界面/13_球员数据页面_04_欧冠黄牌榜.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 44 | `fc界面/13_球员数据页面_05_欧冠红牌榜.jxr` | `364d2f59607ddd2d5390b162ee925c43bf3fb341889a82fa224d0186137f7aaf` | UI10 | `previews/fc界面/13_球员数据页面_05_欧冠红牌榜.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 45 | `fc界面/13_球员数据页面_06_欧冠平均评分榜.jxr` | `80199a003e66b7bcc50bb8f49ba685dde83fe98fd1f9c3a95ac439d93c3f9fca` | UI10 | `previews/fc界面/13_球员数据页面_06_欧冠平均评分榜.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 46 | `fc界面/14_编辑球员页面_01_基本信息_范戴克.jxr` | `fc6e397f51838ec97fd40b3c3ffe4ec191964a63b7fbd7ab9ddc0a9e320cbfb3` | 无直接映射（仅游戏编辑器字段观察，不复刻编辑接口） | `review/37.jpg`（查看副本；无全尺寸PNG） | VIEWED | 已看：游戏编辑器的基本身份字段列表与右侧球员渲染。该页不是平台管理参考。 |
| 47 | `fc界面/14_编辑球员页面_02_身体数据_范戴克.jxr` | `f07da3eab2291c8686368a6998821fa5a93b920a7db8f8bea850e9b606f7e382` | 无直接映射（仅游戏编辑器字段观察，不复刻编辑接口） | `review/38.jpg`（查看副本；无全尺寸PNG） | VIEWED | 已看：身高/体重体型页。该页不是现实资料来源。 |
| 48 | `fc界面/14_编辑球员页面_03_位置与惯用脚_范戴克.jxr` | `2ce6b9e2c8477afc54aa3356df1f5bf9eef00f88125ab6bb4918f9a6a8768ffe` | 无直接映射（仅游戏编辑器字段观察，不复刻编辑接口） | `review/39.jpg`（查看副本；无全尺寸PNG） | VIEWED | 已看：位置、角色、惯用脚字段页。编码/含义仍须由字段字典确认。 |
| 49 | `fc界面/15_赛前页面_阵容与比赛选项.jxr` | `60c007f6efbd5f0e0448c8f67e9f915ecc90be857d0a6fbfb5cc0861855f7fd4` | UI12 | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 50 | `fc界面/16_比赛画面_范戴克进球回放.jxr` | `35334473c7c750aa81a7fb6c2aae30b09a16319e182184a3b6e5f3b34d8e97a1` | 无直接页面映射（游戏设置） | 未转换 | NOT_CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 51 | `fc界面/17_比赛概况页面_01_赛前统计.jxr` | `2b3c18c5cf37864221e62fb09bb3c163a8c4a9f064e50d3bc1154f46c0917b47` | UI09 | `previews/fc界面/17_比赛概况页面_01_赛前统计.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 52 | `fc界面/17_比赛概况页面_02_总览.jxr` | `07e549774af2b7314564066651eab447bfca6768625918841399fa086ecf25f2` | UI09 | `previews/fc界面/17_比赛概况页面_02_总览.png` | VIEWED | 实现后补充原图复核（负责人/Astra，2026-09-25；查看副本`review/match-overview-final.jpg`）：比分位于主客队上方，中部并排比较双方数值，含控球、射门、xG、传球、抢断等；两侧以圆环表示成功率。 |
| 53 | `fc界面/17_比赛概况页面_03_控球统计.jxr` | `d2657830926d5fe97c3b9e219584ca3c6ca15955ad66111598275c880484cbb4` | UI09 | `previews/fc界面/17_比赛概况页面_03_控球统计.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 54 | `fc界面/17_比赛概况页面_04_射门统计.jxr` | `f8b339f224adc9cd8ae35083fffd140a3f0c08fdb1a80c978a757fb4b3c28afa` | UI09 | `previews/fc界面/17_比赛概况页面_04_射门统计.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 55 | `fc界面/17_比赛概况页面_05_传球统计.jxr` | `6d7c86685f6a8b79981c7199f1bcfdc243ee0db6c9aa5fa2cb731df38b0011fe` | UI09 | `previews/fc界面/17_比赛概况页面_05_传球统计.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 56 | `fc界面/17_比赛概况页面_06_防守统计.jxr` | `5f69dd78371f053b0bc5aa8b513cfab2361709032d31dd2c5ed6458fb10aa80a` | UI09 | `previews/fc界面/17_比赛概况页面_06_防守统计.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 57 | `fc界面/17_比赛概况页面_07_进球事件时间线.jxr` | `432ed14c528343617a66b6e128ddaaa99e5583f83781177073a51da8547dc042` | UI09 | `previews/fc界面/17_比赛概况页面_07_进球事件时间线.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 58 | `fc界面/18_球员比赛概况页面_01_尼科威廉姆斯_总览.jxr` | `b16334507d92d35db2ea81389f3122310f5057fdc0d53a2bcc66238e41ef4847` | UI04 | `previews/fc界面/18_球员比赛概况页面_01_尼科威廉姆斯_总览.png` | VIEWED | 已看：比赛表现页以队内名单、球场热区与比赛统计并排；这是现实比赛数据布局参考，不作为FC能力分值来源。 |
| 59 | `fc界面/18_球员比赛概况页面_02_尼科威廉姆斯_控球.jxr` | `3b2489119ccec7a55d095d5ff7967bbae21e3703e05594fb39def54b6c06f792` | UI04 | `previews/fc界面/18_球员比赛概况页面_02_尼科威廉姆斯_控球.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 60 | `fc界面/18_球员比赛概况页面_03_尼科威廉姆斯_盘带.jxr` | `02405c66e74e7e132353947e73e0bed0ceb2504d710678a1804c73aa31f9fc96` | UI04 | `previews/fc界面/18_球员比赛概况页面_03_尼科威廉姆斯_盘带.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 61 | `fc界面/18_球员比赛概况页面_04_尼科威廉姆斯_射门.jxr` | `26d46cb65193c67ef3208e60d3858b4a93934c4a986efd0f3ec269d1c4c58f67` | UI04 | `previews/fc界面/18_球员比赛概况页面_04_尼科威廉姆斯_射门.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 62 | `fc界面/18_球员比赛概况页面_05_尼科威廉姆斯_传球.jxr` | `0374455eedec15daf078899b4a820d5352673311a84c9fa3368164dfc8e3d724` | UI04 | `previews/fc界面/18_球员比赛概况页面_05_尼科威廉姆斯_传球.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 63 | `fc界面/18_球员比赛概况页面_06_尼科威廉姆斯_防守.jxr` | `4a10eaec73486a859b75b9414f5ff7c735823148a51b68555aa9b54734d7cfa6` | UI04 | `previews/fc界面/18_球员比赛概况页面_06_尼科威廉姆斯_防守.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 64 | `fc界面/18_球员比赛概况页面_07_阿利松_守门.jxr` | `747879f3c8ef0fbf8886b8228111b8104d2e1387f22a6afd68320ddadc966c18` | UI04 | `previews/fc界面/18_球员比赛概况页面_07_阿利松_守门.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 65 | `fc界面/18_球员比赛概况页面_08_科纳特_防守.jxr` | `07afa638275e7ac5a52b862da4f8acfffe7a356fc3417bd45847af0bee70d84c` | UI04 | `previews/fc界面/18_球员比赛概况页面_08_科纳特_防守.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |
| 66 | `fc界面/18_球员比赛概况页面_09_科纳特_传球.jxr` | `db8b2c0366d2cd21536940c2a95687881b4263b78ae5570823b2afb0dac43606` | UI04 | `previews/fc界面/18_球员比赛概况页面_09_科纳特_传球.png` | CONVERTED_NOT_VIEWED | 未实际查看图像内容；不能按文件名断言页面细节。 |

## 已定位给实现的直接参考

- UI01首页：`originals/fc界面/01_主页面_01_联赛赛程与待办.jxr`；查看副本 `review/01.jpg`。
- UI03/UI12阵容：`originals/fc界面/03_球队阵容管理页面_01_首发阵容与球员资料.jxr`；查看副本 `review/02.jpg`。
- UI06球员属性：`originals/fc界面/05_球队中心页面_04_球员属性_哈兰德.jxr`；实际打开 `review/33.jpg` 查看副本。该图没有全尺寸PNG，不能称为PNG预览。
- UI06字段组参考：`originals/fc界面/06_发展计划页面_01_守门员能力_奥尔特加.jxr` 和 `.../06_发展计划页面_02_后卫能力_奥赖利.jxr`；实际打开查看副本 `review/35.jpg`、`review/36.jpg`，均没有全尺寸PNG。
- UI13筛选：`originals/fc界面/07_转会页面_04_搜索球员与筛选条件.jxr`；查看副本 `review/03.jpg`。
- UI14报价：`originals/fc界面/07_转会页面_03_我的报价.jxr`；查看副本 `review/04.jpg`。
- UI15历史：`originals/fc界面/07_转会页面_05_转会历史记录_所有俱乐部.jxr`；查看副本 `review/05.jpg`。
- 编辑器字段观察（不直接映射平台页面）：`originals/fc界面/14_编辑球员页面_01_基本信息_范戴克.jxr`、`..._02_身体数据_...jxr`、`..._03_位置与惯用脚_...jxr`；实际打开 `review/37.jpg`–`review/39.jpg`。三张为JXR查看JPEG副本，无全尺寸PNG；字段编码仍以数据字典为准。

## 页面映射与缺口

- UI07“能力比较”没有找到专属比较截图；目前以UI06的直接属性面板为视觉基础，并保留相同属性轴与并排数值差异。
- UI05 FC目录筛选以UI06球员列表和UI13筛选卡组合映射；游戏属性页和市场筛选入口保持GAME/SIMULATION语义分离。
- GAME截图中的数值是界面示例，不作为导入校验预期；只由CSV/DTO原值驱动软件。
- 仅 `VIEWED` 表示调用本地图片查看工具并见到图像。`CONVERTED_NOT_VIEWED` 的PNG虽然可用，仍需实现该页面前实际打开。
- 查看日期：2026-09-25。表中 VIEWED 仅表示该行所指的本地 `review/*.jpg` 或全尺寸PNG副本已用图像查看工具打开。44张PNG是格式转换总数，不等于已查看数；未查看标记不因文件名、清单或转换而改变。实现页面浏览器复核由主负责人另行记录，本表不把本地原图查看当作浏览器验收。
