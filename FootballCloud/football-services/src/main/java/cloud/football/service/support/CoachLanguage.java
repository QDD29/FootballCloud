package cloud.football.service.support;

/** Display vocabulary for historical and new assistant prose. Wire messages and evidence IDs stay intact. */
public final class CoachLanguage {
    private CoachLanguage() {}
    public static String display(String text) {
        if(text==null)return null;
        return text.replace("示例数据","参考资料").replace("正在读取真实发布数据","正在准备资料")
            .replace("未纳入图表","缺少可比指标").replace("继续存档","备战方案")
            .replace("模拟存档","备战方案").replace("存档","备战方案").replace("模拟市场","引援评估")
            .replace("交易 Agent","AI 战术助教").replace("交易Agent","AI 战术助教").replace("交易助手","战术与引援助教")
            .replace("现实 / FC","赛季与能力资料").replace("FC 能力","技战术评估").replace("FC能力","技战术评估")
            .replaceAll("FC\\s+(\\d{1,3})", "综合战力 $1").replace("FPL_R2","赛季逐场统计")
            .replace("FPL","赛季逐场").replace("买入谈判","引援可行性评估");
    }
}
