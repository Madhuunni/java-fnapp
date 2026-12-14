$ErrorActionPreference = 'Stop'
$url = 'http://localhost:7071/api/tasks'
$task = Invoke-RestMethod -Method Post -Uri $url -ContentType 'application/json' -Body '{"title":"Read the docs"}'
if (!$task.id) { throw 'POST returned no task ID' }
$item = "$url/$($task.id)"
try {
    $all = Invoke-RestMethod -Uri $url
    if ($task.id -notin $all.id) { throw 'Task missing from list' }
    $updated = Invoke-RestMethod -Method Put -Uri $item -ContentType 'application/json' -Body '{"title":"Read the docs","completed":true}'
    if (!$updated.completed -or !(Invoke-RestMethod -Uri $item).completed) { throw 'Update failed' }
} finally {
    Invoke-RestMethod -Method Delete -Uri $item | Out-Null
}
try {
    Invoke-RestMethod -Uri $item | Out-Null
    throw 'Deleted task still exists'
} catch {
    if ([int]$_.Exception.Response.StatusCode -ne 404) { throw }
}
Write-Output 'Task lifecycle passed.'
