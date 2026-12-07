package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import org.eclipse.jetty.util.thread.VirtualThreadPool;
import org.junit.jupiter.api.Test;
import org.springframework.boot.jetty.servlet.JettyServletWebServerFactory;

class RequestThreadsConfigurationTest {
    // [utest -> dsn~web-server-jetty-behind-traefik~1]
    @Test
    void runsRequestsOnABoundedPoolOfVirtualThreads() {
        final JettyServletWebServerFactory factory = new JettyServletWebServerFactory();
        new RequestThreadsConfiguration().virtualRequestThreads(10_000).customize(factory);
        assertThat(factory.getThreadPool()).isInstanceOfSatisfying(VirtualThreadPool.class, pool -> {
            assertThat(pool.getMaxConcurrentTasks()).isEqualTo(10_000);
            assertThat(pool.getName()).isEqualTo("http-request-");
        });
    }
}
