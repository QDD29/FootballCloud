package cloud.football.persistence.game;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.persistence.EntityManager;
import javax.persistence.TypedQuery;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameRepositoryTest {
 @SuppressWarnings("unchecked")
 @Test public void mappingVersionPredicatePrecedesOneHundredRowLimit()throws Exception{
  AtomicReference<String> jpql=new AtomicReference<String>();AtomicInteger limit=new AtomicInteger();Map<String,Object> parameters=new HashMap<String,Object>();
  TypedQuery<PlayerIdentityMatch> query=(TypedQuery<PlayerIdentityMatch>)Proxy.newProxyInstance(TypedQuery.class.getClassLoader(),new Class<?>[]{TypedQuery.class},(proxy,method,args)->{
   if("setParameter".equals(method.getName())){parameters.put((String)args[0],args[1]);return proxy;}
   if("setMaxResults".equals(method.getName())){limit.set((Integer)args[0]);return proxy;}
   if("getResultList".equals(method.getName()))return Collections.emptyList();
   throw new AssertionError("unexpected query operation: "+method.getName());
  });
  EntityManager em=(EntityManager)Proxy.newProxyInstance(EntityManager.class.getClassLoader(),new Class<?>[]{EntityManager.class},(proxy,method,args)->{
   if("createQuery".equals(method.getName())){jpql.set((String)args[0]);return query;}
   throw new AssertionError("unexpected manager operation: "+method.getName());
  });
  GameRepository repository=new GameRepository();Field field=GameRepository.class.getDeclaredField("em");field.setAccessible(true);field.set(repository,em);
  repository.identityMatches("CANDIDATE","qa-target");
  assertTrue(jpql.get().contains("where m.status=:status and m.mappingVersion=:version order by m.id desc"));
  assertEquals("CANDIDATE",parameters.get("status"));assertEquals("qa-target",parameters.get("version"));assertEquals(100,limit.get());
  repository.identityMatches("ALL","qa-target");
  assertTrue(jpql.get().contains("where m.mappingVersion=:version order by m.id desc"));
  assertEquals(100,limit.get());
 }
}
