package net.skycomposer.sgc.gateway.logapply.internal.adapter.instancegroup;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import net.skycomposer.sgc.gateway.InstanceGroupEntries;

/** The dead letters of the apply in the instance group, asked for lazily, since the group applies their entries. */
@Configuration(proxyBeanMethods = false)
class DeadLetterConfiguration {
    @Bean
    InstanceGroupDeadLetters instanceGroupDeadLetters(final ObjectProvider<InstanceGroupEntries> group) {
        return new InstanceGroupDeadLetters(group::getIfAvailable);
    }
}
