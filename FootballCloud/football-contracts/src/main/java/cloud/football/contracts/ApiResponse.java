package cloud.football.contracts;
import java.io.Serializable;
public final class ApiResponse implements Serializable {
 private static final long serialVersionUID=1L;
 public int status; public String json;
 public ApiResponse(){} public ApiResponse(int status,String json){this.status=status;this.json=json;}
}
