package io.github.skyglass.ddc.gateway;

import org.eclipse.jetty.util.thread.VirtualThreadPool;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jetty.ConfigurableJettyWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Runs every HTTP request of the gateway on a virtual thread (ADR-75): a request that waits holds no platform thread.
 * Only Jetty's request threads change; Spring's task executors keep their own settings, unlike with
 * {@code spring.threads.virtual.enabled}. Jetty's pool admits 200 virtual threads at once unless told otherwise, so the
 * limit is set explicitly.
 */
@Configuration(proxyBeanMethods = false)
public class RequestThreadsConfiguration {
    /**
     * @param maxConcurrentRequests the requests an instance handles at once, waiting ones included
     * @return the customizer that gives Jetty a pool of virtual threads
     */
    // [impl -> dsn~web-server-jetty-behind-traefik~1]
    @Bean
    public WebServerFactoryCustomizer<ConfigurableJettyWebServerFactory> virtualRequestThreads(
            @Value("${ddc.gateway.http.max-concurrent-requests:10000}") final int maxConcurrentRequests) {
        return factory -> {
            final VirtualThreadPool threads = new VirtualThreadPool(maxConcurrentRequests);
            threads.setName("http-request-");
            factory.setThreadPool(threads);
        };
    }
}
