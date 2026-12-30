## Overview

Outputs log events in [JSON Lines](https://jsonlines.org) format (also known as NDJSON): one JSON object per line

## Features

* small footprint (only 500kb)
* high performance
* zero allocation while creating json

## Requirements

Java 21 or later. Releases up to 1.0-8 work on Java 8.

Logback and SLF4J are not bundled, the application provides them.

| Artifact                         | SLF4J | Logback                                              |
|----------------------------------|-------|------------------------------------------------------|
| `strilog-json-encoder-shaded`    | 2.0.x | built with 1.6.10, checked with 1.3.16 and 1.5.38    |
| `strilog-json-encoder-shaded-1`  | 1.7.x | built with 1.2.13                                    |

Use Logback 1.6.5 or later when possible. Logback 1.2.x is end-of-life and has known vulnerabilities
without a fix, so `strilog-json-encoder-shaded-1` is only for applications that cannot move to SLF4J 2.

## Include to pom.xml

```xml
<repositories>
    <repository>
        <id>pne</id>
        <name>payneteasy repo</name>
        <url>https://maven.pne.io</url>
    </repository>
</repositories>

<dependency>
    <groupId>com.payneteasy.strilog-encoder</groupId>
    <artifactId>strilog-json-encoder-shaded</artifactId>
    <version>1.0-4</version>
</dependency>
```

## Configure logback.xml

```xml
<property scope="context" name="app-name"     value="example"   />
<property scope="context" name="app-instance" value="example-1" />

<appender name="STDOUT" class="ch.qos.logback.core.ConsoleAppender">
    <encoder class="com.payneteasy.strilog.encoder.json.JsonEncoder">
    </encoder>
</appender>

<appender name="JSON_ONE_FILE" class="ch.qos.logback.core.FileAppender">
    <file>/var/log/example-app/logs/json.log</file>
    <append>true</append>
    <immediateFlush>false</immediateFlush>
    <encoder class="com.payneteasy.strilog.encoder.json.JsonEncoder">
    </encoder>
</appender>

<appender name="JSON" class="ch.qos.logback.core.rolling.RollingFileAppender">
    <rollingPolicy class="ch.qos.logback.core.rolling.TimeBasedRollingPolicy">
      <fileNamePattern>/var/log/example-app/json/json-%d{yyyy-MM-dd-HH}.log</fileNamePattern>
      <maxHistory>30</maxHistory>
      <totalSizeCap>3GB</totalSizeCap>
    </rollingPolicy>
    <encoder class="com.payneteasy.strilog.encoder.json.JsonEncoder">
    </encoder>
</appender>

```
