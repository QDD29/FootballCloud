// 用途：为真实 SaaS 入口提供选定领域的云服务环境。
package cloud.football.portal;

import java.util.logging.Logger;
import javax.servlet.ServletContext;

public final class CloudServiceFactory {
    private static final String DOMAIN_PARAMETER = "football.cloud.domain";
    private static final String ATTRIBUTE = ICloud.class.getName();
    private static final Logger LOG = Logger.getLogger(CloudServiceFactory.class.getName());

    private CloudServiceFactory() {}

    static ICloud produce(String domain) {
        if (domain == null || domain.trim().isEmpty() || "football".equals(domain.trim())) {
            return new FootballCloudEnvironment();
        }
        throw new IllegalArgumentException("Unsupported portal domain: " + domain);
    }

    static ICloud forApplication(ServletContext context) {
        synchronized (context) {
            ICloud cloud = (ICloud) context.getAttribute(ATTRIBUTE);
            if (cloud == null) {
                cloud = produce(context.getInitParameter(DOMAIN_PARAMETER));
                context.setAttribute(ATTRIBUTE, cloud);
                LOG.info("SaaS cloud environment selected: " + cloud.getClass().getSimpleName());
            }
            return cloud;
        }
    }
}
