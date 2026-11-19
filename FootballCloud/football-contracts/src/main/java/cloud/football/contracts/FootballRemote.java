// 用途：定义门户调用 WildFly 远程业务层的执行契约。
package cloud.football.contracts;
import javax.ejb.Remote;
@Remote public interface FootballRemote { ApiResponse execute(ApiRequest request); }
