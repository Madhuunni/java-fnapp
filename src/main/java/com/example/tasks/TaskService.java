package com.example.tasks;

import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import org.springframework.stereotype.Service;

@Service
public class TaskService implements Function<TaskService.Command, TaskService.Result> {
    public enum Action { LIST, CREATE, GET, REPLACE, DELETE }
    public record Task(UUID id, String title, boolean completed) {}
    public record Command(Action action, UUID id, String title, boolean completed) {}
    public record Result(int status, Object body) {}

    // Demonstration only. Each Java worker has its own data.
    private final ConcurrentHashMap<UUID, Task> tasks = new ConcurrentHashMap<>();

    @Override
    public Result apply(Command command) {
        var id = command.id();
        return switch (command.action()) {
            case LIST -> new Result(200, tasks.values().stream()
                    .sorted(Comparator.comparing(Task::id)).toList());
            case GET -> {
                var task = tasks.get(id);
                yield task == null ? missing() : new Result(200, task);
            }
            case CREATE -> {
                var task = new Task(UUID.randomUUID(), command.title(), command.completed());
                tasks.put(task.id(), task);
                yield new Result(201, task);
            }
            case REPLACE -> {
                var task = new Task(id, command.title(), command.completed());
                yield tasks.replace(id, task) == null ? missing() : new Result(200, task);
            }
            case DELETE -> tasks.remove(id) == null ? missing() : new Result(204, null);
        };
    }

    private Result missing() {
        return new Result(404, Map.of("error", "Task not found"));
    }
}
