package io.github.skyglass.ddc.gateway;

import java.time.Duration;

/** Registers a job that runs on every instance, on the shared scheduler (ADR-158). */
public interface InstanceJobRegistrar {

    /**
     * @param name the job's name, unique on this instance
     * @param interval the wait between the end of one run and the start of the next
     * @param overdueLimit how long after its last success the job counts as overdue
     * @param job the work of one run; a failure is reported and the next run happens as usual
     * @return closes the registration: no further run starts
     */
    AutoCloseable register(String name, Duration interval, Duration overdueLimit, Runnable job);
}
