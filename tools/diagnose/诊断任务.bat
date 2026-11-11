@echo off
chcp 65001 >nul
setlocal enabledelayedexpansion
title WCS 任务诊断 - 日志驱动
color 0F

set "HERE=%~dp0"
set "LOGDIR=%HERE%..\..\logs"

rem 允许把一个日志目录拖到本 bat 图标上，替换默认 logs 目录
if "%~1"=="" goto :pick_py
if not exist "%~1\" goto :pick_py
set "LOGDIR=%~1"

:pick_py
set "PY="
where py >nul 2>nul
if errorlevel 1 goto :try_python
set "PY=py"
goto :py_ok
:try_python
where python >nul 2>nul
if errorlevel 1 goto :no_python
set "PY=python"
:py_ok

if not exist "%LOGDIR%\" goto :no_logs

rem 支持命令行/快捷方式直接传任务号：诊断任务.bat SYS-9A9D2374
if "%~1"=="" goto :menu
if exist "%~1\" goto :menu
set "CODE=%~1"
goto :run

:menu
cls
echo ==============================================================
echo    WCS 任务诊断工具
echo ==============================================================
echo    日志目录: %LOGDIR%
echo.
echo    直接输入 任务号 或 货位号 后回车：
echo       任务号示例  SYS-9A9D2374
echo       货位号示例  B02-02-27-01
echo.
echo    输入 L 列出最近的任务号   输入 Q 退出
echo ==============================================================
echo.
set "CODE="
set /p "CODE= 请输入: "
if not defined CODE goto :menu
set "CODE=%CODE: =%"
if /i "%CODE%"=="Q" goto :end
if /i "%CODE%"=="L" goto :list
if /i "%CODE%"=="/L" goto :list

:run
if not defined CODE goto :menu
echo.
"%PY%" "%HERE%task_diagnose.py" --code "%CODE%" --log-dir "%LOGDIR%"
echo.
set "AGAIN="
set /p "AGAIN= 继续诊断其他单号? (Y/N): "
if /i "%AGAIN%"=="Y" goto :menu
if /i "%AGAIN%"=="L" goto :list
goto :end

:list
echo.
"%PY%" "%HERE%task_diagnose.py" --list --log-dir "%LOGDIR%"
echo.
pause
goto :menu

:no_python
echo.
echo [错误] 未检测到 Python 3，无法解析日志（需要解压 .gz 归档）。
echo    安装地址: https://www.python.org/downloads/
echo    安装时务必勾选 "Add python.exe to PATH"。
echo.
pause
goto :end

:no_logs
echo.
echo [错误] 日志目录不存在: %LOGDIR%
echo    可把 logs 文件夹直接拖到本 bat 图标上重新运行。
echo.
pause
goto :end

:end
endlocal
exit /b 0
