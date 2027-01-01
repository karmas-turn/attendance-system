<#
  End-to-end API smoke test that needs no camera and no biometric service.
  It exercises admin setup, approval, enrollment, the session state machine, the QR endpoint,
  RBAC, and the fail-fast order of POST /attendance/confirm (stops at "face not registered").

  Usage:  powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1
  The backend and database must be running (see TESTING.md).
#>
param(
    [string]$Base = 'http://localhost:8080/api/v1',
    [string]$AdminEmail = 'admin@university.edu',
    [string]$AdminPassword = 'ChangeMe!12345'
)
$ErrorActionPreference = 'Stop'
$script:failures = 0

function Call([string]$Method, [string]$Path, $Body = $null, [string]$Token = '') {
    $p = @{ Method = $Method; Uri = "$Base$Path"; Headers = @{} }
    if ($Token) { $p.Headers.Authorization = "Bearer $Token" }
    if ($null -ne $Body) { $p.Body = ($Body | ConvertTo-Json -Depth 6); $p.ContentType = 'application/json' }
    Invoke-RestMethod @p
}

# Returns the HTTP status and error code of a call that is expected to fail.
function CallExpectError([string]$Method, [string]$Path, $Body = $null, [string]$Token = '') {
    try { Call $Method $Path $Body $Token | Out-Null; return @{ Status = 200; Code = 'NO_ERROR' } }
    catch {
        $status = [int]$_.Exception.Response.StatusCode
        $code = ''
        try { $code = ($_.ErrorDetails.Message | ConvertFrom-Json).code } catch { }
        return @{ Status = $status; Code = $code }
    }
}

function Check([string]$Name, [bool]$Ok, [string]$Detail = '') {
    if ($Ok) { Write-Host "  PASS  $Name" -ForegroundColor Green }
    else { Write-Host "  FAIL  $Name  $Detail" -ForegroundColor Red; $script:failures++ }
}

$suffix = Get-Random -Minimum 10000 -Maximum 99999
$pw = 'Passw0rd!234'

Write-Host '1. Admin login and setup'
$admin = (Call POST '/auth/login' @{ email = $AdminEmail; password = $AdminPassword }).token
Check 'admin can log in' ([bool]$admin)
$hall = Call POST '/admin/halls' @{ hallName = "LH-$suffix"; buildingName = 'Smoke Block'; centerLat = 5.1160; centerLng = -1.2995; radiusMeters = 40 } $admin
Check 'hall created' ($hall.id -gt 0)
$bad = CallExpectError POST '/admin/halls' @{ hallName = 'X'; buildingName = 'Y'; centerLat = 5.1; centerLng = -1.3; radiusMeters = 5 } $admin
Check 'radius below 10 m rejected (400)' ($bad.Status -eq 400) "got $($bad.Status)"

Write-Host '2. Registration and approval'
Call POST '/auth/register' @{ email = "lec$suffix@uni.test"; password = $pw; fullName = "Lecturer $suffix"; role = 'LECTURER' } | Out-Null
Call POST '/auth/register' @{ email = "stu$suffix@uni.test"; password = $pw; fullName = "Student $suffix"; role = 'STUDENT'; indexNumber = "IDX$suffix" } | Out-Null
$pre = CallExpectError POST '/auth/login' @{ email = "stu$suffix@uni.test"; password = $pw }
Check 'pending account cannot log in (403)' ($pre.Status -eq 403 -and $pre.Code -eq 'ACCOUNT_PENDING') "got $($pre.Status) $($pre.Code)"
$pending = Call GET '/admin/users?status=PENDING' $null $admin
$lecId = ($pending | Where-Object { $_.email -eq "lec$suffix@uni.test" }).id
$stuId = ($pending | Where-Object { $_.email -eq "stu$suffix@uni.test" }).id
Call POST "/admin/users/$lecId/approve" $null $admin | Out-Null
Call POST "/admin/users/$stuId/approve" $null $admin | Out-Null
$lec = (Call POST '/auth/login' @{ email = "lec$suffix@uni.test"; password = $pw }).token
$stu = (Call POST '/auth/login' @{ email = "stu$suffix@uni.test"; password = $pw }).token
Check 'approved users can log in' ([bool]$lec -and [bool]$stu)

Write-Host '3. RBAC'
Check 'student blocked from admin API (403)' ((CallExpectError GET '/admin/users' $null $stu).Status -eq 403)
Check 'lecturer blocked from student API (403)' ((CallExpectError GET '/student/courses' $null $lec).Status -eq 403)
Check 'no token gives 401' ((CallExpectError GET '/lecturer/courses').Status -eq 401)

Write-Host '4. Course and enrollment'
$course = Call POST '/admin/courses' @{ courseCode = "SM$suffix"; courseTitle = 'Smoke Testing'; lecturerId = $lecId } $admin
Call POST "/admin/courses/$($course.id)/enrollments" @{ studentIds = @($stuId) } $admin | Out-Null
$stats = Call GET '/lecturer/courses' $null $lec
Check 'lecturer sees 1 enrolled student' (($stats | Where-Object { $_.courseId -eq $course.id }).enrolledCount -eq 1)

Write-Host '5. Session state machine and QR'
$s = Call POST '/lecturer/sessions' @{ courseId = $course.id; hallId = $hall.id; durationMinutes = 15 } $lec
Check 'session starts in START_WINDOW' ($s.phase -eq 'START_WINDOW')
$dup = CallExpectError POST '/lecturer/sessions' @{ courseId = $course.id; hallId = $hall.id; durationMinutes = 15 } $lec
Check 'second open session for the course rejected (409)' ($dup.Status -eq 409)
$qr1 = Call GET "/lecturer/sessions/$($s.id)/qr" $null $lec
Check 'opening QR is for checkpoint START' ($qr1.checkpoint -eq 'START' -and $qr1.token -like "ATT1.$($s.id).S.*")
Start-Sleep -Seconds ($qr1.stepSeconds + 1)
$qr2 = Call GET "/lecturer/sessions/$($s.id)/qr" $null $lec
Check 'QR token rotated after one step' ($qr1.token -ne $qr2.token)
$early = CallExpectError POST "/lecturer/sessions/$($s.id)/open-closing" @{ durationMinutes = 10 } $lec
Check 'cannot open closing check-in before locking opening (409)' ($early.Status -eq 409 -and $early.Code -eq 'INVALID_TRANSITION')

Write-Host '6. Confirm pipeline fails fast (student has no registered face)'
$active = Call GET '/student/sessions/active' $null $stu
Check 'student sees the open session' (@($active).Count -eq 1)
$tmp = Join-Path $env:TEMP 'smoke.jpg'
[IO.File]::WriteAllBytes($tmp, [byte[]](0xFF, 0xD8, 0xFF, 0xD9))
$ch = Call GET '/attendance/liveness-challenge' $null $stu
$out = & curl.exe -s -w "`n%{http_code}" -X POST "$Base/attendance/confirm" -H "Authorization: Bearer $stu" `
    -F "sessionId=$($s.id)" -F "qrToken=$($qr2.token)" -F 'latitude=5.1160' -F 'longitude=-1.2995' -F 'accuracyMeters=10' `
    -F "gpsTimestampMs=$([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds())" -F "challenge=$($ch.challenge)" `
    -F "challengeIssuedAtMs=$($ch.issuedAtMs)" -F "challengeSignature=$($ch.signature)" `
    -F "frame=@$tmp;type=image/jpeg" -F "challengeFrame=@$tmp;type=image/jpeg"
$lines = $out -split "`n"
Check 'confirm without a registered face returns 403 FACE_NOT_REGISTERED' (($lines[-1].Trim() -eq '403') -and ($lines[0] -match 'FACE_NOT_REGISTERED')) ($out -join ' ')
Remove-Item $tmp -ErrorAction SilentlyContinue

Write-Host '7. Close the session'
Call POST "/lecturer/sessions/$($s.id)/lock-opening" $null $lec | Out-Null
Call POST "/lecturer/sessions/$($s.id)/open-closing" @{ durationMinutes = 5 } $lec | Out-Null
$qr3 = Call GET "/lecturer/sessions/$($s.id)/qr" $null $lec
Check 'closing QR is for checkpoint END' ($qr3.checkpoint -eq 'END' -and $qr3.token -like "ATT1.$($s.id).E.*")
$closed = Call POST "/lecturer/sessions/$($s.id)/close" $null $lec
Check 'session is CLOSED' ($closed.phase -eq 'CLOSED')
$rec = Call GET "/lecturer/sessions/$($s.id)/records" $null $lec
Check 'student without check-ins is ABSENT' (($rec | Where-Object { $_.studentId -eq $stuId }).finalStatus -eq 'ABSENT')
$csv = Invoke-WebRequest -Uri "$Base/lecturer/sessions/$($s.id)/export.csv" -Headers @{ Authorization = "Bearer $lec" } -UseBasicParsing
Check 'CSV export works' ($csv.Content -match 'Index Number')

Write-Host ''
if ($script:failures -eq 0) { Write-Host 'ALL CHECKS PASSED' -ForegroundColor Green; exit 0 }
Write-Host "$($script:failures) CHECK(S) FAILED" -ForegroundColor Red
exit 1
