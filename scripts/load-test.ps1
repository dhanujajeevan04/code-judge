param([int]$Count = 20)

$api = "http://localhost:8080/api/submissions"
$body = @{
    problemId  = 1
    language   = "java"
    sourceCode = "public class Main { public static void main(String[] a) { java.util.Scanner s = new java.util.Scanner(System.in); System.out.println(s.nextInt() + s.nextInt()); } }"
} | ConvertTo-Json

$final = @("ACCEPTED", "WRONG_ANSWER", "TIME_LIMIT_EXCEEDED", "RUNTIME_ERROR", "COMPILATION_ERROR", "INTERNAL_ERROR")

$start = Get-Date
$ids = @()
for ($i = 0; $i -lt $Count; $i++) {
    $response = Invoke-RestMethod -Method Post -Uri $api -ContentType "application/json" -Body $body
    $ids += $response.id
}
$submitSeconds = ((Get-Date) - $start).TotalSeconds
Write-Host ("Submitted {0} submissions in {1:N1} s" -f $Count, $submitSeconds)

$pending = @($ids)
$results = @{}
while ($pending.Count -gt 0) {
    Start-Sleep -Seconds 1
    $stillPending = @()
    foreach ($id in $pending) {
        $submission = Invoke-RestMethod -Uri "$api/$id"
        if ($final -contains $submission.status) {
            $results[$id] = $submission.status
        } else {
            $stillPending += $id
        }
    }
    $pending = @($stillPending)
}

$totalSeconds = ((Get-Date) - $start).TotalSeconds
Write-Host ("All {0} judged in {1:N1} s" -f $Count, $totalSeconds)
Write-Host ("Throughput: {0:N1} submissions/min" -f ($Count / $totalSeconds * 60))
$results.Values | Group-Object | ForEach-Object { Write-Host ("{0}: {1}" -f $_.Name, $_.Count) }