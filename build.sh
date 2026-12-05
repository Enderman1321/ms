#!/bin/sh
mvn clean package && mkdir -p jars && cp */target/MineStar*.jar jars/ && ls jars
