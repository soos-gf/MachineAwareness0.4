@echo off
setlocal
where java >nul 2>nul || (echo ERROR: Java is not installed.& exit /b 1)
where gradle >nul 2>nul || (echo ERROR: Gradle is not installed. Install Gradle 8.x first.& exit /b 1)
java -version 2>&1 | findstr /C:"17." >nul
if errorlevel 1 (
  echo WARNING: This project targets Java 17. Your default Java may not be Java 17.
  echo Set JAVA_HOME to a JDK 17 installation before building.
)
call gradle build
if errorlevel 1 (
  echo.
  echo BUILD FAILED. Copy the full Gradle output when reporting the error.
  exit /b 1
)
echo.
echo Build completed. Check build\libs\machineawareness-0.4.0.jar
endlocal
