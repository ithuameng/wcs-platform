@echo off
chcp 65001 >nul
set JAVA_HOME=D:\jdk-17
set PATH=D:\jdk-17\bin;D:\maven\apache-maven-3.9.16\bin;%PATH%
cd /d F:\wcs-platform
call D:\maven\apache-maven-3.9.16\bin\mvn.cmd -q -o -pl wcs-app -am -DskipTests compile
echo EXIT_CODE=%ERRORLEVEL%
