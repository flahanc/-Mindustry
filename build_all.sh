#!/bin/bash
set -e
javac -d server server/VoiceServer.java
javac -d client client/VoiceClientGUI.java
echo "Compiled server and client. Run start_all.sh to launch."
