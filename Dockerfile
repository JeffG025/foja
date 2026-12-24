FROM node:24-slim AS web
WORKDIR /web
RUN npm install -g pnpm@11.1.1
COPY web/package.json web/pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile
COPY web .
RUN pnpm build

FROM maven:3.9-eclipse-temurin-21 AS servidor
WORKDIR /servidor
COPY servidor/pom.xml .
RUN mvn -B -q dependency:go-offline
COPY servidor/src ./src
COPY --from=web /web/dist ./src/main/resources/static
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre
# Un PDF puede pedir letras que no trae incluidas
RUN apt-get update && apt-get install -y --no-install-recommends fontconfig fonts-liberation && rm -rf /var/lib/apt/lists/*
WORKDIR /app
RUN useradd foja && mkdir datos && chown foja datos
COPY --from=servidor /servidor/target/foja-*.jar foja.jar
COPY documentos ./documentos
COPY examen ./examen
ENV ANFITRION=0.0.0.0 PUERTO=8095 FOJA_DATOS=/app/datos FOJA_EJEMPLOS=/app/documentos FOJA_EXAMEN=/app/examen FOJA_BD_EMBEBIDA=false
USER foja
VOLUME /app/datos
EXPOSE 8095
CMD ["java", "-jar", "foja.jar"]
