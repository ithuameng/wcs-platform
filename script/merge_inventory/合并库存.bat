@echo off
chcp 65001 >nul
title WMS库存 → WCS库位 匹配工具

:: 切换到自身所在目录
cd /d "%~dp0"

echo =====================================================
echo   检查 Python 环境 ...
echo =====================================================

:: 检测可用的 Python 命令
set PYTHON_CMD=
where python >nul 2>&1
if %errorlevel% equ 0 set PYTHON_CMD=python
where py >nul 2>&1
if %errorlevel% equ 0 set PYTHON_CMD=py
where python3 >nul 2>&1
if %errorlevel% equ 0 set PYTHON_CMD=python3

if "%PYTHON_CMD%"=="" (
    echo [错误] 未找到 Python，请先安装 Python 3
    pause
    exit /b 1
)

echo 使用 Python: %PYTHON_CMD%

:: 检查 openpyxl，没有则自动安装
echo.
echo 检查依赖库 openpyxl ...
%PYTHON_CMD% -c "import openpyxl" 2>nul
if %errorlevel% neq 0 (
    echo 正在安装 openpyxl ...
    %PYTHON_CMD% -m pip install openpyxl -q
    if %errorlevel% neq 0 (
        echo [错误] 安装 openpyxl 失败，请检查网络连接
        pause
        exit /b 1
    )
    echo openpyxl 安装完成
) else (
    echo openpyxl 已就绪
)

:: 检查文件是否存在
echo.
if not exist "库存导出.xlsx" (
    echo [错误] 缺少 库存导出.xlsx，请放到本目录
    pause
    exit /b 1
)

dir /b 库位管理_*.csv >nul 2>&1
if %errorlevel% neq 0 (
    echo [错误] 缺少 库位管理_*.csv，请放到本目录
    pause
    exit /b 1
)

echo 找到 WMS 库存：库存导出.xlsx
for %%f in (库位管理_*.csv) do (
    echo 找到 WCS 库位：%%f
    goto :found
)
:found

echo.
echo =====================================================
echo   开始匹配更新 ...
echo =====================================================
echo.

%PYTHON_CMD% "merge_inventory.py"