@echo off
javac -d server server\VoiceServer.java
javac -d client client\VoiceClientGUI.java
echo Compiled server and client. Use start_all.bat to run.
pause
