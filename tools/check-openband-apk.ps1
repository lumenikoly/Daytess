# Verify the distribution built by AGP, including manifest entries contributed by libraries.
param(
    [Parameter(Mandatory)] [string] $Apk,
    [string] $Sdk = $env:ANDROID_HOME
)
$ErrorActionPreference = 'Stop'
$apkPath = (Resolve-Path -LiteralPath $Apk).Path
$analyzer = Join-Path $Sdk 'cmdline-tools/latest/bin/apkanalyzer.bat'
[xml] $manifest = (& $analyzer manifest print $apkPath) -join [Environment]::NewLine
if ($LASTEXITCODE -ne 0) { throw "APK Analyzer failed for $apkPath" }

$ns = [Xml.XmlNamespaceManager]::new($manifest.NameTable)
$ns.AddNamespace('android', 'http://schemas.android.com/apk/res/android')
if ($manifest.manifest.package -ne 'app.openband.android') { throw 'Unexpected application ID' }
$launchers = $manifest.SelectNodes("/manifest/application/*[intent-filter[action[@android:name='android.intent.action.MAIN'] and category[@android:name='android.intent.category.LAUNCHER']]]", $ns)
if ($launchers.Count -ne 1 -or $launchers[0].name -ne 'app.openband.android.OpenBandActivity') {
    throw 'Expected one Daytess launcher'
}
foreach ($permission in 'android.permission.INTERNET', 'nodomain.freeyourgadget.internethelper.INTERNET') {
    if ($manifest.SelectSingleNode("/manifest/uses-permission[@android:name='$permission']", $ns)) {
        throw "Unexpected network permission: $permission"
    }
}
foreach ($entry in @{
    'nodomain.freeyourgadget.gadgetbridge.activities.ControlCenterv2' = 'app.openband.android.OpenBandActivity'
    'nodomain.freeyourgadget.gadgetbridge.activities.AuthKeyActivity' = 'app.openband.android.BandKeyActivity'
}.GetEnumerator()) {
    $alias = $manifest.SelectSingleNode("/manifest/application/activity-alias[@android:name='$($entry.Key)']", $ns)
    if ($null -eq $alias -or $alias.targetActivity -ne $entry.Value) { throw "Broken route: $($entry.Key)" }
}

Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::OpenRead($apkPath)
try {
    foreach ($entry in $archive.Entries) {
        if ($entry.FullName -match '^classes\d*\.dex$') {
            # These ASCII literals survive both D8 and R8 when the original paths are present.
            $reader = [IO.StreamReader]::new($entry.Open(), [Text.Encoding]::ASCII)
            try {
                $dex = $reader.ReadToEnd()
                foreach ($marker in 'nodomain.freeyourgadget.gadgetbridge.command.DEBUG_HEAP_DUMP',
                        'decryptionKey: {}', 'encryptionKey: {}', 'decryptionNonce: {}', 'encryptionNonce: {}') {
                    if ($dex.Contains($marker)) { throw "Forbidden diagnostic marker in $($entry.FullName): $marker" }
                }
            } finally {
                $reader.Dispose()
            }
        }
        if ($entry.FullName -match '^assets/(fossil_hr/|workouts/exercises/(garmin|zeppos)\.json$)') {
            throw "Unexpected vendor asset: $($entry.FullName)"
        }
    }
} finally {
    $archive.Dispose()
}
Write-Output "Daytess APK verified: $apkPath"
