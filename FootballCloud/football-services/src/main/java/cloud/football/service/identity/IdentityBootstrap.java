package cloud.football.service.identity;
import javax.ejb.*;import javax.annotation.PostConstruct;import java.nio.file.*;import java.nio.charset.StandardCharsets;
@Singleton @Startup public class IdentityBootstrap {
 @EJB private IdentityServiceBean identity;
 @PostConstruct public void initialize(){String path=System.getProperty("football.bootstrap.passwordFile");if(path==null)throw new IllegalStateException("football.bootstrap.passwordFile is required");try{identity.bootstrap(new String(Files.readAllBytes(Paths.get(path)),StandardCharsets.UTF_8).trim());}catch(java.io.IOException e){throw new IllegalStateException("Cannot read bootstrap configuration",e);}}
}
