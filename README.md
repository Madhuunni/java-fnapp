# Tasks REST API on Azure Functions

Java 21 · Maven · Spring Boot 3.5.16 · Spring Cloud Function 4.3.4 · Azure Functions v4

## Run locally with PowerShell

Install a full JDK 21, Maven 3.9 and Azure Functions Core Tools v4. Set JAVA_HOME to your JDK.
Check that Maven reports Java 21. Run the commands from the folder containing pom.xml.

```powershell
mvn -version
func --version
Copy-Item local.settings.example.json local.settings.json
mvn clean package
mvn azure-functions:run
```

Copy the settings once. Keep local.settings.json out of source control. The sample uses
UseDevelopmentStorage=true. These HTTP triggers work locally without storage bindings.
If the host requests local storage, start Azurite in a separate terminal.

Open another PowerShell window in the same folder and run the lifecycle check.

```powershell
.\smoke.ps1
```

Or try the endpoints individually.

```powershell
$url = 'http://localhost:7071/api/tasks'
$task = Invoke-RestMethod -Uri $url -Method Post -ContentType 'application/json' -Body '{"title":"Review API"}'
Invoke-RestMethod -Uri $url
$item = "$url/$($task.id)"
Invoke-RestMethod -Uri $item
Invoke-RestMethod -Uri $item -Method Put -ContentType 'application/json' -Body '{"title":"Review API","completed":true}'
Invoke-RestMethod -Uri $item -Method Delete
```

## API contract

| Method | Route | Success |
| --- | --- | --- |
| POST | /api/tasks | 201 with task and Location header |
| GET | /api/tasks | 200 with JSON array |
| GET | /api/tasks/{id} | 200 with task |
| PUT | /api/tasks/{id} | 200 with replacement |
| DELETE | /api/tasks/{id} | 204 with empty body |

POST and PUT accept JSON with a required string title (1–120 characters after trimming)
and an optional boolean completed. Omitting completed sets it to false, including on PUT.
The server assigns a UUID. Unknown fields, malformed JSON and invalid UUIDs return 400.
A missing task returns 404 with `{"error":"Task not found"}`.

## How it works

- Application starts the Spring context. The Azure adapter integrates Spring with the Java worker.
- TaskFunctions contains two HTTP triggers. It validates input, calls the injected TaskService and builds HTTP responses.
- TaskService implements java.util.function.Function and is registered as taskService in Spring Cloud Function.
- The concurrent map is temporary and local to each worker. Restarts clear the map and scaled-out workers have separate data. Replace it with shared persistent storage before using this API for real records.
- Run `mvn test` for the handler and Spring context tests. The package phase creates a thin JAR, dependency directory and function.json files under target/azure-functions/tasks-local. Start the Functions host to serve requests.

## Optional Azure deployment

Use a sandbox subscription. Deployment can create billable resources and update an existing app.
Install the Azure CLI, choose a globally unique new app name, and verify your subscription and region.
The Maven configuration targets Linux and Java 21. Change the region if necessary.

```powershell
az login
az account show --output table
$app = 'tasks-' + [guid]::NewGuid().ToString('N').Substring(0,12)
mvn clean package azure-functions:deploy "-DfunctionAppName=$app" "-DfunctionResourceGroup=rg-tasks-dev" "-DfunctionRegion=centralindia"
```

Use the HTTPS hostname shown by Azure. Both triggers require function-level authorization in Azure.
Send the appropriate key in the x-functions-key header. A host key can call both triggers.
Keep keys out of source files and client-side code. Local Core Tools normally bypasses key checks.
For user-specific access, configure identity-based authentication and authorization before production.

[Spring Cloud Function Azure adapter](https://docs.spring.io/spring-cloud-function/reference/adapters/azure-intro.html)
· [Azure Functions Java guide](https://learn.microsoft.com/en-us/azure/azure-functions/functions-reference-java)
