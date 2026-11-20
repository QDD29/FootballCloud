package cloud.football.portal;

import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.contracts.FootballRemote;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Properties;
import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;

/** Private portal configuration and the shared WildFly remote proxy. */
final class FootballServiceConnection {
    private final Properties configuration = new Properties();
    private volatile FootballRemote remote;

    void configure() {
        String path = System.getProperty("football.client.config");
        if (path == null) {
            throw new IllegalStateException("Portal client configuration required");
        }
        try (InputStream input = Files.newInputStream(Paths.get(path))) {
            configuration.load(input);
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot load portal client configuration", failure);
        }
    }

    private synchronized FootballRemote service() throws NamingException {
        if (remote == null) {
            Properties env = new Properties();
            env.put(Context.INITIAL_CONTEXT_FACTORY, "org.jboss.naming.remote.client.InitialContextFactory");
            env.put(Context.PROVIDER_URL, configuration.getProperty("provider.url", "http-remoting://127.0.0.1:8080"));
            env.put(Context.SECURITY_PRINCIPAL, configuration.getProperty("username"));
            env.put(Context.SECURITY_CREDENTIALS, configuration.getProperty("password"));
            env.put("jboss.naming.client.ejb.context", true);
            env.put("jboss.naming.client.connect.options.org.xnio.Options.SASL_POLICY_NOANONYMOUS", "true");
            env.put("jboss.naming.client.connect.options.org.xnio.Options.SASL_POLICY_NOPLAINTEXT", "false");
            env.put("remote.connectionprovider.create.options.org.xnio.Options.SSL_ENABLED", "false");
            remote = (FootballRemote) new InitialContext(env).lookup(
                "football-paas/football-services/FootballFacade!cloud.football.contracts.FootballRemote");
        }
        return remote;
    }

    ApiResponse execute(ApiRequest request) throws Exception {
        return ReadOnlyReconnect.execute(request.method, () -> executeDirect(request), this::invalidate);
    }

    ApiResponse executeDirect(ApiRequest request) throws NamingException {
        return service().execute(request);
    }

    void invalidate() {
        remote = null;
    }

    String uploadDirectory() {
        return configuration.getProperty("uploads");
    }
}
