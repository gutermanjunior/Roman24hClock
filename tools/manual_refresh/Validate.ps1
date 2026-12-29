[CmdletBinding()]
param([string]$WatchSerial, [switch]$InstallProvider)
$ErrorActionPreference = 'Stop'
Push-Location (Join-Path $PSScriptRoot '../..')
try {
    function Invoke-Checked([string]$Program, [string[]]$Arguments) {
        & $Program @Arguments
        if ($LASTEXITCODE -ne 0) { throw "$Program failed ($LASTEXITCODE)" }
    }
    Invoke-Checked git @('status','--short','--branch')
    Invoke-Checked git @('rev-parse','HEAD')
    Invoke-Checked git @('diff','--check')
    Invoke-Checked '.\gradlew.bat' @('--version')
    Invoke-Checked '.\gradlew.bat' @(':solar-engine:test',':solar-provider:test',':solar-provider:assembleDebug',':watchface:assembleDebug','--rerun-tasks','--console=plain')
    $reports = Get-ChildItem './solar-provider/build/test-results/testDebugUnitTest' -Filter 'TEST-*.xml'
    foreach ($suite in 'RefreshGateTest','ManualRefreshTest','LocationPolicyEngineTest') {
        $file = $reports | Where-Object { $_.Name.EndsWith(".$suite.xml") } | Select-Object -First 1
        if (!$file) { throw "Missing test report for $suite" }
        $result = ([xml](Get-Content -LiteralPath $file.FullName -Raw)).testsuite
        if ([int]$result.tests -lt 1 -or [int]$result.skipped -or [int]$result.errors -or [int]$result.failures) {
            throw "Incomplete test suite $suite"
        }
        Write-Host "$suite OK ($($result.tests))"
    }
    if ($InstallProvider) {
        if (!$WatchSerial -or $WatchSerial.StartsWith('emulator-')) { throw 'Supply the physical watch serial from adb devices -l' }
        $apk = (Resolve-Path './solar-provider/build/outputs/apk/debug/solar-provider-debug.apk').Path
        Invoke-Checked adb @('-s',$WatchSerial,'get-state')
        $characteristics = Invoke-Checked adb @('-s',$WatchSerial,'shell','getprop','ro.build.characteristics')
        if ($characteristics -notmatch '\bwatch\b' -or $characteristics -match 'emulator') { throw 'Unexpected target' }
        Invoke-Checked adb @('-s',$WatchSerial,'install','-r',$apk)
    }
} finally {
    Pop-Location
}
