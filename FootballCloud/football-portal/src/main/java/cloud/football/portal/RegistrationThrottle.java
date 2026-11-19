package cloud.football.portal;
import java.util.*;

/** Per-client signup attempts only; never trusts a forwarded client address. */
final class RegistrationThrottle {
 private final Map<String,long[]> clients=new LinkedHashMap<String,long[]>();
 synchronized boolean allow(String client,long now){
  Iterator<long[]> entries=clients.values().iterator();while(entries.hasNext())if(now-entries.next()[0]>=60000)entries.remove();
  long[] window=clients.get(client);
  if(window==null){if(clients.size()>=4096)return false;window=new long[]{now,0};clients.put(client,window);}
  return ++window[1]<=5;
 }
}
