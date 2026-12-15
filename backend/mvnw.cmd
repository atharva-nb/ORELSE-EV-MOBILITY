@echo off
@setlocal EnableExtensions EnableDelayedExpansion

if exist "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot" (
    set "JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
)

set "PATH=%JAVA_HOME%\bin;C:\ProgramData\chocolatey\lib\maven\apache-maven-3.10.2\bin;%PATH%"

mvn %*
