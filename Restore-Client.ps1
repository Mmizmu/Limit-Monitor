$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
$dest = "app/src/main/jniLibs/arm64-v8a"
New-Item -Type Directory -Force $dest,build/native | Out-Null
$archive = "build/native/codex.tgz"
curl.exe -fLsS --retry 2 https://github.com/openai/codex/releases/download/rust-v0.179.0/codex-aarch64-unknown-linux-musl.tar.gz -o $archive
if ($LASTEXITCODE -ne 0 -or (Get-FileHash $archive).Hash -ne "822d7addc8c196cb61a6e34a6f5f95bbd8a60932c348784e70d6535582097a04") { throw "Archive check failed" }
tar.exe -xf $archive -C build/native codex-aarch64-unknown-linux-musl
$file = "build/native/codex-aarch64-unknown-linux-musl"
if ($LASTEXITCODE -ne 0 -or (Get-FileHash $file).Hash -ne "EE3D5DC0B4AA3DD3AD758D580B91DAC0E88A464D24E49C4E506D965969BBF6AC") { throw "Binary check failed" }
Copy-Item $file "$dest/libmetercli.so"

