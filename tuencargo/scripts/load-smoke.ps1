# Medicion indicativa de NFR-01 y NFR-02 contra una instancia ya iniciada.
# Uso: powershell -File scripts/load-smoke.ps1 -BaseUrl http://127.0.0.1:8081 -Users 100
param(
    [string]$BaseUrl = "http://127.0.0.1:8081",
    [int]$Users = 100,
    [string]$Email = "cliente@tuencargo.com",
    [string]$Password = "Cliente123*"
)

function Invoke-Parallel {
    param([scriptblock]$Script, $Items, $Arguments = @(), [int]$Throttle = 100)

    $pool = [runspacefactory]::CreateRunspacePool(1, $Throttle)
    $pool.Open()
    $runs = foreach ($item in $Items) {
        $ps = [powershell]::Create()
        $ps.RunspacePool = $pool
        [void]$ps.AddScript($Script).AddArgument($item)
        foreach ($argument in $Arguments) {
            [void]$ps.AddArgument($argument)
        }
        [pscustomobject]@{ PowerShell = $ps; Handle = $ps.BeginInvoke() }
    }
    $results = foreach ($run in $runs) {
        $run.PowerShell.EndInvoke($run.Handle)
        $run.PowerShell.Dispose()
    }
    $pool.Close()
    $pool.Dispose()
    return $results
}

function Percentile($values, [double]$p) {
    $sorted = @($values | Sort-Object)
    $index = [Math]::Ceiling($p * $sorted.Count) - 1
    if ($index -lt 0) { $index = 0 }
    return $sorted[$index]
}

function Summary([string]$label, $values) {
    $ok = @($values | Where-Object { $_ -ge 0 })
    if ($ok.Count -eq 0) {
        Write-Output "$label : sin respuestas validas"
        return
    }
    Write-Output ("{0}: n={1} p50={2:N0} ms p95={3:N0} ms max={4:N0} ms" -f $label, $ok.Count,
        (Percentile $ok 0.50), (Percentile $ok 0.95), ($ok | Measure-Object -Maximum).Maximum)
}

1..5 | ForEach-Object { Invoke-WebRequest -UseBasicParsing -Uri "$BaseUrl/login" | Out-Null }

$readScript = {
    param($i, $base)
    $watch = [Diagnostics.Stopwatch]::StartNew()
    $response = Invoke-WebRequest -UseBasicParsing -Uri "$base/login" -ErrorAction SilentlyContinue
    $watch.Stop()
    if ($response -and $response.StatusCode -eq 200) { return $watch.Elapsed.TotalMilliseconds }
    return -1
}

Write-Output "Midiendo NFR-01 con $Users lecturas concurrentes..."
$reads = Invoke-Parallel -Script $readScript -Items (1..$Users) `
    -Arguments @($BaseUrl) -Throttle $Users

Write-Output "Midiendo NFR-02 con $Users cotizaciones concurrentes..."
$quoteScript = {
    param($i, $base, $user, $secret)
    try {
        $loginPage = Invoke-WebRequest -UseBasicParsing -Uri "$base/login" -SessionVariable session
        $csrf = [regex]::Match($loginPage.Content, 'name="_csrf" value="([^"]+)"').Groups[1].Value
        Invoke-WebRequest -UseBasicParsing -Uri "$base/login" -Method Post -WebSession $session `
            -Body @{ username = $user; password = $secret; _csrf = $csrf } | Out-Null
        $form = Invoke-WebRequest -UseBasicParsing -Uri "$base/quotations/new" -WebSession $session
        $csrf2 = [regex]::Match($form.Content, 'name="_csrf" value="([^"]+)"').Groups[1].Value
        $body = @{ url = "https://www.amazon.com/dp/LOAD$i$([guid]::NewGuid().ToString('N'))"
                   _csrf = $csrf2 }
        $watch = [Diagnostics.Stopwatch]::StartNew()
        $response = Invoke-WebRequest -UseBasicParsing -Uri "$base/quotations" -Method Post `
            -WebSession $session -Body $body -ErrorAction SilentlyContinue
        $watch.Stop()
        if ($response -and $response.StatusCode -eq 200) { return $watch.Elapsed.TotalMilliseconds }
        return -1
    } catch {
        return -1
    }
}

$quotes = Invoke-Parallel -Script $quoteScript -Items (1..$Users) `
    -Arguments @($BaseUrl, $Email, $Password) -Throttle $Users

Summary "NFR-01 GET /login" $reads
Summary "NFR-02 POST /quotations" $quotes
