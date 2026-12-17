package net.skycomposer.sgc.gateway.access.internal.adapter.instancegroup;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import net.skycomposer.sgc.gateway.InstanceGroupEntries;
import net.skycomposer.sgc.gateway.InstanceGroupEntryApplier;

/** The grant snapshots in the instance group, asked for lazily, since the group applies their entries. */
@Configuration(proxyBeanMethods = false)
class GrantSnapshotConfiguration {
    @Bean
    InstanceGroupGrantSnapshots instanceGroupGrantSnapshots(final ObjectProvider<InstanceGroupEntries> group) {
        return new InstanceGroupGrantSnapshots(group::getIfAvailable);
    }

    @Bean
    InstanceGroupEntryApplier grantSnapshotRefreshes(final InstanceGroupGrantSnapshots snapshots) {
        return snapshots.refreshes();
    }
}
