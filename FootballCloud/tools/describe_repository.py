"""生成按目录浏览的中文文件用途索引。"""
import argparse
from collections import defaultdict
from pathlib import Path, PurePosixPath
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[2]
OUTPUT = PurePosixPath("FootballCloud/docs/目录索引.md")
DIRECTORIES = {
    "FootballCloud": "Java EE 工程、配置、工具与资料",
    "football-contracts": "远程 EJB 接口和请求、响应契约",
    "football-domain": "与容器无关的领域规则",
    "football-ingestion": "原始数据解析、校验与导入",
    "football-integration-tests": "跨模块与部署链路测试",
    "football-paas": "WildFly EAR 组装与部署",
    "football-persistence": "JPA 实体、查询与数据库迁移",
    "football-portal": "Tomcat WAR、浏览器页面和服务入口",
    "football-services": "EJB 业务服务、授权与事务",
    "audit": "测试、发布、课件核查及资源取证",
    "config": "运行参数和部署配置模板",
    "data": "目录扩展、数据清单及来源标记",
    "design": "门户设计、交互约定及设计取证",
    "docs": "启动、架构、数据、测试、运维与课程说明",
    "schema-proposals": "FC26 和现实目录的历史 SQL 设计稿",
    "superpowers": "球员训练与工作区重构的历史方案和计划",
    "tools": "开发、验证、部署与恢复工具",
    "release": "历史交付包清单和恢复脚本",
    "原始数据": "FC26 和英超只读输入",
    "FC数据": "FC26 能力快照和媒体资源",
    "英超现实数据": "英超逐场统计与赛季档案",
    "英超2025-26真实数据": "2025–26 赛季英超解压数据",
    "pl_stats": "英超官网逐场和赛季数据",
    "fpl_data": "FPL 球员与赛程数据",
    "assets": "门户脚本、样式与静态资源",
    "media": "门户展示媒体及出处信息",
    "vendor": "第三方前端库、许可及版本清单",
    "portrait-crops": "球员展示用头像裁切",
    "migration": "按版本执行的数据库结构变更",
    "test": "自动化回归与测试夹具",
    "resources": "模块配置及数据文件",
}
AREAS = {
    "agent": "交易与谈判助手", "analytics": "球员指标和比较",
    "catalog": "比赛、球队与球员目录", "identity": "账号、会话和权限",
    "ingestion": "数据导入", "provenance": "来源、同步和版本发布",
    "game": "FC26 球员能力", "real": "英超现实数据", "personal": "收藏和个人阵容存档",
    "simulation": "模拟市场、合同与预算", "training": "训练与助理",
    "injury": "体能风险与伤病康复", "health": "体能风险与伤病康复",
    "player": "统一球员资料", "portal": "门户入口和请求适配",
    "contracts": "远程服务和跨层契约", "support": "请求校验及服务辅助",
    "negotiation": "谈判工作区", "registration": "自助注册", "data-sync": "FPL 同步管理",
    "data-update": "FPL 数据新鲜度", "lineup": "阵容存档与选人", "market": "模拟市场",
    "trade": "模拟交易", "workspace": "个人工作区", "comparison": "球员比较",
    "media": "图片和出处", "course": "课程要求与验收", "integrity": "数据与资源完整性",
    "layout": "门户布局", "local-setup": "首次运行配置", "delivery": "交付包验证",
    "browser": "浏览器交互", "pdf": "课件和报告",
}
FILES = {
    ".gitattributes": "为原始数据和迁移固定 Git 字节处理规则",
    ".gitignore": "排除私有配置、缓存和构建产物",
    "启动足球云.cmd": "双击启动已配置的足球云环境",
    "资源使用说明.md": "数据和图片的用途、来源与署名",
    "目录索引.md": "逐目录查找仓库文件及中文用途",
    "AGENTS.md": "工程维护、数据、验证和提交规则",
    "GETTING_STARTED.md": "环境配置、启动及功能使用",
    "ARCHITECTURE.md": "八模块架构、接口与权限契约",
    "FEATURES_AND_USAGE.md": "功能使用说明的原路径入口",
    "API_AND_DATA.md": "原始数据、来源口径与发布流程",
    "CONTRACT_V1.md": "API 契约的原路径入口",
    "DEVELOPMENT_AND_TESTING.md": "开发、测试、部署及运维",
    "OPERATIONS.md": "部署运维说明的原路径入口",
    "COURSE_REQUIREMENTS.md": "课程要求、现有证据与待补项",
    "PROJECT_STATUS.md": "当前功能、验证入口和历史记录",
    "index.html": "足球云门户及各功能视图入口",
    "app.js": "门户导航、会话、请求和视图切换",
    "money.js": "交易金额格式和缺失值展示",
    "media-credits.html": "展示资源的来源及署名",
    "build_peer.ps1": "按成员独立配置构建 WAR 和 EAR",
    "start_all.ps1": "启动并检查 MySQL、WildFly 和 Tomcat",
    "configure_peer.py": "生成成员运行配置及空库初始化文件",
    "database.py": "初始化、迁移和查询项目数据库",
    "check_repository.py": "检查链接、资源、模块和迁移完整性",
    "verification_runtime.py": "隔离验收的时钟、数据与请求辅助",
    "FootballCloudEnvironment.java": "组装体育云门户、身份和业务服务",
    "FootballServiceConnection.java": "读取私有配置并连接远程 EJB",
    "ICloud.java": "约定领域云的门户与服务入口",
    "PortalServlet.java": "通过门户建造者输出用户页面",
    "ServicePortalBuilder.java": "按门户部件和用户角色组装页面",
    "ServicePortalDirector.java": "协调门户建造步骤",
    "UserProfileServiceFacade.java": "统一协调登录、注册及用户资料请求",
    "describe_repository.py": "生成和核对中文目录索引",
    "package_project.py": "生成交付压缩包及校验清单",
    "runtime.ps1": "按私有配置启动指定运行组件",
    "runtime.example.json": "运行参数与原始数据路径模板",
    "persistence.xml": "JPA 实体清单和 JNDI 数据源",
    "player-search-names.tsv": "球员姓名及搜索别名映射",
    "web.xml": "门户部署配置",
    "test_integration_upgrade.py": "验证旧同步数据库的兼容判定",
    "英超2025-26真实数据.zip": "英超 2025–26 赛季统计原包",
    "FC26_LiveStart_2026-05-25_PL_Data_2D(1).zip": "2026-05-25 版 FC26 能力和媒体原包",
}
MIGRATIONS = (
    "初始业务、用户和数据表", "模拟初始化来源", "交易财务与合同", "交易审计事件",
    "交换与附加条款", "交换现金方向", "俱乐部谈判性格", "租借工资分摊",
    "租借合同承诺", "模拟球员合同", "迁移账本", "交易规则快照", "独立阵容存档",
    "对话交易助手", "买入谈判", "训练会话与增益", "个人伤情与康复",
    "个人阵容伤情范围", "FPL 数据同步和发布管理",
)


def area(path):
    for word in reversed(path.parts[:-1]):
        if word in AREAS:
            return AREAS[word]
    name = path.stem.lower().replace("_", "-")
    for word, label in AREAS.items():
        if word in name:
            return label
    return ""


def directory_purpose(path):
    if path.as_posix() == "FootballCloud/football-persistence/src/main/resources/catalog":
        return "球员搜索别名资源"
    if path.name in DIRECTORIES:
        return DIRECTORIES[path.name]
    if "audit" in path.parts:
        return f"{area(path / 'case') or area(path) or '本阶段'}的历史取证"
    if "原始数据" in path.parts:
        return "按数据来源、球队或统计口径组织的原始输入"
    if "src" in path.parts:
        return f"{area(path / 'case') or '本模块'}的{'测试' if 'test' in path.parts else '实现与配置'}"
    return "该专题的说明或配套文件"


def file_purpose(path):
    name, ext = path.name, path.suffix.lower()
    if "audit" not in path.parts and "vendor" not in path.parts and ext in {".java", ".js", ".ps1", ".py", ".xml", ".html"}:
        with (ROOT / path).open(encoding="utf-8-sig", errors="replace") as stream:
            for _ in range(3):
                match = re.match(r"^(?://|#|<!--)\s*用途：\s*(.*?)\s*(?:-->)?\s*$", stream.readline())
                if match:
                    return match.group(1).rstrip("。")
    if name in FILES:
        return FILES[name]
    if path == PurePosixPath("README.md"):
        return "项目启动、架构、团队分工和协作时间线"
    if name == "README.md":
        purpose = directory_purpose(path.parent)
        return purpose if purpose.endswith("说明") else purpose + "说明"
    if name == "pom.xml":
        return "Maven 模块、版本、依赖及构建配置"
    if ext == ".sql" and name[:1] == "V" and name[1:4].isdigit():
        ordinal = int(name[1:4])
        if 1 <= ordinal <= len(MIGRATIONS):
            return MIGRATIONS[ordinal - 1] + "迁移"
    topic = area(path)
    if "audit" in path.parts:
        kind = {".png": "截图", ".jpg": "图像证据", ".html": "页面证据", ".json": "结构化记录",
                ".txt": "文本证据", ".md": "核查说明", ".csv": "核查明细", ".pdf": "参考材料",
                ".py": "取证脚本", ".ps1": "取证脚本"}.get(ext, "留存材料")
        return (topic or "当前阶段") + kind
    if "原始数据" in path.parts and ext == ".csv":
        if "players_stats" in path.parts:
            return "对应球队的球员统计原表"
        if "events_stats" in path.parts:
            return "对应球队的比赛事件统计原表"
        return "上游英超或 FPL 数据表"
    if ext in {".png", ".jpg", ".jpeg", ".webp", ".svg"}:
        return "球员／球队或门户展示图像资源" if "assets" in path.parts else "设计、来源或交付图像"
    if name.endswith("Test.java") or "test" in path.parts or name.startswith("test_"):
        return (topic or "相关模块") + "自动化测试或夹具"
    if ext == ".java":
        role = next((label for suffix, label in (
            ("Repository", "持久化查询"), ("ServiceBean", "EJB 服务"), ("Rules", "业务规则"),
            ("Store", "数据存取"), ("Servlet", "请求入口"), ("Dto", "传输对象"))
            if path.stem.endswith(suffix)), "业务类型或实现")
        return (topic or "本模块") + role
    kind = {".js": "门户控制或渲染脚本", ".css": "门户样式", ".html": "门户页面",
            ".py": "开发或维护工具", ".ps1": "运行或维护脚本", ".cjs": "Node 检查脚本",
            ".json": "配置、来源或数据清单", ".xml": "构建或运行配置", ".md": "设计或使用说明",
            ".txt": "文本记录或许可", ".sha256": "文件校验和", ".csv": "结构化数据表",
            ".tsv": "制表符分隔数据表", ".zip": "原始或历史归档"}.get(ext, "版本化配套文件")
    return topic + kind if topic else kind


def render():
    raw = subprocess.check_output(
        ["git", "ls-files", "-z", "--cached"], cwd=ROOT
    ).decode("utf-8")
    files = {PurePosixPath(p) for p in raw.split("\0") if p and (ROOT / p).is_file()}
    files.add(OUTPUT)
    groups = defaultdict(list)
    for file in sorted(files, key=lambda value: value.as_posix()):
        groups[file.parent].append(file)
        for parent in file.parent.parents:
            groups.setdefault(parent, [])
    lines = ["# 目录与文件用途", "", "展开目录查看文件名和简短用途。此索引由维护工具生成。", ""]
    for path, entries in sorted(groups.items(), key=lambda item: item[0].as_posix()):
        label = "仓库根目录" if str(path) == "." else path.as_posix()
        purpose = "项目入口与基础配置" if str(path) == "." else directory_purpose(path)
        lines.extend([f"<details><summary>{label} · {purpose}</summary>", ""])
        if entries:
            common = []
            purpose = ""
            course_roots = (
                PurePosixPath("FootballCloud/audit/course-20260928"),
                PurePosixPath("FootballCloud/audit/course-20261009_143808"),
            )
            media_root = PurePosixPath("FootballCloud/football-portal/src/main/webapp/assets/media")
            if any(path == course or course in path.parents for course in course_roots):
                common = [entry for entry in entries if entry.suffix.lower() == ".txt"]
                purpose = "课程提取文本"
            elif path == media_root or media_root in path.parents:
                common = [entry for entry in entries if entry.suffix.lower() in {".png", ".jpg", ".jpeg", ".webp"}]
                purpose = "图片资源"
            if len(common) < 8:
                common = []
            common_set = set(common)
            lines.append("~~~text")
            for entry in entries:
                if common and entry == common[0]:
                    lines.append(f"{purpose}  ·  共 {len(common)} 项，按当前目录查看")
                if entry not in common_set:
                    lines.append(f"{entry.name}  ·  {file_purpose(entry)}")
            lines.extend(["~~~", ""])
        lines.extend(["</details>", ""])
    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="检查索引是否与工作树一致")
    args = parser.parse_args()
    output = ROOT / str(OUTPUT)
    index = render()
    if args.check:
        if output.read_text(encoding="utf-8") != index:
            sys.exit("目录索引与工作树不一致，请重新生成。")
    else:
        output.write_text(index, encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
