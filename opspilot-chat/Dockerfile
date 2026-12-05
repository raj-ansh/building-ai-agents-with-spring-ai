# Chapter 22: the OpsPilot image. Build the jar first, then the image:
#   mvn -pl opspilot-chat -am package -DskipTests
#   docker build -t opspilot-chat:1.0 opspilot-chat
# The JRE tag is pinned: the same build gives the same image.
ARG JRE=eclipse-temurin:21.0.13.1_2-jre-noble

# Stage 1: split the Spring Boot jar into layers.
FROM ${JRE} AS layers
WORKDIR /build
COPY target/opspilot-chat-*.jar application.jar
RUN java -Djarmode=tools -jar application.jar \
        extract --layers --destination extracted

# Stage 2: the image that runs. Libraries change least, so they come
# first; a code change rebuilds only the last layer.
FROM ${JRE}
RUN useradd --system --uid 10001 opspilot
WORKDIR /app
COPY --from=layers /build/extracted/dependencies/ ./
COPY --from=layers /build/extracted/spring-boot-loader/ ./
COPY --from=layers /build/extracted/snapshot-dependencies/ ./
COPY --from=layers /build/extracted/application/ ./
USER opspilot
# Without this the JVM takes a quarter of the container's memory.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "application.jar"]
