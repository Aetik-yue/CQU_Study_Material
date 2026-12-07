@echo off
cd /d "%~dp0"
if not exist target\classes javac -encoding UTF-8 -d target\classes src\main\java\com\cqu\chat\*.java
start javaw -cp "target\classes" com.cqu.chat.ChatServerMain
