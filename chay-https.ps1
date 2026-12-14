# Chay app bang HTTPS de thu GPS tren dien thoai (chi dung khi phat trien).
# Cach chay:  powershell -ExecutionPolicy Bypass -File .\chay-https.ps1
# File nay khong dau de PowerShell 5.1 hien dung.

Set-Location $PSScriptRoot
$port = 8443

# IP cua may trong mang dang co Internet
$ip = (Get-NetIPConfiguration |
    Where-Object { $_.IPv4DefaultGateway -and $_.NetAdapter.Status -eq 'Up' } |
    Select-Object -First 1).IPv4Address.IPAddress
if (-not $ip) { Write-Host 'Khong tim thay mang. Hay ket noi Wi-Fi roi chay lai.'; exit 1 }

New-Item -ItemType Directory -Force certs | Out-Null
if (-not (Test-Path certs\password.txt)) {
    [guid]::NewGuid().ToString('N') | Set-Content certs\password.txt -Encoding ascii
    Remove-Item certs\giasu.p12 -ErrorAction SilentlyContinue
}
$password = (Get-Content certs\password.txt).Trim()

# Tao chung chi moi khi chua co hoac IP thay doi
$oldIp = if (Test-Path certs\ip.txt) { (Get-Content certs\ip.txt).Trim() } else { '' }
if ($oldIp -ne $ip -or -not (Test-Path certs\giasu.p12)) {
    Remove-Item certs\giasu.p12 -ErrorAction SilentlyContinue
    $javaHome = ((cmd /c 'java -XshowSettings:properties -version 2>&1' | Select-String 'java.home') -split '=')[1].Trim()
    & "$javaHome\bin\keytool.exe" -genkeypair -alias giasu -keyalg RSA -keysize 2048 -validity 825 `
        -storetype PKCS12 -keystore certs\giasu.p12 -storepass $password `
        -dname 'CN=Gia Su (thu nghiem)' -ext "SAN=dns:localhost,ip:127.0.0.1,ip:$ip"
    if (-not (Test-Path certs\giasu.p12)) { Write-Host 'Khong tao duoc chung chi.'; exit 1 }
    $ip | Set-Content certs\ip.txt -Encoding ascii
}

$env:SERVER_PORT = "$port"
$env:SERVER_SSL_KEY_STORE = 'file:./certs/giasu.p12'
$env:SERVER_SSL_KEY_STORE_PASSWORD = $password
$env:SERVER_SSL_KEY_STORE_TYPE = 'PKCS12'
# Them cong HTTP chi cho may nay; ten cookie rieng de khong vuong cookie cu
$env:APP_LOCALHTTPPORT = '8080'
# Ma QR va link chia se tro toi dia chi dien thoai mo duoc
$env:APP_PUBLICURL = "https://${ip}:$port"
$env:SERVER_SERVLET_SESSION_COOKIE_NAME = 'CORELINK_SESSION'

Write-Host ''
Write-Host 'Tren may tinh:   http://localhost:8080'
Write-Host "Tren dien thoai: https://${ip}:$port   (cung Wi-Fi voi may tinh)"
Write-Host 'Tren dien thoai, trinh duyet se canh bao chung chi tu ky: chon Nang cao -> Tiep tuc truy cap.'
Write-Host 'Dung app: Ctrl+C.  Luu y: phai tat ban dang chay o cong 8080 truoc.'
Write-Host ''

try { .\mvnw.cmd spring-boot:run }
finally {
    Remove-Item Env:SERVER_PORT, Env:SERVER_SSL_KEY_STORE, Env:SERVER_SSL_KEY_STORE_PASSWORD, Env:SERVER_SSL_KEY_STORE_TYPE, Env:APP_LOCALHTTPPORT, Env:APP_PUBLICURL, Env:SERVER_SERVLET_SESSION_COOKIE_NAME -ErrorAction SilentlyContinue
}
