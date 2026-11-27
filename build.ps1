param(
    [switch]$Test,
    [switch]$Run,
    [switch]$Cli,
    [string]$RepoPath = ""
)

$ErrorActionPreference = "Stop"
$ProjectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path

function Resolve-JdkTool([string]$ToolName) {
    $cmd = Get-Command $ToolName -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }

    if ($env:JAVA_HOME) {
        $candidate = Join-Path $env:JAVA_HOME "bin\$ToolName.exe"
        if (Test-Path $candidate) { return $candidate }
    }

    $adoptiumDirs = Get-ChildItem "C:\Program Files\Eclipse Adoptium\jdk-*" -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending
    foreach ($dir in $adoptiumDirs) {
        $candidate = Join-Path $dir.FullName "bin\$ToolName.exe"
        if (Test-Path $candidate) { return $candidate }
    }

    throw "Could not find $ToolName. Please ensure JDK 21 is installed and on PATH or JAVA_HOME."
}

$Javac = Resolve-JdkTool "javac"
$Java = Resolve-JdkTool "java"
$Jar = Resolve-JdkTool "jar"

$MainOut = Join-Path $ProjectRoot "target\classes"
$TestOut = Join-Path $ProjectRoot "target\test-classes"
$ToolsDir = Join-Path $ProjectRoot ".tools"
$JunitJar = Join-Path $ToolsDir "junit-platform-console-standalone-1.11.4.jar"
$JunitUrl = "https://repo1.maven.org/maven2/org/junit/platform/junit-platform-console-standalone/1.11.4/junit-platform-console-standalone-1.11.4.jar"

New-Item -ItemType Directory -Force -Path $MainOut | Out-Null
$mainSources = Get-ChildItem (Join-Path $ProjectRoot "src\main\java") -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }

Write-Host "Compiling main sources ($($mainSources.Count) files)..."
& $Javac --release 21 -encoding UTF-8 -d $MainOut $mainSources
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$JarFile = Join-Path $ProjectRoot "target\backtrack-1.0.0.jar"
$ManifestFile = Join-Path $ProjectRoot "target\MANIFEST.MF"
Set-Content -Path $ManifestFile -Value "Main-Class: com.backtrack.ui.Main`r`n" -Encoding ASCII
& $Jar cfm $JarFile $ManifestFile -C $MainOut .
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Write-Host "Packaged $JarFile"

if ($Test -or (-not $Run -and -not $Cli)) {
    New-Item -ItemType Directory -Force -Path $ToolsDir | Out-Null
    New-Item -ItemType Directory -Force -Path $TestOut | Out-Null
    if (-not (Test-Path $JunitJar)) {
        Write-Host "Downloading JUnit 5 Platform Console Standalone..."
        Invoke-WebRequest -Uri $JunitUrl -OutFile $JunitJar
    }

    $testSources = Get-ChildItem (Join-Path $ProjectRoot "src\test\java") -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }
    Write-Host "Compiling test sources ($($testSources.Count) files)..."
    & $Javac --release 21 -encoding UTF-8 -cp "$MainOut;$JunitJar" -d $TestOut $testSources
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    Write-Host "Running JUnit 5 test suite..."
    & $Java -jar $JunitJar execute --class-path "$MainOut;$TestOut" --scan-class-path
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

if ($Cli) {
    $argsList = @("--cli")
    if ($RepoPath) { $argsList += $RepoPath }
    & $Java -jar $JarFile @argsList
} elseif ($Run) {
    $argsList = @()
    if ($RepoPath) { $argsList += $RepoPath }
    & $Java -jar $JarFile @argsList
}
