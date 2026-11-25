package com.tutornet.search.support;

import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;

/** Runs the local Postman owner stand-ins, never the Search service itself. */
public final class SearchSimulation implements AutoCloseable {
    public final String url;
    private final Process process;

    public SearchSimulation() {
        try {
            String supplied = System.getenv("SEARCH_SIMULATION_URL");
            if (supplied != null && !supplied.isBlank()) {
                url = supplied;
                process = null;
                return;
            }
            int port;
            try (var socket = new ServerSocket(0)) {
                port = socket.getLocalPort();
            }
            url = "http://127.0.0.1:" + port;
            Path logs = Path.of("target/test-logs");
            Files.createDirectories(logs);
            process = new ProcessBuilder(
                            "postman",
                            "simulation",
                            "run",
                            "postman/simulations/search-sources.sim.yaml",
                            "--port",
                            Integer.toString(port),
                            "--output",
                            "ndjson")
                    .redirectOutput(logs.resolve("search-simulation.ndjson").toFile())
                    .redirectError(logs.resolve("search-simulation.err").toFile())
                    .start();
            var client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(1))
                    .build();
            long until = System.nanoTime() + Duration.ofSeconds(30).toNanos();
            while (System.nanoTime() < until && process.isAlive()) {
                try {
                    var request = HttpRequest.newBuilder(URI.create(url + "/profile/__test/stats"))
                            .timeout(Duration.ofSeconds(1))
                            .GET()
                            .build();
                    if (client.send(request, HttpResponse.BodyHandlers.discarding())
                                    .statusCode()
                            == 200) return;
                } catch (Exception ignored) {
                }
                Thread.sleep(200);
            }
            close();
            throw new IllegalStateException(
                    "Postman simulation did not start; see target/test-logs/search-simulation.err");
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Postman CLI >=1.70 or SEARCH_SIMULATION_URL required for HTTP integration tests", e);
        }
    }

    @Override
    public void close() {
        if (process != null) {
            process.descendants().forEach(ProcessHandle::destroy);
            process.destroy();
        }
    }
}
