@echo off
cd /d "%~dp0"
if not exist target\classes javac -encoding UTF-8 -d target\classes src\main\java\com\cqu\whiteboard\*.java
start javaw -cp "target\classes" com.cqu.whiteboard.WhiteboardServerMain
