FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY . .
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -pl ruoyi-admin -am package -DskipTests

FROM eclipse-temurin:17-jre-jammy
RUN useradd --create-home --uid 10001 qx && mkdir -p /data/uploads /home/ruoyi/logs && chown -R qx:qx /data /home/ruoyi
WORKDIR /home/qx
COPY --from=build /src/ruoyi-admin/target/ruoyi-admin.jar /app.jar
USER qx
EXPOSE 8080
ENTRYPOINT ["java","-Xms128m","-Xmx512m","-Dfile.encoding=UTF-8","-jar","/app.jar"]
