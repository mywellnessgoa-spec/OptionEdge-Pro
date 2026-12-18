#!/bin/bash
set -eu
d=$(mktemp -d)
jar=${JSON_JAR:-$d/json.jar}
if [ ! -f "$jar" ]; then
 curl --retry 3 -fsSL https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar -o "$jar"
fi
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$jar" -d "$d" app/src/main/java/com/optionedge/pro/{ReviewPolicy,PaperArchive,PaperReview,MarketResearch,StrategyResearch,OptionSnapshot,PlanProtocol,ExpiryRisk,ManagementRisk,Book,Scenario,Feed,Orders,ExecutionGuard,MarketSessionManager}.java tests/*.java
java -ea -cp "$d:$jar" RiskTest
echo 'PASS risk thresholds'
java -ea -cp "$d:$jar" com.optionedge.pro.EngineTest
java -ea -cp "$d:$jar" com.optionedge.pro.ArchiveTest
java -ea -cp "$d:$jar" com.optionedge.pro.ExecutionGuardTest
