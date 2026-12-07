@echo off
cd /d "%~dp0"
if not exist target\classes javac -encoding UTF-8 -d target\classes src\main\java\com\cqu\whiteboard\*.java
start javaw -Dfile.encoding=UTF-8 -cp "target\classes" com.cqu.whiteboard.WhiteboardClient 127.0.0.1 Client
