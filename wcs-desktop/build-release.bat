@echo off
chcp 65001 >nul
setlocal EnableDelayedExpansion
cd /d "%~dp0"

rem ============================================================
rem  WCS-Desktop 一键打包发布脚本
rem  1. 输入新版本号与更新内容
rem  2. 自动更新 package.json / package-lock.json 版本号
rem  3. 写入 build\release-notes.md（供 electron-builder 写入 latest.yml）
rem  4. 构建桌面包，并把新版本包复制到下方配置的绝对路径
rem ============================================================

rem 发布目录（绝对路径），与后端 application.yml 的 app.desktop-update.dir 保持一致
set "DEPLOY_DIR=F:\wcs-platform\desktop-updates"

title WCS-Desktop 打包发布

echo ============================================
echo   WCS-Desktop 一键打包发布
echo   发布目录: !DEPLOY_DIR!
echo ============================================
echo.

where node >nul 2>nul
if errorlevel 1 goto no_node
where npm >nul 2>nul
if errorlevel 1 goto no_node

if not exist "node_modules" goto no_modules
goto start

:no_node
echo [错误] 未检测到 node/npm，请先安装 Node.js 并加入 PATH
pause
exit /b 1

:no_modules
echo [错误] 未找到 node_modules，请先在本目录执行 npm install
pause
exit /b 1

:start
for /f "usebackq delims=" %%v in (`node -p "JSON.parse(require('fs').readFileSync('package.json','utf8')).version"`) do set "CUR_VER=%%v"
if "!CUR_VER!"=="" goto read_version_failed
echo 当前版本: v!CUR_VER!
echo.

set "NEW_VER="
set /p "NEW_VER=请输入新版本号（直接回车保持 v!CUR_VER!）: "
if "!NEW_VER!"=="" set "NEW_VER=!CUR_VER!"

rem 校验版本号格式：x.y.z 或 x.y.z-后缀
node -e "const v=process.argv[1];const r=/^\d+\.\d+\.\d+(-[0-9A-Za-z.]+)?$/;process.exit(r.test(v)?0:1)" "!NEW_VER!"
if errorlevel 1 goto bad_version

echo.
echo 请输入本次更新内容（可多行，每行一条；直接回车空行结束）：
echo 例如：1. 修复 xxx 问题，2. 优化 xxx 功能
set "NOTES_FILE=build\release-notes.md"
type nul > "!NOTES_FILE!"

:input_notes
set "LINE="
set /p "LINE=> "
if "!LINE!"=="" goto notes_done
>>"!NOTES_FILE!" echo(!LINE!
goto input_notes

:notes_done
for %%A in ("!NOTES_FILE!") do set "NOTES_SIZE=%%~zA"
if "!NOTES_SIZE!"=="0" goto empty_notes

echo.
echo --------------------------------------------
echo 版本号: v!NEW_VER!
echo 更新内容:
type "!NOTES_FILE!"
echo --------------------------------------------
echo 发布目录: !DEPLOY_DIR!
echo.

set "CONFIRM="
set /p "CONFIRM=确认开始打包发布？(Y/N，默认 Y): "
if /i "!CONFIRM!"=="N" goto cancelled

if "!NEW_VER!"=="!CUR_VER!" goto build
echo.
echo 正在更新版本号...
call npm version !NEW_VER! --no-git-tag-version --allow-same-version >nul
if errorlevel 1 goto version_failed

:build
echo.
echo 开始构建，请稍候...
call npm run electron:build
if errorlevel 1 goto build_failed

set "SETUP=release\WCS-Desktop Setup !NEW_VER!.exe"
set "BLOCKMAP=release\WCS-Desktop Setup !NEW_VER!.exe.blockmap"
set "LATEST=release\latest.yml"
if not exist "!SETUP!" goto missing_artifact
if not exist "!BLOCKMAP!" goto missing_artifact
if not exist "!LATEST!" goto missing_artifact

if not exist "!DEPLOY_DIR!" mkdir "!DEPLOY_DIR!"
echo.
echo 正在复制新版本包到发布目录...
copy /y "!SETUP!" "!DEPLOY_DIR!\" >nul
if errorlevel 1 goto copy_failed
copy /y "!BLOCKMAP!" "!DEPLOY_DIR!\" >nul
if errorlevel 1 goto copy_failed
copy /y "!LATEST!" "!DEPLOY_DIR!\" >nul
if errorlevel 1 goto copy_failed

echo.
echo [完成] v!NEW_VER! 已发布到 !DEPLOY_DIR!
echo   - WCS-Desktop Setup !NEW_VER!.exe
echo   - WCS-Desktop Setup !NEW_VER!.exe.blockmap
echo   - latest.yml
echo 提示: 旧版本安装包未删除，如不需要可手动清理。
pause
exit /b 0

:empty_notes
echo [提示] 更新内容不能为空，请重新输入：
goto input_notes

:read_version_failed
echo [错误] 读取 package.json 版本号失败
pause
exit /b 1

:bad_version
echo [错误] 版本号格式不正确，应为 1.0.6 或 1.0.6-beta.1
pause
exit /b 1

:cancelled
echo 已取消发布
pause
exit /b 0

:version_failed
echo [错误] 更新版本号失败
pause
exit /b 1

:build_failed
echo [错误] 构建失败，请查看上方日志
pause
exit /b 1

:missing_artifact
echo [错误] 未找到构建产物，请检查 release 目录
echo   需要: !SETUP!
echo   需要: !BLOCKMAP!
echo   需要: !LATEST!
pause
exit /b 1

:copy_failed
echo [错误] 复制发布文件失败，请检查发布目录权限
pause
exit /b 1
