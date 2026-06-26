#!/bin/bash
set -e
mkdir -p build
javac -d build *.java
jar cf prac7.jar -C build .
echo "Build successful. Run with:"
echo "  java -cp prac7.jar Main config.properties"