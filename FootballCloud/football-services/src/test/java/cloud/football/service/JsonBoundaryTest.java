package cloud.football.service;
import cloud.football.contracts.ApiRequest;import cloud.football.domain.DomainException;import cloud.football.service.support.Json;import org.junit.Test;import static org.junit.Assert.*;
public class JsonBoundaryTest {
 @Test public void rejectsNonObjectsAndDuplicateKeys(){for(String text:new String[]{"null","[]","42","{\"role\":\"USER\",\"role\":\"ADMIN\"}"}){ApiRequest r=new ApiRequest();r.body=text;try{Json.body(r);fail(text);}catch(DomainException e){assertEquals("INVALID_INPUT",e.code);}}}
 @Test public void nestedCanonicalizationIgnoresPropertyOrder()throws Exception{assertEquals(Json.canonical(Json.MAPPER.readTree("{\"b\":{\"z\":1,\"a\":2},\"a\":[2,1]}")),Json.canonical(Json.MAPPER.readTree("{\"a\":[2,1],\"b\":{\"a\":2,\"z\":1}}")));}
}
