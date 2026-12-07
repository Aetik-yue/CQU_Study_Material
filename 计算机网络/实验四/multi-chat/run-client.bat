@echo off
cd /d "%~dp0"
if not exist target\classes javac -encoding UTF-8 -d target\classes src\main\java\com\cqu\chat\*.java
start javaw -Dfile.encoding=UTF-8 -cp "target\classes" com.cqu.chat.ChatClient 127.0.0.1 Client
