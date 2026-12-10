package io.github.skyglass.ddc.database.spi;

import java.util.List;

/** The rows of a result, fetched in chunks by the client, so that a large result never sits in memory whole. */
public interface ResultRows extends AutoCloseable {
    /** @return the result's columns */
    List<ResultColumn> columns();

    /**
     * @param maximum the most rows to fetch
     * @return the next rows, each a list of values in the columns' order ({@code null} for {@code NULL}); empty at the end
     * @throws ProviderException when the database fails while fetching
     */
    List<List<Object>> fetch(int maximum) throws ProviderException;

    /** Releases the result. */
    @Override
    void close() throws ProviderException;
}
