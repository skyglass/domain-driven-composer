package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import javax.net.ssl.KeyManager;
import javax.net.ssl.TrustManager;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * How one instance takes part in the instance group (ADR-196): {@code ddc.gateway.instance-group.*}.
 *
 * @param instanceId      this instance's peer
 * @param peers           every peer of the installation, this one included; empty for a single instance alone
 * @param host            where this peer listens
 * @param port            its port, 0 for any free port
 * @param directory       where it keeps the group's log and snapshots
 * @param electionTimeout the shortest time a follower waits for its leader before it asks for votes; the longest is
 *                        twice as long
 * @param requestTimeout  how long a proposal waits for its acknowledgement
 * @param snapshotEntries after how many entries a peer takes a snapshot
 * @param tls             the installation's key and the certificates it trusts, required with several peers
 */
public record InstanceGroupSettings(String instanceId, List<Peer> peers, String host, int port, Path directory,
        Duration electionTimeout, Duration requestTimeout, long snapshotEntries, Tls tls) {

    /**
     * @throws IllegalArgumentException with {@code E-DDC-61} when the peers do not list this instance, or when several
     *                                  peers have no TLS
     */
    public InstanceGroupSettings {
        Objects.requireNonNull(instanceId, "instanceId");
        Objects.requireNonNull(directory, "directory");
        peers = List.copyOf(peers);
        if (!peers.isEmpty() && peers.stream().noneMatch(peer -> peer.id().equals(instanceId))) {
            throw invalid("the peers " + peers + " do not list this instance " + instanceId,
                    "List every instance of the installation in ddc.gateway.instance-group.peers, this one included.");
        }
        if (peers.size() > 1 && tls == null) {
            throw invalid("several peers have no TLS between them",
                    "Set ddc.gateway.instance-group.keystore and ddc.gateway.instance-group.trusted-certificates.");
        }
    }

    /**
     * @param peers the peers, as {@code <id>@<host>:<port>}, comma-separated
     * @return the peers
     * @throws IllegalArgumentException with {@code E-DDC-61} when a peer has another form
     */
    public static List<Peer> parsePeers(final String peers) {
        final List<Peer> parsed = new ArrayList<>();
        for (final String peer : peers.split(",")) {
            final String text = peer.strip();
            if (text.isEmpty()) {
                continue;
            }
            final int at = text.indexOf('@');
            final int colon = text.lastIndexOf(':');
            if (at <= 0 || colon <= at + 1 || colon == text.length() - 1) {
                throw invalid("the peer '" + text + "' is not <id>@<host>:<port>",
                        "Write each peer of ddc.gateway.instance-group.peers as <id>@<host>:<port>, comma-separated.");
            }
            try {
                parsed.add(new Peer(text.substring(0, at), text.substring(at + 1, colon),
                        Integer.parseInt(text.substring(colon + 1))));
            } catch (final NumberFormatException _) {
                throw invalid("the port of peer '" + text + "' is not a number",
                        "Write each peer of ddc.gateway.instance-group.peers as <id>@<host>:<port>, comma-separated.");
            }
        }
        return parsed;
    }

    private static IllegalArgumentException invalid(final String reason, final String mitigation) {
        return new IllegalArgumentException(ErrorMessage.error("E-DDC-61")
                .message("The instance group's settings are invalid: {{reason}}.", reason).mitigation(mitigation)
                .toString());
    }

    /** @return whether this instance runs alone, as in development */
    public boolean alone() {
        return this.peers.size() <= 1;
    }

    /**
     * @param id   the peer's ID
     * @param host its host
     * @param port its port
     */
    public record Peer(String id, String host, int port) {
        /** @return {@code <host>:<port>} */
        public String address() {
            return this.host + ":" + this.port;
        }
    }

    /**
     * @param keys  the installation's key and certificate, which every peer presents
     * @param trust the certificates a peer trusts, only the installation's
     */
    public record Tls(KeyManager keys, TrustManager trust) {
    }
}
