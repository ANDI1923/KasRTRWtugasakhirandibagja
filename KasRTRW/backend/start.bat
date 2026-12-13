@echo off
title Server KasRTRW
cd /d "%~dp0"

where node >nul 2>nul
if errorlevel 1 (
  echo Node.js belum terpasang. Install versi LTS dari https://nodejs.org lalu jalankan file ini lagi.
  pause
  exit /b 1
)

if not exist node_modules (
  echo Memasang dependency, tunggu sebentar...
  call npm install
  if errorlevel 1 (
    echo npm install gagal. Cek koneksi internet.
    pause
    exit /b 1
  )
)

set "ADB="
if defined ANDROID_HOME if exist "%ANDROID_HOME%\platform-tools\adb.exe" set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
if not defined ADB if exist "%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe" set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"

if defined ADB (
  "%ADB%" reverse tcp:3000 tcp:3000
  if errorlevel 1 (
    echo [!] adb reverse gagal. Pastikan HP tercolok USB dan Debugging USB aktif, lalu jalankan ulang file ini.
  ) else (
    echo [OK] HP terhubung ke server lewat kabel USB.
  )
) else (
  echo [!] adb tidak ditemukan. Aplikasi bisa tetap dipakai lewat Wi-Fi: isi alamat server dengan IP komputer.
)

echo.
echo Server berjalan di http://localhost:3000 - jangan tutup jendela ini.
echo.
node server.js
pause
