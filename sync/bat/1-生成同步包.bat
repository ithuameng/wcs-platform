@echo off
chcp 65001 >nul
title WCS同步 - 1.生成同步包（在平台上执行）
set GIT=D:\Git\cmd\git.exe
set TOOL=%USERPROFILE%\.codebuddy\skills\wcs-upstream-sync\scripts\sync_tool.py
set UP=F:\wcs-platform

echo ============================================
echo  第1步：生成同步包（打 tag + manifest + zip）
echo ============================================
echo.
echo 当前平台未提交的改动：
%GIT% -C %UP% status --short --untracked-files=no
echo.
echo （若上面有内容，请先到平台提交代码后再来）
echo.
set /p ok=确认生成同步包? (Y/N): 
if /i not "%ok%"=="Y" goto :end

py %TOOL% release --repo %UP%

echo.
echo 完成！同步包在 %UP%\sync\ 目录下
:end
echo.
pause
