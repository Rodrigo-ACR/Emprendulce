# ---------- 1. Compilar ----------
FROM maven:3.9-eclipse-temurin-21 AS compilar
WORKDIR /app
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src src
RUN mvn -q package -DskipTests

# ---------- 2. Correr (imagen chica, sin Maven ni el código) ----------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
# La carpeta /datos es donde se guardan las fotos (en tu PC queda en 3.Proyecto\Archivos)
RUN addgroup -S app && adduser -S app -G app && mkdir -p /datos && chown app:app /datos
USER app
COPY --from=compilar /app/target/archivos-*.jar app.jar
EXPOSE 8084
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
