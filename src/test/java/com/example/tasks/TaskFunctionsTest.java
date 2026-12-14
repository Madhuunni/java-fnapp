package com.example.tasks;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.azure.functions.*;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.cloud.function.context.FunctionCatalog;

import static com.microsoft.azure.functions.HttpMethod.*;
import static org.junit.jupiter.api.Assertions.*;

class TaskFunctionsTest {
    private final TaskFunctions api = new TaskFunctions(new TaskService());

    @Test
    void springRegistersFunctionAndTriggers() {
        try (var context = SpringApplication.run(Application.class)) {
            assertNotNull(context.getBean(TaskFunctions.class));
            assertNotNull(context.getBean(FunctionCatalog.class).lookup("taskService"));
        }
    }

    @Test
    void completeLifecycle() throws Exception {
        var created = api.collection(new Request(POST, "{\"title\":\" Review \"}"));
        assertEquals(201, created.getStatusCode());
        assertEquals("application/json", created.getHeader("Content-Type"));
        var task = parse(created);
        String id = task.get("id").asText();
        assertEquals("Review", task.get("title").asText());
        assertFalse(task.get("completed").asBoolean());
        assertEquals("/api/tasks/" + id, created.getHeader("Location"));
        assertEquals(task, parse(api.collection(new Request(GET, null))).get(0));
        assertEquals(task, parse(api.item(new Request(GET, null), id)));
        var update = new Request(PUT, "{\"title\":\"Approved\",\"completed\":true}");
        var updated = api.item(update, id);
        assertEquals(200, updated.getStatusCode());
        assertTrue(parse(updated).get("completed").asBoolean());
        assertEquals("Approved", parse(api.item(new Request(GET, null), id)).get("title").asText());
        var removed = api.item(new Request(DELETE, null), id);
        assertEquals(204, removed.getStatusCode());
        assertNull(removed.getBody());
        assertEquals(404, api.item(new Request(GET, null), id).getStatusCode());
        assertEquals(404, api.item(update, id).getStatusCode());
        assertEquals(404, api.item(new Request(DELETE, null), id).getStatusCode());
        assertTrue(parse(api.collection(new Request(GET, null))).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{", "null", "{}", "[]", "{\"title\":\"  \"}", "{\"title\":1}",
            "{\"title\":\"A\",\"completed\":\"true\"}", "{\"title\":\"A\",\"id\":1}", "{\"title\":\"A\"} {}"})
    void rejectsInvalidInput(String body) throws Exception {
        var result = api.collection(new Request(POST, body));
        assertEquals(400, result.getStatusCode());
        assertTrue(parse(result).has("error"));
    }

    @Test
    void rejectsInvalidIdAndLongTitle() {
        assertEquals(400, api.item(new Request(GET, null), "bad-id").getStatusCode());
        String input = "{\"title\":\"" + "a".repeat(121) + "\"}";
        assertEquals(400, api.collection(new Request(POST, input)).getStatusCode());
    }

    private JsonNode parse(HttpResponseMessage response) throws Exception {
        return new ObjectMapper().readTree((String) response.getBody());
    }

    private record Request(HttpMethod method, String body) implements HttpRequestMessage<Optional<String>> {
        public URI getUri() { return URI.create("http://localhost:7071/api/tasks?code=secret"); }
        public HttpMethod getHttpMethod() { return method; }
        public Map<String, String> getHeaders() { return Map.of(); }
        public Map<String, String> getQueryParameters() { return Map.of(); }
        public Optional<String> getBody() { return Optional.ofNullable(body); }
        public HttpResponseMessage.Builder createResponseBuilder(HttpStatus status) { return new Response().status(status); }
        public HttpResponseMessage.Builder createResponseBuilder(HttpStatusType status) { return new Response().status(status); }
    }

    private static class Response implements HttpResponseMessage, HttpResponseMessage.Builder {
        private final Map<String, String> headers = new HashMap<>();
        private HttpStatusType status;
        private Object body;
        public Builder status(HttpStatusType status) { this.status = status; return this; }
        public Builder header(String name, String value) { headers.put(name, value); return this; }
        public Builder body(Object body) { this.body = body; return this; }
        public HttpResponseMessage build() { return this; }
        public HttpStatusType getStatus() { return status; }
        public String getHeader(String name) { return headers.get(name); }
        public Object getBody() { return body; }
    }
}
