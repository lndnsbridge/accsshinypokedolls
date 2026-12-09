[CmdletBinding()]
param(
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$GradleCache = $(if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $HOME ".gradle" }),
    [switch]$Offline
)
$ErrorActionPreference = 'Stop'
$project = Split-Path $PSScriptRoot -Parent
$runtime = Join-Path $project 'runtime-test'
if (-not $JavaHome) { throw 'Set JAVA_HOME to a JDK 21 installation or pass -JavaHome.' }
$java = Join-Path $JavaHome 'bin\java.exe'
if (-not (Test-Path -LiteralPath $java)) { throw "Java 21 missing: $java" }
$env:JAVA_HOME = $JavaHome
$env:GRADLE_USER_HOME = $GradleCache

Push-Location $project
try {
    $buildArgs = @('check', 'remapJar', 'remapGameTestJar')
    if ($Offline) { $buildArgs += '--offline' }
    & .\gradlew.bat @buildArgs
    if ($LASTEXITCODE -ne 0) { throw 'Build failed.' }
    New-Item -ItemType Directory -Path "$runtime\mods" -Force | Out-Null
    if (-not (Test-Path -LiteralPath "$runtime\fabric-server-launch.jar")) {
        # Official installer; all files and the disposable test world stay inside this project.
        Invoke-WebRequest -Uri 'https://maven.fabricmc.net/net/fabricmc/fabric-installer/1.1.2/fabric-installer-1.1.2.jar' -OutFile "$runtime\fabric-installer.jar"
        Copy-Item -LiteralPath "$GradleCache\caches\fabric-loom\1.21.1\minecraft-server.jar" -Destination "$runtime\server.jar"
        & $java -jar "$runtime\fabric-installer.jar" server -mcversion 1.21.1 -loader 0.17.2 -dir $runtime
        if ($LASTEXITCODE -ne 0) { throw 'Isolated test launcher installation failed.' }
    }
    foreach ($name in @('pokeblocks-1.5.0-1.21.1.jar','Cobblemon-fabric-1.8.2+1.21.1.jar','shinycookie-fabric-0.2.1.jar','geckolib-fabric-1.21.1-4.9.3.jar')) {
        Copy-Item -LiteralPath "$project\libs\$name" -Destination "$runtime\mods\$name" -Force
    }
    foreach ($dependency in @('fabric-api\0.116.6+1.21.1','fabric-gametest-api-v1\2.0.5+6fc22b9919')) {
        $jar = Get-ChildItem -LiteralPath "$GradleCache\caches\modules-2\files-2.1\net.fabricmc.fabric-api\$dependency" -Recurse -File |
            Where-Object { $_.Extension -eq '.jar' -and $_.Name -notlike '*sources*' } | Select-Object -First 1
        if (-not $jar) { throw "Missing cached test dependency: $dependency" }
        Copy-Item -LiteralPath $jar.FullName -Destination "$runtime\mods" -Force
    }
    Copy-Item -LiteralPath "$project\build\libs\[ACCS] ShinyPokedolls 1.0.0.jar" -Destination "$runtime\mods" -Force
    Copy-Item -LiteralPath "$project\build\libs\accsshinypokedolls-gametest.jar" -Destination "$runtime\mods" -Force
    @('server-ip=127.0.0.1','server-port=0','online-mode=false','spawn-protection=0','view-distance=2','simulation-distance=2') |
        Set-Content -LiteralPath "$runtime\server.properties"

    Push-Location $runtime
    try {
        foreach ($phase in @('interaction','restart')) {
            $arguments = @('-Xmx3G','-Dfabric-api.gametest',"-Dfabric-api.gametest.report-file=../build/$phase-results.xml")
            if ($phase -eq 'restart') { $arguments += '-Daccssp.restart-verify=true' }
            $reportPath = "$project\build\$phase-results.xml"
            if (Test-Path -LiteralPath $reportPath) { Remove-Item -LiteralPath $reportPath }
            & $java @arguments -jar fabric-server-launch.jar nogui *> "$project\build\$phase-console.log"
            if ($LASTEXITCODE -ne 0) { throw "$phase test process failed; see build/$phase-console.log" }
            if (-not (Test-Path -LiteralPath $reportPath)) { throw "$phase test report missing." }
            [xml]$report = Get-Content -LiteralPath $reportPath -Raw
            if ($report.SelectNodes('//testcase').Count -lt 1 -or $report.SelectNodes('//failure | //error').Count -gt 0) {
                throw "$phase integration tests failed."
            }
            Write-Output "$phase integration tests: PASS"
        }
        Get-FileHash -LiteralPath "$runtime\mods\[ACCS] ShinyPokedolls 1.0.0.jar" -Algorithm SHA256 |
            Select-Object Hash | ConvertTo-Json | Set-Content -LiteralPath "$project\build\tested-release.json"
    } finally { Pop-Location }
} finally { Pop-Location }
