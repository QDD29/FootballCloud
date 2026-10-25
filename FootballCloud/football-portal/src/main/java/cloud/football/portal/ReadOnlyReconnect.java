package cloud.football.portal;
import java.util.concurrent.Callable;
/** Reconnect a broken EJB channel once for reads. Never retry a write. */
final class ReadOnlyReconnect {
 static <T>T execute(String method,Callable<T> request,Runnable invalidate)throws Exception{
  try{return request.call();}catch(Exception first){
   boolean missing=false;Throwable cause=first;for(int i=0;cause!=null&&i<16;i++,cause=cause.getCause())if(cause.getMessage()!=null&&(cause.getMessage().contains("EJBCLIENT000025:")||cause instanceof java.io.IOException&&cause.getMessage().startsWith("Channel ")&&cause.getMessage().endsWith("has been closed"))){missing=true;break;}
   if(!missing||!("GET".equals(method)||"HEAD".equals(method)))throw first;
   invalidate.run();return request.call();
  }
 }
 private ReadOnlyReconnect(){}
}
