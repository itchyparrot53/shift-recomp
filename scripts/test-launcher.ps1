# Tests the launcher's checkers of the disc image and of the title update on this PC against the real files, which it only reads.
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$bin = "$root\tools\android\jdk21\bin"
$out = "$root\logs\launcher-test"
New-Item -ItemType Directory -Force "$out\classes" | Out-Null
$iso = (Get-ChildItem -LiteralPath $root -Filter '*.iso' | Select-Object -First 1).FullName
& "$bin\javac.exe" -encoding UTF-8 -d "$out\classes" "$root\android\java\com\shift\recomp\Disc.java" "$root\android\java\com\shift\recomp\DiscSearch.java" "$root\android\java\com\shift\recomp\Update.java" "$root\android\java\com\shift\recomp\Chip.java" "$root\android\tests\ChipTest.java" "$root\android\tests\DiscTest.java" "$root\android\tests\UpdateTest.java"
if ($LASTEXITCODE) { exit 1 }
& "$bin\java.exe" '-Djava.awt.headless=true' -cp "$out\classes" com.shift.recomp.DiscTest $iso $out
if ($LASTEXITCODE) { exit 1 }
# With a log of the Thor, where there is one (scripts/thor-speed.py keeps them).
$log = Get-ChildItem "$root\logs\thor-speed" -Recurse -Filter most.log -ErrorAction SilentlyContinue | Sort-Object LastWriteTime | Select-Object -Last 1
& "$bin\java.exe" -cp "$out\classes" com.shift.recomp.ChipTest $(if ($log) { $log.FullName })
if ($LASTEXITCODE) { exit 1 }
$update = (Get-ChildItem -LiteralPath "$root\updates\v3" -Recurse -File -Filter 'TU_*' | Select-Object -First 1).FullName
& "$bin\java.exe" -cp "$out\classes" com.shift.recomp.UpdateTest $update "$root\updates\v3\unpacked" "$out\update"
exit $LASTEXITCODE
