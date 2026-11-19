package cloud.football.service.identity;

import cloud.football.domain.DomainException;
import cloud.football.domain.identity.Passwords;
import cloud.football.persistence.identity.*;
import javax.ejb.*;
import java.sql.SQLException;
import java.util.UUID;

/** A failed concurrent signup rolls back both the account and its private workspace. */
@Stateless @LocalBean
public class AccountRegistration {
 @EJB private IdentityRepository repo;

 public static void validate(String username,String password,String confirmation){
  if(username==null||!username.matches("[A-Za-z0-9_.-]{3,64}"))throw new DomainException("INVALID_INPUT","账号须为3至64位字母、数字或_.-");
  if(password==null||password.length()<12||password.length()>128)throw new DomainException("INVALID_INPUT","密码长度须为12至128个字符");
  if(!password.equals(password.trim()))throw new DomainException("INVALID_INPUT","密码首尾不能包含空白字符");
  if(!password.equals(confirmation))throw new DomainException("INVALID_INPUT","两次输入的密码不一致");
 }

 @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
 public UserAccount register(String username,String password,String confirmation,String requestId){
  validate(username,password,confirmation);
  UserAccount u=new UserAccount();u.id="usr-"+UUID.randomUUID();u.username=username;
  u.passwordHash=Passwords.hash(password);u.role="USER";u.mustChangePassword=false;
  repo.save(u);
  WorkspaceMember m=new WorkspaceMember();m.workspaceId="ws-"+u.id;m.userId=u.id;m.id=m.workspaceId+"|"+u.id;m.role="OWNER";repo.save(m);
  repo.audit(u.id,"REGISTER_USER",u.id,requestId);
  repo.flush();
  return u;
 }

 public static boolean duplicate(Throwable failure){
  for(int i=0;failure!=null&&i<20;i++,failure=failure.getCause()){
   if(failure instanceof SQLException){SQLException sql=(SQLException)failure;
    if(sql.getErrorCode()==1062&&"23000".equals(sql.getSQLState())||"23505".equals(sql.getSQLState()))return true;
   }
  }
  return false;
 }
}
