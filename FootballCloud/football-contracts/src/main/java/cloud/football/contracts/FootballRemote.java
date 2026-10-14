package cloud.football.contracts;
import javax.ejb.Remote;
@Remote public interface FootballRemote { ApiResponse execute(ApiRequest request); }
