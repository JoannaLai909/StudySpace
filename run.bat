@echo off
rem StudySpace - compile and start (Windows)
rem Usage: run.bat              formal SQLite mode (data\studyspace.db)
rem        run.bat data\demo.db  use another database file
rem        run.bat --demo       DEMO ONLY in-memory data
cd /d "%~dp0"
if not exist out mkdir out
javac --release 17 -encoding UTF-8 -cp "lib/*" -sourcepath src -d out src/studyspace/Main.java
if errorlevel 1 (
  echo Compile failed. Please check that JDK 17 or later is installed.
  pause
  exit /b 1
)
java -cp "out;lib/*" studyspace.Main %*
