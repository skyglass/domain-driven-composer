package io.github.skyglass.ddc.gateway;

/** Whether changing the leader could reasonably help a failed leader job. */
public enum LeaderJobFailureScope {
    /** A shared dependency is unavailable, so the leader stays in place. */
    DEPENDENCY,
    /** The local instance failed, and repeated failures may transfer the leadership. */
    LOCAL
}
