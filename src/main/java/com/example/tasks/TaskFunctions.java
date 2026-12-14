package com.example.tasks;

import com.example.tasks.TaskService.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.microsoft.azure.functions.*;
import com.microsoft.azure.functions.annotation.*;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

import static com.microsoft.azure.functions.HttpMethod.*;

@Component
public class TaskFunctions {
    private final TaskService tasks;
    private final JsonMapper json = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY).build();

    public TaskFunctions(TaskService tasks) {
        this.tasks = tasks;
    }

    @FunctionName("TaskCollection")
    public HttpResponseMessage collection(
            @HttpTrigger(name = "req", route = "tasks", methods = {GET, POST},
                    authLevel = AuthorizationLevel.FUNCTION) HttpRequestMessage<Optional<String>> req) {
        return handle(req, req.getHttpMethod() == GET ? Action.LIST : Action.CREATE, null);
    }

    @FunctionName("TaskItem")
    public HttpResponseMessage item(
            @HttpTrigger(name = "req", route = "tasks/{id}", methods = {GET, PUT, DELETE},
                    authLevel = AuthorizationLevel.FUNCTION) HttpRequestMessage<Optional<String>> req,
            @BindingName("id") String rawId) {
        UUID id;
        try {
            id = UUID.fromString(rawId);
            if (!id.toString().equalsIgnoreCase(rawId)) {
                return badRequest(req, "Expected a UUID");
            }
        } catch (IllegalArgumentException e) {
            return badRequest(req, "Expected a UUID");
        }
        return switch (req.getHttpMethod()) {
            case GET -> handle(req, Action.GET, id);
            case PUT -> handle(req, Action.REPLACE, id);
            case DELETE -> handle(req, Action.DELETE, id);
            default -> req.createResponseBuilder(HttpStatus.METHOD_NOT_ALLOWED).build();
        };
    }

    private HttpResponseMessage handle(HttpRequestMessage<Optional<String>> req, Action action, UUID id) {
        String title = null;
        boolean completed = false;
        if (action == Action.CREATE || action == Action.REPLACE) {
            try {
                var input = json.readTree(req.getBody().orElse(""));
                if (!input.isObject() || !input.path("title").isTextual()) {
                    return badRequest(req, "Expected a JSON object with a string title");
                }
                title = input.get("title").textValue().strip();
                if (title.isEmpty() || title.codePointCount(0, title.length()) > 120) {
                    return badRequest(req, "Title must contain 1 to 120 characters");
                }
                if (input.has("completed") && !input.get("completed").isBoolean()) {
                    return badRequest(req, "Completed must be a boolean");
                }
                if (input.size() > (input.has("completed") ? 2 : 1)) {
                    return badRequest(req, "Only title and completed are allowed");
                }
                completed = input.path("completed").asBoolean(false);
            } catch (JsonProcessingException e) {
                return badRequest(req, "Malformed JSON");
            }
        }
        return respond(req, tasks.apply(new Command(action, id, title, completed)));
    }

    private HttpResponseMessage badRequest(HttpRequestMessage<?> req, String message) {
        return respond(req, new Result(400, Map.of("error", message)));
    }

    private HttpResponseMessage respond(HttpRequestMessage<?> req, Result result) {
        var response = req.createResponseBuilder(HttpStatus.valueOf(result.status()));
        if (result.status() == 204) return response.build();
        if (result.status() == 201 && result.body() instanceof Task task) {
            response.header("Location", req.getUri().getPath().replaceFirst("/+$", "") + "/" + task.id());
        }
        try {
            return response.header("Content-Type", "application/json")
                    .body(json.writeValueAsString(result.body())).build();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize response", e);
        }
    }
}
