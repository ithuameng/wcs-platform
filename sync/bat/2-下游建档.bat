@echo off
chcp 65001 >nul
title WCS同步 - 2.下游建档（新项目只需一次）
set TOOL=%USERPROFILE%\.codebuddy\skills\wcs-upstream-sync\scripts\sync_tool.py
set UP=F:\wcs-platform
rem 下游项目: 拖拽项目文件夹到本bat上, 或运行后按菜单选择
set DOWN=%~1
call "%~dp0_select.bat" DOWN "%~1"
if not defined DOWN goto :end

echo ================================================
echo  第2步：下游建档 init-baseline（新项目仅首次需要）
echo ================================================
echo  下游项目: %DOWN%
echo.

rem 固定名同步包（1-生成同步包.bat 的产物）
set MANIFEST=%UP%\sync\wcs-sync-manifest-latest.json
if not exist "%MANIFEST%" echo [提示] 未找到同步包清单, 请先双击运行 1-生成同步包.bat & goto :end
echo 使用清单: %MANIFEST%
echo.
set /p ok=确认建档? (Y/N): 
if /i not "%ok%"=="Y" goto :end

py %TOOL% init-baseline --repo "%DOWN%" --manifest "%MANIFEST%"

echo.
echo 建档完成！基线保存在 %DOWN%\sync-state\baseline.json
echo 如果提示"基线已存在"，说明建过档了，正常跳过即可。
:end
echo.
pause
