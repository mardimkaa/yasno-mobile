@echo off
set JAVA_HOME=C:\Program Files\Android\Android Studio\jbr
set PATH=%JAVA_HOME%\bin;%PATH%
"D:\StudioProjects\SSS-main-V2\backend\gradlew.bat" -p "D:\StudioProjects\SSS-main-V2\backend" buildFatJar
if errorlevel 1 exit /b 1
"%JAVA_HOME%\bin\java.exe" -jar "D:\StudioProjects\SSS-main-V2\backend\build\libs\yasno-api-all.jar"
