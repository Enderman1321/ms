@echo off
mvn clean package && mkdir jars && copy /Y *\target\MineStar*.jar jars\
