package io.github.skyglass.ddc.jdbc;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** The JSON of the gateway's protocol: decimals and big integers stay exact. */
final class Json {
    static final JsonMapper MAPPER = JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();

    private Json() {
    }

    /**
     * @param name the command's name
     * @return the command
     */
    static ObjectNode command(final String name) {
        return MAPPER.createObjectNode().put("command", name);
    }
}
