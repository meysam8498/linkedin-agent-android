@echo off
rem Starts LinkedIn Agent for desktop. Needs Java 17 or newer.
set "DIR=%~dp0"
java -jar "%DIR%linkedin-agent-desktop.jar" %*
