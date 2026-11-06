@echo off
chcp 65001 >nul
title WCS同步 - 4.应用同步（先预览，再确认执行）
set TOOL=%USERPROFILE%\.codebuddy\skills\wcs-upstream-sync\scripts\sync_tool.py
set UP=F:\wcs-platform
rem 下游项目: 拖拽项目文件夹到本bat上, 或运行后按菜单选择
set DOWN=%~1
call "%~dp0_select.bat" DOWN "%~1"
if not defined DOWN goto :end

echo ================================================
echo  第4步：应用同步（先 dry-run 预览，确认后才写入）
echo ================================================
echo  下游项目: %DOWN%
echo  提醒: 有 REVIEW 冲突时, 只会自动处理安全项, 冲突文件留给人工/CodeBuddy
echo.

rem 固定名同步包（1-生成同步包.bat 的产物）
set MANIFEST=%UP%\sync\wcs-sync-manifest-latest.json
set ZIP=%UP%\sync\wcs-sync-latest-files.zip
if not exist "%MANIFEST%" echo [提示] 未找到同步包清单, 请先双击运行 1-生成同步包.bat & goto :end
if not exist "%ZIP%" echo [提示] 未找到文件包 zip, 请先双击运行 1-生成同步包.bat & goto :end
echo 使用清单: %MANIFEST%
echo 使用文件包: %ZIP%
echo.
echo ---------- 预览（dry-run, 不改文件） ----------
py %TOOL% apply --repo "%DOWN%" --manifest "%MANIFEST%" --zip "%ZIP%"
echo.
set /p ok=按上面计划执行? (Y/N): 
if /i not "%ok%"=="Y" goto :end

echo.
echo ---------- 正式执行 ----------
py %TOOL% apply --repo "%DOWN%" --manifest "%MANIFEST%" --zip "%ZIP%" --yes
echo.
echo 完成！建议检查后自行 git commit。
:end
echo.
pause
