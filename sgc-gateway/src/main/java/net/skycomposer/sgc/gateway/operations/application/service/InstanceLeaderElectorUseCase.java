package net.skycomposer.sgc.gateway.operations.application.service;

import java.util.concurrent.CompletableFuture;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import net.skycomposer.sgc.ddd.ApplicationService;
import net.skycomposer.sgc.gateway.operations.application.port.InstanceGroup;
import net.skycomposer.sgc.gateway.operations.domain.CommittedEntry;
import net.skycomposer.sgc.gateway.operations.domain.GroupEntry;
import net.skycomposer.sgc.gateway.operations.domain.GroupStatus;

/**
 * Lets the gateway's instances elect one leader and order their entries ({@code uc~operations.instance-leader-elector~1},
 * ADR-196): it proposes entries to the instance group and tells readiness and metrics what this instance knows of it.
 */
@ApplicationService
@Service
@ConditionalOnProperty("sgc.gateway.instance-group.instance-id")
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
