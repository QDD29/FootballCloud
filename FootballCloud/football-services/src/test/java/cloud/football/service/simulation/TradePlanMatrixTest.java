package cloud.football.service.simulation;
import cloud.football.domain.DomainException;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.node.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import static org.junit.Assert.*;
@RunWith(Parameterized.class) public class TradePlanMatrixTest {
 private final String name,fee;private final ObjectNode body;private final boolean accepted;
 public TradePlanMatrixTest(String n,String f,ObjectNode b,boolean a){name=n;fee=f;body=b;accepted=a;}
 @Parameterized.Parameters(name="{0}") public static Collection<Object[]> cases(){
  List<Object[]> rows=new ArrayList<Object[]>();
  for(int count=0;count<=5;count++)for(String upfront:Arrays.asList("0","0.01","100"))for(boolean objects:new boolean[]{true,false}){
   ObjectNode n=Json.MAPPER.createObjectNode().put("upfrontAmount",upfront);ArrayNode a=n.putArray("installments");for(int i=0;i<count;i++){if(objects)a.addObject().put("amount","0.01");else a.add("0.01");}
   String total=new BigDecimal(upfront).add(new BigDecimal("0.01").multiply(BigDecimal.valueOf(count))).toPlainString();rows.add(new Object[]{"count-"+count+"-upfront-"+upfront+"-objects-"+objects,total,n,count<=4});
  }
  for(String amount:Arrays.asList("0","-0.01","0.001","NaN","")){ObjectNode n=Json.MAPPER.createObjectNode().put("upfrontAmount","0");n.putArray("installments").addObject().put("amount",amount);rows.add(new Object[]{"invalid-amount-"+amount,"1",n,false});}
  for(String mismatch:Arrays.asList("0.99","1.01")){ObjectNode n=Json.MAPPER.createObjectNode().put("upfrontAmount","0.50");n.putArray("installments").addObject().put("amount","0.50");rows.add(new Object[]{"sum-mismatch-"+mismatch,mismatch,n,false});}
  ObjectNode numeric=Json.MAPPER.createObjectNode().put("upfrontAmount","0");numeric.putArray("installments").add(1);rows.add(new Object[]{"non-text-money","1",numeric,false});
  ObjectNode shape=Json.MAPPER.createObjectNode().put("upfrontAmount","0");shape.putObject("installments");rows.add(new Object[]{"wrong-array-shape","1",shape,false});
  rows.add(new Object[]{"default-full-upfront","1",Json.MAPPER.createObjectNode(),true});
  return rows;
 }
 @Test public void validatesPlanAndPreservesEveryPenny(){try{TradeMath.Plan p=TradeMath.plan(TradeMath.amount(fee),body);assertTrue(name,accepted);assertEquals(TradeMath.amount(fee),p.upfront.add(p.future));}catch(DomainException e){assertFalse(name+": "+e.getMessage(),accepted);assertEquals("INVALID_INPUT",e.code);}}
}
