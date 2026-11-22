$curl = "C:\Windows\System32\curl.exe"
$base = "http://localhost:8080/reuseloop"

function Get-Csrf($path, $jar) {
    $html = & $curl -s -c $jar -b $jar "$base$path"
    $m = $html | Select-String -Pattern 'name="csrfToken" value="([^"]+)"'
    if ($m) { return $m.Matches.Groups[1].Value } else { return $null }
}

function GetPage($path, $jar) {
    & $curl -s -L -c $jar -b $jar "$base$path"
}

function PostForm($path, $jar, $fields) {
    $args = @("-s", "-L", "-c", $jar, "-b", $jar)
    foreach ($k in $fields.Keys) {
        $args += @("--data-urlencode", "$k=$($fields[$k])")
    }
    & $curl $args "$base$path"
}

$ownerJar = "C:\dev\ReUseLoop\owner_cookies.txt"
Remove-Item $ownerJar -ErrorAction SilentlyContinue

Write-Host "=== Login as owner ==="
$csrf = Get-Csrf "/login" $ownerJar
$body = PostForm "/login" $ownerJar @{ csrfToken=$csrf; email="owner@test.edu"; password="OwnerPass123" }
Write-Host "Owner login done."

Write-Host "=== GET resources list ==="
$html = GetPage "/resources" $ownerJar
Write-Host ("List length: " + $html.Length)
Write-Host ("Has 'Resources': " + ($html -like "*Resources*"))
Write-Host ("Has publish link: " + ($html -like "*resources/publish*"))

Write-Host "=== GET publish form ==="
$html = GetPage "/resources/publish" $ownerJar
$csrf = Get-Csrf "/resources/publish" $ownerJar
Write-Host ("Publish form: " + ($html -like "*Publish a Resource*"))
Write-Host ("CSRF present: " + ($null -ne $csrf))

Write-Host "=== POST publish resource ==="
$body = PostForm "/resources/publish" $ownerJar @{ csrfToken=$csrf; title="Used Textbook"; description="A gently used calculus textbook."; categoryId="1"; condition="good"; location="Library Room 201"; quantity="2" }
Write-Host ("Publish result lines: " + @($body).Length)

Write-Host "=== GET resources list after publish ==="
$html = GetPage "/resources" $ownerJar
Write-Host ("Shows Used Textbook: " + ($html -like "*Used Textbook*"))

Write-Host "=== Extract resource id ==="
$idMatch = ($html | Select-String -Pattern '/resources/detail\?id=([0-9]+)' -AllMatches | ForEach-Object { $_.Matches.Groups[1].Value } | Select-Object -Last 1)
Write-Host ("Resource id: " + $idMatch)

Write-Host "=== GET detail ==="
if ($idMatch) {
    $html = GetPage ("/resources/detail?id=" + $idMatch) $ownerJar
    Write-Host ("Detail shows title: " + ($html -like "*Used Textbook*"))
}

Write-Host "=== GET edit form ==="
if ($idMatch) {
    $editPath = "/resources/edit?id=" + $idMatch
    $html = GetPage $editPath $ownerJar
    $csrf2 = Get-Csrf $editPath $ownerJar
    Write-Host ("Edit form: " + ($html -like "*Edit Resource*"))
    Write-Host ("Edit CSRF present: " + ($null -ne $csrf2))
    Write-Host "=== POST edit resource ==="
    $body = PostForm $editPath $ownerJar @{ csrfToken=$csrf2; title="Used Textbook (Revised)"; description="Revised description."; categoryId="1"; condition="like_new"; location="Library Room 201"; quantity="3" }
    Write-Host ("Edit result lines: " + @($body).Length)
    $html = GetPage ("/resources/detail?id=" + $idMatch) $ownerJar
    Write-Host ("Detail shows revised: " + ($html -like "*Used Textbook (Revised)*"))
}

Write-Host "=== CSRF rejection on publish (bad token) ==="
$body = PostForm "/resources/publish" $ownerJar @{ csrfToken="invalid"; title="X"; description="D"; categoryId="1"; condition="good"; location="L"; quantity="1" }
Write-Host ("Bad CSRF lines: " + @($body).Length)

Write-Host "=== DELETE resource as owner ==="
if ($idMatch) {
    $csrf = Get-Csrf "/resources/detail?id=$idMatch" $ownerJar
    $body = PostForm "/resources/delete" $ownerJar @{ csrfToken=$csrf; id=$idMatch }
    Write-Host ("Delete result lines: " + @($body).Length)
    $html = GetPage "/resources" $ownerJar
    Write-Host ("List after delete shows Used Textbook: " + ($html -like "*Used Textbook*"))
}

Write-Host "=== DONE ==="
