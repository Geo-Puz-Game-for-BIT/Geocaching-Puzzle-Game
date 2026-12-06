param(
    [string]$Java = 'D:\Android\Android Studio\jbr\bin\java.exe',
    [string]$GradleCache = (Join-Path $env:USERPROFILE '.gradle\caches\modules-2\files-2.1')
)
$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path $PSScriptRoot -Parent
function Jar([string]$module, [string]$version) {
    $found = Get-ChildItem (Join-Path $GradleCache "$module\$version") -Recurse -Filter *.jar | Select-Object -First 1
    if (-not $found) { throw "Missing cached jar: $module $version" }
    return $found.FullName
}
$jars = @(
    (Jar 'org.jetbrains.kotlin\kotlin-compiler-embeddable' '2.2.21'),
    (Jar 'org.jetbrains.kotlin\kotlin-stdlib' '2.2.21'),
    (Jar 'org.jetbrains.kotlin\kotlin-script-runtime' '2.2.21'),
    (Jar 'org.jetbrains.kotlin\kotlin-reflect' '2.2.10'),
    (Jar 'org.jetbrains.kotlin\kotlin-daemon-embeddable' '2.2.21'),
    (Jar 'org.jetbrains.kotlinx\kotlinx-coroutines-core-jvm' '1.10.2'),
    (Jar 'org.jetbrains.kotlinx\kotlinx-datetime-jvm' '0.6.2'),
    (Jar 'org.jetbrains\annotations' '13.0'),
    (Jar 'junit\junit' '4.13.2'),
    (Jar 'org.hamcrest\hamcrest-core' '1.3')
    (Jar 'com.google.code.gson\gson' '2.11.0')
)
$classPath = $jars -join [IO.Path]::PathSeparator
$sourceRoot = Join-Path $repoRoot 'android-app\app\src'
$files = @('main\java\com\bitse\geotreasure\core\model\DomainModels.kt',
    'main\java\com\bitse\geotreasure\core\location\GeoMath.kt',
    'main\java\com\bitse\geotreasure\core\map\CampusMapFlow.kt',
    'main\java\com\bitse\geotreasure\core\map\CampusTransitFlow.kt',
    'main\java\com\bitse\geotreasure\core\map\CampusTransitReviewLoader.kt',
    'main\java\com\bitse\geotreasure\core\map\VectorMapProjection.kt',
    'main\java\com\bitse\geotreasure\core\map\MapExperienceController.kt',
    'main\java\com\bitse\geotreasure\core\map\MapProgressSession.kt',
    'main\java\com\bitse\geotreasure\core\map\MapAccountAdapter.kt',
    'main\java\com\bitse\geotreasure\core\map\MapSnapshotMapping.kt',
    'main\java\com\bitse\geotreasure\core\map\CampusCalibrationCandidate.kt',
    'test\java\com\bitse\geotreasure\core\map\CampusMapFlowTest.kt',
    'test\java\com\bitse\geotreasure\core\map\VectorMapProjectionTest.kt',
    'test\java\com\bitse\geotreasure\core\map\MapExperienceControllerTest.kt',
    'test\java\com\bitse\geotreasure\core\map\CampusTransitFlowTest.kt',
    'test\java\com\bitse\geotreasure\core\map\CampusTransitReviewLoaderTest.kt',
    'test\java\com\bitse\geotreasure\core\map\MapAccountAdapterTest.kt',
    'test\java\com\bitse\geotreasure\core\map\MapProgressSessionTest.kt') | ForEach-Object { Join-Path $sourceRoot $_ }
$output = Join-Path $env:TEMP ('pinji-map-core-' + [guid]::NewGuid().ToString('N') + '.jar')
& $Java -cp $classPath org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 17 -classpath $classPath -d $output @files
if ($LASTEXITCODE -ne 0) { throw 'Kotlin compilation failed' }
& $Java "-Dpinji.transit.review=$(Join-Path $repoRoot 'docs\design\calibration-revised-2026-11-30\transit.review.json')" -cp "$output;$classPath" org.junit.runner.JUnitCore com.bitse.geotreasure.core.map.CampusMapFlowTest com.bitse.geotreasure.core.map.VectorMapProjectionTest com.bitse.geotreasure.core.map.MapExperienceControllerTest com.bitse.geotreasure.core.map.MapProgressSessionTest com.bitse.geotreasure.core.map.CampusTransitFlowTest com.bitse.geotreasure.core.map.CampusTransitReviewLoaderTest com.bitse.geotreasure.core.map.MapAccountAdapterTest
if ($LASTEXITCODE -ne 0) { throw 'Map core tests failed' }
