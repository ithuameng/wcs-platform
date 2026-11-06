@echo off
rem 公共组件: 选择下游项目。其他 bat 通过 call 调用:
rem   call "%~dp0_select.bat" DOWN "%~1"
rem   成功后变量 DOWN = 所选项目路径
setlocal enabledelayedexpansion
set "__out="

rem 用法1: 把项目文件夹拖到 bat 图标上, 路径由 %~2 传入
if not "%~2"=="" set "__out=%~2" & goto :done

rem 用法2: 双击运行, 从注册表菜单选序号
set "REG=%~dp0下游项目.txt"
if not exist "%REG%" echo [错误] 未找到项目注册表: %REG% & goto :done

echo 可用的下游项目:
set n=0
for /f "usebackq eol=; delims=" %%p in ("%REG%") do (
    set /a n+=1
    echo    !n!. %%p
)
if %n%==0 echo [错误] 注册表为空, 请先在 下游项目.txt 中添加项目路径 & goto :done

set /p idx=请输入序号, 直接回车为 1: 
if not defined idx set "idx=1"
set "idx=%idx: =%"

set j=0
for /f "usebackq eol=; delims=" %%p in ("%REG%") do (
    set /a j+=1
    if "!idx!"=="!j!" set "__out=%%p"
)
if not defined __out echo [错误] 无效序号: !idx!

:done
endlocal & set "%~1=%__out%"
goto :eof
