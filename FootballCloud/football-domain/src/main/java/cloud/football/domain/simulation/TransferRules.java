package cloud.football.domain.simulation;
import java.math.BigDecimal;import java.time.Instant;import java.util.*;import cloud.football.domain.DomainException;
public final class TransferRules {
 private TransferRules(){}
 public static long instant(String value){try{return Instant.parse(value).toEpochMilli();}catch(Exception e){throw new DomainException("INVALID_INPUT","时间须为带Z的ISO-8601 UTC时间");}}
 public static BigDecimal fee(String text){try{BigDecimal n=new BigDecimal(text);if(n.signum()<0||n.scale()>2||n.precision()-n.scale()>16)throw new NumberFormatException();return n.setScale(2);}catch(Exception e){throw new DomainException("INVALID_INPUT","费用须为非负GBP金额，最多两位小数");}}
 public static void state(String actual,String... allowed){if(!Arrays.asList(allowed).contains(actual))throw new DomainException("TRANSFER_STATE_CONFLICT","当前状态"+actual+"不允许此操作");}
 public static void version(long actual,long expected){if(actual!=expected)throw new DomainException("VERSION_CONFLICT","版本已变化，请刷新");}
 public static void ownership(String from,String current,String loan,String reserved,String offer){if(current==null)throw new DomainException("UNKNOWN_MEMBERSHIP","模拟初始归属待确认");if(!from.equals(current))throw new DomainException("OWNERSHIP_CHANGED","模拟归属已变化");if(loan!=null)throw new DomainException("ACTIVE_LOAN","活跃租借不能再交易");if(reserved!=null&&!reserved.equals(offer))throw new DomainException("PLAYER_RESERVED","球员已被其他接受报价占用");}
 public static void terms(String type,BigDecimal fee,long expires,Long loanEnd,long now){if(!Arrays.asList("PERMANENT","LOAN").contains(type))throw new DomainException("INVALID_INPUT","交易类型无效");if(fee==null)throw new DomainException("INVALID_INPUT","提交前须填写模拟费用");if(expires<=now)throw new DomainException("TRANSFER_STATE_CONFLICT","报价已到期");if("LOAN".equals(type)&&(loanEnd==null||loanEnd<=now))throw new DomainException("INVALID_INPUT","租借结束时间须晚于成交时间");}
 public static void clock(long current,long next){if(next<=current)throw new DomainException("INVALID_INPUT","模拟时间必须向前推进");}
}
