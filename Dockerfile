# Imagem usada pela hospedagem (Render). Duas etapas: compila com Maven e roda só o .jar.

# 1) Compilação
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src ./src
RUN mvn -q -DskipTests package

# 2) Execução
FROM eclipse-temurin:21-jre
# Roda com um usuário comum, sem poder de administrador dentro do contêiner: se alguém achar uma falha
# no app, não ganha controle total da máquina virtual. Só a pasta de fotos precisa aceitar gravação.
RUN groupadd --system app && useradd --system --gid app --home-dir /app --shell /usr/sbin/nologin app
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
RUN mkdir -p /app/uploads /app/logs && chown -R app:app /app/uploads /app/logs
USER app
# Perfil de produção: exige JWT_SECRET, DB_URL, DB_USER e DB_PASSWORD (ver application-prod.yml)
ENV SPRING_PROFILES_ACTIVE=prod
# Usa no máximo 75% da memória do servidor (o plano gratuito tem pouca)
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
