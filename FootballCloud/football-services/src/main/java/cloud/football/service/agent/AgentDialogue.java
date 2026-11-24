package cloud.football.service.agent;

import java.util.regex.Pattern;
import cloud.football.persistence.agent.*;
import java.util.List;

/** Turn-local conversation decisions; past scouting is context, not a permanent workflow mode. */
final class AgentDialogue {
 static final String LEGACY_PROGRESS="需求已更新，正在按本轮条件重新查询；旧报告不作为当前推荐或比较依据。";
 private AgentDialogue(){}
 static boolean informationQuestion(String text){
  if(text==null)return false;
  String actions=text.replaceAll("(?:不要|不能|禁止|不允许|不)(?:创建|修改)报价", "");
  boolean quoteRequested=Pattern.compile("(?:创建|修改)报价").matcher(actions).find()
    && !Pattern.compile("[?？]|能否|是否|为什么|怎么|如何|可否|吗").matcher(text).find();
  if(quoteRequested||Pattern.compile("(?:开始|继续|自动|直接)(?:买入|卖出|租入|租出|交换)?(?:交易|谈判|报价|推进)|帮我(?:买|卖|租|换)|我要(?:买|卖|租|换)|买下|卖掉|确认成交|把.+(?:买入|卖出|租入|租出)|(?:预算|底价|工资|年薪|合同|条件).*(?:改成|改为|调整为)").matcher(actions).find())return false;
  return Pattern.compile("[?？]|吗[。！]?|么[。！]?|是否|能否|在不在|谁|哪|多少|几个|几名|是什么|什么意思|系统时间|系统日期|电脑时间|日期|今天|生日|出生日期|入队日期|惯用脚|告诉我|查一下|看看|看下|查查|讲讲|介绍|说说|解释|说明|分析|评估|阵型适配|阵容厚度").matcher(text).find();
 }
 static boolean factQuestion(AgentRun run,List<AgentMessage> messages,List<AgentStep> steps){String text=AgentRecruitment.latestText(run,messages);if(!informationQuestion(text)||Pattern.compile("你(?:能|会|可以)|你的功能|怎么用你|你好|谢谢|辛苦").matcher(text).find())return false;return AgentScoutingContext.latest(run,steps,false)!=null||Pattern.compile("系统时间|系统日期|电脑时间|日期|今天|战术|阵型|阵容|引援|xG|xA|球队|球员|后腰|前锋|中场|后卫|门将|总评|潜力|位置|预算|资金|余额|工资|年薪|估值|生日|出生|入队|惯用脚|现实|赛季|进球|助攻|合同|报价|交易|速度|传球|防守").matcher(text).find();}
}
