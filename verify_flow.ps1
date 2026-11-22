$curl = "C:\Windows\System32\curl.exe"
$base = "http://localhost:8080/reuseloop"
$jar = "C:\dev\ReUseLoop\flow_cookies.txt"
Remove-Item $jar -ErrorAction SilentlyContinue

function Http($method, $path, $extra) {
    $args = @("-s", "-w", "\n%{http_code}", "-c", $jar, "-b", $jar)
    foreach ($e in $extra) { $args += $e }
    & $curl $args "$base$path"
}

function Get-Csrf($path) {
    $out = Http "GET" $path @()
    $m = $out | Select-String -Pattern 'name="csrfToken" value="([^"]+)"'
    if ($m) { return $m.Matches.Groups[1].Value } else { return $null }
}

Write-Host "=== Login as owner ==="
$csrf = Get-Csrf "/login"
$out = Http "POST" "/login" @("--data-urlencode", "csrfToken=$csrf", "--data-urlencode", "email=owner@test.edu", "--data-urlencode", "password=OwnerPass123")
$code = $out[-1]
Write-Host ("Login status code: $code")

Write-Host "=== GET /resources ==="
$out = Http "GET" "/resources" @()
$code = $out[-1]; $body = $out[0..($out.Length-2)] -join "`n"
Write-Host ("Resources status: $code  length: " + $body.Length)
Write-Host ("  Shows Resources heading: " + ($body -like "*Resources*"))
Write-Host ("  Has publish link: " + ($body -like "*resources/publish*"))

Write-Host "=== GET /resources/publish ==="
$out = Http "GET" "/resources/publish" @()
$code = $out[-1]; $body = $out[0..($out.Length-2)] -join "`n"
$csrf = Get-Csrf "/resources/publish"
Write-Host ("Publish form status: $code  form present: " + ($body -like "*Publish a Resource*") + "  csrf: " + ($null -ne $csrf))

Write-Host "=== POST /resources/publish ==="
$out = Http "POST" "/resources/publish" @("--data-urlencode", "csrfToken=$csrf", "--data-urlencode", "title=Used Textbook", "--data-urlencode", "description=A gently used calculus textbook.", "--data-urlencode", "categoryId=1", "--data-urlencode", "condition=good", "--data-urlencode", "location=Library Room 201", "--data-urlencode", "quantity=2")
$code = $out[-1]; $body = $out[0..($out.Length-2)] -join "`n"
Write-Host ("Publish status: $code")
Write-Host ("  Redirects to detail: " + ($body -like "*detail?id=*"))

Write-Host "=== GET /resources after publish ==="
$out = Http "GET" "/resources" @()
$body = $out[0..($out.Length-2)] -join "`n"
Write-Host ("  Shows Used Textbook: " + ($body -like "*Used Textbook*"))
$idMatch = ($body | Select-String -Pattern '/resources/detail\?id=([0-9]+)' -AllMatches | ForEach-Object { $_.Matches.Groups[1].Value } | Select-Object -Last 1)
Write-Host ("  Resource id: $idMatch")

Write-Host "=== GET /resources/detail?id=$idMatch ==="
$out = Http "GET" "/resources/detail?id=$idMatch" @()
$body = $out[0..($out.Length-2)] -join "`n"
Write-Host ("  Detail shows title: " + ($body -like "*Used Textbook*"))

Write-Host "=== GET /resources/edit?id=$idMatch ==="
$out = Http "GET" "/resources/edit?id=$idMatch" @()
$code = $out[-1]; $body = $out[0..($out.Length-2)] -join "`n"
$csrf2 = Get-Csrf "/resources/edit?id=$idMatch"
Write-Host ("  Edit status: $code  form present: " + ($body -like "*Edit Resource*") + "  csrf: " + ($null -ne $csrf2))

Write-Host "=== POST /resources/edit?id=$idMatch ==="
$out = Http "POST" "/resources/edit?id=$idMatch" @("--data-urlencode", "csrfToken=$csrf2", "--data-urlencode", "title=Used Textbook (Revised)", "--data-urlencode", "description=Revised description.", "--data-urlencode", "categoryId=1", "--data-urlencode", "condition=like_new", "--data-urlencode", "location=Library Room 201", "--data-urlencode", "quantity=3")
$code = $out[-1]; $body = $out[0..($out.Length-2)] -join "`n"
Write-Host ("  Edit status: $code")
$out = Http "GET" "/resources/detail?id=$idMatch" @()
$body = $out[0..($out.Length-2)] -join "`n"
Write-Host ("  Detail shows revised: " + ($body -like "*Used Textbook (Revised)*"))

Write-Host "=== CSRF rejection on publish ==="
$out = Http "POST" "/resources/publish" @("--data-urlencode", "csrfToken=invalid", "--data-urlencode", "title=X", "--data-urlencode", "description=D", "--data-urlencode", "categoryId=1", "--data-urlencode", "condition=good", "--data-urlencode", "location=L", "--data-urlencode", "quantity=1")
$code = $out[-1]
Write-Host ("  Bad CSRF status: $code (expect 400)")

Write-Host "=== DELETE as owner ==="
$out = Http "POST" "/resources/delete" @("--data-urlencode", "csrfToken=$csrf2", "--data-urlencode", "id=$idMatch")
$code = $out[-1]; $body = $out[0..($out.Length-2)] -join "`n"
Write-Host ("  Delete status: $code")
Write-Host ("  Redirects to ?deleted=1: " + ($body -like "*deleted=1*"))

Write-Host "=== DONE ==="
