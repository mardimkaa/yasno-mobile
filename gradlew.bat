@ECHO OFF
SETLOCAL
SET DIRNAME=%~dp0
SET APP_HOME=%DIRNAME%
SET CLASSPATH=%APP_HOME%gradle\wrapper\gradle-wrapper.jar

IF DEFINED JAVA_HOME (
  SET "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
  IF NOT EXIST "%JAVA_EXE%" SET "JAVA_EXE="
) 
IF NOT DEFINED JAVA_EXE (
  IF EXIST "C:\Program Files\Android\Android Studio\jbr\bin\java.exe" (
    SET "JAVA_EXE=C:\Program Files\Android\Android Studio\jbr\bin\java.exe"
  )
) 
IF NOT DEFINED JAVA_EXE (
  FOR /F "delims=" %%i IN ('where java 2^>NUL') DO SET "JAVA_EXE=%%i"
) 
IF NOT DEFINED JAVA_EXE (
  ECHO Java runtime not found. Set JAVA_HOME or install Android Studio JBR.
  EXIT /B 1
)

"%JAVA_EXE%" %DEFAULT_JVM_OPTS% %JAVA_OPTS% %GRADLE_OPTS% "-Dorg.gradle.appname=%~n0" -classpath "%CLASSPATH%" org.gradle.wrapper.GradleWrapperMain %*
ENDLOCAL
