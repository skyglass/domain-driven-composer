package io.github.skyglass.ddc.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * An HTTP endpoint that answers every S3 request with the answer the test chose, so the adapter's mapping of each
 * status code and body is tested over real HTTP, without a store and without mocking the SDK.
 */
final class FakeS3Endpoint implements AutoCloseable {
    /** One answer: an HTTP status and its XML body (empty for none). */
    record Answer(int status, String body) {
        static Answer ok(final String body) {
            return new Answer(200, body);
        }

        static Answer error(final int status, final String code) {
            return new Answer(status, "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Error><Code>" + code
                    + "</Code><Message>" + code + "</Message></Error>");
        }

        static Answer listing(final boolean truncated, final String nextToken, final String... keys) {
            final StringBuilder xml = new StringBuilder(
                    "<?xml version=\"1.0\" encoding=\"UTF-8\"?><ListBucketResult xmlns=\"http://s3.amazonaws.com/doc/2006-03-01/\">"
                            + "<Name>bucket</Name><IsTruncated>" + truncated + "</IsTruncated>");
            if (nextToken != null) {
                xml.append("<NextContinuationToken>").append(nextToken).append("</NextContinuationToken>");
            }
            for (final String key : keys) {
                xml.append("<Contents><Key>").append(key).append("</Key><Size>1</Size></Contents>");
            }
            return ok(xml.append("</ListBucketResult>").toString());
        }
    }

    private final HttpServer server;
    private final List<String> requests = Collections.synchronizedList(new ArrayList<>());
    private volatile Function<HttpExchange, Answer> answers = exchange -> Answer.ok("");

    FakeS3Endpoint() throws IOException {
        this.server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        this.server.createContext("/", this::handle);
        this.server.start();
    }

    /** @param answers the answer to each request, chosen from the request */
    void answer(final Function<HttpExchange, Answer> answers) {
        this.answers = answers;
    }

    /** @param answer the answer to every request */
    void answerAlways(final Answer answer) {
        answer(exchange -> answer);
    }

    /** @return the method, path, and query of each request so far */
    List<String> requests() {
        return List.copyOf(this.requests);
    }

    URI uri() {
        return URI.create("http://127.0.0.1:" + this.server.getAddress().getPort());
    }

    private void handle(final HttpExchange exchange) throws IOException {
        try (exchange; InputStream body = exchange.getRequestBody()) {
            body.readAllBytes();
            final URI uri = exchange.getRequestURI();
            this.requests.add(exchange.getRequestMethod() + " " + uri.getPath()
                    + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery()));
            final Answer answer = this.answers.apply(exchange);
            final byte[] bytes = answer.body().getBytes(StandardCharsets.UTF_8);
            final boolean head = "HEAD".equals(exchange.getRequestMethod());
            if (bytes.length > 0) {
                exchange.getResponseHeaders().set("Content-Type", "application/xml");
            }
            exchange.sendResponseHeaders(answer.status(), head || bytes.length == 0 ? -1 : bytes.length);
            if (!head && bytes.length > 0) {
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            }
        }
    }

    @Override
    public void close() {
        this.server.stop(0);
    }
}
