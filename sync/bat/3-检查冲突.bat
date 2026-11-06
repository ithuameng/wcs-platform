@echo off
chcp 65001 >nul
>>"%~dp0_select_debug.log" echo ===== bat3 start %date% %time% drag-arg=[%~1] =====
title WCS同步 - 3.检查冲突（只读，不改文件）
set TOOL=%USERPROFILE%\.codebuddy\skills\wcs-upstream-sync\scripts\sync_tool.py
set UP=F:\wcs-platform
rem 下游项目: 拖拽项目文件夹到本bat上, 或运行后按菜单选择
set DOWN=%~1
call "%~dp0_select.bat" DOWN "%~1"
if not defined DOWN goto :end

echo ================================================
echo  第3步：检查冲突（只读报告，不会改任何文件）
echo ================================================
echo  下游项目: %DOWN%
echo.

rem 固定名同步包（1-生成同步包.bat 的产物）
set MANIFEST=%UP%\sync\wcs-sync-manifest-latest.json
if not exist "%MANIFEST%" echo [提示] 未找到同步包清单, 请先双击运行 1-生成同步包.bat & goto :end
echo 使用清单: %MANIFEST%
echo.

py %TOOL% report --repo "%DOWN%" --manifest "%MANIFEST%"

echo.
echo 分类含义:
echo   AUTO-NEW        直接新增(安全)          AUTO-OVERWRITE  直接覆盖(下游没改过,安全)
echo   REVIEW-NEW      同名冲突,需人工合并      REVIEW-CHANGED  双方都改过,需人工合并
echo   SKIP-UPSTREAM   规则跳过(配置/SQL等)     DELETE-UPSTREAM 上游删除了文件
echo.
echo 明细报告: %DOWN%\sync-state\ 目录下最新的 report-*.md
echo 有 REVIEW 冲突时, 建议让 CodeBuddy 来做合并。
:end
echo.
pause
