# Builds the app, then the server, then a small image that runs both.
FROM node:24-slim AS app
WORKDIR /src/app
COPY app/package*.json ./
RUN npm ci
COPY app/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS server
WORKDIR /src/server
COPY server/pom.xml ./
RUN mvn -q dependency:go-offline
COPY server/src ./src
COPY --from=app /src/server/src/main/resources/static ./src/main/resources/static
RUN mvn -q package -DskipTests

FROM eclipse-temurin:21-jre-noble
RUN apt-get update && apt-get install -y --no-install-recommends libtesseract5 fontconfig fonts-dejavu-core && rm -rf /var/lib/apt/lists/*
WORKDIR /srv
COPY --from=server /src/server/target/snapfind.jar ./
COPY tessdata ./tessdata
# Unpacked, it starts faster than as one file
RUN java -Djarmode=tools -jar snapfind.jar extract --destination app && rm snapfind.jar \
    && useradd -r snapfind && mkdir data accounts && chown snapfind data accounts
USER snapfind
# Runs as the read-only demo unless told otherwise. For sign up and login, see "Accounts online" in README.md.
# The memory settings fit a small free host with 512 MB. Reading one picture at a time matters most.
ENV SNAPFIND_BIND=0.0.0.0 SNAPFIND_DEMO=true SNAPFIND_DATA=/srv/data SNAPFIND_TESSDATA=/srv/tessdata MALLOC_ARENA_MAX=2 OMP_THREAD_LIMIT=1 \
    SERVER_TOMCAT_THREADS_MAX=16 SERVER_TOMCAT_THREADS_MINSPARE=2 \
    JAVA_TOOL_OPTIONS="-Xmx140m -Xss512k -XX:+UseSerialGC -XX:ActiveProcessorCount=1 -XX:TieredStopAtLevel=1 -XX:ReservedCodeCacheSize=48m -XX:MinHeapFreeRatio=10 -XX:MaxHeapFreeRatio=25"
# Read the samples now, for both kinds of demo, so they open straight away. This also stops the build if reading doesn't work here.
RUN SNAPFIND_PREPARE=true java --enable-native-access=ALL-UNNAMED -jar app/snapfind.jar \
    && SNAPFIND_PREPARE=true SNAPFIND_MODE=accounts SNAPFIND_DEMO=false SNAPFIND_DATA=/srv/accounts \
       java --enable-native-access=ALL-UNNAMED -jar app/snapfind.jar \
    && rm -rf accounts/db
EXPOSE 8080
CMD ["java", "--enable-native-access=ALL-UNNAMED", "-jar", "app/snapfind.jar"]
