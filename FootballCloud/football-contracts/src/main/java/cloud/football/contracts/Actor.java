package cloud.football.contracts;
import java.io.Serializable;
public final class Actor implements Serializable {
 private static final long serialVersionUID=1L;
 public final String id,username,role; public final boolean mustChangePassword;
 public Actor(String id,String username,String role,boolean mustChangePassword){this.id=id;this.username=username;this.role=role;this.mustChangePassword=mustChangePassword;}
 public boolean admin(){return "ADMIN".equals(role);} public boolean maintainer(){return admin()||"MAINTAINER".equals(role);}
}
