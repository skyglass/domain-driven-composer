package io.github.skyglass.ddc.database.spi;

import java.io.DataInputStream;
import java.io.OutputStream;

/**
 * One side of a relayed connection.
 *
 * @param input  what this side sends
 * @param output where to write to this side
 */
public record ProtocolStreams(DataInputStream input, OutputStream output) {
}
