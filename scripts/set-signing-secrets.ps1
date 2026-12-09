<#
  Prepara la firma de las releases de SecureSMS:
    1. Si no existe, crea un keystore propio (PKCS12, RSA 4096, alias "securesms", ~27 años).
    2. Comprueba alias y contraseña con keytool.
    3. Crea en GitHub los cuatro secretos que usa .github/workflows/release.yml:
       SIGNING_KEYSTORE_BASE64, SIGNING_STORE_PASSWORD, SIGNING_KEY_ALIAS, SIGNING_KEY_PASSWORD

  Uso:
    .\scripts\set-signing-secrets.ps1
    .\scripts\set-signing-secrets.ps1 -Keystore C:\ruta\otro.jks -Alias otro -Repo alexwing/SecureSMS
    .\scripts\set-signing-secrets.ps1 -NoUpload     # solo crea/comprueba el keystore

  Las contraseñas se piden sin mostrarlas, se pasan a keytool por variable de entorno
  y no se guardan en ningún fichero. Requiere un JDK (keytool) y gh con sesión iniciada.

  IMPORTANTE: guarda el keystore y su contraseña con copia de seguridad, fuera del repo.
  Si se pierden, no podrás publicar actualizaciones que se instalen encima de la app.
#>
param(
    [string]$Keystore = "$env:USERPROFILE\.android\securesms-release.jks",
    [string]$Alias = "securesms",
    [string]$Repo = "alexwing/SecureSMS",
    [switch]$NoUpload
)

$ErrorActionPreference = "Stop"
$PassEnv = "SECURESMS_KEYSTORE_PASS"

function Read-Secret([string]$prompt) {
    $secure = Read-Host -Prompt $prompt -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }
}

function Find-Keytool {
    $cmd = Get-Command keytool -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    if ($env:JAVA_HOME) {
        $candidate = Join-Path $env:JAVA_HOME "bin\keytool.exe"
        if (Test-Path $candidate) { return $candidate }
    }
    throw "No se encuentra keytool: instala un JDK o define JAVA_HOME."
}

function Invoke-Keytool {
    # keytool escribe su progreso en stderr; con "Stop" PowerShell 5.1 lo trataría como error.
    $ErrorActionPreference = "Continue"
    $out = & $script:keytool @args 2>&1 | ForEach-Object { "$_" }
    $script:KeytoolExit = $LASTEXITCODE
    $out
}

function Set-RepoSecret([string]$name, [string]$value) {
    if ([string]::IsNullOrEmpty($value)) { throw "El valor de $name está vacío." }
    gh secret set $name --repo $Repo --body $value
    if ($LASTEXITCODE -ne 0) { throw "gh no pudo crear $name." }
}

$keytool = Find-Keytool

if (-not $NoUpload) {
    if (-not (Get-Command gh -ErrorAction SilentlyContinue)) { throw "No se encuentra gh (GitHub CLI)." }
    gh auth status *> $null
    if ($LASTEXITCODE -ne 0) { throw "gh no tiene sesión iniciada: ejecuta 'gh auth login'." }
}

Write-Host "Repositorio: $Repo"
Write-Host "Keystore:    $Keystore"
Write-Host "Alias:       $Alias"

try {
    if (Test-Path $Keystore) {
        Write-Host "El keystore ya existe: se usa tal cual."
        $password = Read-Secret "Contraseña del keystore"
        $env:SECURESMS_KEYSTORE_PASS = $password
    } else {
        Write-Host "El keystore no existe: se va a crear uno nuevo."
        $password = Read-Secret "Contraseña nueva (mínimo 12 caracteres)"
        if ($password.Length -lt 12) { throw "La contraseña tiene menos de 12 caracteres. No se ha creado nada." }
        $again = Read-Secret "Repite la contraseña"
        if ($password -ne $again) { throw "Las contraseñas no coinciden. No se ha creado nada." }
        Remove-Variable again

        $dir = Split-Path -Parent $Keystore
        if (-not (Test-Path $dir)) { New-Item -ItemType Directory -Force $dir | Out-Null }

        $env:SECURESMS_KEYSTORE_PASS = $password
        # En PKCS12 la clave usa la misma contraseña que el almacén.
        Invoke-Keytool -genkeypair -storetype PKCS12 -keystore $Keystore -alias $Alias `
            -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=SecureSMS" `
            "-storepass:env" $PassEnv "-keypass:env" $PassEnv | Out-Null
        if ($KeytoolExit -ne 0 -or -not (Test-Path $Keystore)) { throw "keytool no pudo crear el keystore." }
        Write-Host "Keystore creado."
    }

    # Comprobaciones: contraseña y alias por separado.
    $listing = Invoke-Keytool -list -keystore $Keystore "-storepass:env" $PassEnv
    if ($KeytoolExit -ne 0) { throw "La contraseña del keystore no es correcta. No se ha subido nada." }
    Invoke-Keytool -list -keystore $Keystore -alias $Alias "-storepass:env" $PassEnv | Out-Null
    if ($KeytoolExit -ne 0) {
        $aliases = $listing | Where-Object { $_ -match 'PrivateKeyEntry' } | ForEach-Object { ($_ -split ',')[0].Trim() }
        throw "El alias '$Alias' no existe. Alias disponibles: $($aliases -join ', '). Usa -Alias. No se ha subido nada."
    }
    Write-Host "keytool: contraseña y alias correctos."
    Invoke-Keytool -list -v -keystore $Keystore -alias $Alias "-storepass:env" $PassEnv |
        Where-Object { $_ -match 'SHA256:' } | Select-Object -First 1 | ForEach-Object { Write-Host "Huella del certificado:$($_ -replace '^\s*SHA256:', ' ')" }

    if ($NoUpload) {
        Write-Host "Modo -NoUpload: no se ha subido nada a GitHub."
        return
    }

    $keystoreBase64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path $Keystore)))
    Set-RepoSecret "SIGNING_KEYSTORE_BASE64" $keystoreBase64
    Set-RepoSecret "SIGNING_STORE_PASSWORD" $password
    Set-RepoSecret "SIGNING_KEY_ALIAS" $Alias
    Set-RepoSecret "SIGNING_KEY_PASSWORD" $password

    Write-Host ""
    gh secret list --repo $Repo
    Write-Host "Listo. Para publicar: git tag v0.1.0; git push origin v0.1.0"
    Write-Host "Haz copia de seguridad de $Keystore y de su contraseña."
} finally {
    Remove-Item "Env:\$PassEnv" -ErrorAction SilentlyContinue
    Remove-Variable password, keystoreBase64 -ErrorAction SilentlyContinue
}
