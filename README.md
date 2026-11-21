# 绿茵云 Football Cloud

> 本分支保留历史交付，工程用途说明见项目目录。

完整项目私有交付仓库。源码、运行图片、原始业务数据、老师资料和交接文档位于本仓库目录；完整包包含全部资源及审计图片、构建产物，下载入口为[私有Release](https://github.com/QDD29/FootballCloud/releases/tag/delivery-20261013)。

## 数据与图片资源用途

**非商用，非盈利，仅用于学术研究用途。**

球员、球队、联赛和比赛数据，以及头像、队徽、联赛图标、球衣及相关参考图片，仅用于学术研究、课程实验、教学演示与学习交流。该说明同时覆盖本仓库的完整交付包附件。相关权利、来源和原始许可信息保留，详见[资源用途声明](RESOURCE_USAGE.md)。

## 接手入口

- [项目索引：架构、类与方法定位](FootballCloud/docs/项目索引.md)

- [详细交接说明](FootballCloud/docs/PROJECT_HANDOFF.md)
- [环境配置和启动指南](FootballCloud/docs/AI_SETUP_GUIDE.md)
- [技术架构说明](FootballCloud/docs/TECHNICAL_ARCHITECTURE.md)
- [功能说明](FootballCloud/docs/FUNCTIONAL_SPECIFICATION.md)
- [使用手册](FootballCloud/docs/USER_MANUAL.md)
- [统一项目规则](FootballCloud/AGENTS.md)
- [统一进度](项目统一进度.md)

Java 8 / Java EE 7 / Maven / Tomcat 9 / WildFly 10 / JPA / MySQL 5.7。原生HTML/CSS/JavaScript，网站地址http://127.0.0.1:8088/football-portal/#home。

## 获取完整包

Release的两个分卷与merge_release.py放在同一目录，执行python merge_release.py。脚本合并为原ZIP并校验完整SHA256；解压后执行python verify_package.py。

GitHub的Code→Download ZIP下载的是源码快照；所有完整交付资源使用Release分卷。UPLOAD_CONTENTS.json记录每个文件所在位置。大型参考ZIP、WAR/EAR及审计二进制材料完整保存在同一私有仓库Release中。

本仓库和Release保持私有。作者个人密码、本机数据库与第三方软件安装程序不在共享包中，新电脑按配置指南生成自己的环境。

本次交付源码构建49测试通过。异机首次配置、导入和运行请按指南验收。照片及老师资料保留原权利；两条AI辅助头像在页面和署名中标识。
