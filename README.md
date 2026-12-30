## Overview

Outputs log events in [JSON Lines](https://jsonlines.org) format (also known as NDJSON): one JSON object per line

## Features

* small footprint (only 500kb)
* high performance

## Requirements

* Java 21 or later
* SLF4J 2.0.x
* Logback 1.6.5 or later. Older versions have known vulnerabilities, but the encoder also works with 1.3.16 and 1.5.38

Logback and SLF4J are not bundled, the application provides them.

Older applications can use previous releases:

* Java 8: 1.0-8
* SLF4J 1.7 with Logback 1.2: `strilog-json-encoder-shaded-1` version 2.0-1. This artifact is no longer released,
  because Logback 1.2 is end-of-life and has known vulnerabilities without a fix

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
    <version>2.0-2</version>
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

## Fuzz testing

The `strilog-json-fuzz` module feeds random events to the encoder with [Jazzer](https://github.com/CodeIntelligenceTesting/jazzer)
and checks with another JSON parser that every event is one line of valid JSON with the same values.
The module is not published.

A normal build only runs saved inputs and an empty one. To search for new problems, run one test class at a time:

```shell
JAZZER_FUZZ=1 JAZZER_MAX_DURATION=10m ./mvnw test -pl strilog-json-fuzz -am \
    -Dtest=JsonLayoutFuzzTest -Dsurefire.failIfNoSpecifiedTests=false -Djacoco.skip=true
```

The other test class is `LogEventEncoderFuzzTest`. An input that breaks a test is saved to
`strilog-json-fuzz/src/test/resources`. Commit it together with the fix, then every build checks it.
