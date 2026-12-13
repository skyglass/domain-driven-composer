package io.github.skyglass.ddc.gateway.operations.application.service;

import java.util.concurrent.CompletableFuture;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import io.github.skyglass.ddc.ddd.ApplicationService;
import io.github.skyglass.ddc.gateway.operations.application.port.InstanceGroup;
import io.github.skyglass.ddc.gateway.operations.domain.CommittedEntry;
import io.github.skyglass.ddc.gateway.operations.domain.GroupEntry;
import io.github.skyglass.ddc.gateway.operations.domain.GroupStatus;

/**
 * Lets the gateway's instances elect one leader and order their entries ({@code uc~operations.instance-leader-elector~1},
 * ADR-196): it proposes entries to the instance group and tells readiness and metrics what this instance knows of it.
 */
@ApplicationService
@Service
@ConditionalOnProperty("ddc.gateway.instance-group.instance-id")
public class InstanceLeaderElectorUseCase {
    private final InstanceGroup group;

    /** @param group the instance group */
    public InstanceLeaderElectorUseCase(final InstanceGroup group) {
        this.group = group;
    }

    /**
     * @param entry the entry, at most 64 KiB of metadata, as {@link GroupEntry} checked
     * @return completes once a majority of the peers stored it
     */
    public CompletableFuture<CommittedEntry> propose(final GroupEntry entry) {
        return this.group.propose(entry);
    }

    /** @return what this instance knows of the group */
    public GroupStatus status() {
        return this.group.status();
    }
}
