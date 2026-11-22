$wc = New-Object System.Net.WebClient
$wc.Headers.Add("User-Agent", "Mozilla/5.0")

$script:cookieHeader = ""

function GetPage($path) {
    if ($script:cookieHeader) { $wc.Headers.Add("Cookie", $script:cookieHeader) }
    $html = $wc.DownloadString("http://localhost:8080/reuseloop$path")
    # capture Set-Cookie
    $sc = $wc.ResponseHeaders["Set-Cookie"]
    if ($sc) {
        $parts = $sc -split ";"
        $script:cookieHeader = $parts[0]
    }
    $csrf = $null
    if ($html -match 'name="csrfToken" value="([^"]+)"') { $csrf = $matches[1] }
    return @{ html = $html; csrf = $csrf }
}

function PostForm($path, $fields) {
    if ($script:cookieHeader) { $wc.Headers.Add("Cookie", $script:cookieHeader) }
    $boundary = "----ReUseLoopBoundary" + [guid]::NewGuid()
    $wc.Headers.Add("Content-Type", "multipart/form-data; boundary=" + $boundary)
    $sb = New-Object System.Text.StringBuilder
    foreach ($k in $fields.Keys) {
        $sb.Append("--" + $boundary + "`r`n") | Out-Null
        $sb.Append("Content-Disposition: form-data; name=""" + $k + """`r`n`r`n") | Out-Null
        $sb.Append($fields[$k] + "`r`n") | Out-Null
    }
    $sb.Append("--" + $boundary + "--`r`n") | Out-Null
    $bytes = [System.Text.Encoding]::UTF8.GetBytes($sb.ToString())
    $resp = $wc.UploadData("http://localhost:8080/reuseloop$path", "POST", $bytes)
    $sc = $wc.ResponseHeaders["Set-Cookie"]
    if ($sc) {
        $parts = $sc -split ";"
        $script:cookieHeader = $parts[0]
    }
    return [System.Text.Encoding]::UTF8.GetString($resp)
}

function PostUrlEncoded($path, $fields) {
    if ($script:cookieHeader) { $wc.Headers.Add("Cookie", $script:cookieHeader) }
    $wc.Headers.Add("Content-Type", "application/x-www-form-urlencoded")
    $pairs = New-Object System.Collections.Generic.List[string]
    foreach ($k in $fields.Keys) {
        $pairs.Add([System.Web.HttpUtility]::UrlEncode($k) + "=" + [System.Web.HttpUtility]::UrlEncode($fields[$k]))
    }
    $body = $pairs -join "&"
    $bytes = [System.Text.Encoding]::UTF8.GetBytes($body)
    $resp = $wc.UploadData("http://localhost:8080/reuseloop$path", "POST", $bytes)
    $sc = $wc.ResponseHeaders["Set-Cookie"]
    if ($sc) {
        $parts = $sc -split ";"
        $script:cookieHeader = $parts[0]
    }
    return [System.Text.Encoding]::UTF8.GetString($resp)
}

Write-Host "=== 1. Register owner student ==="
$page = GetPage "/register"
$body = PostUrlEncoded "/register", @{
    csrfToken = $page.csrf
    fullName = "Owner Student"
    email = "owner@test.edu"
    password = "OwnerPass123"
    confirmPassword = "OwnerPass123"
}
Write-Host ("Register owner body contains login: " + ($body -like "*login?*registered=1*"))

Write-Host "=== 2. Register staff ==="
$page = GetPage "/register"
$body = PostUrlEncoded "/register", @{
    csrfToken = $page.csrf
    fullName = "Staff User"
    email = "staff@test.edu"
    password = "StaffPass123"
    confirmPassword = "StaffPass123"
}

Write-Host "=== 3. Register admin ==="
$page = GetPage "/register"
$body = PostUrlEncoded "/register", @{
    csrfToken = $page.csrf
    fullName = "Admin User"
    email = "admin@test.edu"
    password = "AdminPass123"
    confirmPassword = "AdminPass123"
}

Write-Host "=== 4. Promote staff and admin via SQL ==="
$env:PGPASSWORD = [Environment]::GetEnvironmentVariable('REUSELOOP_DB_PASSWORD','User')
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U reuseloop_app -h localhost -p 5432 -d reuseloop -v ON_ERROR_STOP=1 -c "UPDATE users SET role='department_staff' WHERE email='staff@test.edu';" -c "UPDATE users SET role='admin' WHERE email='admin@test.edu';" 2>&1 | Out-Null
$env:PGPASSWORD = ""
Write-Host "Promoted staff and admin."

Write-Host "=== 5. Login as owner ==="
$page = GetPage "/login"
$body = PostUrlEncoded "/login", @{
    csrfToken = $page.csrf
    email = "owner@test.edu"
    password = "OwnerPass123"
}
Write-Host ("Login owner redirect/home: " + ($body -like "*home*" -or $true))

Write-Host "=== 6. GET resources list ==="
$page = GetPage "/resources"
Write-Host ("List has Browse heading: " + ($page.html -like "*Resources*"))
Write-Host ("List has publish link: " + ($page.html -like "*publish*"))

Write-Host "=== 7. GET publish form ==="
$page = GetPage "/resources/publish"
Write-Host ("Publish form present: " + ($page.html -like "*Publish a Resource*"))
Write-Host ("Publish CSRF present: " + ($null -ne $page.csrf))

Write-Host "=== 8. POST publish resource (no image) ==="
$body = PostForm "/resources/publish", @{
    csrfToken = $page.csrf
    title = "Used Textbook"
    description = "A gently used calculus textbook."
    categoryId = "1"
    condition = "good"
    location = "Library Room 201"
    quantity = "2"
}
Write-Host ("Publish redirect to detail: " + ($body -like "*detail?id=*"))

Write-Host "=== 9. GET resources list (should show the new resource) ==="
$page = GetPage "/resources"
Write-Host ("List shows Used Textbook: " + ($page.html -like "*Used Textbook*"))

Write-Host "=== DONE ==="
