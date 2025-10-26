#!/bin/bash
java -cp server VoiceServer &
sleep 1
java -cp client VoiceClientGUI &
echo "Started server and client."
